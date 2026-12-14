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

    val webhookUrl: Flow<String> = dataStore.data.map { it[KEY_WEBHOOK_URL].orEmpty() }
    val apiToken: Flow<String> = dataStore.data.map { it[KEY_TOKEN].orEmpty() }

    suspend fun save(webhookUrl: String, apiToken: String) {
        dataStore.edit {
            it[KEY_WEBHOOK_URL] = webhookUrl
            it[KEY_TOKEN] = apiToken
        }
    }

    companion object {
        val KEY_WEBHOOK_URL = stringPreferencesKey("webhook_url")
        val KEY_TOKEN = stringPreferencesKey("api_token")
    }
}
