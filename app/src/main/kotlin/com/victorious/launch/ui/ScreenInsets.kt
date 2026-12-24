package com.victorious.launch.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Modifier

/*
 * Why this exists: VictorLaunch targets SDK 35, so on Android 15 and later the system draws every
 * window edge to edge. Pages then run under the status bar, the navigation buttons (3-button or
 * the gesture handle), a camera cutout and the keyboard unless they pad themselves. On Android 14
 * and older the window still fits the system bars, these insets read as zero, and nothing moves.
 *
 * Insets are consumed on the way down, so a page that uses [pageInsets] inside a parent that
 * already did (for example inside the home overlay scrim) is not padded twice.
 */

/**
 * Padding for a full-screen page or full-screen dialog: clear of the status bar, the navigation
 * bar, a display cutout (also in landscape, where the buttons and cutout sit at the side) and the
 * keyboard. Put it on the page root, before `verticalScroll`, so the last item can scroll fully
 * into view above the buttons.
 */
fun Modifier.pageInsets(): Modifier = windowInsetsPadding(WindowInsets.safeDrawing)

/**
 * Padding for the home page itself: system bars and cutout, but not the keyboard, so the dock
 * does not jump up when a widget or the search bar opens the keyboard.
 */
fun Modifier.homeInsets(): Modifier = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
