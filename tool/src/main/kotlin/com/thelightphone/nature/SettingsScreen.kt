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
 * Each row is the setting and its current value. Settings with several values open a page
 * of their own to pick from ([ChoiceScreen]), so one stray tap cannot change them; the
 * photos switch is the one plain on/off and stays a switch.
 */
@Composable
fun ColumnScope.SettingsScreen(
    showPhotos: Boolean,
    sortOrder: SortOrder,
    language: Language,
    useFor: UseFor,
    plantNetKey: String,
    onToggleShowPhotos: () -> Unit,
    onOpenChoice: (ChoiceSetting) -> Unit,
    onEditPlantNetKey: () -> Unit,
) {
    val strings = LocalStrings.current

    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        // First, because it decides what the rest of the tool looks like.
        SettingRow(
            label = strings.useForSetting,
            value = useForLabel(useFor, strings),
            onClick = { onOpenChoice(ChoiceSetting.UseFor) },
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
            value = orderLabel(sortOrder, strings),
            onClick = { onOpenChoice(ChoiceSetting.Order) },
            toggled = null,
        )
        SettingRow(
            // The value is the language's own name for itself, never translated: it is what
            // someone who has landed in a language they do not read needs in order to get out.
            label = strings.languageSetting,
            value = language.label,
            onClick = { onOpenChoice(ChoiceSetting.Language) },
            toggled = null,
        )
    }
}

/** One option on a [ChoiceScreen]. */
class ChoiceOption(val title: String, val detail: String?, val selected: Boolean, val onPick: () -> Unit)

/**
 * A setting's own page: every option on a row with what it means, the current one ticked.
 * The same shape as Prat's choosers. Picking an option sets it and goes back; the top bar's
 * back arrow leaves without changing anything.
 */
@Composable
fun ColumnScope.ChoiceScreen(options: List<ChoiceOption>) {
    LightScrollView(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 1f.gridUnitsAsDp()),
    ) {
        options.forEach { option ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .lightClickable(onClick = option.onPick)
                    .padding(vertical = 0.75f.gridUnitsAsDp()),
            ) {
                LightText(
                    text = if (option.selected) "${option.title}  ✓" else option.title,
                    variant = LightTextVariant.Heading,
                )
                if (option.detail != null) {
                    LightText(text = option.detail, variant = LightTextVariant.Detail, lighten = true)
                }
            }
        }
    }
}

/** The options for [setting], in the order they are shown. */
fun choiceOptions(
    setting: ChoiceSetting,
    useFor: UseFor,
    sortOrder: SortOrder,
    language: Language,
    strings: com.thelightphone.nature.text.NatureStrings,
    onSetUseFor: (UseFor) -> Unit,
    onSetSortOrder: (SortOrder) -> Unit,
    onSetLanguage: (Language) -> Unit,
): List<ChoiceOption> = when (setting) {
    ChoiceSetting.UseFor -> listOf(
        ChoiceOption(strings.useForBoth, strings.useForBothDetail, useFor == UseFor.Both) { onSetUseFor(UseFor.Both) },
        ChoiceOption(strings.useForBirds, strings.useForBirdsDetail, useFor == UseFor.Birds) { onSetUseFor(UseFor.Birds) },
        ChoiceOption(strings.useForPlants, strings.useForPlantsDetail, useFor == UseFor.Plants) { onSetUseFor(UseFor.Plants) },
    )
    ChoiceSetting.Order -> SortOrder.entries.map { order ->
        ChoiceOption(orderLabel(order, strings), null, order == sortOrder) { onSetSortOrder(order) }
    }
    ChoiceSetting.Language -> Language.entries.map { lang ->
        ChoiceOption(lang.label, null, lang == language) { onSetLanguage(lang) }
    }
}

fun choiceTitle(setting: ChoiceSetting, strings: com.thelightphone.nature.text.NatureStrings): String =
    when (setting) {
        ChoiceSetting.UseFor -> strings.useForSetting
        ChoiceSetting.Order -> strings.order
        ChoiceSetting.Language -> strings.languageSetting
    }

private fun useForLabel(useFor: UseFor, strings: com.thelightphone.nature.text.NatureStrings) = when (useFor) {
    UseFor.Both -> strings.useForBoth
    UseFor.Birds -> strings.useForBirds
    UseFor.Plants -> strings.useForPlants
}

private fun orderLabel(order: SortOrder, strings: com.thelightphone.nature.text.NatureStrings) = when (order) {
    SortOrder.Alphabetical -> strings.orderAlphabetical
    SortOrder.Newest -> strings.orderNewest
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
