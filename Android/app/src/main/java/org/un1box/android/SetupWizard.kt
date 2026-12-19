package org.un1box.android

import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.net.Uri
import android.widget.VideoView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

internal enum class SetupStep { VIDEO, WELCOME, FILES, CREATING, DONE }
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
 * The wizard is the 2012 Setup Assistant, screen for screen: a dark slate page of fine fabric, the
 * "slide to set up" slider, and panes that slide in from the right under a near-black bar with a dark Close chip
 * on the left and a blue Next chip on the right. Each pane is white 44 pt groups with white text printed on the
 * fabric around them, exactly as the assistant drew them.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun SetupWizard(state: SetupState, canCancel: Boolean, onPickFolder: () -> Unit, onPickSystem: () -> Unit,
                         onPickRom: () -> Unit, onCreate: () -> Unit, onPrepare: () -> Unit,
                         onFinish: (start: Boolean) -> Unit, onCancel: () -> Unit, onSaveLogs: () -> Unit = {},
                         savingLogs: Boolean = false, onImport: () -> Unit = {}) {
    val context = LocalContext.current
    BackHandler {
        when {
            state.step == SetupStep.VIDEO -> {
                context.getSharedPreferences("welcome", Context.MODE_PRIVATE).edit().putBoolean("welcome_video_shown", true).apply()
                state.step = SetupStep.WELCOME
            }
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
                (slideInHorizontally(tween(280)) { it } + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(tween(280)) { -it / 3 } + fadeOut(tween(160)))
            }) { step ->
            when (step) {
                SetupStep.VIDEO -> WelcomeVideo(
                    onComplete = {
                        context.getSharedPreferences("welcome", Context.MODE_PRIVATE).edit().putBoolean("welcome_video_shown", true).apply()
                        state.step = SetupStep.WELCOME
                    },
                    onError = { state.step = SetupStep.WELCOME }
                )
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
 * The page that came before the assistant. iOS 6 printed nothing on it but the slider and a small
 * information button above it, on the same slate fabric the panes use; the slider's words changed
 * language every second or so. The name and the two links are Un1box's, set in the assistant's own
 * white type so the page still reads as one screen.
 */
@Composable
private fun Welcome(onPrepare: () -> Unit, onImport: () -> Unit, onFiles: () -> Unit) {
    val fabric = ImageBitmap.imageResource(R.drawable.ios6_linen)
    val fabricBrush = remember(fabric) { ShaderBrush(ImageShader(fabric, TileMode.Repeated, TileMode.Repeated)) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawBehind {
            drawRect(fabricBrush)
            // Crosshatch linen: fine vertical and horizontal strokes over the fabric.
            val step = 4.dp.toPx()
            var x = 0f
            while (x < size.width) {
                drawLine(Color.White.copy(alpha = 0.045f), Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(Color.Black.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            // Subtle centre radial highlight.
            drawRect(Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
                center = Offset(size.width / 2f, size.height * 0.42f),
                radius = size.maxDimension * 0.55f))
        })
        // Status bar: solid black band behind the system icons.
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars).background(Color.Black))
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp)) {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().offset(y = (-35).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Un1box", style = MaterialTheme.typography.displayMedium.copy(
                    color = Setup6.Text, fontWeight = FontWeight.Light, fontSize = 52.sp,
                    shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 4f)))
                Spacer(Modifier.height(8.dp))
                Text("Classic iPod touch and iPhone software, on this phone.",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Setup6.TextDim, fontSize = 15.sp),
                    textAlign = TextAlign.Center)
            }
            Spacer(Modifier.weight(2f))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WelcomeLinkButton("Import from another phone or computer", onImport, Modifier.testTag("setup_import"))
                WelcomeLinkButton("I already have the device files", onFiles, Modifier.testTag("setup_advanced"))
            }
            Spacer(Modifier.height(90.dp))
        }
        val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Full-width dark glossy dock pinned to the bottom edge, behind the gesture bar.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .height(74.dp + bottomInset)
            .drawBehind {
                drawRect(Brush.verticalGradient(
                    0f to Color(0xFF4A4C4F),
                    0.5f to Color(0xFF4A4C4F),
                    0.5f to Color(0xFF151517),
                    1f to Color(0xFF151517)))
                drawLine(Color.White.copy(alpha = 0.32f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                drawRect(Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.10f),
                    0.25f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.25f)))
            }
            .padding(start = 0.dp, top = 10.dp, end = 0.dp, bottom = bottomInset + 10.dp)) {
            Ios6SetupSlider(onPrepare, Modifier.testTag("setup_start").fillMaxWidth())
        }
    }
}

