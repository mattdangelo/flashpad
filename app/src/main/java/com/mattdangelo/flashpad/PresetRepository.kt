package com.mattdangelo.flashpad

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.presetDataStore: DataStore<Preferences> by preferencesDataStore(name = "presets")

// Where the user's recorded presets are kept, in the order they were recorded
interface PresetStore {
    val presets: Flow<List<Preset>>
    suspend fun add(preset: Preset)
    suspend fun delete(index: Int)
}

// Saves presets to a DataStore file, so they're kept between launches (and in backups)
class PresetRepository(private val dataStore: DataStore<Preferences>) : PresetStore {
    override val presets: Flow<List<Preset>> = dataStore.data
        .catch { e ->
            // An unreadable file shouldn't stop the app from working, it just starts with no presets
            if (e !is IOException) throw e
            Log.e(TAG, "Unable to read the presets", e)
            emit(emptyPreferences())
        }
        .map { decodePresets(it[PRESETS_KEY].orEmpty()) }

    // Two recordings finished in quick succession could both see a free slot, so the limit is checked again here
    override suspend fun add(preset: Preset) = editPresets { if (it.size < MAX_PRESETS) it + preset else it }

    override suspend fun delete(index: Int) = editPresets { presets ->
        presets.filterIndexed { i, _ -> i != index }
    }

    private suspend fun editPresets(transform: (List<Preset>) -> List<Preset>) {
        dataStore.edit { preferences ->
            preferences[PRESETS_KEY] = encodePresets(transform(decodePresets(preferences[PRESETS_KEY].orEmpty())))
        }
    }

    companion object {
        private const val TAG = "PresetRepository"
        private val PRESETS_KEY = stringPreferencesKey("presets")

        fun create(context: Context) = PresetRepository(context.applicationContext.presetDataStore)
    }
}
