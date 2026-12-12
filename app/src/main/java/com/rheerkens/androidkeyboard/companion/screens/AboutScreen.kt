package com.rheerkens.androidkeyboard.companion.screens

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.intl.LocaleList

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import com.rheerkens.androidkeyboard.R
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SOURCE_URL = "https://github.com/opstudio-eu/lowkey"
private const val APACHE_ASSET = "licenses/Apache-2.0.txt"
private const val OVERVIEW_ASSET = "licenses/README.txt"

/** Every bundled license text: the overview first, then assets/licenses (with subfolders) and dict/NOTICE. */
private fun licenseAssets(context: android.content.Context): List<String> {
    fun walk(dir: String): List<String> = context.assets.list(dir).orEmpty().sorted().flatMap { name ->
        val path = "$dir/$name"
        if (context.assets.list(path).isNullOrEmpty()) listOf(path) else walk(path)
    }
    val all = walk("licenses") + "dict/NOTICE"
    return listOf(OVERVIEW_ASSET) + (all - OVERVIEW_ASSET)
}

@Composable
private fun licenseTitle(path: String): String = when (path) {
    OVERVIEW_ASSET -> stringResource(R.string.about_components)
    APACHE_ASSET -> "Apache License 2.0"
    "dict/NOTICE" -> stringResource(R.string.about_aosp_notice)
    else -> path.removePrefix("licenses/").removeSuffix(".txt").replace("/", " / ")
}

private data class Reference(val name: String, val url: String, @StringRes val role: Int, val licenseVersion: String)

private val references = listOf(
    Reference(
        name = "FUTO Keyboard",
        url = "https://github.com/futo-org/android-keyboard",
        role = R.string.about_futo_role,
        licenseVersion = "1.1",
    ),
    Reference(
        name = "Moonshine voice-input fork (Today20092/voice-input)",
        url = "https://github.com/Today20092/voice-input",
        role = R.string.about_moonshine_role,
        licenseVersion = "1.0",
    ),
)

@Composable
fun AboutScreen(modifier: Modifier) {
    val context = LocalContext.current
    val version = remember { appVersion(context) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var openLicense by rememberSaveable { mutableStateOf<String?>(null) }
    openLicense?.let { file ->
        LicenseDialog(
            title = licenseTitle(file),
            file = file,
            onDismiss = { openLicense = null },
        )
    }

    // One page for what you rarely need: the version and its updates first, then what the app is
    // and does with your data, and troubleshooting last.
    val list = rememberLazyListState()
    RevealSettingHighlight(list)
    LazyColumn(modifier.fillMaxWidth(), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "version") {
            Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 2.dp)) {
                Text(stringResource(R.string.brand_about_name), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.about_version, version), style = MaterialTheme.typography.bodyMedium, color = muted)
            }
        }
        item(key = "updates") { UpdatesSection() }
        item(key = "about") { AboutSection(onLicense = { openLicense = it }) }
        item(key = "diagnostics") { DiagnosticsSection() }
        item(key = "package") {
            Text(
                stringResource(R.string.about_package, context.packageName),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
    }
}

/** What Lowkey is, what it does with your data, and whose work it builds on. */
@Composable
private fun AboutSection(onLicense: (String) -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    var creditsOpen by rememberSaveable { mutableStateOf(false) }
    var trademarksOpen by rememberSaveable { mutableStateOf(false) }
    Column {
        GroupTitle(stringResource(R.string.about_heading))
        Text(
            stringResource(R.string.about_intro),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )

        SettingsGroup(stringResource(R.string.about_privacy)) {
            GroupText(stringResource(R.string.about_privacy_body))
        }

        SettingsGroup(stringResource(R.string.about_open_source)) {
            LinkRow("Apache License 2.0", stringResource(R.string.about_own_license)) { onLicense(APACHE_ASSET) }
            LinkRow(stringResource(R.string.about_source), SOURCE_URL.removePrefix("https://")) { uri.openUri(SOURCE_URL) }
            DisclosureRow(stringResource(R.string.about_licenses), licensesOpen, { licensesOpen = !licensesOpen },
                summary = stringResource(R.string.about_licenses_summary))
            if (licensesOpen) {
                val licenseFiles = remember { licenseAssets(context) }
                licenseFiles.forEach { file ->
                    TextButton(
                        onClick = { onLicense(file) },
                        modifier = Modifier.padding(horizontal = 8.dp).heightIn(min = 48.dp),
                    ) { Text(licenseTitle(file)) }
                }
            }
        }

        SettingsGroup(stringResource(R.string.about_credits)) {
            DisclosureRow(stringResource(R.string.about_acknowledgements), creditsOpen, { creditsOpen = !creditsOpen },
                summary = stringResource(R.string.about_acknowledgements_summary))
            if (creditsOpen) {
                CreditHeading(stringResource(R.string.voice_models))
                GroupText(
                    stringResource(R.string.about_credit_models),
                )
                CreditHeading(stringResource(R.string.about_credit_word_lists))
                GroupText(
                    stringResource(R.string.about_credit_word_lists_body),
                )
                CreditHeading(stringResource(R.string.about_credit_libraries))
                GroupText(
                    stringResource(R.string.about_credit_libraries_body),
                )
                CreditHeading(stringResource(R.string.about_credit_design))
                GroupText(
                    stringResource(R.string.about_credit_design_body),
                )
                references.forEach { ref ->
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Text(ref.name, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(ref.role), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.about_license, stringResource(R.string.about_reference_license, ref.licenseVersion)), style = MaterialTheme.typography.bodySmall, color = muted)
                        TextButton(
                            onClick = { uri.openUri(ref.url) },
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text(ref.url, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            DisclosureRow(stringResource(R.string.about_trademarks), trademarksOpen, { trademarksOpen = !trademarksOpen })
            if (trademarksOpen) {
                GroupText(
                    stringResource(R.string.about_trademarks_body),
                )
            }
        }
    }
}

@Composable
private fun CreditHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp).semantics { heading() },
    )
}

@Composable
private fun LicenseDialog(title: String, file: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // Paragraphs, so long notices are laid out lazily.
    val loading = stringResource(R.string.about_license_loading)
    val missingLicense = stringResource(R.string.about_missing_license)
    val paragraphs by produceState<List<AnnotatedString>?>(null, file, missingLicense) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(file).bufferedReader().use { it.readText() }
                    .split(Regex("\\n\\s*\\n")).map { it.trimEnd() }.filter { it.isNotBlank() }
                    .map { AnnotatedString(it, SpanStyle(localeList = LocaleList("en"))) }
            }.getOrElse { listOf(AnnotatedString(missingLicense)) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.about_close)) } },
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(paragraphs ?: listOf(AnnotatedString(loading))) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
    )
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
}
