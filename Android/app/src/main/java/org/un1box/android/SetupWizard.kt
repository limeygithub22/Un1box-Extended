package org.un1box.android

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
 * Each step is one page of iOS 6's Setup Assistant: a blue welcome page that ends in a single white bar, grouped
 * tables of white cells under a blue bar, the twelve-spoke spinner while it prepares, and a finished page.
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
        AnimatedContent(state.step, label = "setup-step") { step ->
            when (step) {
                SetupStep.WELCOME -> Welcome(onPrepare, onImport) { state.step = SetupStep.FILES }
                SetupStep.FILES -> Files(state, canCancel, onPickFolder, onPickSystem, onPickRom, onCreate, onPrepare, onCancel)
                SetupStep.CREATING -> Creating(state.phase, state.progress)
                SetupStep.DONE -> Done(state.created ?: "Your device", state.timings, onFinish, onSaveLogs, savingLogs)
            }
        }
    }
}

// ---------------------------------------------------------------- welcome

/**
 * The page iOS 6's Setup Assistant opened with: deep blue water, one large app tile, white words, and then a single
 * white bar to press. The other two ways in sit under it as plain white links, because the assistant never shows
 * three equal buttons.
 */
@Composable
private fun Welcome(onPrepare: () -> Unit, onImport: () -> Unit, onFiles: () -> Unit) {
    Ios6WallpaperPage {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 26.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center) {
                Spacer(Modifier.height(28.dp))
                Box(Modifier.size(76.dp).ios6Lacquer(RoundedCornerShape(15.dp), Ios6.ButtonTop, Ios6.ButtonBottom, Ios6.ButtonEdge),
                    contentAlignment = Alignment.Center) {
                    Icon(LtIcons.Phone, null, Modifier.size(44.dp), tint = Color.White)
                }
                Spacer(Modifier.height(18.dp))
                Text("Un1box", style = MaterialTheme.typography.displayMedium.copy(color = Color.White, fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(6.dp))
                Text("Classic iPod touch and iPhone software, running on this phone.",
                    style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.82f)))
                Spacer(Modifier.height(26.dp))
                Need(LtIcons.Phone, "Choose a device and iOS version", "The iPod touch 2G on iOS 3.1.3 is the easiest place to start")
                Need(LtIcons.Download, "Un1box downloads it", "iOS comes from Apple, or the Internet Archive when Apple no longer has it")
                Need(LtIcons.Layers, "And prepares it", "From a minute to half an hour, with 1.5 to 10 GB free")
                Spacer(Modifier.height(28.dp))
            }
            WhiteBar("Get started", onPrepare, Modifier.testTag("setup_start"))
            TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth().testTag("setup_import")) {
                Text("Import from another phone or computer",
                    style = MaterialTheme.typography.labelLarge.copy(color = Color.White, fontWeight = FontWeight.Bold))
            }
            TextButton(onClick = onFiles, modifier = Modifier.fillMaxWidth().testTag("setup_advanced")) {
                Text("I already have the device files",
                    style = MaterialTheme.typography.labelLarge.copy(color = Color.White.copy(alpha = 0.9f)))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** One of the three things setup does, drawn on the blue page with a round silver backing behind its glyph. */
@Composable
private fun Need(icon: ImageVector, title: String, detail: String) {
    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.SemiBold))
            Text(detail, style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.72f)))
        }
    }
}

/** The wide white bar a Setup Assistant page ends in: white lacquer, blue bold words. */
@Composable
private fun WhiteBar(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(modifier.fillMaxWidth().height(46.dp)
        .ios6Lacquer(RoundedCornerShape(9.dp), Color.White, Color(0xFFE7EBF1), Color(0xFF8C9AAD),
            gloss = if (pressed) 0.3f else 1f)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .semantics { role = Role.Button },
        contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(color = Ios6.BlueDeep, fontWeight = FontWeight.Bold))
    }
}

// ---------------------------------------------------------------- files

/**
 * The files a prepared device needs, as a grouped table: white cells with hairlines between them, a group heading
 * printed in grey above the group, and the one blue button that creates the device.
 */
