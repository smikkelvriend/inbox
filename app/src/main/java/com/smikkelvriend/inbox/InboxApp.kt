package com.smikkelvriend.inbox

import android.app.Application
import com.smikkelvriend.inbox.data.Store
import com.smikkelvriend.inbox.update.UpdateScheduler

class InboxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        UpdateScheduler.schedule(this)
    }
}
