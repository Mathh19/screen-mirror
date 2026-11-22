package io.screenmirror.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import io.screenmirror.app.Notice
import io.screenmirror.app.UiState
import io.screenmirror.domain.RenameError
import io.screenmirror.domain.SavedVideo
import io.screenmirror.domain.renameError
import io.screenmirror.domain.videoFileName
import io.screenmirror.media.EditResult
import io.screenmirror.media.deleteVideo
import io.screenmirror.media.queryVideos
import io.screenmirror.media.renameVideo
import io.screenmirror.media.uri
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CardShape = RoundedCornerShape(Tokens.RadiusCard)
private val ThumbShape = RoundedCornerShape(topStart = Tokens.RadiusCard, topEnd = Tokens.RadiusCard)
private val FieldShape = RoundedCornerShape(Tokens.RadiusChip)
private val TagShape = RoundedCornerShape(Tokens.RadiusTag)

/** RN-18 video list, shared by the gallery and the overlay's newest-video thumbnail (§14). Main thread only. */
@Stable
internal class Library(private val resolver: ContentResolver) {
    /** Newest first; null until the 1st query succeeds. */
    var videos by mutableStateOf<List<SavedVideo>?>(null)
        private set

    /** Technical line of the last failed query; null after a successful one. */
    var error by mutableStateOf<String?>(null)
        private set

    // ponytail: one fixed-size LRU (~45 thumbs of 512×288); size it by the cell width if TVs show them soft.
    val thumbs = object : LruCache<Long, Bitmap>(THUMB_CACHE_BYTES) {
        override fun sizeOf(key: Long, value: Bitmap) = value.byteCount
    }

    /** Keeps the current list on screen while it reloads, so a new recording just appears on top (§14.3). */
    suspend fun reload() {
        withContext(Dispatchers.IO) { runCatching { queryVideos(resolver) } }
            .onSuccess { videos = it; error = null }
            .onFailure { error = it.message ?: it.javaClass.simpleName }
    }
}

private const val THUMB_CACHE_BYTES = 24 * 1024 * 1024
private const val THUMB_WIDTH = 512
private const val THUMB_HEIGHT = 288

/** One gallery edit; [newName] null = delete. Kept while the system asks the user (RN-18). */
private data class PendingEdit(val video: SavedVideo, val newName: String?)

/**
 * §14.3 / I-17: full screen over the monitor (video, sound and recording go on behind). Focus can't leave it; Back
 * or ← closes. [notices] are drawn on top. [margin] = the §3.3 side margin of this format.
 */
