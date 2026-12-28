package com.eveai.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
