package com.rheerkens.androidkeyboard.keyboard.ui

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.rheerkens.androidkeyboard.R

/** How the theme editor groups [ColorRole]s. */
enum class RoleGroup(@StringRes val labelResource: Int) {
    BACKGROUND(R.string.theme_group_background),
    KEYS(R.string.theme_group_keys),
    ACCENT(R.string.theme_group_accent),
    TEXT(R.string.theme_group_text),
    POPUPS(R.string.theme_group_popups),
    VOICE(R.string.theme_group_voice),
    STATUS(R.string.theme_group_status),
}

/**
 * Every colour role of [KeyboardColors], with the editor's group and label. The five roles with a
 * [seed] are the custom theme's seed colours; every other role can be overridden on its own.
 * [keyboardColorsOf] is the only place that maps roles to constructor parameters.
 */
enum class ColorRole(
    val group: RoleGroup,
    val label: String,
    @StringRes val labelResource: Int,
    val seed: SeedRole? = null,
    val read: (KeyboardColors) -> Color,
) {
    BACKGROUND(RoleGroup.BACKGROUND, "Background", R.string.theme_role_background, SeedRole.BACKGROUND, { it.background }),
    DIVIDER(RoleGroup.BACKGROUND, "Top line", R.string.theme_role_divider, read = { it.divider }),
    CHIP_DIVIDER(RoleGroup.BACKGROUND, "Suggestion separators", R.string.theme_role_chip_divider, read = { it.chipDivider }),

    KEY(RoleGroup.KEYS, "Keys", R.string.theme_role_key, SeedRole.KEYS, { it.key }),
    KEY_MOD(RoleGroup.KEYS, "Function keys", R.string.theme_role_key_mod, SeedRole.FUNCTION_KEYS, { it.keyMod }),
    NUMBER_KEY(RoleGroup.KEYS, "Number row", R.string.theme_role_number_key, read = { it.numberKey }),
    KEY_PRESSED(RoleGroup.KEYS, "Pressed keys and buttons", R.string.theme_role_key_pressed, read = { it.keyPressed }),
    KEY_ON(RoleGroup.KEYS, "Active keys (Shift on)", R.string.theme_role_key_on, read = { it.keyOn }),
    KEY_TEXT(RoleGroup.KEYS, "Text and icons", R.string.theme_role_key_text, SeedRole.TEXT, { it.keyText }),
    SPACE_TEXT(RoleGroup.KEYS, "Space bar label", R.string.theme_role_space_text, read = { it.spaceText }),

    ENTER(RoleGroup.ACCENT, "Accent and Enter", R.string.theme_role_enter, SeedRole.ACCENT, { it.enter }),
    ENTER_PRESSED(RoleGroup.ACCENT, "Pressed Enter", R.string.theme_role_enter_pressed, read = { it.enterPressed }),
    ENTER_INK(RoleGroup.ACCENT, "Text and icons on the accent", R.string.theme_role_enter_ink, read = { it.enterInk }),

    CHIP_TEXT(RoleGroup.TEXT, "Suggestions", R.string.theme_role_chip_text, read = { it.chipText }),
    CHIP_SAVED(RoleGroup.TEXT, "Saved and best suggestion", R.string.theme_role_chip_saved, read = { it.chipSaved }),
    MUTED(RoleGroup.TEXT, "Secondary text, hints and small icons", R.string.theme_role_muted, read = { it.muted }),

    POPUP(RoleGroup.POPUPS, "Popups, pickers and clipboard previews", R.string.theme_role_popup, read = { it.popup }),
    POPUP_BORDER(RoleGroup.POPUPS, "Popup borders and separators", R.string.theme_role_popup_border, read = { it.popupBorder }),

    PILL(RoleGroup.VOICE, "Model button", R.string.theme_role_pill, read = { it.pill }),
    BUSY(RoleGroup.VOICE, "Busy button and progress track", R.string.theme_role_busy, read = { it.busy }),
    TOGGLE_VOICE_BG(RoleGroup.VOICE, "Keyboard button", R.string.theme_role_toggle_voice_bg, read = { it.toggleVoiceBg }),
    TOGGLE_VOICE_RING(RoleGroup.VOICE, "Keyboard button border", R.string.theme_role_toggle_voice_ring, read = { it.toggleVoiceRing }),
    STOP(RoleGroup.VOICE, "Stop button", R.string.theme_role_stop, read = { it.stop }),
    STOP_PRESSED(RoleGroup.VOICE, "Pressed Stop button", R.string.theme_role_stop_pressed, read = { it.stopPressed }),
    STOP_INK(RoleGroup.VOICE, "Stop icon and text", R.string.theme_role_stop_ink, read = { it.stopInk }),

    GREEN(RoleGroup.STATUS, "Ready: level meter, model dot and checks", R.string.theme_role_green, read = { it.green }),
    AMBER(RoleGroup.STATUS, "Warnings and missing model", R.string.theme_role_amber, read = { it.amber }),
    DANGER(RoleGroup.STATUS, "Delete-all zone and Clear clipboard", R.string.theme_role_danger, read = { it.danger }),
    DANGER_INK(RoleGroup.STATUS, "Delete-all label", R.string.theme_role_danger_ink, read = { it.dangerInk }),
    ;

    /** Stable name in saved preferences. */
    val key: String get() = name.lowercase()

    companion object {
        /** Roles the advanced editor can override: all but the seeds. */
        val overridable: List<ColorRole> = entries.filter { it.seed == null }

        fun ofKey(key: String): ColorRole? = entries.firstOrNull { it.key == key }

        fun forSeed(seed: SeedRole): ColorRole = entries.first { it.seed == seed }
    }
}