@OptIn(ExperimentalComposeUiApi::class) // focusProperties.exit: the D-pad must not reach the controls behind
@Composable
internal fun GalleryScreen(
    s: UiState,
    library: Library,
    margin: Dp,
    onNotice: (Notice, String?) -> Unit,
    onClose: () -> Unit,
    notices: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val videos = library.videos
    val error = library.error
    val back = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    val firstThumb = remember { FocusRequester() }
    var focusFirst by remember { mutableStateOf(true) }
    val canShare = remember { canShare(context) }
    var renaming by remember { mutableStateOf<SavedVideo?>(null) }
    var deleting by remember { mutableStateOf<SavedVideo?>(null) }
    /** The edit the system is asking about, and whether its RESULT_OK already applied it (API 30+ delete). */
    var consent by remember { mutableStateOf<Pair<PendingEdit, Boolean>?>(null) }
    val state = when {
        error != null -> GalleryState.ERROR
        videos == null -> GalleryState.LOADING
        videos.isEmpty() -> GalleryState.EMPTY
        else -> GalleryState.LIST
    }
    LaunchedEffect(state) {
        when (state) {
            GalleryState.ERROR -> retry.requestFocus()
            GalleryState.LOADING, GalleryState.EMPTY -> back.requestFocus()
            GalleryState.LIST -> Unit // the 1st thumbnail takes it once composed
        }
    }

    lateinit var finish: (PendingEdit, EditResult) -> Unit
    val run: (PendingEdit, Boolean) -> Unit = { edit, retried ->
        scope.launch {
            val uri = edit.video.uri
            val result = withContext(Dispatchers.IO) {
                if (edit.newName == null) deleteVideo(resolver, uri, retried) else renameVideo(resolver, uri, videoFileName(edit.newName), retried)
            }
            finish(edit, result)
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val (edit, applied) = consent ?: return@rememberLauncherForActivityResult
        consent = null
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult // declined: nothing changes, no notice
        if (applied) finish(edit, EditResult.Done) else run(edit, true)
    }
    finish = { edit, result ->
        val delete = edit.newName == null
        when (result) {
            EditResult.Done -> {
                if (delete) {
                    onNotice(Notice.VIDEO_DELETED, null)
                    library.thumbs.remove(edit.video.id)
                    focusFirst = true // its buttons are gone: hand the focus to the 1st card
                }
                scope.launch { library.reload() }
            }
            is EditResult.NeedsConsent -> {
                consent = edit to result.applied
                launcher.launch(IntentSenderRequest.Builder(result.request).build())
            }
            is EditResult.Failed -> onNotice(if (delete) Notice.DELETE_FAILED else Notice.RENAME_FAILED, result.detail)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Tokens.SurfacePanel)
            .pointerInput(Unit) { detectTapGestures { } } // taps never reach the video behind
            .focusProperties { exit = { FocusRequester.Cancel } }
            .focusGroup(),
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            GalleryHeader(s, videos, back, onClose, Modifier.padding(start = margin, end = margin, top = margin))
            when (state) {
                GalleryState.ERROR -> GalleryMessage(Icons.Filled.Warning, "Não foi possível ler as gravações", null, error, margin) {
                    TextAction("Tentar de novo", Tokens.VioletText, { scope.launch { library.reload() } }, Modifier.focusRequester(retry))
                }
                GalleryState.EMPTY -> GalleryMessage(
                    AppIcons.Videocam, "Nenhuma gravação ainda",
                    "Grave ou salve um replay e o vídeo aparece aqui. Os vídeos ficam em Filmes/ScreenMirror.", null, margin,
                )
                GalleryState.LOADING, GalleryState.LIST -> LazyVerticalGrid(
                    GridCells.Adaptive(Tokens.GalleryCellMin),
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(margin),
                    horizontalArrangement = Arrangement.spacedBy(Tokens.Md),
                    verticalArrangement = Arrangement.spacedBy(Tokens.Md),
                ) {
                    if (videos == null) {
                        items(LOADING_CARDS) { LoadingCard() }
                    } else {
                        itemsIndexed(videos, key = { _, v -> v.id }) { i, v ->
                            if (i == 0 && focusFirst) LaunchedEffect(Unit) { runCatching { firstThumb.requestFocus() }; focusFirst = false }
                            VideoCard(
                                v, library, canShare, firstThumb.takeIf { i == 0 },
                                onPlay = { if (!openVideo(context, v.uri)) onNotice(Notice.NO_PLAYER, null) },
                                onShare = { shareVideo(context, v.uri) },
                                onRename = { renaming = v },
                                onDelete = { deleting = v },
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(margin)) { notices() }
    }

    renaming?.let { v ->
        val others = videos.orEmpty().filter { it.id != v.id }.map { it.title }
        RenameDialog(v, others, onCancel = { renaming = null }) { name -> renaming = null; run(PendingEdit(v, name), false) }
    }
    deleting?.let { v ->
        DeleteDialog(v, onCancel = { deleting = null }) { deleting = null; run(PendingEdit(v, null), false) }
    }
}

private enum class GalleryState { LOADING, EMPTY, ERROR, LIST }

private const val LOADING_CARDS = 3

@Composable
private fun GalleryHeader(s: UiState, videos: List<SavedVideo>?, back: FocusRequester, onClose: () -> Unit, modifier: Modifier) = Row(
    modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Tokens.Md),
    verticalAlignment = Alignment.CenterVertically,
) {
    RoundButton("Voltar", onClose, Modifier.focusRequester(back), size = Tokens.Touch) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
    }
    Column(Modifier.weight(1f)) {
        Text("Gravações", style = Type.Title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        videos?.takeIf { it.isNotEmpty() }?.let { Text(librarySummary(it), style = Type.Caption) }
    }
    // §14.4: the replay alone can hold the mic open, so the pill also shows (Mic only) when not recording.
    if (s.recording || s.micActive) Pill {
        if (s.recording) PulsingDot(Tokens.Red, pulsing = true)
        if (s.micActive) MicOnIcon()
        if (s.recording) {
            val now = clockMs(s.recordingSince)
            Text(elapsedText(((now - s.recordingSince) / 1000).coerceAtLeast(0)), style = Type.Body, maxLines = 1)
        }
    }
}

/** §14.3 empty and error states: still ring + title + text + technical line + optional action. */
@Composable
private fun GalleryMessage(icon: ImageVector, title: String, text: String?, technical: String?, margin: Dp, action: (@Composable () -> Unit)? = null) =
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margin),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Md, Alignment.CenterVertically),
    ) {
        SignalRing(icon, spinning = false, Modifier.size(Tokens.EmptyRing))
        Text(title, style = Type.Title, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = Tokens.DialogMaxWidth))
        text?.let { Text(it, style = Type.Body, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = Tokens.DialogMaxWidth)) }
        technical?.let { Text(it, style = Type.Technical, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        action?.invoke()
    }

/** §14.3 loading: an empty, still card the size of a real one, not focusable. */
@Composable
private fun LoadingCard() = Column(Modifier.background(Tokens.Surface2, CardShape).border(Tokens.Stroke, Tokens.Border, CardShape)) {
    Spacer(Modifier.fillMaxWidth().aspectRatio(Tokens.ThumbAspect))
    Spacer(Modifier.height(Tokens.Touch * 2))
}

/**
 * §14.3 card: 16:9 thumbnail (play) · name · "Hoje · 14:32 · 1,2 GB" · Compartilhar · Renomear · Apagar.
 * The thumbnail reads everything for TalkBack; ← → walk thumbnail and actions, ↑↓ go on geometrically.
 */
@Composable
private fun VideoCard(
    v: SavedVideo,
    library: Library,
    canShare: Boolean,
    /** The 1st card's thumbnail takes the focus when the gallery opens. */
    initialFocus: FocusRequester?,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) = Column(Modifier.background(Tokens.Surface2, CardShape).border(Tokens.Stroke, Tokens.Border, CardShape)) {
    val now = remember { System.currentTimeMillis() }
    val zone = remember { ZoneId.systemDefault() }
    val (thumb, share, edit, delete) = remember { List(4) { FocusRequester() } }
    val firstAction = if (canShare) share else edit
    Thumbnail(
        v, library,
        (initialFocus?.let { Modifier.focusRequester(it) } ?: Modifier).focusRequester(thumb).focusProperties { right = firstAction },
        playDescription(v, now, zone), onPlay,
    )
    Column(Modifier.padding(Tokens.Md), verticalArrangement = Arrangement.spacedBy(Tokens.Xs)) {
        Text(v.title, style = Type.Item, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
        Text(videoCaption(v, now, zone), style = Type.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
            if (canShare) {
                CardAction("Compartilhar ${v.title}", Icons.Filled.Share, Modifier.focusRequester(share).focusProperties { left = thumb; right = edit }, onShare)
            }
            CardAction("Renomear ${v.title}", Icons.Filled.Edit, Modifier.focusRequester(edit).focusProperties { left = if (canShare) share else thumb; right = delete }, onRename)
            CardAction("Apagar ${v.title}", Icons.Filled.Delete, Modifier.focusRequester(delete).focusProperties { left = edit }, onDelete)
        }
    }
}

@Composable
private fun CardAction(description: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) =
    RoundButton(description, onClick, modifier, size = Tokens.Touch) {
        Icon(icon, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
    }

@Composable
private fun Thumbnail(v: SavedVideo, library: Library, modifier: Modifier, description: String, onPlay: () -> Unit) {
    val image = rememberThumb(v, library)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(Tokens.ThumbAspect)
            .then(focusRing(interaction, ThumbShape))
            .clip(ThumbShape)
            .background(Tokens.Surface2)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onPlay)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.size(Tokens.IconBox).clip(CircleShape).background(Tokens.Surface), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Tokens.Text)
            }
        } else {
            Icon(AppIcons.Videocam, contentDescription = null, tint = Tokens.TextSecondary)
        }
        if (v.replay) Tag("REPLAY", Tokens.VioletText, Modifier.align(Alignment.TopStart))
        if (v.durationMs > 0) Tag(durationText(v.durationMs), Tokens.Text, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Tag(text: String, color: Color, modifier: Modifier) = Text(
    text, style = Type.Label.copy(color = color), maxLines = 1,
    modifier = modifier.padding(Tokens.Sm).clip(TagShape).background(Tokens.Surface).padding(horizontal = Tokens.Sm, vertical = Tokens.Xs),
)

/** Cached, else loaded on IO; null while loading or when the system can't make one. */
@Composable
private fun rememberThumb(v: SavedVideo, library: Library): ImageBitmap? {
    val resolver = LocalContext.current.contentResolver
    var image by remember(v.id) { mutableStateOf(library.thumbs.get(v.id)?.asImageBitmap()) }
    // BUG-04: cancelling the coroutine can't stop the blocking decode; the signal does when the card scrolls away.
    val signal = remember(v.id) { CancellationSignal() }
    DisposableEffect(signal) { onDispose { signal.cancel() } }
    LaunchedEffect(v.id) {
        if (image != null) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching { resolver.loadThumbnail(v.uri, Size(THUMB_WIDTH, THUMB_HEIGHT), signal) }.getOrNull()
        } ?: return@LaunchedEffect
        library.thumbs.put(v.id, bitmap)
        image = bitmap.asImageBitmap()
    }
    return image
}

