package com.reelcounter.app

import android.app.Application
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.widget.WidgetUpdater

class FeedbrakeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WidgetUpdater.start(this, FeedbrakeStore.get(this))
    }
}