/** A dark two-tone glossy rounded button, used for the welcome screen's two links. */
@Composable
private fun WelcomeLinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(10.dp))
        .drawBehind {
            drawRect(Brush.verticalGradient(
                0f to Color(0xFF3A3D42),
                0.5f to Color(0xFF3A3D42),
                0.5f to Color(0xFF25282C),
                1f to Color(0xFF25282C)))
            drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, 1f), Offset(size.width, 1f), 1f)
        }
        .border(1.dp, Color(0xFF1A1C1F), RoundedCornerShape(10.dp))
        .clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(
            color = Setup6.Text, fontWeight = FontWeight.Medium, fontSize = 15.sp))
    }
}

// ---------------------------------------------------------------- panes

/**
 * The device files, drawn as the assistant's Wi-Fi pane is: the name of the step in the bar with a
 * dark Close chip and the blue Next chip, a bold white heading on the fabric, one white group of
 * 44 pt rows, then the white small print under it.
 */
@Composable
private fun Files(state: SetupState, canCancel: Boolean, onPickFolder: () -> Unit, onPickSystem: () -> Unit,
                  onPickRom: () -> Unit, onCreate: () -> Unit, onPrepare: () -> Unit, onCancel: () -> Unit) {
    Ios6SetupPage {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6SetupBar("Device Files",
                start = { if (canCancel) Ios6SetupChip("Close", onCancel) },
                end = {
                    Ios6SetupChip("Next", onCreate, enabled = state.system != null, blue = true, tag = "setup_create")
                })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                // Only the iPod touch 1G and 2G and the original iPhone boot from a boot ROM; a system known to be for
                // another device needs none.
                val board = state.system?.board ?: ""
                val rom = Bootrom.forBoard(board)
                val romRow = board.isEmpty() || rom != null
                Ios6SetupGroup("Choose the device files") {
                    Ios6SetupRow(LtStrings.Folder, onPickFolder, tag = "setup_folder",
                        value = state.scanned, chevron = true, last = !romRow)
                    Ios6SetupRow(LtStrings.System, onPickSystem, tag = "setup_system",
                        value = state.system?.name, chosen = state.system != null,
                        placeholder = "Required · .itbase", last = !romRow)
                    if (romRow) Ios6SetupRow(LtStrings.Boot, onPickRom, tag = "setup_rom",
                        value = state.rom?.name, chosen = state.rom != null,
                        placeholder = rom?.let { "The ${it.label} boot ROM" } ?: "Required for iPod touch 1G and 2G",
                        last = true)
                }
                Ios6SetupFooter(if (state.system != null && state.rom == null && rom != null)
                    "Without the boot file this device will not start; you can still add it now."
                    else "An iOS system prepared on a computer, such as on a Mac. The iPod touch 1G and 2G and the " +
                        "original iPhone also need their boot file.",
                    warn = state.system != null && state.rom == null && rom != null)

                Ios6SetupGroup("Name") {
                    Ios6SetupFieldRow(state.name, { if (fitsDeviceName(it)) state.name = it },
                        "Named after the model and iOS version", Modifier.testTag("setup_name"))
                }
                if (state.error.isNotEmpty()) Ios6SetupFooter(state.error, warn = true)
                Spacer(Modifier.height(22.dp))
                Ios6SetupSilverButton("Prepare from an IPSW instead", onPrepare,
                    Modifier.padding(horizontal = 4.dp).testTag("setup_prepare"))
                Spacer(Modifier.height(8.dp))
                GuideLink()
                Spacer(Modifier.height(26.dp))
            }
        }
    }
}

/** The row titles, kept in one place so the pane reads like the assistant's own list. */
private object LtStrings {
    const val Folder = "Choose a Folder"
    const val System = "iOS System"
    const val Boot = "Boot File"
}

