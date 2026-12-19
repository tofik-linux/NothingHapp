package com.nothinghapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nothinghapp.R

val DotoFamily = FontFamily(Font(R.font.doto_regular, FontWeight.Bold))
val SpaceGroteskFamily = FontFamily(Font(R.font.space_grotesk_regular, FontWeight.Normal))
val SpaceMonoFamily = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold)
)

@Immutable
data class NothingColors(
    val background: Color,
    val surface: Color,
    val border: Color,
    val textDisplay: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val accentRed: Color = Color(0xFFD71921),
    val statusGreen: Color = Color(0xFF00C853),
    val statusAmber: Color = Color(0xFFFFAB00)
)

val DarkNothingColors = NothingColors(
    background = Color(0xFF000000),
    surface = Color(0xFF0D0D0D),
    border = Color(0xFF262626),
    textDisplay = Color(0xFFFFFFFF),
    textPrimary = Color(0xE6FFFFFF),
    textSecondary = Color(0x99FFFFFF),
    textDisabled = Color(0x66FFFFFF)
)

val LightNothingColors = NothingColors(
    background = Color(0xFFF5F5F0),
    surface = Color(0xFFEBEBE4),
    border = Color(0xFFD4D4CC),
    textDisplay = Color(0xFF0A0A0A),
    textPrimary = Color(0xE60A0A0A),
    textSecondary = Color(0x990A0A0A),
    textDisabled = Color(0x660A0A0A)
)

object NothingSpacing {
    val Tight = 6.dp
    val Medium = 16.dp
    val Wide = 28.dp
    val Vast = 48.dp
}

object NothingType {
    val DisplayHero = TextStyle(fontFamily = DotoFamily, fontSize = 52.sp, lineHeight = 54.sp, letterSpacing = (-1).sp)
    val BodyPrimary = TextStyle(fontFamily = SpaceGroteskFamily, fontSize = 17.sp, lineHeight = 22.sp)
    val LabelMono = TextStyle(fontFamily = SpaceMonoFamily, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.1.sp)
}

val LocalNothingColors = staticCompositionLocalOf { DarkNothingColors }