// ---- dialogs (§14.3) ----------------------------------------------------------------------------

internal fun renameErrorText(e: RenameError) = when (e) {
    RenameError.EMPTY -> "Digite um nome."
    RenameError.INVALID -> "Não use / \\ : * ? \" < > | nem ponto no início."
    RenameError.TOO_LONG -> "Use até 80 caracteres."
    RenameError.EXISTS -> "Já existe um vídeo com esse nome."
}

/** Opens with the whole name selected and the keyboard up; errors show only after typing. Salvar = IME Done. */
@Composable
private fun RenameDialog(v: SavedVideo, others: List<String>, onCancel: () -> Unit, onSave: (String) -> Unit) = AppDialog("Renomear", onCancel) {
    var field by remember { mutableStateOf(TextFieldValue(v.title, TextRange(0, v.title.length))) }
    var typed by remember { mutableStateOf(false) }
    val error = renameError(field.text, others)
    val canSave = error == null && field.text.trim() != v.title
    val shown = error.takeIf { typed }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus(); keyboard?.show() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor = when {
        shown != null -> Tokens.Red
        focused -> Tokens.Violet
        else -> Tokens.Border
    }
    // §4.12: the field scrolls under a fixed Salvar/Cancelar when the keyboard leaves little room.
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
        Text("Nome do vídeo", style = Type.Caption)
        BasicTextField(
            value = field,
            onValueChange = { if (it.text != field.text) typed = true; field = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Nome do vídeo" },
            textStyle = Type.Item,
            singleLine = true,
            cursorBrush = SolidColor(Tokens.VioletText),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSave) onSave(field.text) }),
            interactionSource = interaction,
            decorationBox = { inner ->
                Row(
                    Modifier
                        .defaultMinSize(minHeight = Tokens.FieldMinHeight)
                        .clip(FieldShape)
                        .background(Tokens.Surface2)
                        .border(if (focused) Tokens.FieldFocusStroke else Tokens.Stroke, borderColor, FieldShape)
                        .padding(horizontal = Tokens.Md),
                    horizontalArrangement = Arrangement.spacedBy(Tokens.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { inner() }
                    Text(".mp4", style = Type.Caption)
                }
            },
        )
        shown?.let { Text(renameErrorText(it), style = Type.Caption.copy(color = Tokens.Red), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    // ponytail: always the 2-line layout of §14.5 (Salvar full width on top), so nothing has to measure whether both fit.
    PrimaryButton("Salvar", Modifier.fillMaxWidth(), enabled = canSave) { onSave(field.text) }
    Box(Modifier.align(Alignment.End)) { TextAction("Cancelar", Tokens.VioletText, onCancel) }
}

/** Cancelar takes the focus, so a stray OK never deletes. */
@Composable
private fun DeleteDialog(v: SavedVideo, onCancel: () -> Unit, onDelete: () -> Unit) = AppDialog("Apagar vídeo?", onCancel) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancel.requestFocus() }
    Text(
        "‘${v.title}’ será apagado deste aparelho. Não dá para desfazer.", style = Type.Body,
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
    )
    Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
        TextAction("Cancelar", Tokens.VioletText, onCancel, Modifier.focusRequester(cancel))
        TextAction("Apagar", Tokens.Red, onDelete)
    }
}

