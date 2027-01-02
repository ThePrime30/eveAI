package com.eveai.app.updater

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** Material 3 dialog look used across NymAsk. */
@Composable
fun defaultUpdateDialogStyle(): UpdateDialogStyle {
    val cs = MaterialTheme.colorScheme
    return UpdateDialogStyle(
        shape = RoundedCornerShape(28.dp),
        container = cs.surfaceContainerHigh,
        border = null,
        accent = cs.primary,
        onAccent = cs.onPrimary,
    )
}
