package org.un1box.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/*
 * The Setup Assistant, from the 2012 screenshots.
 *
 * Apple's first-boot assistant is not the blue-and-pinstripe Settings look. It is a dark
 * slate page of fine fabric, a near-black navigation bar with a gloss line, a dark Back chip
 * on the left and a blue Next chip on the right, white lacquer-free groups of 44 pt rows, and
 * white text printed straight on the fabric. The artwork here is drawn once by
 * tools/ios6_assets.py from colours sampled off those screenshots, and stretched or tiled by
 * these composables, so nothing is guessed at run time.
 */

/** The assistant's ink: white text on the slate page, black text in a white group. */
internal object Setup6 {
    val Ink = Color(0xFF111113)
    val InkDim = Color(0xFF6F6F75)
    val Tick = Color(0xFF1F5FAF)
    val Text = Color(0xFFFFFFFF)
    val TextDim = Color(0xFFD9DCE3)
    val Warn = Color(0xFFFFD666)
    val Separator = Color(0xFFC6C6CB)
}

/** Draw a drawable as a picture that fills the node, scaled to whatever size it is given. */
@Composable
internal fun Modifier.ios6Art(id: Int): Modifier {
    val bitmap = ImageBitmap.imageResource(id)
    return this.drawBehind {
        drawImage(bitmap, dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1),
            size.height.roundToInt().coerceAtLeast(1)))
    }
}

/**
 * A full-screen page of the assistant: the slate fabric, tiled without a seam, under a black
 * status bar. Both schemes use it; the assistant never had a light mode.
 */
@Composable
internal fun Ios6SetupPage(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val fabric = ImageBitmap.imageResource(R.drawable.ios6_linen)
    val brush = remember(fabric) {
        ShaderBrush(ImageShader(fabric, TileMode.Repeated, TileMode.Repeated))
    }
    Box(modifier.fillMaxSize().background(brush)) {
        content()
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars).background(Color.Black))
    }
}

/**
 * The assistant's navigation bar: near-black gloss, one bold white title, and a chip in each
 * corner. [start] usually holds Back or Close, [end] the chip that goes on.
 */
@Composable
internal fun Ios6SetupBar(
    title: String,
    modifier: Modifier = Modifier,
    start: (@Composable RowScope.() -> Unit)? = null,
    end: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth().height(44.dp).ios6Art(R.drawable.ios6_navbar)
        .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        start?.invoke(this)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(
                color = Setup6.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 0f)),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        end?.invoke(this)
    }
}

/**
 * A bar chip. Back and Close wear the dark chip; the chip that goes on wears iOS 6's blue,
 * and turns grey while there is nothing to go on to.
 */
@Composable
internal fun Ios6SetupChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    blue: Boolean = false,
    tag: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val art = when {
        blue && enabled -> R.drawable.ios6_bar_next
        blue -> R.drawable.ios6_bar_next_off
        else -> R.drawable.ios6_bar_back
    }
    val shape = RoundedCornerShape(5.dp)
    val edge = when {
        blue && enabled -> Color(0xFF123A6B)
        blue -> Color(0xFF0A0A0C)
        else -> Color(0xFF08080A)
    }
    Box(modifier.heightIn(min = 29.dp).clip(shape).ios6Art(art).border(1.dp, edge, shape)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .semantics { contentDescription = label; role = Role.Button }
        .padding(horizontal = 9.dp, vertical = 5.dp)
        .alpha(if (pressed) 0.75f else 1f),
        contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium.copy(color = Setup6.Text,
            fontWeight = FontWeight.Bold, fontSize = 12.sp,
            shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 0f)), maxLines = 1)
    }
}

/**
 * A group of rows. iOS 6 prints the heading as plain bold white text on the fabric and sets a
 * white rounded table under it; the white is the only boundary, and there is no border.
 */
@Composable
internal fun Ios6SetupGroup(
    header: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (header != null) {
            Text(header, Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 7.dp),
                style = MaterialTheme.typography.titleMedium.copy(color = Setup6.Text,
                    fontWeight = FontWeight.Bold, fontSize = 17.sp))
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(Color.White)) { content() }
    }
}

/**
 * One 44 pt row: the title on the left, and on the right either the chosen value in blue with
 * a tick, a grey placeholder, or the chevron that says a list opens. The assistant puts the
 * value on the right hand side, never under the title.
 */