// ---- intents ------------------------------------------------------------------------------------

/**
 * Hands the file to a player. Our own MediaStore Uri, read grant only. NO_USER_ACTION: opening the player is not
 * "leaving the app", so it doesn't float the video (RN-14). False = no app can play it.
 */
internal fun openVideo(context: Context, uri: Uri): Boolean {
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, VIDEO_MIME)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    return try { context.startActivity(intent); true } catch (e: ActivityNotFoundException) { false }
}

/** §14.3 "Compartilhar vídeo" chooser; ClipData carries the read grant through it. */
private fun shareVideo(context: Context, uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).setType(VIDEO_MIME).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    val chooser = Intent.createChooser(send, "Compartilhar vídeo").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    runCatching { context.startActivity(chooser) }
}

/** §14.3: the share button is hidden when nothing can receive a video (common on TV). Needs the <queries> entry. */
@Suppress("DEPRECATION") // the ResolveInfoFlags overload is API 33+
private fun canShare(context: Context) =
    context.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).setType(VIDEO_MIME), 0).isNotEmpty()

private const val VIDEO_MIME = "video/mp4"

// ---- texts --------------------------------------------------------------------------------------

private val MONTHS = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")

/** "Hoje" · "Ontem" · "22 nov" · "22 nov 2025" for [atMs] seen at [nowMs]. */
internal fun dayText(atMs: Long, nowMs: Long, zone: ZoneId): String {
    val day = Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val month = MONTHS[day.monthValue - 1]
    return when {
        day == today -> "Hoje"
        day == today.minusDays(1) -> "Ontem"
        day.year == today.year -> "${day.dayOfMonth} $month"
        else -> "${day.dayOfMonth} $month ${day.year}"
    }
}

