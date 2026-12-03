package com.rheerkens.androidkeyboard.companion.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.rheerkens.androidkeyboard.R
import com.rheerkens.androidkeyboard.keyboard.ui.ratioLabel
import com.rheerkens.androidkeyboard.settings.BackgroundImageError
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rheerkens.androidkeyboard.AppGraph
import com.rheerkens.androidkeyboard.companion.theme.isDarkTheme
import com.rheerkens.androidkeyboard.keyboard.ui.ColorRole
import com.rheerkens.androidkeyboard.keyboard.ui.ContrastCheck
import com.rheerkens.androidkeyboard.keyboard.ui.ContrastFix
import com.rheerkens.androidkeyboard.keyboard.ui.CustomKeyboardTheme
import com.rheerkens.androidkeyboard.keyboard.ui.KeyboardBackgroundImage
import com.rheerkens.androidkeyboard.keyboard.ui.KeyboardSeed
import com.rheerkens.androidkeyboard.keyboard.ui.KeyboardTheme
import com.rheerkens.androidkeyboard.keyboard.ui.KeyboardThemePreview
import com.rheerkens.androidkeyboard.keyboard.ui.MAX_DIM
import com.rheerkens.androidkeyboard.keyboard.ui.MIN_DIM
import com.rheerkens.androidkeyboard.keyboard.ui.RoleGroup
import com.rheerkens.androidkeyboard.keyboard.ui.SeedRole
import com.rheerkens.androidkeyboard.keyboard.ui.blue8
import com.rheerkens.androidkeyboard.keyboard.ui.dimmingForImage
import com.rheerkens.androidkeyboard.keyboard.ui.fixContrast
import com.rheerkens.androidkeyboard.keyboard.ui.get
import com.rheerkens.androidkeyboard.keyboard.ui.green8
import com.rheerkens.androidkeyboard.keyboard.ui.parseHexColor
import com.rheerkens.androidkeyboard.keyboard.ui.red8
import com.rheerkens.androidkeyboard.keyboard.ui.standardKeyboardColors
import com.rheerkens.androidkeyboard.keyboard.ui.toHex
import com.rheerkens.androidkeyboard.settings.BackgroundImport
import com.rheerkens.androidkeyboard.settings.KeyboardThemeCodec
import com.rheerkens.androidkeyboard.settings.LoadedBackground
import com.rheerkens.androidkeyboard.settings.StoredKeyboardTheme
import com.rheerkens.androidkeyboard.ui.SlimIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The draft survives rotation and process recreation in the same form the store saves; an empty
 * string means no draft. A draft image whose file has gone shows as missing, not as a broken image.
 */
internal val DraftSaver = Saver<CustomKeyboardTheme?, String>(
    save = { draft ->
        draft?.let {
            val s = KeyboardThemeCodec.encode(KeyboardTheme(enabled = true, custom = it))
            listOf(s.colors.orEmpty(), s.overrides.orEmpty(), s.image.orEmpty(), s.dim?.toString().orEmpty()).joinToString("\n")
        } ?: ""
    },
    restore = { saved ->
        val parts = saved.split('\n')
        if (parts.size != 4) null
        else KeyboardThemeCodec.decode(
            StoredKeyboardTheme(
                enabled = true,
                colors = parts[0],
                overrides = parts[1].ifEmpty { null },
                image = parts[2].ifEmpty { null },
                dim = parts[3].toIntOrNull(),
            ),
        ).custom
    },
)

/** Pairs listed before "and N more". */
private const val SHOWN_FAILURES = 6

/**
 * Normalize case and an optional leading `#`, preserving invalid input so validation can explain
 * it. Never filter or truncate a paste into a different, valid colour.
 */
internal fun hexFieldInput(raw: String): String =
    raw.trim().removePrefix("#").uppercase()

