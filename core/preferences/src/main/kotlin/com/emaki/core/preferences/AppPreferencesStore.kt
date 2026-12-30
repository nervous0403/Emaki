package com.emaki.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Thin wrapper around a Preferences DataStore dedicated to small typed app settings.
 * A corrupted preferences file is replaced with empty preferences so callers fall back to
 * documented defaults instead of crashing. Cookies, uconfig and binary blobs never belong here.
 */
class AppPreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val preferences: Flow<Preferences> = dataStore.data

    suspend fun snapshot(): Preferences = dataStore.data.first()

    suspend fun edit(transform: (MutablePreferences) -> Unit) {
        dataStore.edit { transform(it) }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    companion object {
        const val DEFAULT_FILE_NAME = "emaki_settings"

        fun create(
            context: Context,
            name: String = DEFAULT_FILE_NAME,
            scope: CoroutineScope = defaultScope(),
        ): AppPreferencesStore {
            val appContext = context.applicationContext
            return create(
                produceFile = { appContext.preferencesDataStoreFile(name) },
                scope = scope,
            )
        }

        fun create(
            produceFile: () -> File,
            scope: CoroutineScope = defaultScope(),
        ): AppPreferencesStore {
            val dataStore = PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = produceFile,
            )
            return AppPreferencesStore(dataStore)
        }

        private fun defaultScope(): CoroutineScope =
            CoroutineScope(Dispatchers.IO + SupervisorJob())
    }
}
