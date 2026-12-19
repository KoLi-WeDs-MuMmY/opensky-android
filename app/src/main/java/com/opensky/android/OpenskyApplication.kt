package com.opensky.android

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.opensky.android.settings.SettingsManager

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "opensky_prefs")

class OpenskyApplication : Application() {

    companion object {
        @Volatile
        private var instance: OpenskyApplication? = null

        fun current(): OpenskyApplication = checkNotNull(instance) { "OpenskyApplication not initialized" }
    }

    val settings: SettingsManager by lazy { SettingsManager(applicationContext.dataStore) }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }
}

fun Context.app(): OpenskyApplication = applicationContext as OpenskyApplication
