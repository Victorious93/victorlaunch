package com.victorious.launch.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.victorious.launch.core.launcher.MenuFit

/**
 * A [DropdownMenu] whose height never runs under the status bar or the navigation
 * buttons: long menus scroll inside the visible part of the screen instead
 * (see [MenuFit]). Use it for long-press menus.
 */
@Composable
fun FitDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.toFloat()
    val topDp = with(density) { insets.getTop(this).toDp().value }
    val bottomDp = with(density) { insets.getBottom(this).toDp().value }
    val maxHeight = MenuFit.maxHeightDp(screenHeightDp, topDp, bottomDp).dp
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.heightIn(max = maxHeight),
        content = content,
    )
}
