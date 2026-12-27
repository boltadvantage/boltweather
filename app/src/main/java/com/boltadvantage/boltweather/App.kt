package com.boltadvantage.boltweather

import android.app.Application
import com.boltadvantage.boltweather.alerts.AlertWorker
import com.boltadvantage.boltweather.data.Api
import com.boltadvantage.boltweather.data.Store

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Api.init(this)
        AlertWorker.createChannel(this)
        if (Store(this).notify) AlertWorker.schedule(this)
    }
}
