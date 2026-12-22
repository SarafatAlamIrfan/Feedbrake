package com.reelcounter.app.setup

import android.content.Context

/** One thing the user has to do in Android settings, in words that match what they will see there. */
data class SetupStep(
    val id: String,
    val title: String,
    val why: String,
    val howTo: List<String>,
    val actionLabel: String,
    val action: (Context) -> Unit,
    /** True/false when the app can check for itself, null when only the user knows. */
    val done: Boolean?,
    /** Shown when a step only applies to some phones. */
    val note: String? = null,
)
