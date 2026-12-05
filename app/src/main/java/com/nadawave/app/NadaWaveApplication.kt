package com.nadawave.app

import android.app.Application
import com.nadawave.app.data.local.NadaWaveDatabase
import com.nadawave.app.data.local.UserPreferencesRepository
import com.nadawave.app.data.repository.MusicRepository

class NadaWaveApplication : Application() {

    val database: NadaWaveDatabase by lazy {
        NadaWaveDatabase.getDatabase(this)
    }

    val prefsRepo: UserPreferencesRepository by lazy {
        UserPreferencesRepository(this)
    }

    val repository: MusicRepository by lazy {
        MusicRepository(this, database, prefsRepo)
    }
}
