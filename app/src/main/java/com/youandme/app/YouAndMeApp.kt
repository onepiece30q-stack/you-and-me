package com.youandme.app

import android.app.Application
import com.google.firebase.FirebaseApp

class YouAndMeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Crash hone par error save karo, agli baar app khulne par dikhayenge
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                getSharedPreferences("crash", MODE_PRIVATE).edit()
                    .putString("last", android.util.Log.getStackTraceString(error).take(6000))
                    .commit()
            }
            previous?.uncaughtException(thread, error)
        }
        runCatching { FirebaseApp.initializeApp(this) }
    }
}
