package com.faah.recorder

import android.app.Application
import android.content.Context
import com.faah.recorder.data.ScriptRepository
import com.faah.recorder.data.SettingsStore

class FaahApp : Application() {
    lateinit var scripts: ScriptRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        scripts = ScriptRepository(this)
        settings = SettingsStore(this)
    }
}

val Context.app: FaahApp get() = applicationContext as FaahApp
