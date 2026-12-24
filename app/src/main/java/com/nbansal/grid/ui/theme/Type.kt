package com.nbansal.grid.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font as GoogleFontEntry
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.nbansal.grid.R
import com.nbansal.grid.render.CaptionFonts

private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

/** For measurements only (card sizes, versions). */
val JetBrainsMono: FontFamily = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium).map { GoogleFontEntry(GoogleFont("JetBrains Mono"), provider, it) },
)

/** The bundled variable Space Grotesk, so UI text never waits for a download. */
@OptIn(ExperimentalTextApi::class)
private fun spaceGrotesk(assets: AssetManager) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.Bold).map {
        Font(CaptionFonts.CLEAN_ASSET, assets, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

/** Material's scale in Space Grotesk, with nothing under 13sp. */
@Composable
fun rememberGridTypography(): Typography {
    val assets = LocalContext.current.assets
    return remember(assets) {
        val family = spaceGrotesk(assets)
        val base = Typography()
        fun TextStyle.ui() = copy(fontFamily = family, letterSpacing = 0.sp)
        fun TextStyle.small() = copy(fontFamily = family, fontSize = 13.sp, letterSpacing = 0.sp)
        base.copy(
            displayLarge = base.displayLarge.ui(),
            displayMedium = base.displayMedium.ui(),
            displaySmall = base.displaySmall.ui(),
            headlineLarge = base.headlineLarge.ui(),
            headlineMedium = base.headlineMedium.ui(),
            headlineSmall = base.headlineSmall.ui(),
            titleLarge = base.titleLarge.ui(),
            titleMedium = base.titleMedium.ui().copy(fontSize = 18.sp, letterSpacing = 0.sp),
            titleSmall = base.titleSmall.ui(),
            bodyLarge = base.bodyLarge.ui(),
            bodyMedium = base.bodyMedium.ui(),
            bodySmall = base.bodySmall.small(),
            labelLarge = base.labelLarge.ui().copy(fontSize = 15.sp),
            labelMedium = base.labelMedium.small(),
            labelSmall = base.labelSmall.small(),
        )
    }
}

val MonoLabel = TextStyle(
    fontFamily = JetBrainsMono,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
)
