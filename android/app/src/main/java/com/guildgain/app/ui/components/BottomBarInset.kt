package com.guildgain.app.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Height the floating bottom bar covers. Pages draw behind the bar, so a scrolling list adds this
 * below its last item; zero on screens without the bar.
 */
val LocalBottomBarInset = compositionLocalOf<Dp> { 0.dp }
