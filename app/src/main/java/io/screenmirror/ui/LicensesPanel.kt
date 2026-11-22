package io.screenmirror.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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

/** §4.12: open-source notices required to ship the APK. */
@Composable
fun LicensesPanel(onClose: () -> Unit) = AppDialog("Licenças de código aberto", onClose, closeFocus = true) {
    var showApache by remember { mutableStateOf(false) }
    // weight(fill = false): header and "Fechar" stay fixed, the list scrolls when the screen is short.
    // Padding inside the scroll so the focus ring of the first/last item isn't clipped.
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = Tokens.Sm)) {
        thirdParties.forEach { n ->
            FocusableItem {
                Text(n.name, style = Type.Body)
                Text("${n.license} · ${n.url}", style = Type.Technical)
            }
        }
        ListButton(if (showApache) "Ocultar texto da Apache License 2.0" else "Ver texto da Apache License 2.0") {
            showApache = !showApache
        }
        if (showApache) ApacheLicenseText()
    }
    Box(Modifier.align(Alignment.End)) { TextAction("Fechar", Tokens.VioletText, onClose) }
}

/**
 * §4.12 dialog shell: max 400dp, radius 24, 70 % scrim, title + ✕. Back or tap outside closes.
 * [closeFocus]: the D-pad starts on ✕ (else the caller focuses its own first control).
 */
@Composable
internal fun AppDialog(title: String, onClose: () -> Unit, closeFocus: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(Tokens.DialogScrimAlpha) }
        val close = remember { FocusRequester() }
        if (closeFocus) LaunchedEffect(Unit) { close.requestFocus() }
        // imePadding: the card shrinks above the keyboard (rename); callers scroll their own body (weight(1f, fill = false)).
        GlassCard(Modifier.imePadding().padding(Tokens.Xxl).widthIn(max = Tokens.DialogMaxWidth), RoundedCornerShape(Tokens.RadiusSheet)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = Type.Title, modifier = Modifier.weight(1f))
                RoundButton("Fechar", onClick = onClose, modifier = Modifier.focusRequester(close), size = Tokens.Touch) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
                }
            }
            content()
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
internal fun FocusableItem(content: @Composable ColumnScope.() -> Unit) {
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