private fun clockText(atMs: Long, zone: ZoneId): String {
    val t = Instant.ofEpochMilli(atMs).atZone(zone)
    return "%02d:%02d".format(t.hour, t.minute)
}

private const val BYTES_PER_MB = 1_000_000L
private const val BYTES_PER_TENTH_GB = 100_000_000L

/** SI like Android: "1,2 GB" (one decimal, rounded down) from 1 GB, else "850 MB" (at least 1). */
internal fun sizeText(bytes: Long): String {
    val tenths = bytes.coerceAtLeast(0) / BYTES_PER_TENTH_GB
    return if (tenths >= 10) "${tenths / 10},${tenths % 10} GB" else "${(bytes / BYTES_PER_MB).coerceAtLeast(1)} MB"
}

/** Card caption: "Hoje · 14:32 · 1,2 GB". */
internal fun videoCaption(v: SavedVideo, nowMs: Long, zone: ZoneId) =
    "${dayText(v.addedMs, nowMs, zone)} · ${clockText(v.addedMs, zone)} · ${sizeText(v.sizeBytes)}"

/** Header: "3 vídeos · 1,2 GB". */
internal fun librarySummary(videos: List<SavedVideo>) =
    "${videos.size} ${if (videos.size == 1) "vídeo" else "vídeos"} · ${sizeText(videos.sumOf { it.sizeBytes })}"

/** Duration tag: "0:42" · "12:04" · "1:05:00". */
internal fun durationText(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** "12 minutos e 4 segundos" · "1 hora, 5 minutos e 0 segundos" → parts that are zero are left out. */
internal fun durationSpoken(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    fun unit(n: Long, one: String, many: String) = if (n == 1L) "1 $one" else "$n $many"
    val parts = listOfNotNull(
        unit(s / 3600, "hora", "horas").takeIf { s >= 3600 },
        unit(s % 3600 / 60, "minuto", "minutos").takeIf { s % 3600 >= 60 },
        unit(s % 60, "segundo", "segundos").takeIf { s % 60 > 0 || s == 0L },
    )
    return if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString(", ") + " e " + parts.last()
}

/** Thumbnail contentDescription: "Assistir {nome}. Replay, 12 minutos e 4 segundos, hoje às 14:32, 1,2 GB". */
internal fun playDescription(v: SavedVideo, nowMs: Long, zone: ZoneId): String {
    val day = dayText(v.addedMs, nowMs, zone).replaceFirstChar { it.lowercase() }
    val details = listOfNotNull(
        "Replay".takeIf { v.replay },
        durationSpoken(v.durationMs).takeIf { v.durationMs > 0 },
        "$day às ${clockText(v.addedMs, zone)}",
        sizeText(v.sizeBytes),
    )
    return "Assistir ${v.title}. " + details.joinToString(", ").replaceFirstChar { it.uppercase() }
}
