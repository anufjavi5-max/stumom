package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.stumomDataStore: DataStore<Preferences> by preferencesDataStore(name = "stumom_prefs")

data class LocalPrefsState(
    val activeRole: UserRole = UserRole.STUDENT,
    val cachedPinHash: String = "",
    val darkModeOverride: Boolean? = null,
    val localStudyLockActive: Boolean = false
)

class PreferencesStore(private val context: Context) {
    private val keyRole = stringPreferencesKey("active_role")
    private val keyPinHash = stringPreferencesKey("cached_pin_hash")
    private val keyDarkMode = stringPreferencesKey("dark_mode") // "SYSTEM", "DARK", "LIGHT"
    private val keyLocalStudyLock = booleanPreferencesKey("local_study_lock")

    val prefsFlow: Flow<LocalPrefsState> = context.stumomDataStore.data.map { prefs ->
        val darkPref = when (prefs[keyDarkMode]) {
            "DARK" -> true
            "LIGHT" -> false
            else -> null
        }
        LocalPrefsState(
            activeRole = UserRole.fromRaw(prefs[keyRole]),
            cachedPinHash = prefs[keyPinHash].orEmpty(),
            darkModeOverride = darkPref,
            localStudyLockActive = prefs[keyLocalStudyLock] ?: false
        )
    }

    suspend fun setActiveRole(role: UserRole) {
        context.stumomDataStore.edit { it[keyRole] = role.name }
    }

    suspend fun setCachedPinHash(hash: String) {
        context.stumomDataStore.edit { it[keyPinHash] = hash }
    }

    suspend fun setLocalStudyLock(active: Boolean) {
        context.stumomDataStore.edit { it[keyLocalStudyLock] = active }
    }

    suspend fun setDarkModeOverride(dark: Boolean?) {
        context.stumomDataStore.edit { prefs ->
            prefs[keyDarkMode] = when (dark) {
                true -> "DARK"
                false -> "LIGHT"
                null -> "SYSTEM"
            }
        }
    }
}
