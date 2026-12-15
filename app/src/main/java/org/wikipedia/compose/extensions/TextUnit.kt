package org.wikipedia.compose.extensions

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

// An icon next to a line of text is sized in sp, so that it grows with the device font size, as the text does.
@Composable
fun TextUnit.toIconDp(): Dp = with(LocalDensity.current) { toDp() }
