package com.kclab.kcplayer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.R

/**
 * Bundled Google Fonts (offline static .ttf in res/font/) paired for crisp hierarchy:
 * - Default pairing: Plus Jakarta Sans (Display/Titles) + Inter (Body/Labels)
 * - Additional curated studio fonts selectable live from Settings -> Customisation.
 * Uses sp sizes exclusively so Android system font scaling & accessibility settings remain intact.
 */
val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal)
)

val PoppinsFontFamily = FontFamily(
    Font(R.font.poppins, FontWeight.Normal)
)

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal)
)

val DmSansFontFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal)
)

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

val SystemDefaultFontFamily = InterFontFamily

data class AppFontOption(
    val key: String,
    val displayName: String,
    val tagline: String,
    val displayFamily: FontFamily,
    val bodyFamily: FontFamily
)

object AppFontCatalog {
    private val plusJakartaOption = AppFontOption(
        key = "plus_jakarta",
        displayName = "Plus Jakarta + Inter",
        tagline = "Balanced studio display & crisp UI legibility",
        displayFamily = PlusJakartaSansFontFamily,
        bodyFamily = InterFontFamily
    )

    val options: List<AppFontOption> = listOf(
        plusJakartaOption,
        AppFontOption(
            key = "poppins",
            displayName = "Poppins Modern",
            tagline = "Geometric friendly headlines & clean body",
            displayFamily = PoppinsFontFamily,
            bodyFamily = InterFontFamily
        ),
        AppFontOption(
            key = "outfit",
            displayName = "Outfit Minimal",
            tagline = "Sleek contemporary headings & DM Sans copy",
            displayFamily = OutfitFontFamily,
            bodyFamily = DmSansFontFamily
        ),
        AppFontOption(
            key = "dm_sans",
            displayName = "DM Sans Editorial",
            tagline = "Crisp minimal sans-serif across every screen",
            displayFamily = DmSansFontFamily,
            bodyFamily = DmSansFontFamily
        ),
        AppFontOption(
            key = "space_grotesk",
            displayName = "Space Grotesk",
            tagline = "Expressive architectural display & Inter copy",
            displayFamily = SpaceGroteskFontFamily,
            bodyFamily = InterFontFamily
        ),
        AppFontOption(
            key = "jetbrains_mono",
            displayName = "JetBrains Studio",
            tagline = "Precision technical monospace headlines",
            displayFamily = JetBrainsMonoFontFamily,
            bodyFamily = InterFontFamily
        ),
        AppFontOption(
            key = "system",
            displayName = "System Default",
            tagline = "Android device default sans-serif typeface",
            displayFamily = FontFamily.SansSerif,
            bodyFamily = FontFamily.SansSerif
        )
    )

    fun byKey(key: String?): AppFontOption {
        val list = options
        return list.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: plusJakartaOption
    }
}

fun buildAppTypography(
    fontKey: String = "plus_jakarta",
    fontScale: Float = 1.0f
): Typography {
    val option = AppFontCatalog.byKey(fontKey)
    return buildTypographyFromOption(option, fontScale)
}

private fun buildTypographyFromOption(
    option: AppFontOption,
    fontScale: Float = 1.0f
): Typography {
    val s = fontScale.coerceIn(0.85f, 1.25f)
    val display = option.displayFamily
    val body = option.bodyFamily
    return Typography(
        displayLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (32f * s).sp,
            lineHeight = (40f * s).sp,
            letterSpacing = (-0.4).sp
        ),
        displayMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (26f * s).sp,
            lineHeight = (34f * s).sp,
            letterSpacing = (-0.3).sp
        ),
        displaySmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (22f * s).sp,
            lineHeight = (28f * s).sp,
            letterSpacing = (-0.25).sp
        ),
        headlineLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (24f * s).sp,
            lineHeight = (30f * s).sp,
            letterSpacing = (-0.25).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * s).sp,
            lineHeight = (26f * s).sp,
            letterSpacing = (-0.2).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * s).sp,
            lineHeight = (24f * s).sp,
            letterSpacing = (-0.15).sp
        ),
        titleLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * s).sp,
            lineHeight = (26f * s).sp,
            letterSpacing = (-0.2).sp
        ),
        titleMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * s).sp,
            lineHeight = (22f * s).sp,
            letterSpacing = (-0.1).sp
        ),
        titleSmall = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * s).sp,
            lineHeight = (20f * s).sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * s).sp,
            lineHeight = (22f * s).sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (13.5f * s).sp,
            lineHeight = (19f * s).sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (12f * s).sp,
            lineHeight = (16f * s).sp,
            letterSpacing = 0.1.sp
        ),
        labelLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * s).sp,
            lineHeight = (18f * s).sp,
            letterSpacing = 0.sp
        ),
        labelMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (12f * s).sp,
            lineHeight = (16f * s).sp,
            letterSpacing = 0.1.sp
        ),
        labelSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * s).sp,
            lineHeight = (14f * s).sp,
            letterSpacing = 0.15.sp
        )
    )
}

val KCPlayerTypography: Typography by lazy {
    buildAppTypography()
}

val Typography: Typography by lazy {
    KCPlayerTypography
}