@Composable
internal fun Ios6SetupRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    value: String? = null,
    chosen: Boolean = false,
    chevron: Boolean = false,
    placeholder: String = "",
    last: Boolean = false,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp).background(Color.White)
        .drawBehind {
            if (!last) drawLine(Setup6.Separator, Offset(0f, size.height - 0.5f),
                Offset(size.width, size.height - 0.5f), 1f)
        }
        .clickable(onClick = onClick)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .semantics { role = Role.Button }
        .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(
            color = Setup6.Ink, fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        val ink = if (chosen) Setup6.Tick else Setup6.InkDim
        Text(value ?: placeholder, style = MaterialTheme.typography.bodyLarge.copy(color = ink, fontSize = 17.sp),
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
        if (chosen) {
            Canvas(Modifier.padding(start = 6.dp).size(16.dp)) {
                val stroke = 2.4.dp.toPx()
                drawLine(Setup6.Tick, Offset(size.width * 0.06f, size.height * 0.52f),
                    Offset(size.width * 0.38f, size.height * 0.84f), stroke, cap = StrokeCap.Round)
                drawLine(Setup6.Tick, Offset(size.width * 0.38f, size.height * 0.84f),
                    Offset(size.width * 0.96f, size.height * 0.16f), stroke, cap = StrokeCap.Round)
            }
        } else if (chevron) {
            Canvas(Modifier.padding(start = 6.dp).size(8.dp, 13.dp)) {
                val colour = Color(0xFF8A8A90)
                drawLine(colour, Offset(size.width * 0.2f, size.height * 0.06f),
                    Offset(size.width * 0.8f, size.height * 0.5f), 2.2f, cap = StrokeCap.Round)
                drawLine(colour, Offset(size.width * 0.8f, size.height * 0.5f),
                    Offset(size.width * 0.2f, size.height * 0.94f), 2.2f, cap = StrokeCap.Round)
            }
        }
    }
}

/** A row that is a text field, for the device's name: white paper, black text, grey prompt. */
@Composable
internal fun Ios6SetupFieldRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().heightIn(min = 44.dp).background(Color.White)
        .padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Setup6.Ink, fontSize = 17.sp),
            cursorBrush = SolidColor(Setup6.Tick),
        ) { inner ->
            Box(Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyLarge.copy(
                        color = Setup6.InkDim, fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        }
    }
}

/** The small print under a group: two or three white lines, telling what the rows are for. */
@Composable
internal fun Ios6SetupFooter(text: String, modifier: Modifier = Modifier, warn: Boolean = false) {
    Text(text, modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 9.dp),
        style = MaterialTheme.typography.bodyMedium.copy(
            color = if (warn) Setup6.Warn else Setup6.TextDim, fontSize = 13.sp, lineHeight = 17.sp),
        textAlign = TextAlign.Center)
}

/** A link as the assistant prints one: bold white, underlined, no button around it. */
@Composable
internal fun Ios6SetupLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    enabled: Boolean = true,
) {
    Text(text, modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .semantics { contentDescription = text; role = Role.Button }
        .padding(horizontal = 12.dp, vertical = 8.dp)
        .alpha(if (enabled) 1f else 0.5f),
        style = MaterialTheme.typography.labelLarge.copy(color = Setup6.Text,
            fontWeight = FontWeight.Bold, fontSize = 15.sp,
            textDecoration = TextDecoration.Underline),
        textAlign = TextAlign.Center)
}

/**
 * The big silver button the assistant puts under a table, like "Connect to iTunes". It is
 * white lacquer, not blue: on this page blue is kept for the one chip that goes on.
 */
