package io.screenmirror.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.screenmirror.app.Connection

/** §4.11 / §7.2: ring, title, text and the connection line with the pieces already in place lit. */
@Composable
internal fun EmptyState(connection: Connection, margin: Dp) = Box(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margin),
    contentAlignment = Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = Tokens.SidePanelWidth).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Lg),
    ) {
        val (title, body) = when (connection) {
            Connection.WAITING_PERMISSION -> "Permita o acesso à placa" to "Toque em “OK” no aviso do Android para mostrar a imagem."
            Connection.CONNECTING -> "Conectando…" to "Combinando resolução e taxa de quadros com a placa."
            else -> "Conecte a placa de captura" to "Ligue o cabo HDMI na placa e a placa neste aparelho com o adaptador USB-OTG."
        }
        val icon = when (connection) {
            Connection.WAITING_PERMISSION -> Icons.Filled.Lock
            Connection.CONNECTING -> AppIcons.Videocam
            else -> AppIcons.Usb
        }
        SignalRing(icon, spinning = connection == Connection.CONNECTING, Modifier.size(Tokens.EmptyRing))
        Text(title, style = Type.Title, textAlign = TextAlign.Center)
        Text(body, style = Type.Body.copy(color = Tokens.TextSecondary), textAlign = TextAlign.Center)
        ConnectionLine(litPieces(connection))
    }
}

/** §4.11 table: which of Console · Placa · OTG · Aparelho are already in place. */
internal fun litPieces(connection: Connection): List<Boolean> = when (connection) {
    Connection.WAITING_PERMISSION -> listOf(true, true, true, false)
    Connection.CONNECTING, Connection.STREAMING -> listOf(true, true, true, true)
    Connection.NO_DEVICE -> listOf(true, false, false, true)
}

/** Console ou PC › Placa de captura › Adaptador OTG › Este celular (TV: Cabo USB · Esta TV). */
@Composable
internal fun ConnectionLine(lit: List<Boolean>) {
    val tv = LocalTv.current
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= Tokens.CompactBreakpoint.value
    val pieces = listOf(
        AppIcons.Gamepad to "Console ou PC",
        AppIcons.Videocam to "Placa de captura",
        AppIcons.Usb to if (tv) "Cabo USB" else "Adaptador OTG",
        when {
            tv -> AppIcons.Tv to "Esta TV"
            tablet -> AppIcons.Smartphone to "Este tablet"
            else -> AppIcons.Smartphone to "Este celular"
        },
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        pieces.forEachIndexed { i, (icon, label) ->
            if (i > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Tokens.TextSecondary,
                    modifier = Modifier.padding(top = Tokens.Md).size(Tokens.IconSmall),
                )
            }
            Piece(icon, label, lit[i], Modifier.weight(1f))
        }
    }
}

/** Connected = solid border, mint icon. Pending = dashed border, secondary icon. */
@Composable
private fun Piece(icon: ImageVector, label: String, lit: Boolean, modifier: Modifier) = Column(
    modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Tokens.Xs),
) {
    val shape = RoundedCornerShape(Tokens.RadiusChip)
    val frame = if (lit) {
        Modifier.border(Tokens.Stroke, Tokens.Mint, shape)
    } else {
        Modifier.drawBehind {
            val dash = Tokens.Dash.toPx()
            val r = Tokens.RadiusChip.toPx()
            drawRoundRect(
                Tokens.TextSecondary, cornerRadius = CornerRadius(r),
                style = Stroke(Tokens.Stroke.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
            )
        }
    }
    Box(Modifier.size(Tokens.Piece).then(frame), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = if (lit) Tokens.Mint else Tokens.TextSecondary)
    }
    Text(label, style = Type.Caption, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
}
