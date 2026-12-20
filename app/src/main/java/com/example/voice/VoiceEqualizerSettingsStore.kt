package com.example.voice

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.voice.model.VoiceAudioProfile
import com.example.voice.model.VoiceEqualizerPreset
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.voiceEqualizerDataStore by preferencesDataStore(name = "voice_equalizer_profiles")

class VoiceEqualizerSettingsStore(context: Context) {
    companion object {
        private const val TAG = "VoiceEqualizerStore"
        private val PROFILES_KEY = stringPreferencesKey("profiles_json")
    }

    private val dataStore = context.applicationContext.voiceEqualizerDataStore
    private val gson = Gson()
    private val mapType = object : TypeToken<Map<String, VoiceAudioProfile>>() {}.type

    fun observeProfile(key: String): Flow<VoiceAudioProfile> = dataStore.data.map { preferences ->
        decodeProfiles(preferences[PROFILES_KEY])[key]?.normalized()
            ?: VoiceAudioProfile.forPreset(VoiceEqualizerPreset.NATURAL_VOICE)
    }

    suspend fun getProfile(key: String): VoiceAudioProfile =
        observeProfile(key).first()

    suspend fun saveProfile(key: String, profile: VoiceAudioProfile) {
        val normalized = profile.normalized()
        dataStore.edit { preferences ->
            val profiles = decodeProfiles(preferences[PROFILES_KEY])
            preferences[PROFILES_KEY] = gson.toJson(profiles + (key to normalized), mapType)
        }
    }

    private fun decodeProfiles(json: String?): Map<String, VoiceAudioProfile> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            gson.fromJson<Map<String, VoiceAudioProfile>>(json, mapType).orEmpty()
        } catch (error: Exception) {
            Log.w(TAG, "Ignoring invalid equalizer profile data", error)
            emptyMap()
        }
    }
}
