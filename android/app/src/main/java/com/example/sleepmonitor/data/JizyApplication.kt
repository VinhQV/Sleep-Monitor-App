package com.example.sleepmonitor.data

import android.app.Application
import com.example.sleepmonitor.BuildConfig

/** Hai ban Vinh va Jizy khoi tao mang truoc khi Activity hoac Service chay. */
class JizyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        JizyNetwork.initialize(applicationContext, BuildConfig.BUILD_TYPE)
    }
}