/** Where a background image stands in the editor. */
private sealed interface ImageState {
    data object None : ImageState
    data object Loading : ImageState
    data object Missing : ImageState
    class Loaded(val image: LoadedBackground) : ImageState
}

/**
 * Keyboard theme: the standard palette (following the app theme) or one custom theme of five seed
 * colours, optional overrides for every other role, and an optional background image. Edits,
 * including the image, are a draft until Save. Leaving with changes asks before discarding them.
 */
@Composable
fun KeyboardThemeScreen(modifier: Modifier, onDirtyChange: (Boolean) -> Unit = {}) {
    val store = AppGraph.keyboardTheme
    val theme by store.theme.collectAsStateWithLifecycle()
    val settings by AppGraph.settings.settings.collectAsStateWithLifecycle()
    val standardSeed = KeyboardSeed.of(standardKeyboardColors(isDarkTheme(settings.theme)))
    val saved = theme.custom ?: CustomKeyboardTheme(standardSeed)
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()

    var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf<CustomKeyboardTheme?>(null) }
    var selectedName by rememberSaveable { mutableStateOf(ColorRole.BACKGROUND.name) }
    val selected = ColorRole.valueOf(selectedName)
    var advancedOpen by rememberSaveable { mutableStateOf(false) }
    // An import or a write in flight; both end with this screen (rotation cancels them).
    var importing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val busy = importing || saving
    var imageError by rememberSaveable { mutableStateOf<BackgroundImageError?>(null) }
    var saveError by rememberSaveable { mutableStateOf(false) }
    var confirmingStandard by rememberSaveable { mutableStateOf(false) }
    val shown = draft ?: saved
    val dirty = draft != null && draft != saved
    val reportDirty by rememberUpdatedState(onDirtyChange)
    LaunchedEffect(dirty) { reportDirty(dirty) }
    DisposableEffect(Unit) { onDispose { reportDirty(false) } }
    fun edit(t: CustomKeyboardTheme) { draft = t }

    // Holds this draft's image (restored after rotation or process recreation) and deletes image
    // files left by an earlier draft that was never saved; the saved one and this draft's stay.
    LaunchedEffect(Unit) { store.setDraftImage(draft?.image) }

    /** Runs a write; the draft and its image stay when it fails, so Save can be tried again. */
    fun write(block: suspend () -> Boolean, onStored: () -> Unit) {
        if (busy) return
        scope.launch {
            saving = true
            saveError = false
            try {
                if (block()) onStored() else saveError = true
            } finally {
                saving = false
            }
        }
    }

    val imageState by produceState<ImageState>(ImageState.None, shown.image) {
        val name = shown.image
        value = if (name == null) ImageState.None else ImageState.Loading
        if (name != null) value = store.images.load(name)?.let { ImageState.Loaded(it) } ?: ImageState.Missing
    }
    val loaded = (imageState as? ImageState.Loaded)?.image?.takeIf { it.name == shown.image }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (busy) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            imageError = null
            try {
                // The new file is held until taken below. If this screen goes first (rotation,
                // Back), the result is never delivered and the hold lapses, so cleanup removes it.
                when (val result = store.images.import(resolver, uri)) {
                    is BackgroundImport.Imported -> {
                        val current = store.theme.value
                        if (current.enabled) {
                            draft = (draft ?: current.custom ?: CustomKeyboardTheme(standardSeed)).copy(image = result.name)
                            // A replaced draft image is deleted; the saved one never is.
                            store.setDraftImage(result.name)
                        } else {
                            store.discardImport(result.name)
                        }
                    }
                    is BackgroundImport.Failed -> imageError = result.error
                }
            } finally {
                importing = false
            }
        }
    }

    fun choose(custom: Boolean) {
        write({ store.setEnabled(custom, initial = standardSeed) }) {
            if (!custom) {
                draft = null
                store.setDraftImage(null)
            }
        }
    }
    fun cancel() {
        draft = null
        imageError = null
        saveError = false
        store.setDraftImage(null)
    }
    fun save() {
        val d = draft ?: return
        write({ store.save(d) }) {
            if (draft == d) {
                draft = null
            } else {
                // Edited while it was stored: keep holding what the draft shows now.
                store.setDraftImage(draft?.image)
            }
        }
    }

    if (confirmingStandard) {
        DiscardThemeChangesDialog(
            onDiscard = { confirmingStandard = false; choose(false) },
            onKeepEditing = { confirmingStandard = false },
        )
    }

    Column(modifier.fillMaxWidth()) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        item {
            // Not while an image is imported into the draft or a change is being stored.
            SettingsGroup {
                Column(Modifier.selectableGroup()) {
                    ThemeOption(
                        stringResource(R.string.theme_standard_option),
                        stringResource(R.string.theme_standard_summary) +
                            if (theme.custom != null && !theme.enabled) ". " + stringResource(R.string.theme_custom_kept) else "",
                        selected = !theme.enabled, enabled = !busy,
                    ) {
                        if (theme.enabled) {
                            if (dirty) confirmingStandard = true else choose(false)
                        }
                    }
                    ThemeOption(
                        stringResource(R.string.theme_custom_option),
                        if (theme.enabled) stringResource(R.string.theme_custom_active)
                        else stringResource(R.string.theme_custom_summary),
                        selected = theme.enabled, enabled = !busy,
                    ) { if (!theme.enabled) choose(true) }
                }
            }
        }
        if (saveError) item { ErrorNote(stringResource(R.string.theme_save_failed)) }
        if (!theme.enabled) return@LazyColumn

        item {
            val colors = remember(shown) { shown.effectiveColors() }
            KeyboardThemePreview(
                colors,
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                image = loaded?.let { KeyboardBackgroundImage(it.bitmap, shown.dim) },
            )
        }
        item { GroupTitle(stringResource(R.string.theme_colors)) }
        item { Swatches(shown.seed, selected.seed) { selectedName = ColorRole.forSeed(it).name } }
        selected.seed?.let { seedRole ->
            item {
                ColorPicker(stringResource(seedRole.labelResource), selected, shown.seed[seedRole]) { edit(shown.with(selected, it)) }
            }
        }
        item { GroupTitle(stringResource(R.string.theme_background_image)) }
        item {
            ImageSection(
                shown, imageState, importing, busy, imageError,
                onChoose = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = {
                    imageError = null
                    edit(shown.copy(image = null))
                    store.setDraftImage(null)
                },
                onDim = { edit(shown.copy(dim = it)) },
            )
        }
        item {
            AdvancedHeader(advancedOpen, shown.overrides.size) { advancedOpen = !advancedOpen }
        }
        if (advancedOpen) {
            val colors = shown.effectiveColors()
            RoleGroup.entries.forEach { group ->
                item(key = "group-${group.name}") {
                    Text(
                        stringResource(group.labelResource),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
                    )
                }
                ColorRole.entries.filter { it.group == group }.forEach { role ->
                    item(key = "role-${role.name}") {
                        RoleRow(
                            role, colors[role], overridden = role in shown.overrides, open = role == selected,
                            onToggle = { selectedName = if (role == selected) ColorRole.BACKGROUND.name else role.name },
                        )
                        if (role == selected && role.seed == null) {
                            ColorPicker(stringResource(role.labelResource), role, colors[role]) { edit(shown.with(role, it)) }
                            if (role in shown.overrides) {
                                TextButton(
                                    onClick = { edit(shown.with(role, null)) },
                                    modifier = Modifier.padding(start = 8.dp),
                                ) { Text(stringResource(R.string.theme_reset_automatic)) }
                            }
                        }
                    }
                }
            }
        }
        item { GroupTitle(stringResource(R.string.theme_contrast)) }
        item { ContrastSection(shown, loaded, ::edit) }
        item {
            val restored = shown.copy(seed = standardSeed, overrides = emptyMap())
            Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                TextButton(
                    onClick = { draft = restored },
                    enabled = shown != restored && !busy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.theme_restore_colors)) }
                Note(stringResource(R.string.theme_restore_summary))
            }
        }
        item { Spacer(Modifier.padding(12.dp)) }
    }
    if (theme.enabled) {
        // Always in reach while editing: the draft only reaches the keyboard on Save.
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                when {
                    saving -> stringResource(R.string.theme_saving)
                    dirty -> stringResource(R.string.theme_unsaved)
                    else -> stringResource(R.string.theme_saved)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (dirty) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = ::cancel, enabled = dirty && !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.ui_cancel)) }
            Button(onClick = ::save, enabled = dirty && !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (saving) stringResource(R.string.theme_saving) else stringResource(R.string.theme_save))
            }
        }
    }
    }
}

