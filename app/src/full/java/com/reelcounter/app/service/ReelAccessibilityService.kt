package com.reelcounter.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.reelcounter.app.core.Box
import com.reelcounter.app.core.BrakePolicy
import com.reelcounter.app.core.Landing
import com.reelcounter.app.core.PageSnap
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.Scroll
import com.reelcounter.app.core.SwipeTracker
import com.reelcounter.app.data.AtLimit
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.ProblemLog
import com.reelcounter.app.data.Settings
import com.reelcounter.app.overlay.BrakeOverlay
import com.reelcounter.app.overlay.PillOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Counts short videos and shows the live counter.
 *
 * Privacy: Android only delivers events from the apps the user switched on (see [limitToChosenApps]).
 * Only list positions and sizes are read, never text. The counter is drawn as an accessibility
 * overlay, which is why the app needs no "display over other apps" permission.
 */
class ReelAccessibilityService : AccessibilityService() {
    private lateinit var store: FeedbrakeStore
    private lateinit var pill: PillOverlay
    private lateinit var brake: BrakeOverlay
    private lateinit var notifier: CounterNotifier

    private val main = Handler(Looper.getMainLooper())
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val swipes = SwipeTracker()

    private class Session(val platform: Platform, var confirmedById: Boolean) {
        val startedAt = SystemClock.elapsedRealtime()
        var lastSwipeAt = startedAt
        var lastTickAt = startedAt
        var unsavedMillis = 0L
        var missedChecks = 0

        /** The list that holds the videos, and the item that filled the screen last time. */
        var list: AccessibilityNodeInfo? = null
        var page: AccessibilityNodeInfo? = null
        /** A new page seen without a scroll, waiting to see whether the scroll is still to come. */
        var pending: AccessibilityNodeInfo? = null
        var pendingSince = 0L
        /** When the video on screen came to rest, while it still has to be watched long enough. */
        var arrivedAt: Long? = null
        var counted = 0
        var swipes = 0
        /** Times in a row this list stopped somewhere a video feed would not. */
        var misses = 0
    }

    /** A feed that looked like videos once. It has to do so twice in a row before it counts. */
    private class Candidate(
        val platform: Platform,
        val list: Box,
        val page: AccessibilityNodeInfo?,
        val isNew: Boolean,
        val landedAt: Long,
    ) {
        val seenAt = SystemClock.elapsedRealtime()
    }

    private var session: Session? = null
    private var candidate: Candidate? = null
    private var gestureList: AccessibilityNodeInfo? = null
    private var gesturePlatform: Platform? = null
    private var gestureStartedAt = 0L
    private var lastScrollAt = 0L
    private var viewerCheckQueued = false
    private var scrollsSeen = 0
    private var pausing = false
    private var turnedOffByUs = false
    private var connectedAt = 0L
    private var appListReady = false
    private var wasPowered = true

