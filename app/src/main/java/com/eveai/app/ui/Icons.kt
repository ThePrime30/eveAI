package com.eveai.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun icon(name: String, d: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black), pathBuilder = d).build()

val CopyIcon: ImageVector = icon("copy") {
    moveTo(16f, 1f); horizontalLineTo(4f); curveTo(2.9f, 1f, 2f, 1.9f, 2f, 3f); verticalLineToRelative(14f); horizontalLineToRelative(2f)
    verticalLineTo(3f); horizontalLineToRelative(12f); close()
    moveTo(19f, 5f); horizontalLineTo(8f); curveTo(6.9f, 5f, 6f, 5.9f, 6f, 7f); verticalLineToRelative(14f)
    curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f); horizontalLineToRelative(11f); curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
    verticalLineTo(7f); curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f); close()
    moveTo(19f, 21f); horizontalLineTo(8f); verticalLineTo(7f); horizontalLineToRelative(11f); close()
}
val StopIcon: ImageVector = icon("stop") { moveTo(6f, 6f); horizontalLineToRelative(12f); verticalLineToRelative(12f); horizontalLineTo(6f); close() }
val SparkIcon: ImageVector = icon("spark") {
    moveTo(12f, 2f); quadTo(13.2f, 10.8f, 22f, 12f); quadTo(13.2f, 13.2f, 12f, 22f); quadTo(10.8f, 13.2f, 2f, 12f); quadTo(10.8f, 10.8f, 12f, 2f); close()
}

private fun svgIcon(name: String, vararg paths: Pair<String, Float>) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    // stroke width 0 = filled path, otherwise an outline of that width
    paths.forEach { (d, w) ->
        if (w == 0f) addPath(addPathNodes(d), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd)
        else addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = w,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
}.build()

/** The X (formerly Twitter) mark. */
val XLogoIcon: ImageVector = svgIcon("x",
    "M18.244 2.25h3.308l-7.227 8.26 8.502 11.24H16.17l-5.214-6.817L4.99 21.75H1.68l7.73-8.835L1.254 2.25H8.08l4.713 6.231zm-1.161 17.52h1.833L7.084 4.126H5.117z" to 0f)

/** Instagram-style camera outline. */
val InstagramIcon: ImageVector = svgIcon("instagram",
    "M7.5 2.5h9a5 5 0 0 1 5 5v9a5 5 0 0 1 -5 5h-9a5 5 0 0 1 -5 -5v-9a5 5 0 0 1 5 -5z" to 2f,
    "M12 8a4 4 0 1 1 0 8a4 4 0 1 1 0 -8z" to 2f,
    "M17.5 5.4a1.1 1.1 0 1 1 0 2.2a1.1 1.1 0 1 1 0 -2.2z" to 0f)

val PaletteIcon: ImageVector = svgIcon("palette",
    "M12 3a9 9 0 0 0 0 18c1.1 0 1.7-0.8 1.7-1.6 0-0.5-0.2-0.8-0.5-1.2-0.3-0.3-0.5-0.7-0.5-1.2 0-0.9 0.8-1.6 1.7-1.6H16.5a4.5 4.5 0 0 0 4.5-4.5C21 6.6 17 3 12 3z" to 1.8f,
    "M7.5 10.5a1.2 1.2 0 1 1 0 2.4a1.2 1.2 0 1 1 0 -2.4z" to 0f,
    "M10 6.6a1.2 1.2 0 1 1 0 2.4a1.2 1.2 0 1 1 0 -2.4z" to 0f,
    "M14.5 6.6a1.2 1.2 0 1 1 0 2.4a1.2 1.2 0 1 1 0 -2.4z" to 0f)

val GlobeIcon: ImageVector = svgIcon("globe",
    "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18z" to 1.8f,
    "M3 12h18" to 1.8f,
    "M12 3c2.5 2.6 3.6 5.6 3.6 9s-1.1 6.4 -3.6 9c-2.5 -2.6 -3.6 -5.6 -3.6 -9s1.1 -6.4 3.6 -9z" to 1.8f)

val ChatLangIcon: ImageVector = svgIcon("chat",
    "M5 4h14a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-8l-5 4v-4h-1a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2z" to 1.8f)

/** Attach a photo: a picture frame with a sun and hills, and a small plus. */
val AddPhotoIcon: ImageVector = svgIcon("add_photo",
    "M13 4h-7a2.5 2.5 0 0 0 -2.5 2.5v11a2.5 2.5 0 0 0 2.5 2.5h11a2.5 2.5 0 0 0 2.5 -2.5v-6" to 1.8f,
    "M4 17l4.5 -4.5l3 3l2 -2l5.5 5" to 1.8f,
    "M9 7.2a1.5 1.5 0 1 1 0 3a1.5 1.5 0 1 1 0 -3z" to 0f,
    "M19 2.5v6M16 5.5h6" to 1.8f)

val CameraIcon: ImageVector = svgIcon("camera",
    "M4.5 7.5h3l1.6 -2.5h5.8l1.6 2.5h3a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1 -1.5 1.5h-15a1.5 1.5 0 0 1 -1.5 -1.5v-9a1.5 1.5 0 0 1 1.5 -1.5z" to 1.8f,
    "M12 9.5a3.5 3.5 0 1 1 0 7a3.5 3.5 0 1 1 0 -7z" to 1.8f)

val GalleryIcon: ImageVector = svgIcon("gallery",
    "M6 4h12a2.5 2.5 0 0 1 2.5 2.5v11a2.5 2.5 0 0 1 -2.5 2.5h-12a2.5 2.5 0 0 1 -2.5 -2.5v-11a2.5 2.5 0 0 1 2.5 -2.5z" to 1.8f,
    "M4 17l4.5 -4.5l3 3l2 -2l6 6" to 1.8f,
    "M15.5 7.5a1.5 1.5 0 1 1 0 3a1.5 1.5 0 1 1 0 -3z" to 0f)
