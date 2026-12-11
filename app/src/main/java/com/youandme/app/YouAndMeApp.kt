package com.youandme.app

import android.app.Application
import com.google.firebase.FirebaseApp

class YouAndMeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
    }
}