package com.sosbyphone.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "sosbyphone_settings")

class SettingsStore(context: Context) {
    private val dataStore = context.settingsDataStore

    val mistralApiKey: Flow<String> = dataStore.data.map { it[KEY_API_KEY].orEmpty() }
    val apiToken: Flow<String> = dataStore.data.map { it[KEY_TOKEN].orEmpty() }

    suspend fun save(mistralApiKey: String, apiToken: String) {
        dataStore.edit {
            it[KEY_API_KEY] = mistralApiKey
            it[KEY_TOKEN] = apiToken
        }
    }

    companion object {
        val KEY_API_KEY = stringPreferencesKey("mistral_api_key")
        val KEY_TOKEN = stringPreferencesKey("api_token")
    }
}