    override fun onServiceConnected() {
        store = FeedbrakeStore.get(this)
        pill = PillOverlay(this, store, onLeave = ::leaveFeed)
        brake = BrakeOverlay(this, store, onLeave = ::leaveFeed)
        notifier = CounterNotifier(this)
        running = this
        pausing = false
        turnedOffByUs = false
        connectedAt = SystemClock.elapsedRealtime()
        appListReady = false
        wasPowered = store.settings.value.power
        // Android may reuse this object after disconnecting it, and by then the old scope is gone.
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        notifier.clearOffReminder()
        ProblemLog.add(this, "connected")
        scope.launch { store.settings.collect { onSettingsChanged(it) } }
        main.postDelayed(sendAppListAfterSettings, APP_LIST_CHECK_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (running !== this) return
        val pkg = event.packageName?.toString() ?: return
        val settings = store.settings.value
        settings.pauseApp(pkg)?.let { app ->
            // Nothing else is ever looked at in these apps, only that one opened.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) pauseFor(app)
            return
        }
        if (!settings.power) return
        val platform = settings.trackedApp(pkg) ?: return
        when {
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED -> onScrolled(event, platform)
            // Without a named player there is nothing to look for, so leave the app alone. Every look
            // interrupts it, and a news feed changes many times a second while posts load.
            session != null || platform.viewerIds.isNotEmpty() -> queueViewerCheck()
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        shutDown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutDown()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (running === this) pill.reposition()
    }

    private fun shutDown() {
        if (running !== this) return
        endSession()
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        running = null
        val after = "after ${SystemClock.elapsedRealtime() - connectedAt} ms, app list sent: $appListReady, switch: ${AutoPause.isSwitchedOn(this)}"
        ProblemLog.add(this, if (turnedOffByUs) "off, by Feedbrake, $after" else "off, by the phone or in settings, $after")
        when {
            pausing -> Unit
            turnedOffByUs || !store.settings.value.power -> CounterService.stop(this)
            // Some phones only suspend the service for a moment, for example while Settings is open.
            else -> CounterService.waitForReturn(this)
        }
    }

    private fun switchOff() {
        turnedOffByUs = true
        // Normally this object is disconnected long before this runs, which cancels it. Queued
        // first, so that an immediate disconnect cancels it too.
        main.postDelayed({
            ProblemLog.add(this, "switching off did not work")
            pausing = false
            turnedOffByUs = false
            CounterService.start(this)
            notifier.showCouldNotTurnOff()
        }, SWITCH_OFF_MS)
        disableSelf()
    }

    /** Really switches the service off, then leaves [CounterService] to watch for the app closing. */
    private fun pauseFor(app: Platform, openedByUs: Boolean = false) {
        if (pausing) return
        pausing = true
        ProblemLog.add(this, "a chosen app opened")
        val watching = CounterService.pauseFor(this, app)
        switchOff()
        if (!openedByUs) notifier.showReopen(app)
        if (!watching) {
            CounterService.stop(this)
            notifier.showOffReminder(app.displayName)
        }
    }

    // --- Settings -------------------------------------------------------------------------------

    private fun onSettingsChanged(settings: Settings) {
        if (appListReady) limitToChosenApps(appsToWatch(settings))
        if (settings.power != wasPowered) {
            ProblemLog.add(this, if (settings.power) "power button on" else "power button off")
            if (settings.power) notifier.clearOffReminder() else notifier.showPoweredOff()
        }
        wasPowered = settings.power
        if (settings.power && settings.notification) CounterService.start(this) else CounterService.stop(this)
        if (!settings.power) {
            main.removeCallbacks(settleGesture)
            gestureList = null
            dropCandidate()
            endSession()
            return
        }
        val s = session ?: return
        if (s.platform !in settings.platforms) endSession() else showCounter(s, settings)
    }

    /**
     * Changing the service while the user is still on the page that switched it on seems to make
     * some phones (seen on OriginOS) switch it straight off again. Until they leave, the list in
     * accessibility_service_config.xml applies, which is just the built-in apps.
     */
    private val sendAppListAfterSettings = object : Runnable {
        override fun run() {
            val front = frontWindow()?.packageName?.toString()
            if (front == null || "settings" in front) {
                main.postDelayed(this, APP_LIST_CHECK_MS)
                return
            }
            appListReady = true
            limitToChosenApps(appsToWatch(store.settings.value))
            ProblemLog.add(this@ReelAccessibilityService, "app list sent")
        }
    }

    /** With the power off, only the apps Feedbrake has to disappear for, as they object even when it does nothing. */
    private fun appsToWatch(settings: Settings): Set<Platform> =
        if (settings.power) settings.platforms + settings.pauseApps else settings.pauseApps.toSet()

    /** Android then never sends this service anything from any other app. */
    private fun limitToChosenApps(platforms: Set<Platform>) {
        val packages = platforms.flatMap { it.packageNames }
        val info = serviceInfo ?: return
        // An empty list would mean "every app", so fall back to our own package.
        val wanted = packages.ifEmpty { listOf(packageName) }
        if (info.packageNames?.toSet() == wanted.toSet()) return
        info.packageNames = wanted.toTypedArray()
        serviceInfo = info
    }

    // --- Counting -------------------------------------------------------------------------------

    private fun onScrolled(event: AccessibilityEvent, platform: Platform) {
        scrollsSeen++
        val list = event.sourceOnly() ?: return
        val box = list.box()
        val metrics = resources.displayMetrics
        if (!PageSnap.isFeedSized(box, metrics.widthPixels, metrics.heightPixels)) return

        // Close the previous app's session first, or ending it later would wipe this gesture.
        if (session != null && session?.platform != platform) endSession()
        if (candidate != null && candidate?.platform != platform) dropCandidate()
        if (gestureList != null && gestureList != list) swipes.discardGesture()
        lastScrollAt = SystemClock.elapsedRealtime()
        if (gestureList == null) gestureStartedAt = lastScrollAt
        // The video may be on its way out. Whether it was depends on where this swipe ends.
        main.removeCallbacks(countWatched)
        gestureList = list
        gesturePlatform = platform
        swipes.onScroll(Scroll(event.fromIndex, event.toIndex, event.scrollDeltaX, event.scrollDeltaY))
        main.removeCallbacks(settleGesture)
        main.postDelayed(settleGesture, SETTLE_MS)
    }

    private val settleGesture = Runnable {
        val list = gestureList ?: return@Runnable
        val platform = gesturePlatform ?: return@Runnable
        gestureList = null
        gesturePlatform = null
        settle(list, platform)
        session?.let(::waitUntilWatched)
    }

    private fun settle(list: AccessibilityNodeInfo, platform: Platform) {
        val byId = isViewerOpen(platform)
        if (!byId && !platform.videosOnly) {
            settleByShape(list, platform)
            return
        }
        candidate = null
        val resting = if (list.refresh()) PageSnap.isResting(list.box(), list.childBoxes()) else false
        // The list the app itself marks as its player needs no further proof.
        val isShortVideoFeed = resting ?: byId || list == viewerList(platform)
        if (!isShortVideoFeed) {
            swipes.discardGesture()
            logSwipe(platform, "ignored, not a full-page feed: ${list.className}, ${list.childCount} children")
            return
        }
        val s = startSession(platform, byId)
        val before = s.page
        s.list = list
        s.page = pageIn(list) ?: s.page
        s.pending = null
        val changed = if (before == null || s.page == null) null else before != s.page
        val detail = swipes.toString()
        swipes.settle(list.box().height, changed)
        s.lastSwipeAt = SystemClock.elapsedRealtime()
        s.swipes++
        logSwipe(platform, "$detail, page changed: $changed, ${swipes.landing}${leftAfter(s)}")
        onLanded(s, lastScrollAt)
    }

    // --- Watched long enough? -------------------------------------------------------------------

    /** A video counts once it has been on screen for [WATCH_MS]. One that is skipped never does. */
    private fun onLanded(s: Session, at: Long) {
        when (swipes.landing) {
            Landing.NEW -> s.arrivedAt = at
            Landing.SEEN -> s.arrivedAt = null
            Landing.SAME -> Unit
        }
    }

    private fun waitUntilWatched(s: Session) {
        main.removeCallbacks(countWatched)
        val since = s.arrivedAt ?: return
        main.postDelayed(countWatched, (since + WATCH_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0))
    }

    private val countWatched = object : Runnable {
        override fun run() {
            val s = session ?: return
            if (s.arrivedAt == null) return
            if (!isStillWatching(s, SystemClock.elapsedRealtime()) || hasLeftPage(s)) {
                // Look again shortly. If it really is gone, the session ends or the new page is noticed.
                main.postDelayed(this, VIEWER_CHECK_MS)
                return
            }
            s.arrivedAt = null
            swipes.markWatched()
            logSwipe(s.platform, "watched ${WATCH_MS / 1000} s, counted 1")
            onNewVideo(s)
        }
    }

    /** For apps that report no usable scrolling, where [lookForNewPage] may not have noticed yet. */
    private fun hasLeftPage(s: Session): Boolean {
        if (swipes.knowsPosition || !(s.confirmedById || s.platform.videosOnly)) return false
        val list = viewerList(s.platform) ?: s.list?.takeIf { it.refresh() } ?: return false
        val page = pageIn(list) ?: return false
        return s.page != null && page != s.page
    }

    private fun leftAfter(s: Session): String {
        val since = s.arrivedAt ?: return ""
        return if (swipes.landing == Landing.SAME) "" else ", skipped one after ${gestureStartedAt - since} ms"
    }

    /**
     * For apps that don't name their video player, such as Facebook. Their news feed scrolls in the
     * same kind of list, so a feed must come to rest on a single page twice in a row, having really
     * changed page, before anything counts. The first video is then added if it was watched.
     */
    private fun settleByShape(list: AccessibilityNodeInfo, platform: Platform) {
        val onScreen = list.refresh()
        val box = list.box()
        // Most scrolling here is the news feed. Recognise that without making the app describe its posts.
        val glance = if (onScreen) list.glanceAtChildren() else emptyList()
        if (PageSnap.isPlainFeed(box, glance) && !PageSnap.isWholePages(swipes.distance, box.height)) {
            logSwipe(platform, "ignored, a feed of posts: ${list.className}, ${glance.size} children")
            onNotVideos(list)
            return
        }
        val boxes = if (onScreen) list.childBoxes() else emptyList()
        if (!PageSnap.isSinglePage(box, boxes)) {
            val shape = boxes.take(4).joinToString { "${percent(it.top - box.top, box)}-${percent(it.bottom - box.top, box)}%" }
            logSwipe(platform, "ignored, not one full page: ${list.className}, ${boxes.size} children at $shape, glance ${glance.size} of ${list.childCount}")
            onNotVideos(list)
            return
        }
        // Another list in the same app, such as the news feed after Reels, has to prove itself again.
        val s = session?.takeIf { it.list == null || it.list == list }
        val first = candidate?.takeIf { SystemClock.elapsedRealtime() - it.seenAt < IDLE_LIMIT_MS && it.list == box }
        if (s == null && first == null) dropCandidate(keepGesture = true)

        val page = pageIn(list)
        val before = if (s != null) s.page else first?.page
        val changed = if (before == null || page == null) null else before != page
        val distance = swipes.distance
        val wholePages = PageSnap.isWholePages(distance, box.height)
        val detail = swipes.toString()
        val firstWatched = s == null && first?.isNew == true && gestureStartedAt - first.landedAt >= WATCH_MS
        if (firstWatched) swipes.markWatched()
        swipes.settle(box.height, changed)
        val moved = changed == true || swipes.knowsPosition || wholePages
        val left = s?.let(::leftAfter).orEmpty()
        logSwipe(platform, "$detail, page changed: $changed, whole pages: $wholePages, session ${s != null}, ${swipes.landing}$left")

        // A swipe that springs back ends where it began. Any other odd distance is free scrolling.
        if (!moved && abs(distance) > box.height * 0.05f) {
            onNotVideos(list)
            return
        }
        if (s == null && (first == null || !moved)) {
            candidate = Candidate(platform, box, page, moved && swipes.landing == Landing.NEW, lastScrollAt)
            return
        }
        if (s != null && !moved) return
        candidate = null
        val active = s ?: startSession(platform, byId = false)
        active.list = list
        active.page = page ?: active.page
        active.pending = null
        active.misses = 0
        active.swipes++
        active.lastSwipeAt = SystemClock.elapsedRealtime()
        if (firstWatched) onNewVideo(active)
        onLanded(active, lastScrollAt)
    }

    private fun onNotVideos(list: AccessibilityNodeInfo) {
        val s = session
        if (s == null) {
            dropCandidate()
            return
        }
        candidate = null
        swipes.discardGesture()
        val videos = s.list
        val sameList = videos == null || videos == list
        // Comments scroll on top of the video, which is still there. A news feed replaces it.
        if (!sameList && videos?.refresh() == true && videos.isVisibleToUser) return
        s.misses++
        // Holding a finger still halfway through a swipe looks like a miss too, so allow one.
        if (!sameList || s.misses >= 2) endSession()
    }

    private fun dropCandidate(keepGesture: Boolean = false) {
        candidate = null
        if (keepGesture) swipes.forgetPosition() else swipes.reset()
    }

    private fun percent(y: Int, list: Box) = if (list.height > 0) y * 100 / list.height else 0

    /**
     * For apps that send no usable scroll events: notices that another item now fills the screen.
     * Not used once the app has shown that its scroll positions can be trusted.
     */
    private fun lookForNewPage(s: Session) {
        if (swipes.knowsPosition || gestureList != null) return
        val list = viewerList(s.platform) ?: s.list?.takeIf { it.refresh() } ?: return
        val page = pageIn(list) ?: return
        val before = s.page
        s.list = list
        // Feeds swap placeholders for videos while they open.
        val opening = SystemClock.elapsedRealtime() - s.startedAt < OPENING_MS
        if (before == null || before == page || opening) {
            s.page = page
            s.pending = null
            return
        }
        // If this app does report scrolling, give it one more look so a swipe isn't counted twice.
        // Without a named player the same page must be there both times: news feeds redraw all the time.
        val seenBefore = if (s.confirmedById || s.platform.videosOnly) s.pending != null else s.pending == page
        if (s.swipes > 0 && !seenBefore) {
            s.pending = page
            s.pendingSince = SystemClock.elapsedRealtime()
            return
        }
        val now = SystemClock.elapsedRealtime()
        s.page = page
        s.arrivedAt = if (s.pending != null) s.pendingSince else now
        s.pending = null
        s.lastSwipeAt = now
        logSwipe(s.platform, "no scroll reported, page changed: true")
        waitUntilWatched(s)
    }

    /** The item filling the screen. Looks through wrappers, as pagers often contain another list. */
    private fun pageIn(list: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var pager = list
        var page = restingChild(list) ?: return null
        var next = page
        repeat(3) {
            val isPager = next.className?.toString().orEmpty().let { "RecyclerView" in it || "Pager" in it }
            val child = restingChild(next) ?: return page
            if (isPager) {
                pager = next
                page = child
            }
            next = child
        }
        return page.takeIf { it != pager }
    }

    private fun restingChild(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val box = node.box()
        return (0 until node.childCount.coerceAtMost(12)).firstNotNullOfOrNull { i ->
            node.getChild(i)?.takeIf { it.isVisibleToUser && PageSnap.isResting(box, listOf(it.box())) == true }
        }
    }

    private fun viewerList(platform: Platform): AccessibilityNodeInfo? {
        val metrics = resources.displayMetrics
        return viewerNodes(platform).firstOrNull {
            it.childCount > 0 && PageSnap.isFeedSized(it.box(), metrics.widthPixels, metrics.heightPixels)
        }
    }

    private fun logSwipe(platform: Platform, what: String) {
        val name = if (platform in Platform.builtIn) platform.id else "added app"
        ProblemLog.addSwipe(this, "$name: $what")
    }

    private fun onNewVideo(s: Session) {
        s.counted++
        store.addReels(s.platform, 1)
        val settings = store.settings.value
        if (settings.haptics) Haptics.tick(this)
        showCounter(s, settings)
        checkLimit(s)
    }

    /** Runs on every new video and on entering a feed, so leaving and coming back is no way round it. */
    private fun checkLimit(s: Session) {
        val settings = store.settings.value
        val total = store.today.value.totalReels
        if (!BrakePolicy.shouldBrake(total, settings.reelLimit, store.allowedUntil)) return
        when (settings.atLimit) {
            AtLimit.BRAKE -> brake.show(s.platform)
            AtLimit.NOTIFY -> {
                notifier.limitReached(total)
                store.allowUntil(total + BrakeOverlay.EXTRA_REELS)
            }
            AtLimit.NOTHING -> Unit
        }
    }

    // --- Sessions -------------------------------------------------------------------------------

    private fun startSession(platform: Platform, byId: Boolean): Session {
        session?.let { s ->
            if (s.platform == platform) {
                s.confirmedById = s.confirmedById || byId
                return s
            }
            endSession()
        }
        val s = Session(platform, byId)
        viewerList(platform)?.let {
            s.list = it
            s.page = pageIn(it)
        }
        session = s
        store.refreshDay()
        showCounter(s, store.settings.value)
        main.postDelayed(sessionTick, TICK_MS)
        checkLimit(s)
        return s
    }

    private fun endSession() {
        val s = session ?: return
        session = null
        candidate = null
        main.removeCallbacks(sessionTick)
        main.removeCallbacks(settleGesture)
        main.removeCallbacks(countWatched)
        saveTime(s)
        val seconds = (SystemClock.elapsedRealtime() - s.startedAt) / 1000
        logSwipe(s.platform, "closed after $seconds s, scroll events $scrollsSeen, swipes ${s.swipes}, counted ${s.counted}, list ${s.list?.className}, by id ${s.confirmedById}")
        scrollsSeen = 0
        gestureList = null
        swipes.reset()
        pill.hide()
        brake.hide()
    }

    private val sessionTick = object : Runnable {
        override fun run() {
            val s = session ?: return
            val now = SystemClock.elapsedRealtime()
            val elapsed = now - s.lastTickAt
            s.lastTickAt = now

            if (isStillWatching(s, now)) {
                s.missedChecks = 0
                s.unsavedMillis += elapsed.coerceAtMost(MAX_TICK_GAP_MS)
                if (s.unsavedMillis >= SAVE_EVERY_MS) saveTime(s)
                lookForNewPage(s)
            } else if (++s.missedChecks >= 2) {
                endSession()
                return
            }
            main.postDelayed(this, TICK_MS)
        }
    }

    private fun isStillWatching(s: Session, now: Long): Boolean {
        if (!getSystemService(PowerManager::class.java).isInteractive) return false
        val front = frontWindow()?.packageName?.toString() ?: return false
        if (front !in s.platform.packageNames) return false
        return if (s.confirmedById) isViewerOpen(s.platform) else now - s.lastSwipeAt < IDLE_LIMIT_MS
    }

    private fun saveTime(s: Session) {
        if (s.unsavedMillis > 0) store.addTime(s.platform, s.unsavedMillis)
        s.unsavedMillis = 0
    }

    /** Content changes arrive many times a second, so look at the screen at most every 600 ms. */
    private fun queueViewerCheck() {
        if (viewerCheckQueued) return
        viewerCheckQueued = true
        main.postDelayed({
            viewerCheckQueued = false
            session?.let {
                lookForNewPage(it)
                return@postDelayed
            }
            val front = frontWindow()?.packageName?.toString()
            val platform = front?.let(store.settings.value::trackedApp)
            if (platform != null && isViewerOpen(platform)) {
                startSession(platform, byId = true)
            }
        }, VIEWER_CHECK_MS)
    }

    private fun isViewerOpen(platform: Platform): Boolean = viewerNodes(platform).any()

    private fun viewerNodes(platform: Platform): Sequence<AccessibilityNodeInfo> {
        if (platform.viewerIds.isEmpty()) return emptySequence()
        val root = frontWindow() ?: return emptySequence()
        val pkg = root.packageName?.toString() ?: return emptySequence()
        if (pkg !in platform.packageNames) return emptySequence()
        return platform.viewerIds.asSequence()
            .flatMap { id -> root.findAccessibilityNodeInfosByViewId("$pkg:id/$id") }
            .filter { it.isVisibleToUser }
    }

    // --- Output ---------------------------------------------------------------------------------

    private fun showCounter(s: Session, settings: Settings) {
        if (settings.pill) pill.show(s.platform) else pill.hide()
    }

    private fun leaveFeed() {
        performGlobalAction(GLOBAL_ACTION_HOME)
        endSession()
    }

    // Android normally makes the app describe everything around an item as well, on the same thread
    // that draws its screen. These ask for the one item only. Older versions don't offer that, and
    // some phones or apps don't answer it, so never decide that something isn't a video on a missing answer.

    private fun frontWindow(): AccessibilityNodeInfo? =
        (if (Build.VERSION.SDK_INT >= 33) getRootInActiveWindow(NO_PREFETCH) else null) ?: rootInActiveWindow

    private fun AccessibilityEvent.sourceOnly(): AccessibilityNodeInfo? =
        (if (Build.VERSION.SDK_INT >= 33) getSource(NO_PREFETCH) else null) ?: source

    private fun AccessibilityNodeInfo.glanceAtChildren(): List<Box> {
        if (Build.VERSION.SDK_INT < 33) return emptyList()
        // Refreshing skips Android's own copy, which can still hold positions from before the swipe.
        return (0 until childCount.coerceAtMost(12)).mapNotNull { i ->
            getChild(i, NO_PREFETCH)?.takeIf { it.refresh() }?.box()
        }
    }

    private fun AccessibilityNodeInfo.box(): Box {
        val r = Rect()
        getBoundsInScreen(r)
        return Box(r.left, r.top, r.right, r.bottom)
    }

    private fun AccessibilityNodeInfo.childBoxes(): List<Box> =
        (0 until childCount.coerceAtMost(12)).mapNotNull { getChild(it)?.box() }

    companion object {
        private const val NO_PREFETCH = 0
        private const val APP_LIST_CHECK_MS = 1_500L
        private const val SWITCH_OFF_MS = 2_500L
        private const val SETTLE_MS = 260L
        /** How long a video must stay on screen before it counts as watched. */
        private const val WATCH_MS = 3_000L
        private const val OPENING_MS = 1_500L
        private const val VIEWER_CHECK_MS = 600L
        private const val TICK_MS = 1_000L
        private const val MAX_TICK_GAP_MS = 3_000L
        private const val SAVE_EVERY_MS = 10_000L
        private const val IDLE_LIMIT_MS = 120_000L

        /** Set only while Android has the service connected. */
        @Volatile private var running: ReelAccessibilityService? = null

        val isRunning: Boolean get() = running != null

        /**
         * Turns the permission itself off, exactly as the switch in Android settings does, and
         * leaves a notification behind that leads straight back to that switch.
         */
        fun turnOff() {
            val service = running ?: return
            service.switchOff()
            service.notifier.showOffReminder()
        }

        /** Turns off for [app] before it is even opened, so it never sees the service. */
        fun pauseFor(app: Platform) {
            running?.pauseFor(app, openedByUs = true)
        }
    }
}