@Composable
internal fun Ios6SetupSilverButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.fillMaxWidth().height(44.dp).clip(shape)
        .ios6Art(R.drawable.ios6_silver_button).border(1.dp, Color(0xFF8A8A90), shape)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
        .semantics { contentDescription = text; role = Role.Button }
        .alpha(if (pressed) 0.8f else 1f),
        contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(color = Setup6.Ink,
            fontWeight = FontWeight.Bold, fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The lock screen slider, carrying "slide to set up": a recessed track drawn from a picture,
 * the words printed in it, and a glossy silver-white knob that must cross the whole track before
 * setup opens. Letting go short of the end snaps the knob back, as it did in 2012.
 */
@Composable
internal fun Ios6SetupSlider(onDone: () -> Unit, modifier: Modifier = Modifier) {
    var fraction by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    val shimmerTransition = rememberInfiniteTransition(label = "shimmer")
    val shimmer by shimmerTransition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer")

    val density = LocalDensity.current
    Box(modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(9.dp))
        .ios6Art(R.drawable.ios6_slider_track)
        .onSizeChanged { trackWidthPx = it.width.toFloat() }
        .pointerInput(Unit) {
            val knobWidth = 52.dp.toPx()
            val travel = (size.width - knobWidth - 6.dp.toPx()).coerceAtLeast(1f)
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (done) fraction = 1f
                    else if (fraction >= 0.92f) { fraction = 1f; done = true; onDone() } else fraction = 0f
                },
                onDragCancel = { if (!done) fraction = 0f },
            ) { change, _ ->
                if (!done) fraction = ((change.position.x - knobWidth / 2f) / travel).coerceIn(0f, 1f)
            }
        }) {
        val padPx = with(density) { 3.dp.toPx() }
        val sidePx = with(density) { 52.dp.toPx() }
        val travelPx = (trackWidthPx - sidePx - padPx * 2f).coerceAtLeast(1f)
        val thumbRightPx = padPx + travelPx * fraction + sidePx
        val textStart = with(density) { (thumbRightPx + padPx).toDp() }
        // Shimmering "slide to set up" text.
        BasicText("slide to set up", Modifier.align(Alignment.Center).padding(start = textStart, end = 8.dp).alpha(1f - fraction * 0.9f),
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold, fontSize = 17.sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 0f),
                brush = Brush.linearGradient(
                    colors = listOf(
                        Setup6.TextDim.copy(alpha = 0.30f),
                        Color.White,
                        Setup6.TextDim.copy(alpha = 0.30f)),
                    start = Offset(shimmer * 320f - 160f, 0f),
                    end = Offset(shimmer * 320f + 160f, 0f))))

        // Glossy silver-white knob with a thick solid dark-grey right arrow.
        Canvas(Modifier.fillMaxSize()) {
            val pad = 3.dp.toPx()
            val side = 52.dp.toPx()
            val travel = (size.width - side - pad * 2f).coerceAtLeast(1f)
            val x = pad + travel * fraction
            val top = (size.height - side) / 2f + 2.dp.toPx()
            val rectH = side - 4.dp.toPx()
            val corner = 8.dp.toPx()
            // glossy silver-white rounded rectangle
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD6D6DB))),
                topLeft = Offset(x, top),
                size = Size(side, rectH),
                cornerRadius = CornerRadius(corner))
            // border
            drawRoundRect(
                Color(0xFF6E6E73),
                topLeft = Offset(x, top),
                size = Size(side, rectH),
                cornerRadius = CornerRadius(corner),
                style = Stroke(width = 1.dp.toPx()))
            // gloss highlight
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.Transparent)),
                topLeft = Offset(x, top),
                size = Size(side, rectH / 2f),
                cornerRadius = CornerRadius(corner))
            // thick, stubby right-pointing arrow with a stem (#555555)
            val cx = x + side / 2f
            val cy = top + rectH / 2f
            val stemW = 12.dp.toPx()
            val stemH = 4.dp.toPx()
            val headW = 9.dp.toPx()
            val headH = 13.dp.toPx()
            val arrowColor = Color(0xFF555555)
            // stem
            drawRect(arrowColor, topLeft = Offset(cx - stemW / 2f - 2.dp.toPx(), cy - stemH / 2f),
                size = Size(stemW, stemH))
            // head
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx + 2.dp.toPx() - headW / 2f, cy - headH / 2f)
                lineTo(cx + 2.dp.toPx() + headW / 2f, cy)
                lineTo(cx + 2.dp.toPx() - headW / 2f, cy + headH / 2f)
                close()
            }
            drawPath(path, arrowColor)
            // subtle white bottom highlight
            drawLine(Color.White.copy(alpha = 0.55f),
                Offset(cx - stemW / 2f - 2.dp.toPx(), cy + stemH / 2f + 1.dp.toPx()),
                Offset(cx + 2.dp.toPx() + headW / 2f, cy + stemH / 2f + 1.dp.toPx()),
                1.dp.toPx())
        }
    }
}
