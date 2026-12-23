package com.reelcounter.app.core

/**
 * An app Feedbrake can track, either built in or added by the user.
 *
 * [id] is a storage key, so never change it. [viewerIds] are view ids that only exist while the
 * short-video player is open. They let us start a session straight away. Without them, or when an
 * app update renames them, a feed is recognised by its full-page snapping shape (see [PageSnap]).
 */
class Platform(
    val id: String,
    val displayName: String,
    val feedName: String,
    val packageNames: List<String>,
    val viewerIds: List<String> = emptyList(),
    val onByDefault: Boolean = true,
    val experimental: Boolean = false,
    /** The app opens straight into its videos and has no news feed that could be mistaken for them. */
    val videosOnly: Boolean = false,
) {
    override fun equals(other: Any?) = other is Platform && other.id == id
    override fun hashCode() = id.hashCode()
    override fun toString() = id

    companion object {
        val INSTAGRAM = Platform(
            "INSTAGRAM",
            "Instagram", "Reels",
            listOf("com.instagram.android"),
            listOf("clips_viewer_view_pager", "clips_video_container", "clips_swipe_refresh_container"),
        )
        val TIKTOK = Platform(
            "TIKTOK",
            "TikTok", "Videos",
            listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
            videosOnly = true,
        )
        val YOUTUBE_SHORTS = Platform(
            "YOUTUBE_SHORTS",
            "YouTube", "Shorts",
            listOf("com.google.android.youtube"),
            listOf("reel_recycler", "reel_player_page_container", "reel_watch_player"),
        )
        val FACEBOOK = Platform(
            "FACEBOOK",
            "Facebook", "Reels",
            listOf("com.facebook.katana"),
        )
        val SNAPCHAT = Platform(
            "SNAPCHAT",
            "Snapchat", "Spotlight",
            listOf("com.snapchat.android"),
            onByDefault = false, experimental = true,
        )
        val REDDIT = Platform(
            "REDDIT",
            "Reddit", "Video feed",
            listOf("com.reddit.frontpage"),
            onByDefault = false, experimental = true,
        )

        val builtIn = listOf(INSTAGRAM, TIKTOK, YOUTUBE_SHORTS, FACEBOOK, SNAPCHAT, REDDIT)

        /** An app the user picked. Its package name doubles as its id. */
        fun custom(packageName: String, label: String) = Platform(
            id = packageName,
            displayName = label,
            feedName = "Added by you",
            packageNames = listOf(packageName),
        )
    }
}
