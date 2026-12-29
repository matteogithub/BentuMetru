package com.example.sailingapp

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.profileStore by preferencesDataStore(name = "profile_prefs")

interface ProfileStore {
    suspend fun getActiveProfile(): SailingProfile
    suspend fun saveActiveProfile(profile: SailingProfile, boat: Boat)
    suspend fun getBoat() = Boat()
    suspend fun includeNight() = false
    suspend fun setNight(value: Boolean) {}
}

class AppPreferences(private val context: Context) : ProfileStore {
    private val store = context.profileStore
    private val profileKey = stringPreferencesKey("active_profile")
    private val length = doublePreferencesKey("waterline")
    private val kind = stringPreferencesKey("boat_type")
    private val night = booleanPreferencesKey("night")

    override suspend fun getActiveProfile(): SailingProfile {
        val raw = store.data.first()[profileKey] ?: return SailingProfile.CROCIERA
        val profile = SailingProfile.fromLabel(raw)
        if (raw == profile.label) store.edit { if (it[profileKey] == raw) it[profileKey] = profile.code }
        return profile
    }

    override suspend fun saveActiveProfile(profile: SailingProfile, boat: Boat) {
        store.edit {
            it[profileKey] = profile.code
            it[kind] = boat.type.code
            it[length] = boat.waterline
        }
        updateOutlook(context)
    }

    override suspend fun getBoat(): Boat {
        val data = store.data.first()
        val type = BoatType.entries.find { it.code == data[kind] } ?: BoatType.KEELBOAT
        return Boat(type, data[length]?.takeIf { it in 1.0..100.0 } ?: type.suggestedLength)
    }

    override suspend fun includeNight() = store.data.first()[night] ?: false
    override suspend fun setNight(value: Boolean) {
        store.edit { it[night] = value }
        updateOutlook(context)
    }
}
