package org.un1box.android

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal enum class SetupStep { WELCOME, FILES, CREATING, DONE }
/** A chosen file or folder; [board] is the prepared system's board when its device lock could be read. */
internal data class PickedFile(val uri: Uri, val name: String, val folder: Boolean = false, val board: String = "")

/** Wizard state; the activity owns it so pickers and the import worker can update it. */
internal class SetupState {
    var step by mutableStateOf(SetupStep.WELCOME)
    var system by mutableStateOf<PickedFile?>(null)
    var rom by mutableStateOf<PickedFile?>(null)
    var name by mutableStateOf("")
    var phase by mutableStateOf("")
    /** How far the current phase is, 0 to 1; negative while its size is unknown. */
    var progress by mutableFloatStateOf(-1f)
    var error by mutableStateOf("")
    var created by mutableStateOf<String?>(null)
    /** How long each stage of a preparation took ("stage\tseconds" lines), shown folded on the finished screen. */
    var timings by mutableStateOf("")
    var scanned by mutableStateOf<String?>(null)
    fun reset(firstRun: Boolean) {
        step = if (firstRun) SetupStep.WELCOME else SetupStep.FILES
        system = null; rom = null; name = ""; phase = ""; progress = -1f; error = ""; created = null; scanned = null; timings = ""
    }
}

/**
 * First launch: a welcome that leads into preparing a device from an IPSW on the phone (PrepareScreen). Its advanced
 * path, also reached from Add a device, adds device files the user already has: an iOS system and boot file, or one
 * folder holding them. Then the device is created and offered to start. Guest tools come with Un1box.
 *
 * The wizard copies iOS 6's Setup Assistant screen for screen: a grey "slide to set up" page, then panes that slide
 * in from the right under a blue bar with the pane's name and one bar button (Next, Agree, Start), and inside them
 * inset white groups of 44 pt rows on the pinstriped page, with a small grey footer under each group.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun SetupWizard(state: SetupState, canCancel: Boolean, onPickFolder: () -> Unit, onPickSystem: () -> Unit,
                         onPickRom: () -> Unit, onCreate: () -> Unit, onPrepare: () -> Unit,
                         onFinish: (start: Boolean) -> Unit, onCancel: () -> Unit, onSaveLogs: () -> Unit = {},
                         savingLogs: Boolean = false, onImport: () -> Unit = {}) {
    BackHandler {
        when {
            state.step == SetupStep.CREATING -> {}  // consumed: the import keeps running behind the wizard
            state.step == SetupStep.FILES && !canCancel && state.system == null -> state.step = SetupStep.WELCOME
            canCancel && state.step != SetupStep.DONE -> onCancel()
            state.step == SetupStep.DONE -> onFinish(false)
        }
    }
    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.testTag("setup")) {
        AnimatedContent(
            state.step,
            label = "setup-step",
            transitionSpec = {
                // The assistant pushes each pane in from the right and takes the old one out to the left.
                (slideInHorizontally(tween(260)) { it } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(260)) { -it / 3 } + fadeOut(tween(180)))
            }) { step ->
            when (step) {
                SetupStep.WELCOME -> Welcome(onPrepare, onImport) { state.step = SetupStep.FILES }
                SetupStep.FILES -> Files(state, canCancel, onPickFolder, onPickSystem, onPickRom, onCreate, onPrepare, onCancel)
                SetupStep.CREATING -> Creating(state.phase, state.progress)
                SetupStep.DONE -> Done(state.created ?: "Your device", state.timings, onFinish, onSaveLogs, savingLogs)
            }
        }
    }
}

// ---------------------------------------------------------------- welcome: slide to set up

/**
 * The page iOS 6 put before the assistant: the product's name on a grey pinstriped page, and the unlock slider,
 * carrying the words "slide to set up". Dragging the knob across the whole track opens setup; letting go short of
 * the end snaps it back, exactly as the original did.
 */
