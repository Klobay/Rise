package com.merqace.rise

import android.app.Application

class RiseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.open(this)
    }
}