@Composable
private fun GuideLink() {
    val context = LocalContext.current
    Ios6SetupLink("Where do I get these?", {
        context.startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse("https://github.com/KlugKlugTG/Un1box/blob/main/docs/ASSETS.md")))
    })
}

/** The pane that holds the twelve-spoke spinner and the blue bar while the device is made. */
@Composable
private fun Creating(phase: String, progress: Float) {
    Ios6SetupPage {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6SetupBar("Creating Your Device")
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Ios6Spinner(Modifier.size(30.dp), color = Setup6.Text)
                Spacer(Modifier.height(22.dp))
                Text(phase.ifEmpty { "Copying files…" } + if (progress >= 0) " ${(progress * 100).toInt()}%" else "",
                    Modifier.testTag("setup_phase"),
                    style = MaterialTheme.typography.bodyLarge.copy(color = Setup6.Text, fontSize = 15.sp),
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Ios6ProgressBar(if (progress >= 0) progress else null, Modifier.fillMaxWidth())
                Spacer(Modifier.height(18.dp))
                Ios6SetupFooter("It may take a few minutes. Keep Un1box open until it finishes.")
            }
        }
    }
}

/** The assistant's last pane: a sentence or two printed on the fabric, then what to do next. */
@Composable
private fun Done(name: String, timings: String, onFinish: (Boolean) -> Unit, onSaveLogs: () -> Unit, savingLogs: Boolean) {
    Ios6SetupPage {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6SetupBar("Device Ready",
                end = { Ios6SetupChip("Start", { onFinish(true) }, blue = true) })
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(40.dp))
                Text("Welcome to Un1box", style = MaterialTheme.typography.headlineSmall.copy(
                    color = Setup6.Text, fontWeight = FontWeight.Bold, fontSize = 24.sp),
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text("$name is ready. The first start takes longer while iOS sets itself up.",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Setup6.TextDim, fontSize = 15.sp),
                    textAlign = TextAlign.Center)
                Spacer(Modifier.height(34.dp))
                Ios6SetupSilverButton("Start It Now", { onFinish(true) },
                    Modifier.padding(horizontal = 6.dp).testTag("setup_launch"))
                Spacer(Modifier.height(10.dp))
                Ios6SetupLink("Not Now", { onFinish(false) })
                if (timings.isNotEmpty()) StageTimes(timings)
                Ios6SetupLink("Save Logs", onSaveLogs, tag = "save_logs", enabled = !savingLogs)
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
    Ios6SetupLink(if (open) "Hide Details" else "Details", { open = !open }, tag = "setup_details")
    if (open) Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        for ((stage, seconds) in rows + ("Total" to "%.1f".format(rows.sumOf { it.second.toDoubleOrNull() ?: 0.0 }))) {
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(stage, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.copy(color = Setup6.TextDim))
                Text("$seconds s", style = MaterialTheme.typography.bodySmall.copy(color = Setup6.TextDim))
            }
        }
    }
}

/** Full-screen video played once on first start, before the welcome slider. */
@Composable
private fun WelcomeVideo(onComplete: () -> Unit, onError: () -> Unit) {
    val context = LocalContext.current
    val resId = listOf("welcome_video", "welcome_animation").firstNotNullOfOrNull { name ->
        context.resources.getIdentifier(name, "raw", context.packageName).takeIf { it != 0 }
    } ?: 0
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (resId != 0) {
            AndroidView(factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(Uri.parse("android.resource://${ctx.packageName}/$resId"))
                    setOnPreparedListener { start() }
                    setOnCompletionListener { onComplete() }
                    setOnErrorListener { _, _, _ ->
                        Toast.makeText(ctx, "Welcome video could not play", Toast.LENGTH_LONG).show()
                        onError(); true
                    }
                }
            }, modifier = Modifier.fillMaxSize())
        } else {
            LaunchedEffect(Unit) {
                Toast.makeText(context, "No welcome video found", Toast.LENGTH_LONG).show()
                onError()
            }
        }

        TextButton(onClick = onComplete, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).testTag("welcome_video_skip")) {
            Text("Skip", color = Color.White)
        }
    }
}
