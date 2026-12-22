package com.reelcounter.app.core

/**
 * A short-video app Feedbrake can track. The enum names are storage keys, so never rename them.
 *
 * [viewerIds] are view ids that only exist while the short-video player is open. They let us start
 * a session straight away. When an app update renames them, detection falls back to recognising the
 * full-page snapping feed (see [PageSnap]), so counting keeps working.
 */
enum class Platform(
    val displayName: String,
    val feedName: String,
    val packageNames: List<String>,
    val viewerIds: List<String> = emptyList(),
    val onByDefault: Boolean = true,
    val experimental: Boolean = false,
) {
    INSTAGRAM(
        "Instagram", "Reels",
        listOf("com.instagram.android"),
        listOf("clips_viewer_view_pager", "clips_video_container", "clips_swipe_refresh_container"),
    ),
    TIKTOK(
        "TikTok", "Videos",
        listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
    ),
    YOUTUBE_SHORTS(
        "YouTube", "Shorts",
        listOf("com.google.android.youtube"),
        listOf("reel_recycler", "reel_player_page_container", "reel_watch_player"),
    ),
    FACEBOOK(
        "Facebook", "Reels",
        listOf("com.facebook.katana"),
    ),
    SNAPCHAT(
        "Snapchat", "Spotlight",
        listOf("com.snapchat.android"),
        onByDefault = false, experimental = true,
    ),
    REDDIT(
        "Reddit", "Video feed",
        listOf("com.reddit.frontpage"),
        onByDefault = false, experimental = true,
    );

    companion object {
        fun fromPackage(pkg: String): Platform? = entries.firstOrNull { pkg in it.packageNames }
    }
}