@Composable
private fun Welcome(onPrepare: () -> Unit, onImport: () -> Unit, onFiles: () -> Unit) {
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Un1box", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(10.dp))
                Text("Classic iPod touch and iPhone software, on this phone.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center)
            }
            SlideToSetUp(onPrepare, Modifier.testTag("setup_start"))
            TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth().testTag("setup_import")) {
                Text("Import from another phone or computer", style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = onFiles, modifier = Modifier.fillMaxWidth().testTag("setup_advanced")) {
                Text("I already have the device files", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * The iOS 6 "slide to set up" slider: a recessed track, the words printed in the middle, and a chrome knob with a
 * chevron that travels the full width. Only a full slide counts, as on the lock screen it copies.
 */
@Composable
private fun SlideToSetUp(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val dark = Ios6.isDark()
    var fraction by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    Box(modifier.fillMaxWidth().height(54.dp).clip(shape)
        .background(Brush.verticalGradient(listOf(
            if (dark) Color(0xFF151517) else Color(0xFFC4CAD2),
            if (dark) Color(0xFF2B2B2F) else Color(0xFFE2E6EB))))
        .border(1.dp, if (dark) Color(0xFF050506) else Color(0xFF85898F), shape)
        .pointerInput(Unit) {
            val travel = (size.width - 52.dp.toPx()).coerceAtLeast(1f)
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (done) fraction = 1f
                    else if (fraction >= 0.92f) { fraction = 1f; done = true; onDone() } else fraction = 0f
                },
                onDragCancel = { if (!done) fraction = 0f }) { change, _ ->
                if (!done) fraction = ((change.position.x - 26.dp.toPx()) / travel).coerceIn(0f, 1f)
            }
        }) {
        // The words sit in the middle of the track and fade as the knob arrives.
        Text("slide to set up", Modifier.align(Alignment.Center).padding(start = 20.dp),
            style = MaterialTheme.typography.titleMedium.copy(
                color = (if (dark) Color(0xFFCFCFD4) else Color(0xFF4A4A4F)).copy(alpha = 1f - fraction * 0.85f),
                fontWeight = FontWeight.Bold))
        // The knob is drawn, not laid out: its travel depends on the track's width, which only the canvas knows.
        Canvas(Modifier.fillMaxSize()) {
            val pad = 3.dp.toPx()
            val knob = size.height - pad * 2f
            val x = pad + (size.width - knob - pad * 2f).coerceAtLeast(1f) * fraction
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFCFCFD), Color(0xFFD2D2D8))),
                topLeft = Offset(x, pad), size = Size(knob, knob), cornerRadius = CornerRadius(7.dp.toPx()))
            drawRoundRect(Color(0xFF8C8C92), topLeft = Offset(x, pad), size = Size(knob, knob),
                cornerRadius = CornerRadius(7.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            val cx = x + knob / 2f
            val cy = size.height / 2f
            drawLine(Color(0xFF5A5A60), Offset(cx - 3.dp.toPx(), cy - 5.dp.toPx()), Offset(cx + 2.dp.toPx(), cy), 2.6f, cap = StrokeCap.Round)
            drawLine(Color(0xFF5A5A60), Offset(cx + 2.dp.toPx(), cy), Offset(cx - 3.dp.toPx(), cy + 5.dp.toPx()), 2.6f, cap = StrokeCap.Round)
        }
    }
}

// ---------------------------------------------------------------- panes

/**
 * The device files, as the assistant's Wi-Fi pane is drawn: the pane's name in the blue bar with a bordered Close
 * button, one inset group of white rows under a small grey heading, a grey footer under the group, and the one bar
 * button that goes on (Next) in the top right, dimmed until there is a system to create.
 */
@Composable
private fun Files(state: SetupState, canCancel: Boolean, onPickFolder: () -> Unit, onPickSystem: () -> Unit,
                  onPickRom: () -> Unit, onCreate: () -> Unit, onPrepare: () -> Unit, onCancel: () -> Unit) {
    val dark = Ios6.isDark()
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6NavBar("Device Files",
                start = { if (canCancel) Ios6BarButton(label = "Close", onClick = onCancel) },
                end = { Ios6BarButton(label = "Next", onClick = onCreate, enabled = state.system != null, tag = "setup_create") })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                SectionLabel("DEVICE FILES", top = 20.dp)
                // Only the iPod touch 1G and 2G and the original iPhone boot from a boot ROM; a system known to be for
                // another device needs none.
                val board = state.system?.board ?: ""
                val rom = Bootrom.forBoard(board)
                val romRow = board.isEmpty() || rom != null
                SetupGroup(dark) {
                    SetupRow(LtIcons.Folder, "Choose a Folder", state.scanned, false,
                        onClick = onPickFolder, tag = "setup_folder", last = !romRow, chevron = true)
                    SetupRow(LtIcons.File, "iOS System", state.system?.name, state.system != null,
                        onClick = onPickSystem, tag = "setup_system", last = !romRow,
                        placeholder = "Required · .itbase")
                    if (romRow) SetupRow(LtIcons.Chip, "Boot File", state.rom?.name, state.rom != null,
                        onClick = onPickRom, tag = "setup_rom", last = true,
                        placeholder = rom?.let { "The ${it.label} boot ROM" } ?: "Required for iPod touch 1G and 2G")
                }
                SetupFooter(if (state.system != null && state.rom == null && rom != null)
                    "Without the boot file this device will not start; you can still add it now."
                    else "An iOS system prepared on a computer, such as on a Mac. The iPod touch 1G and 2G and the " +
                        "original iPhone also need their boot file.",
                    warn = state.system != null && state.rom == null && rom != null, dark = dark)

                SectionLabel("NAME", top = 22.dp)
                SetupGroup(dark) {
                    OutlinedTextField(state.name, { if (fitsDeviceName(it)) state.name = it },
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp).testTag("setup_name"),
                        singleLine = true, placeholder = { Text("Named after the model and iOS version") })
                }
                if (state.error.isNotEmpty()) SetupFooter(state.error, warn = true, dark = dark)
                Spacer(Modifier.height(10.dp))
                GuideLink()
                TextButton(onClick = onPrepare, modifier = Modifier.testTag("setup_prepare")) {
                    Text("Prepare from an IPSW instead")
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

/** One inset group of the assistant's table: white paper, a rounded 10 pt outline, hairlines between its rows. */
@Composable
private fun SetupGroup(dark: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ios6.cell(dark))) { content() }
}

