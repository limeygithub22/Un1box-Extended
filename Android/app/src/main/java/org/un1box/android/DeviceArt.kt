package org.un1box.android

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * What a device's front looks like, in the model's own millimetres (DeviceSkin) plus the hardware it had: the earpiece
 * slot on the iPhones only, the FaceTime camera only from the iPhone 4, iPod touch 4G and iPhone 5, and the chrome,
 * stainless steel or aluminium rim the model was made of.
 */
internal data class DeviceLook(
    val widthMm: Float, val heightMm: Float, val cornerMm: Float, val rim: List<Color>,
    val screenLeftMm: Float, val screenTopMm: Float, val screenWidthMm: Float, val screenHeightMm: Float,
    val homeCenterMm: Float, val homeDiameterMm: Float,
    val earpiece: Boolean, val camera: Boolean,
) {
    companion object {
        /** The board a product type is built on, so the picture has that model's own outline. */
        private fun boardFor(productType: String?): String? = when (productType) {
            "iPod1,1" -> "n45ap"; "iPod2,1" -> "n72ap"; "iPod3,1" -> "n18ap"; "iPod4,1" -> "n81ap"
            "iPhone1,1" -> "m68ap"; "iPhone1,2" -> "n82ap"; "iPhone2,1" -> "n88ap"
            "iPhone3,1" -> "n90ap"; "iPhone4,1" -> "n94ap"; "iPhone5,2" -> "n42ap"
            "iPad1,1" -> "k48ap"; else -> null
        }

        fun of(productType: String?, board: String?): DeviceLook {
            val code = boardFor(productType) ?: board ?: ""
            val skin = DeviceSkin.forBoard(code)
            // The iPod touch 4G was the first iPod with a front camera and the iPhone 4 the first iPhone; the older
            // iPods, the iPhone, 3G and 3GS, and the iPad have none.
            val camera = code.startsWith("n81") || code.startsWith("n90") || code.startsWith("n94") || code.startsWith("n42")
            // Only the iPhones have the earpiece slot above the screen; the iPods and the iPad do not.
            val earpiece = code.startsWith("m68") || code.startsWith("n82") || code.startsWith("n88") ||
                code.startsWith("n90") || code.startsWith("n94") || code.startsWith("n42")
            return DeviceLook(skin.width, skin.height, skin.corner, skin.rim,
                skin.screenLeft, skin.screenTop, skin.screenWidth, skin.screenHeight,
                skin.homeCenterY, skin.homeDiameter, earpiece, camera)
        }
    }
}

/**
 * A small picture of the device's front, at the shape and rim of the real model: used in the device library and the
 * prepare screen where a generic phone icon used to stand.
 */
@Composable
internal fun DeviceArt(productType: String?, board: String?, modifier: Modifier = Modifier) {
    val look = DeviceLook.of(productType, board)
    Canvas(modifier) { drawDeviceFront(look) }
}

private fun DrawScope.drawDeviceFront(look: DeviceLook) {
    if (size.width < 1f || size.height < 1f) return
    val aspect = look.widthMm / look.heightMm
    val height = minOf(size.height, size.width / aspect).coerceAtLeast(1f)
    val width = height * aspect
    val left = (size.width - width) / 2f
    val top = (size.height - height) / 2f
    val mm = height / look.heightMm
    val corner = (look.cornerMm * mm).coerceAtLeast(height * 0.05f)
    // The metal edge around the glass: a hair on the real thing, so it never goes below a visible line.
    val rim = (0.7f * mm).coerceAtLeast(height * 0.022f)

    // The rim, lit from the top left like brushed metal.
    drawRoundRect(Brush.linearGradient(look.rim, Offset(left, top), Offset(left + width, top + height)),
        topLeft = Offset(left, top), size = Size(width, height), cornerRadius = CornerRadius(corner))
    // The black glass that wraps the whole front.
    val glassTopLeft = Offset(left + rim, top + rim)
    val glassSize = Size(width - rim * 2, height - rim * 2)
    val glassCorner = CornerRadius((corner - rim).coerceAtLeast(0f))
    drawRoundRect(Color(0xFF0B0B0C), glassTopLeft, glassSize, glassCorner)

    // The panel, in the place the model's own screen sits.
    val panelLeft = left + look.screenLeftMm * mm
    val panelTop = top + look.screenTopMm * mm
    val panelSize = Size(look.screenWidthMm * mm, look.screenHeightMm * mm)
    val panelCorner = CornerRadius((1.2f * mm).coerceAtLeast(0.6f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF14161B), Color(0xFF20242B)),
        Offset(panelLeft, panelTop), Offset(panelLeft, panelTop + panelSize.height)),
        topLeft = Offset(panelLeft, panelTop), size = panelSize, cornerRadius = panelCorner)
    drawRoundRect(Color(0xFF3A3D44), Offset(panelLeft, panelTop), panelSize, panelCorner, style = Stroke(0.7f))

    // The glass catching the light across its top left corner.
    drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
        Offset(glassTopLeft.x, glassTopLeft.y), Offset(glassTopLeft.x + glassSize.width * 0.85f, glassTopLeft.y + glassSize.height * 0.55f)),
        topLeft = glassTopLeft, size = glassSize, cornerRadius = glassCorner)

    // The earpiece slot, and the FaceTime camera beside it (centred on the iPods, which have no earpiece).
    val hardwareY = top + look.screenTopMm * 0.42f * mm
    val centerX = left + width / 2f
    if (look.earpiece) {
        val slotWidth = width * 0.22f
        val slotHeight = (1.1f * mm).coerceAtLeast(height * 0.008f)
        drawRoundRect(Color(0xFF101114),
            Offset(centerX + width * 0.02f, hardwareY - slotHeight / 2f), Size(slotWidth, slotHeight),
            CornerRadius(slotHeight / 2f))
        drawRoundRect(Color(0xFF4A4D54), Offset(centerX + width * 0.02f, hardwareY - slotHeight / 2f),
            Size(slotWidth, slotHeight), CornerRadius(slotHeight / 2f), style = Stroke(0.6f))
    }
    if (look.camera) {
        val radius = (0.9f * mm).coerceAtLeast(height * 0.012f)
        val x = if (look.earpiece) centerX - width * 0.19f else centerX
        drawCircle(Color(0xFF07080A), radius, Offset(x, hardwareY))
        drawCircle(Color(0xFF3E424B), radius, Offset(x, hardwareY), style = Stroke(0.6f))
        drawCircle(Color(0xFF2A4A6B), radius * 0.45f, Offset(x, hardwareY))
    }

    // The Home button with its square mark.
    val homeRadius = (look.homeDiameterMm * mm / 2f).coerceAtLeast(height * 0.045f)
    val homeCenter = Offset(centerX, top + look.homeCenterMm * mm)
    drawCircle(Color(0xFF08090A), homeRadius, homeCenter)
    drawCircle(Color(0xFF3A3C40), homeRadius, homeCenter, style = Stroke(0.7f))
    if (homeRadius > 2.2f) {
        val box = homeRadius * 0.9f
        drawRoundRect(Color(0xFF9A9CA2), Offset(homeCenter.x - box / 2f, homeCenter.y - box / 2f),
            Size(box, box), CornerRadius(box * 0.22f), style = Stroke(0.7f))
    }

    // A crisp edge so the picture reads on a white row and on the dark fabric alike.
    drawRoundRect(Color(0xFF000000).copy(alpha = 0.35f), Offset(left, top), Size(width, height),
        CornerRadius(corner), style = Stroke(0.7f))
}
