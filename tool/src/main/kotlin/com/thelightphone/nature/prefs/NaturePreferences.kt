package com.thelightphone.nature.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.thelightphone.nature.text.Language
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How the Found page is ordered. */
enum class SortOrder {
    /** By name, Norwegian collation, the default. */
    Alphabetical,

    /** Most recently identified first. */
    Newest,
}

/**
 * What the tool is for. One package is one row in the LightOS menu, so someone who only
 * cares about birds would otherwise carry a PLANTS button they never press, and a Found
 * page half full of empty cells. Turning a kingdom off hides it everywhere; nothing is
 * deleted, so turning it back on brings every earlier find back.
 */
enum class UseFor(val plants: Boolean, val birds: Boolean) {
    Both(plants = true, birds = true),
    Birds(plants = false, birds = true),
    Plants(plants = true, birds = false),
}

data class NatureSettings(
    val showPhotos: Boolean = true,
    val sortOrder: SortOrder = SortOrder.Alphabetical,
    /** English by default; Norsk is one tap away in Settings. */
    val language: Language = Language.English,
    val useFor: UseFor = UseFor.Both,
    /** The user's own Pl@ntNet key; blank until entered. See PlantIdentifier.apiKey. */
    val plantNetKey: String = "",
)

/**
 * The handful of things the tool remembers between launches.
 *
 * These are settings, not data: they live in the SDK's DataStore rather than in the
 * observations table, so a database re-import never disturbs them and changing one
 * never touches the schema.
 */
class NaturePreferences(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<NatureSettings> = dataStore.data.map { prefs ->
        NatureSettings(
            showPhotos = prefs[SHOW_PHOTOS] ?: true,
            sortOrder = prefs[SORT_ORDER]?.let { stored ->
                // An unknown value means a downgrade or a hand-edit, not a crash.
                SortOrder.entries.firstOrNull { it.name == stored }
            } ?: SortOrder.Alphabetical,
            language = prefs[LANGUAGE]?.let { stored ->
                Language.entries.firstOrNull { it.name == stored }
            } ?: Language.English,
            useFor = prefs[USE_FOR]?.let { stored ->
                UseFor.entries.firstOrNull { it.name == stored }
            } ?: UseFor.Both,
            plantNetKey = prefs[PLANTNET_KEY].orEmpty(),
        )
    }

    suspend fun setShowPhotos(show: Boolean) {
        dataStore.edit { it[SHOW_PHOTOS] = show }
    }

    suspend fun setSortOrder(order: SortOrder) {
        dataStore.edit { it[SORT_ORDER] = order.name }
    }

    suspend fun setLanguage(language: Language) {
        dataStore.edit { it[LANGUAGE] = language.name }
    }

    suspend fun setUseFor(useFor: UseFor) {
        dataStore.edit { it[USE_FOR] = useFor.name }
    }

    suspend fun setPlantNetKey(key: String) {
        dataStore.edit { it[PLANTNET_KEY] = key }
    }

    private companion object {
        val SHOW_PHOTOS = booleanPreferencesKey("nature.showPhotos")
        val SORT_ORDER = stringPreferencesKey("nature.sortOrder")
        val LANGUAGE = stringPreferencesKey("nature.language")
        val USE_FOR = stringPreferencesKey("nature.useFor")
        val PLANTNET_KEY = stringPreferencesKey("nature.plantNetKey")
    }
}
