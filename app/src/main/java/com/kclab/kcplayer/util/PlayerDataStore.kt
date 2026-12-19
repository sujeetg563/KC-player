package com.kclab.kcplayer.util

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.kcPlayerPrefsDataStore by preferencesDataStore(name = "kc_video_player_prefs")

object PlayerDataStore {

    private val KEY_SHORTCUT_ORDER = stringPreferencesKey("video_shortcut_priority_order")
    private val KEY_SHOW_TITLE_IN_LANDSCAPE = booleanPreferencesKey("video_show_title_in_landscape_v2")
    private val KEY_BEAT_BUDDY_ENABLED = booleanPreferencesKey("beat_buddy_enabled")
    private val KEY_BEAT_BUDDY_CHARACTER = stringPreferencesKey("beat_buddy_character")

    val defaultShortcutOrder: List<String> = listOf(
        "SUBTITLE",
        "AUDIO",
        "SPEED",
        "SCREENSHOT",
        "BOOKMARKS",
        "BG_AUDIO",
        "PIP",
        "LOOP",
        "LOOP_AB",
        "SLEEP",
        "EQUALIZER",
        "AUDIO_DSP"
    )

    private val excludedShortcutIds: Set<String> = setOf("LOCK", "ZOOM_PAN", "OPEN_SHORT", "SYNC", "MIRROR")

    fun shortcutOrderFlow(context: Context): Flow<List<String>> {
        return context.applicationContext.kcPlayerPrefsDataStore.data.map { prefs ->
            val raw = prefs[KEY_SHORTCUT_ORDER]
            if (raw.isNullOrBlank()) {
                defaultShortcutOrder
            } else {
                val parsed = raw.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() && it !in excludedShortcutIds }
                    .distinct()
                val missingDefaults = defaultShortcutOrder.filter { it !in parsed }
                val merged = parsed + missingDefaults
                if (merged.isEmpty()) defaultShortcutOrder else merged
            }
        }
    }

    suspend fun saveShortcutOrder(context: Context, order: List<String>) {
        context.applicationContext.kcPlayerPrefsDataStore.edit { prefs ->
            prefs[KEY_SHORTCUT_ORDER] = order
                .filter { it.isNotBlank() && it !in excludedShortcutIds }
                .distinct()
                .joinToString(",")
        }
    }

    fun showTitleInLandscapeFlow(context: Context): Flow<Boolean> {
        return context.applicationContext.kcPlayerPrefsDataStore.data.map { prefs ->
            prefs[KEY_SHOW_TITLE_IN_LANDSCAPE] ?: true
        }
    }

    suspend fun saveShowTitleInLandscape(context: Context, enabled: Boolean) {
        context.applicationContext.kcPlayerPrefsDataStore.edit { prefs ->
            prefs[KEY_SHOW_TITLE_IN_LANDSCAPE] = enabled
        }
    }

    fun beatBuddyEnabledFlow(context: Context): Flow<Boolean> {
        return context.applicationContext.kcPlayerPrefsDataStore.data.map { prefs ->
            prefs[KEY_BEAT_BUDDY_ENABLED] ?: false
        }
    }

    suspend fun saveBeatBuddyEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.kcPlayerPrefsDataStore.edit { prefs ->
            prefs[KEY_BEAT_BUDDY_ENABLED] = enabled
        }
    }

    fun beatBuddyCharacterFlow(context: Context): Flow<String> {
        return context.applicationContext.kcPlayerPrefsDataStore.data.map { prefs ->
            prefs[KEY_BEAT_BUDDY_CHARACTER] ?: "DOG"
        }
    }

    suspend fun saveBeatBuddyCharacter(context: Context, characterKey: String) {
        context.applicationContext.kcPlayerPrefsDataStore.edit { prefs ->
            prefs[KEY_BEAT_BUDDY_CHARACTER] = characterKey
        }
    }
}
