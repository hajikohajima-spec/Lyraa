package com.example

import android.app.Application
import com.example.data.local.LyraDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.remote.NetworkModule
import com.example.data.repository.LyricRepository

class LyraApplication : Application() {
    val database: LyraDatabase by lazy { LyraDatabase.getInstance(this) }

    val lyricRepository: LyricRepository by lazy {
        LyricRepository(
            lyricDao = database.lyricDao(),
            lrclibApi = NetworkModule.lrclibApi,
            itunesApi = NetworkModule.itunesApi,
        )
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(this)
    }
}
