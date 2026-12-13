package com.thelightphone.nature

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.thelightphone.nature.prefs.SortOrder
import com.thelightphone.nature.prefs.UseFor
import com.thelightphone.nature.text.Language
import com.thelightphone.nature.text.LocalStrings
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightScrollView
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

/**
 * Settings, reached by the gear on the Found page.
 *
 * Each row is the setting and its current value; tapping the row changes it. No sub-
 * screens and no confirmation, because every one of these is instantly visible on the
 * page you came from and instantly reversible.
 */
@Composable
fun ColumnScope.SettingsScreen(
    showPhotos: Boolean,
    sortOrder: SortOrder,
    language: Language,
    useFor: UseFor,
    plantNetKey: String,
    onToggleShowPhotos: () -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onSetLanguage: (Language) -> Unit,
    onSetUseFor: (UseFor) -> Unit,
    onEditPlantNetKey: () -> Unit,
) {
    val strings = LocalStrings.current

    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        // First, because it decides what the rest of the tool looks like. Cycles
        // both → birds → plants → both; turning a kingdom off hides it, never deletes it.
        SettingRow(
            label = strings.useForSetting,
            value = when (useFor) {
                UseFor.Both -> strings.useForBoth
                UseFor.Birds -> strings.useForBirds
                UseFor.Plants -> strings.useForPlants
            },
            onClick = {
                onSetUseFor(
                    when (useFor) {
                        UseFor.Both -> UseFor.Birds
                        UseFor.Birds -> UseFor.Plants
                        UseFor.Plants -> UseFor.Both
                    },
                )
            },
            toggled = null,
        )
        // Only while plants are on: with them off the key does nothing.
        // Shows the last four characters, enough to tell which key it is.
        if (useFor.plants) {
            SettingRow(
                label = strings.plantNetKeySetting,
                value = if (plantNetKey.isBlank()) strings.plantNetKeyNotSet else "…" + plantNetKey.takeLast(4),
                onClick = onEditPlantNetKey,
                toggled = null,
            )
        }
        SettingRow(
            label = strings.photosInList,
            value = if (showPhotos) strings.on else strings.off,
            onClick = onToggleShowPhotos,
            toggled = showPhotos,
        )
        SettingRow(
            label = strings.order,
            value = when (sortOrder) {
                SortOrder.Alphabetical -> strings.orderAlphabetical
                SortOrder.Newest -> strings.orderNewest
            },
            onClick = {
                onSetSortOrder(
                    when (sortOrder) {
                        SortOrder.Alphabetical -> SortOrder.Newest
                        SortOrder.Newest -> SortOrder.Alphabetical
                    },
                )
            },
            toggled = null,
        )
        SettingRow(
            // The value is the language's own name for itself, never translated: it is
            // what someone looking for Norwegian looks for, and what someone who has
            // landed in a language they do not read needs in order to get back out.
            // The row's own label changes with the language like everything else; between
            // "Språk / Norsk" and "Language / English" there is nothing to be lost in.
            label = strings.languageSetting,
            value = language.label,
            onClick = {
                onSetLanguage(
                    when (language) {
                        Language.English -> Language.Norwegian
                        Language.Norwegian -> Language.English
                    },
                )
            },
            toggled = null,
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    /** Non-null draws LightOS's own on/off switch; null just shows the value. */
    toggled: Boolean?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lightClickable(onClick = onClick)
            .padding(vertical = 0.5f.gridUnitsAsDp()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            LightText(text = label, variant = LightTextVariant.Copy)
            if (toggled == null) {
                LightText(text = value, variant = LightTextVariant.Detail)
            }
        }
        if (toggled != null) {
            LightIcon(
                icon = if (toggled) LightIcons.TOGGLE_STATE_ON else LightIcons.TOGGLE_STATE_OFF,
                size = 2f,
                contentDescription = value,
            )
        }
    }
}
