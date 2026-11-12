package io.screenmirror.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog

// Mirrors THIRD_PARTY_NOTICES.md (B-13). Update both when adding a dependency that ships in the APK.
private data class ThirdParty(val name: String, val license: String, val url: String)

private const val APACHE = "Apache-2.0"
private const val MIT_OR_APACHE = "MIT OR Apache-2.0"

private val thirdParties = listOf(
    ThirdParty("jni (Rust)", MIT_OR_APACHE, "https://crates.io/crates/jni"),
    ThirdParty("libc (Rust)", MIT_OR_APACHE, "https://crates.io/crates/libc"),
    ThirdParty("AndroidX Activity", APACHE, "https://developer.android.com/jetpack/androidx"),
    ThirdParty("Jetpack Compose", APACHE, "https://developer.android.com/jetpack/compose"),
    ThirdParty("Material 3 (Compose)", APACHE, "https://developer.android.com/jetpack/androidx/releases/compose-material3"),
    ThirdParty("Kotlin stdlib", APACHE, "https://kotlinlang.org"),
    ThirdParty("Fonte Satoshi — Indian Type Foundry", "ITF Free Font License 2.0", "https://www.fontshare.com/fonts/satoshi"),
)

/** Open-source notices required to ship the APK (MIT/Apache attribution). Back/tap outside closes. */
@Composable
fun LicensesPanel(onClose: () -> Unit) = Dialog(onDismissRequest = onClose) {
    val close = remember { FocusRequester() }
    LaunchedEffect(Unit) { close.requestFocus() }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Licenças de código aberto", style = Type.Title, modifier = Modifier.weight(1f))
            RoundButton("Fechar licenças", onClick = onClose, modifier = Modifier.focusRequester(close)) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Tokens.TextPrimary)
            }
        }
        // weight(fill = false): header stays fixed, list scrolls when the screen is short.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            thirdParties.forEach { ThirdPartyRow(it) }
        }
    }
}

/** Focusable so the D-pad can walk (and scroll) the list; reads as one item for TalkBack. */
@Composable
private fun ThirdPartyRow(n: ThirdParty) {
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
    ) {
        Text(n.name, style = Type.Body)
        Text("${n.license} · ${n.url}", style = Type.Caption)
    }
}
