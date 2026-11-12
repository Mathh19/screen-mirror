package io.screenmirror.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import io.screenmirror.R

// Mirrors THIRD_PARTY_NOTICES.md (B-13). Update both when adding a dependency that ships in the APK.
private data class ThirdParty(val name: String, val license: String, val url: String)

private const val APACHE = "Apache-2.0"
// jni/libc are dual "MIT OR Apache-2.0"; we take the Apache-2.0 option (PO decision).
private const val APACHE_DUAL = "Apache-2.0 (opção da licença dupla)"

private val thirdParties = listOf(
    ThirdParty("jni (Rust)", APACHE_DUAL, "https://crates.io/crates/jni"),
    ThirdParty("libc (Rust)", APACHE_DUAL, "https://crates.io/crates/libc"),
    ThirdParty("AndroidX Activity", APACHE, "https://developer.android.com/jetpack/androidx"),
    ThirdParty("Jetpack Compose", APACHE, "https://developer.android.com/jetpack/compose"),
    ThirdParty("Material 3 (Compose)", APACHE, "https://developer.android.com/jetpack/androidx/releases/compose-material3"),
    ThirdParty("Kotlin stdlib", APACHE, "https://kotlinlang.org"),
    ThirdParty("kotlinx-coroutines", APACHE, "https://github.com/Kotlin/kotlinx.coroutines"),
    ThirdParty("Fonte Satoshi — Indian Type Foundry", "ITF Free Font License 2.0", "https://www.fontshare.com/fonts/satoshi"),
)

/** Open-source notices required to ship the APK (Apache attribution + license text). Back/tap outside closes. */
@Composable
fun LicensesPanel(onClose: () -> Unit) = Dialog(onDismissRequest = onClose) {
    val close = remember { FocusRequester() }
    LaunchedEffect(Unit) { close.requestFocus() }
    var showApache by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Licenças de código aberto", style = Type.Title, modifier = Modifier.weight(1f))
            RoundButton("Fechar licenças", onClick = onClose, modifier = Modifier.focusRequester(close)) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Tokens.TextPrimary)
            }
        }
        // weight(fill = false): header stays fixed, list scrolls when the screen is short.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            thirdParties.forEach { n ->
                FocusableItem {
                    Text(n.name, style = Type.Body)
                    Text("${n.license} · ${n.url}", style = Type.Caption)
                }
            }
            ListButton(if (showApache) "Ocultar texto da Apache License 2.0" else "Ver texto da Apache License 2.0") {
                showApache = !showApache
            }
            if (showApache) ApacheLicenseText()
        }
    }
}

/** One focusable item per paragraph, so the D-pad can walk (and scroll) the whole text. */
@Composable
private fun ApacheLicenseText() {
    val context = LocalContext.current
    val paragraphs = remember {
        licenseParagraphs(context.resources.openRawResource(R.raw.license_apache_2_0).bufferedReader().use { it.readText() })
    }
    paragraphs.forEach { FocusableItem { Text(it, style = Type.Caption) } }
}

/** Splits on blank lines and unwraps the 80-column hard breaks so the text reflows on any width. */
internal fun licenseParagraphs(text: String): List<String> =
    text.split(Regex("\\n\\s*\\n")).map { it.trim().replace(Regex("\\s*\\n\\s*"), " ") }.filter { it.isNotEmpty() }

/** Focusable so the D-pad can walk (and scroll) the list; reads as one item for TalkBack. */
@Composable
private fun FocusableItem(content: @Composable ColumnScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Tokens.RadiusChip)
    Column(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Tokens.Touch)
            .then(focusRing(interaction, shape))
            .focusable(interactionSource = interaction)
            .semantics(mergeDescendants = true) {}
            .padding(Tokens.Sm),
        content = content,
    )
}