@Composable
private fun Files(state: SetupState, canCancel: Boolean, onPickFolder: () -> Unit, onPickSystem: () -> Unit,
                  onPickRom: () -> Unit, onCreate: () -> Unit, onPrepare: () -> Unit, onCancel: () -> Unit) {
    val dark = Ios6.isDark()
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6NavBar("Device Files", start = {
                if (canCancel) Ios6BarButton(label = "Close", onClick = onCancel)
            })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text("For a device prepared elsewhere, such as on a computer: its iOS system (.itbase) and, for the " +
                    "iPod touch 1G and 2G and the original iPhone, its boot file.",
                    Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                SectionLabel("DEVICE FILES", top = 12.dp)
                // Only the iPod touch 1G and 2G and the original iPhone boot from a boot ROM; a system known to be for
                // another device needs none.
                val board = state.system?.board ?: ""
                val rom = Bootrom.forBoard(board)
                val romRow = board.isEmpty() || rom != null
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ios6.cell(dark))) {
                    FileRow(LtIcons.Folder, "Choose a folder", state.scanned ?: "Un1box finds the files in it",
                        null, onPickFolder, "setup_folder", last = !romRow, action = true)
                    FileRow(LtIcons.Layers, "iOS system", "Required · .itbase", state.system, onPickSystem, "setup_system",
                        last = !romRow)
                    if (romRow) FileRow(LtIcons.Chip, "Boot file",
                        rom?.let { "Required · the ${it.label} boot ROM" }
                            ?: "Required for iPod touch 1G and 2G, and the original iPhone · bootrom.bin",
                        state.rom, onPickRom, "setup_rom", last = true)
                }
                if (state.system != null && state.rom == null && rom != null)
                    Text("Without the boot file this device will not start; you can still add it now.",
                        Modifier.padding(top = 6.dp, start = 2.dp), style = MaterialTheme.typography.bodySmall,
                        color = if (dark) LtColors.Warning else Color(0xFF794A00))

                SectionLabel("NAME", top = 18.dp)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ios6.cell(dark))) {
                    OutlinedTextField(state.name, { if (fitsDeviceName(it)) state.name = it },
                        Modifier.fillMaxWidth().padding(10.dp).testTag("setup_name"), singleLine = true,
                        label = { Text("Name (optional)") }, placeholder = { Text("Named after the model and iOS version") })
                }
                if (state.error.isNotEmpty())
                    Text(state.error, Modifier.padding(top = 10.dp, start = 2.dp), style = MaterialTheme.typography.bodySmall,
                        color = if (dark) MaterialTheme.colorScheme.error else Color(0xFFA32A20))
                Spacer(Modifier.height(22.dp))
                GradientButton("Create device", onCreate, enabled = state.system != null, tag = "setup_create")
                Spacer(Modifier.height(6.dp))
                GuideLink()
                TextButton(onClick = onPrepare, modifier = Modifier.testTag("setup_prepare")) {
                    Text("Prepare from an IPSW instead")
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

/** A row of the device-files table: a lacquered glyph tile, the name, and a check or a chevron. */
@Composable
private fun FileRow(icon: ImageVector, title: String, hint: String, picked: PickedFile?, onPick: () -> Unit,
                    tag: String, last: Boolean = false, action: Boolean = false) {
    Row(Modifier.fillMaxWidth().ios6TableRow(separator = !last)
        .clickable(onClick = onPick).padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).ios6Lacquer(RoundedCornerShape(7.dp),
            if (picked != null) Ios6.ButtonTop else Color(0xFFDCDCE1),
            if (picked != null) Ios6.ButtonBottom else Color(0xFFB8B8BE),
            if (picked != null) Ios6.ButtonEdge else Color(0xFF8E8E93)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp), tint = if (picked != null) Color.White else Ios6.Ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(picked?.name ?: hint, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (picked != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The chosen check and the chevron keep 4.5:1 on the white cell in both themes; the unpicked tile is silver,
        // so its glyph is the dark ink rather than white.
        if (picked != null) Icon(Icons.Filled.CheckCircle, "Chosen",
            tint = if (Ios6.isDark()) Ios6.BlueLight else Ios6.Blue)
        else if (!action) Ios6Chevron(color = if (Ios6.isDark()) Color(0xFF9A9AA0) else Color(0xFF6E6E76))
    }
}

@Composable
private fun GuideLink() {
    val context = LocalContext.current
    TextButton(onClick = {
        context.startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse("https://github.com/KlugKlugTG/Un1box/blob/main/docs/ASSETS.md")))
    }) { Text("Where do I get these?") }
}

// ---------------------------------------------------------------- progress and done

/** The page that holds the twelve-spoke spinner and the candy-striped bar while the device is made. */
@Composable
private fun Creating(phase: String, progress: Float) {
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6NavBar("Preparing Device")
            Column(Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Ios6Spinner(Modifier.size(34.dp), color = if (Ios6.isDark()) Ios6.BlueLight else Ios6.BlueDeep)
                Spacer(Modifier.height(20.dp))
                Text("Creating your device", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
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

/** The finished page: one blue lacquered seal, the device's name, and the bar that starts it. */
@Composable
private fun Done(name: String, timings: String, onFinish: (Boolean) -> Unit, onSaveLogs: () -> Unit, savingLogs: Boolean) {
    Ios6Page {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Ios6NavBar("Device Ready", end = { Ios6BarButton(label = "Done", onClick = { onFinish(false) }) })
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(84.dp).ios6Lacquer(CircleShape, Ios6.ButtonTop, Ios6.ButtonBottom, Ios6.ButtonEdge),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.CheckCircle, null, Modifier.size(46.dp), tint = Color.White)
                }
                Spacer(Modifier.height(20.dp))
                Text("$name is ready", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("The first start takes longer while iOS sets itself up.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(28.dp))
                GradientButton("Start it now", { onFinish(true) }, icon = LtIcons.Play, tag = "setup_launch")
                TextButton(onClick = { onFinish(false) }, modifier = Modifier.padding(top = 6.dp)) { Text("Not now") }
                if (timings.isNotEmpty()) StageTimes(timings)
                TextButton(onClick = onSaveLogs, enabled = !savingLogs, modifier = Modifier.testTag("save_logs")) { Text("Save logs") }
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
        Text(if (open) "Hide details" else "Details")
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
