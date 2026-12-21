package com.tingxue.app

import android.app.Application

class TingXueApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Downloads.init(this)
    }
}
