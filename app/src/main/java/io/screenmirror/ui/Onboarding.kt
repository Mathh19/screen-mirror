package io.screenmirror.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

private const val PERMISSIONS_PAGE = 1

/** §7.1 / §6.1: Boas-vindas → Por que pedimos, shown once before Android's own permission dialogs. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = page > 0) { page-- }
    val next = remember { FocusRequester() }
    LaunchedEffect(page) { next.requestFocus() } // D-pad: OK advances, Voltar goes back
    val advance: () -> Unit = { if (page < PERMISSIONS_PAGE) page++ else onDone() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Tokens.Bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth >= Tokens.CompactBreakpoint
        val minHeight = maxHeight
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = minHeight).padding(if (wide) Tokens.MarginWide else Tokens.MarginCompact),
                contentAlignment = Alignment.Center,
            ) {
                val header: @Composable () -> Unit = { if (page == 0) WelcomeHeader() else PermissionsHeader() }
                val body: @Composable () -> Unit = {
                    if (page == 0) ConnectionLine(listOf(true, true, true, true)) else PermissionList()
                    PrimaryButton("Continuar", Modifier.focusRequester(next), onClick = advance)
                }
                if (wide) {
                    Row(Modifier.widthIn(max = Tokens.OnboardingMaxWidth), horizontalArrangement = Arrangement.spacedBy(Tokens.Xxxl), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Tokens.Md)) { header() }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Tokens.Xxl), horizontalAlignment = Alignment.CenterHorizontally) { body() }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Tokens.Xxl), horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Tokens.Md)) { header() }
                        body()
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(overline: String, title: String, text: String) {
    Text(overline, style = Type.Label)
    Text(title, style = Type.Display, modifier = Modifier.semantics { heading() })
    Text(text, style = Type.Body.copy(color = Tokens.TextSecondary))
}

@Composable
private fun WelcomeHeader() = Header(
    "MONITOR HDMI PORTÁTIL",
    "Use este aparelho como tela",
    "Ligue um console, notebook, câmera ou Raspberry Pi na placa de captura e veja a imagem aqui, com som e em tela cheia.",
)

@Composable
private fun PermissionsHeader() = Header(
    "ANTES DE COMEÇAR",
    "O Android vai pedir 3 permissões",
    "Nada sai do aparelho: sem login, sem internet, sem anúncios.",
)

@Composable
private fun PermissionList() = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Tokens.Lg)) {
    Permission(AppIcons.Videocam, "Câmera", required = true, "O Android trata a placa de captura como uma câmera. A câmera do aparelho não é usada.")
    Permission(AppIcons.Usb, "Acesso USB", required = true, "Para ler a imagem que chega da placa.")
    Permission(AppIcons.Mic, "Microfone", required = false, "Para tocar o som da placa. Sem ele, só o som fica de fora.")
}

@Composable
private fun Permission(icon: ImageVector, name: String, required: Boolean, text: String) = Row(
    Modifier.semantics(mergeDescendants = true) {},
    horizontalArrangement = Arrangement.spacedBy(Tokens.Md),
) {
    Box(Modifier.size(Tokens.IconBox).clip(RoundedCornerShape(Tokens.RadiusChip)).background(Tokens.Surface2), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Tokens.VioletText)
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Tokens.Xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Sm), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = Type.Item)
            Text(
                if (required) "Obrigatória" else "Opcional",
                style = Type.Caption.copy(color = if (required) Tokens.VioletText else Tokens.TextSecondary),
                modifier = Modifier.clip(RoundedCornerShape(Tokens.RadiusTag)).background(Tokens.Surface2).padding(horizontal = Tokens.Sm),
            )
        }
        Text(text, style = Type.Caption)
    }
}