/**
 * A palette from one colour per role. Every constructor parameter is named and none has a default,
 * so a new [KeyboardColors] field does not compile until it has a [ColorRole].
 */
fun keyboardColorsOf(color: (ColorRole) -> Color) = KeyboardColors(
    background = color(ColorRole.BACKGROUND),
    divider = color(ColorRole.DIVIDER),
    key = color(ColorRole.KEY),
    keyMod = color(ColorRole.KEY_MOD),
    numberKey = color(ColorRole.NUMBER_KEY),
    keyPressed = color(ColorRole.KEY_PRESSED),
    keyOn = color(ColorRole.KEY_ON),
    keyText = color(ColorRole.KEY_TEXT),
    spaceText = color(ColorRole.SPACE_TEXT),
    muted = color(ColorRole.MUTED),
    chipText = color(ColorRole.CHIP_TEXT),
    chipSaved = color(ColorRole.CHIP_SAVED),
    chipDivider = color(ColorRole.CHIP_DIVIDER),
    enter = color(ColorRole.ENTER),
    enterPressed = color(ColorRole.ENTER_PRESSED),
    enterInk = color(ColorRole.ENTER_INK),
    green = color(ColorRole.GREEN),
    amber = color(ColorRole.AMBER),
    toggleVoiceBg = color(ColorRole.TOGGLE_VOICE_BG),
    toggleVoiceRing = color(ColorRole.TOGGLE_VOICE_RING),
    stop = color(ColorRole.STOP),
    stopPressed = color(ColorRole.STOP_PRESSED),
    stopInk = color(ColorRole.STOP_INK),
    busy = color(ColorRole.BUSY),
    pill = color(ColorRole.PILL),
    popup = color(ColorRole.POPUP),
    popupBorder = color(ColorRole.POPUP_BORDER),
    danger = color(ColorRole.DANGER),
    dangerInk = color(ColorRole.DANGER_INK),
)

/** [this] palette with each role in [overrides] replaced and every other role unchanged. */
fun KeyboardColors.withOverrides(overrides: Map<ColorRole, Color>): KeyboardColors =
    if (overrides.isEmpty()) this else keyboardColorsOf { overrides[it] ?: it.read(this) }

operator fun KeyboardColors.get(role: ColorRole): Color = role.read(this)