/**
 * A row of that group, 44 pt tall: glyph, title, and either the chosen value in blue with a tick, or a grey
 * placeholder with a chevron. iOS 6 puts the value on the right, never under the title.
 */
@Composable
private fun SetupRow(icon: ImageVector, title: String, value: String?, chosen: Boolean, onClick: () -> Unit,
                     tag: String, last: Boolean = false, chevron: Boolean = false, placeholder: String = "") {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).ios6TableRow(separator = !last)
        .clickable(onClick = onClick).padding(start = 10.dp, end = 10.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).ios6Lacquer(RoundedCornerShape(7.dp),
            if (chosen) Ios6.ButtonTop else Color(0xFFDCDCE1),
            if (chosen) Ios6.ButtonBottom else Color(0xFFB8B8BE),
            if (chosen) Ios6.ButtonEdge else Color(0xFF8E8E93)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp), tint = if (chosen) Color.White else Ios6.Ink)
        }
        Spacer(Modifier.width(10.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        Spacer(Modifier.width(8.dp))
        val ink = if (chosen) (if (Ios6.isDark()) Ios6.BlueLight else Ios6.Blue) else Color(0xFF8E8E93)
        Text(value ?: placeholder, style = MaterialTheme.typography.bodyLarge.copy(color = ink),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
        if (chosen) Icon(Icons.Filled.Check, "Chosen", Modifier.padding(start = 5.dp).size(19.dp), tint = ink)
        else if (chevron) Ios6Chevron(dark = Ios6.isDark(), color = if (Ios6.isDark()) Color(0xFF9A9AA0) else Color(0xFF6E6E76),
            modifier = Modifier.padding(start = 5.dp))
    }
}

/** The small grey line under a group, where the assistant explains what the rows above it are for. */
@Composable
private fun SetupFooter(text: String, warn: Boolean = false, dark: Boolean = Ios6.isDark()) {
    val color = when {
        warn && dark -> LtColors.Warning
        warn -> Color(0xFFA32A20)
        dark -> Color(0xFF9A9AA1)
        else -> Color(0xFF4C566A)
    }
    Text(text, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 7.dp),
        style = MaterialTheme.typography.labelMedium.copy(color = color))
}

@Composable
private fun GuideLink() {
    val context = LocalContext.current
    TextButton(onClick = {
        context.startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse("https://github.com/KlugKlugTG/Un1box/blob/main/docs/ASSETS.md")))
    }) { Text("Where do I get these?") }
}

/** The pane that holds the twelve-spoke spinner and the candy-striped bar while the device is made. */
@Composable
private fun Creating(phase: String, progress: Float) {
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6NavBar("Creating Device")
            Column(Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Ios6Spinner(Modifier.size(34.dp), color = if (Ios6.isDark()) Ios6.BlueLight else Ios6.BlueDeep)
                Spacer(Modifier.height(20.dp))
                Text("Creating Your Device", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(phase.ifEmpty { "Copying files…" } + if (progress >= 0) " ${(progress * 100).toInt()}%" else "",
                    Modifier.testTag("setup_phase"), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(22.dp))
                Ios6ProgressBar(if (progress >= 0) progress else null, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Text("Keep Un1box open until it finishes.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

/** The assistant's last pane: a sentence or two, then the one button that starts the device. */
@Composable
private fun Done(name: String, timings: String, onFinish: (Boolean) -> Unit, onSaveLogs: () -> Unit, savingLogs: Boolean) {
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6NavBar("Device Ready", end = { Ios6BarButton(label = "Start", onClick = { onFinish(true) }) })
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                Text("Welcome to Un1box", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text("$name is ready. The first start takes longer while iOS sets itself up.",
                    Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(26.dp))
                GradientButton("Start It Now", { onFinish(true) }, icon = LtIcons.Play, tag = "setup_launch")
                TextButton(onClick = { onFinish(false) }, modifier = Modifier.padding(top = 6.dp)) { Text("Not Now") }
                if (timings.isNotEmpty()) StageTimes(timings)
                TextButton(onClick = onSaveLogs, enabled = !savingLogs, modifier = Modifier.testTag("save_logs")) { Text("Save Logs") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** A preparation's stages and their seconds, folded until asked for (for debugging slow preparations). */
@Composable
private fun StageTimes(timings: String) {
    var open by remember { mutableStateOf(false) }
    val rows = timings.lines().mapNotNull { line -> line.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }
    TextButton(onClick = { open = !open }, modifier = Modifier.padding(top = 24.dp).testTag("setup_details")) {
        Text(if (open) "Hide Details" else "Details")
    }
    if (open) Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        for ((stage, seconds) in rows + ("Total" to "%.1f".format(rows.sumOf { it.second.toDoubleOrNull() ?: 0.0 }))) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(stage, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$seconds s", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