/** One of the two keyboard color choices, with what it means. */
@Composable
private fun ThemeOption(title: String, description: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Swatches(seed: KeyboardSeed, selected: SeedRole?, onSelect: (SeedRole) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        SeedRole.entries.forEach { r ->
            val swatchLabel = stringResource(r.labelResource)
            val on = r == selected
            Column(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.Tab) { onSelect(r) }
                    .semantics {
                        this.selected = on
                        contentDescription = "$swatchLabel, #${seed[r].toHex()}"
                    }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .padding(if (on) 5.dp else 3.dp)
                        .background(seed[r], CircleShape),
                )
                Text(
                    swatchLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    // The swatch's description already names the role.
                    modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun ImageSection(
    theme: CustomKeyboardTheme,
    state: ImageState,
    importing: Boolean,
    busy: Boolean,
    error: BackgroundImageError?,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
    onDim: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val status = when {
            importing -> stringResource(R.string.theme_image_preparing)
            theme.image == null -> stringResource(R.string.theme_image_none)
            state is ImageState.Missing -> stringResource(R.string.theme_image_missing)
            state is ImageState.Loading -> stringResource(R.string.about_license_loading)
            else -> stringResource(R.string.theme_image_fill)
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        if (error != null) {
            Text(stringResource(when (error) {
                BackgroundImageError.UNREADABLE -> R.string.theme_image_open_failed
                BackgroundImageError.UNSUPPORTED -> R.string.theme_image_unsupported
                BackgroundImageError.TOO_LARGE -> R.string.theme_image_too_large
            }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onChoose, enabled = !busy) {
                Text(if (theme.image == null) stringResource(R.string.theme_image_choose) else stringResource(R.string.theme_image_replace))
            }
            if (theme.image != null) {
                TextButton(onClick = onRemove, enabled = !busy) { Text(stringResource(R.string.theme_image_remove)) }
            }
        }
        if (theme.image != null) {
            val label = stringResource(R.string.theme_dim)
            val dimDescription = stringResource(R.string.theme_percent, theme.dim)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.65f))
                Slider(
                    value = theme.dim.toFloat(),
                    onValueChange = { v -> (v / 5).roundToInt().times(5).coerceIn(MIN_DIM, MAX_DIM).let { if (it != theme.dim) onDim(it) } },
                    valueRange = MIN_DIM.toFloat()..MAX_DIM.toFloat(),
                    steps = (MAX_DIM - MIN_DIM) / 5 - 1,
                    modifier = Modifier.weight(1f).semantics {
                        contentDescription = label
                        stateDescription = dimDescription
                    },
                )
                Text(
                    stringResource(R.string.theme_dim_scale, theme.dim),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(48.dp),
                )
            }
            Text(
                stringResource(R.string.theme_dim_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorNote(text: String) {
    Text(
        text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun AdvancedHeader(open: Boolean, overrides: Int, onToggle: () -> Unit) {
    val disclosureState = stringResource(if (open) R.string.ui_expanded else R.string.ui_collapsed)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .semantics { stateDescription = disclosureState }
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.theme_advanced), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(
                if (overrides == 0) stringResource(R.string.theme_automatic_colors)
                else pluralStringResource(R.plurals.theme_custom_colors, overrides, overrides),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(if (open) SlimIcons.ChevronUp else SlimIcons.ChevronDown, null)
    }
}

@Composable
private fun RoleRow(role: ColorRole, color: Color, overridden: Boolean, open: Boolean, onToggle: () -> Unit) {
    val roleLabel = stringResource(role.labelResource)
    val state = when {
        role.seed != null -> stringResource(R.string.theme_by_seed, stringResource(role.seed.labelResource))
        overridden -> stringResource(R.string.theme_custom_option)
        else -> stringResource(R.string.theme_automatic)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = role.seed == null, onClick = onToggle)
            .semantics(mergeDescendants = true) {
                contentDescription = "$roleLabel, $state, #${color.toHex()}"
                selected = open
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .padding(2.dp)
                .background(color, CircleShape),
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(roleLabel, style = MaterialTheme.typography.bodyMedium)
            Text(
                "$state · #${color.toHex()}",
                style = MaterialTheme.typography.bodySmall,
                color = if (overridden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Red, green and blue sliders and a six-digit hex field for one colour. The sliders always show
 * [color]; the field shows what was typed until it is a valid colour, which then becomes [color].
 * A slider move rewrites the field, so the two never disagree once the field is valid.
 */
@Composable
private fun ColorPicker(label: String, key: ColorRole, color: Color, onChange: (Color) -> Unit) {
    var hex by rememberSaveable(key) { mutableStateOf(color.toHex()) }
    LaunchedEffect(color) { if (parseHexColor(hex) != color) hex = color.toHex() }
    val valid = parseHexColor(hex) != null
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = hex,
            onValueChange = { raw ->
                hex = hexFieldInput(raw)
                parseHexColor(hex)?.let(onChange)
            },
            label = { Text(stringResource(R.string.theme_hex_color, label)) },
            prefix = { Text("#") },
            singleLine = true,
            isError = !valid,
            supportingText = {
                Text(
                    if (valid) stringResource(R.string.theme_hex_valid)
                    else if (hex.length > 6) stringResource(R.string.theme_hex_no_alpha)
                    else stringResource(R.string.theme_hex_example),
                )
            },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Channel(stringResource(R.string.theme_red), color.red8()) { onChange(Color(it, color.green8(), color.blue8())) }
        Channel(stringResource(R.string.theme_green), color.green8()) { onChange(Color(color.red8(), it, color.blue8())) }
        Channel(stringResource(R.string.theme_blue), color.blue8()) { onChange(Color(color.red8(), color.green8(), it)) }
    }
}

@Composable
private fun Channel(name: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { v -> v.roundToInt().coerceIn(0, 255).let { if (it != value) onChange(it) } },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f).semantics { contentDescription = name },
        )
        Text(
            value.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            textAlign = TextAlign.End,
            modifier = Modifier.width(40.dp),
        )
    }
}

/** Whether the user has manually chosen either color in this contrast pair. */
internal fun usesAdvancedColor(check: ContrastCheck, overrides: Set<ColorRole>): Boolean =
    check.foregroundRole in overrides || check.surfaceRole in overrides

@Composable
private fun failureLine(check: ContrastCheck, overrides: Set<ColorRole>): String {
    val foreground = stringResource(when (check.foreground) {
        "Clipboard text" -> R.string.theme_pair_clip_text
        "Strip icons" -> R.string.theme_pair_strip
        "Emoji labels" -> R.string.theme_pair_emoji
        "Level meter" -> R.string.theme_pair_level
        "Model dot" -> R.string.theme_pair_model_dot
        "Warning dot" -> R.string.theme_pair_warning_dot
        else -> check.foregroundRole.labelResource
    })
    val surface = stringResource(when {
        check.overImage -> R.string.theme_background_image
        check.surface == "clipboard chips" -> R.string.theme_pair_clip_chips
        check.surface == "pressed suggestions" -> R.string.theme_pair_pressed_chips
        else -> check.surfaceRole.labelResource
    })
    val pair = stringResource(R.string.theme_contrast_pair, foreground, surface, ratioLabel(check.ratio), ratioLabel(check.minimum))
    return "• " + if (usesAdvancedColor(check, overrides)) stringResource(R.string.theme_contrast_advanced, pair) else pair
}

/**
 * The pairs below WCAG AA with their ratios, and fixes when they help: seed changes (never
 * overrides or the image) and, with an image, more dimming. Both are worked out in the background;
 * the fix's button says stringResource(R.string.theme_contrast_fix) only when it clears every pair, image included.
 */
@Composable
private fun ContrastSection(theme: CustomKeyboardTheme, image: LoadedBackground?, onApply: (CustomKeyboardTheme) -> Unit) {
    val sample = image?.takeIf { it.name == theme.image }?.sample
    val failures = remember(theme, sample) { theme.contrastFailures(sample) }
    var fix by remember { mutableStateOf<Triple<CustomKeyboardTheme, ContrastFix, Int?>?>(null) }
    LaunchedEffect(theme, sample) {
        if (failures.isEmpty()) return@LaunchedEffect
        delay(250) // Let slider drags settle.
        val result = withContext(Dispatchers.Default) {
            Triple(theme, fixContrast(theme, sample), dimmingForImage(theme, sample))
        }
        fix = result
    }
    val scheme = MaterialTheme.colorScheme
    val imageNote = stringResource(R.string.theme_contrast_image_note)
    if (failures.isEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(SlimIcons.Check, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.theme_contrast_pass),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (sample != null) Note(imageNote)
        return
    }
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                pluralStringResource(R.plurals.theme_contrast_low, failures.size, failures.size),
                style = MaterialTheme.typography.titleSmall,
            )
            val manual = theme.overrides.keys
            failures.take(SHOWN_FAILURES).forEach { Text(failureLine(it, manual), style = MaterialTheme.typography.bodySmall) }
            if (failures.size > SHOWN_FAILURES) {
                val remaining = failures.size - SHOWN_FAILURES
                Text(pluralStringResource(R.plurals.theme_contrast_more, remaining, remaining), style = MaterialTheme.typography.bodySmall)
            }
            Text(
                stringResource(R.string.theme_contrast_warn),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (sample != null) Text(imageNote, style = MaterialTheme.typography.bodySmall)
            val current = fix?.takeIf { it.first == theme }
            if (current == null) {
                Text(stringResource(R.string.theme_contrast_search), style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            val (_, seedFix, dim) = current
            if (seedFix.remaining.size < failures.size) {
                val changed = SeedRole.entries.filter { seedFix.seed[it] != theme.seed[it] }
                    .map { stringResource(it.labelResource) }.joinToString(", ")
                Text(
                    if (seedFix.resolvesAll) stringResource(R.string.theme_contrast_fix_summary, changed)
                    else stringResource(R.string.theme_contrast_improve_summary, changed,
                        failures.size - seedFix.remaining.size, failures.size),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { onApply(seedFix.theme) }) {
                    Text(if (seedFix.resolvesAll) stringResource(R.string.theme_contrast_fix) else stringResource(R.string.theme_contrast_improve))
                }
            }
            if (dim != null) {
                Text(stringResource(R.string.theme_contrast_dim_summary), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { onApply(theme.copy(dim = dim)) }) { Text(stringResource(R.string.theme_contrast_set_dim, stringResource(R.string.theme_dim_scale, dim))) }
            }
            if (seedFix.remaining.size >= failures.size && dim == null) {
                Text(stringResource(R.string.theme_contrast_no_fix), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
