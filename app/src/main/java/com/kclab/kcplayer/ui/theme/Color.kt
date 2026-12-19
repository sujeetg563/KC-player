package com.kclab.kcplayer.ui.theme

import androidx.compose.ui.graphics.Color

// =========================================================================
// KC Player Mobile-Inspired Minimal Dark & Light Color System
// Single source of truth for all colors across KC Player.
// =========================================================================

// Core Accent (Unified Cobalt Sapphire across switches, nav pill, headers & primary CTAs)
val KCBlue = Color(0xFF2563EB)
val KCBlueDeep = Color(0xFF1D4ED8)
val KCBlueDark = Color(0xFF4C8DFF)

// Dark Palette (Cool-neutral flagship charcoal with crisp elevation steps)
val KCDarkBg = Color(0xFF121214)
val KCDarkSheet = Color(0xFF18181B)
val KCDarkSurface = Color(0xFF1E1E22)
val KCDarkSurfaceElevated = Color(0xFF27272C)
val KCDarkText = Color(0xFFF4F5F7)
val KCDarkMuted = Color(0xFF9CA3AF)
val KCDarkSwitchOff = Color(0xFF3A3A42)
val KCDarkBorder = Color(0xFF2E2E35)

// Light Palette (Crisp porcelain-neutral with high-contrast slate typography)
val KCLightBg = Color(0xFFF5F7FB)
val KCLightSheet = Color(0xFFFFFFFF)
val KCLightSurface = Color(0xFFFFFFFF)
val KCLightSurfaceElevated = Color(0xFFEDF1F7)
val KCLightText = Color(0xFF0F172A)
val KCLightMuted = Color(0xFF5B677A)
val KCLightSwitchOff = Color(0xFFCBD5E1)
val KCLightBorder = Color(0xFFE2E8F0)

// Brand Title & Active Accent (Harmonized with unified KC Sapphire palette)
val KcBrandTitleLight = KCBlue
val KcBrandBlueLight = KCBlue
val KcBrandBlueDark = KCBlueDark
val KcBrandBlueDeep = KCBlueDeep

// Soft Sapphire / Rose / Ice Light-Theme Status Bar, Top Bar & Main Page Wash Stops
val KcLightTopBarBlue = Color(0xFFDBEAFE)
val KcLightTopBarRed = Color(0xFFFCE7F3)
val KcLightTopBarCyan = Color(0xFFDCF5FA)

// True AMOLED Black Palette
val KcAmoledBg = Color(0xFF000000)
val KcAmoledSurface = Color(0xFF0A0A0C)
val KcAmoledCard = Color(0xFF121215)
val KcAmoledCard2 = Color(0xFF1C1C21)
val KcAmoledBorder = Color(0xFF24242B)

// Universal Scrim & Switch Thumb
val KCScrim = Color(0x80000000) // 50% black
val KCSwitchThumb = Color(0xFFFFFFFF)

// Semantic Status Colors
val IosBlueLight = KCBlue
val IosBlueDark = KCBlue
val IosGreenLight = Color(0xFF239B56)
val IosGreenDark = Color(0xFF34C759)
val IosRedLight = Color(0xFFD93F48)
val IosRedDark = Color(0xFFFF5C66)
val IosOrangeLight = KCBlue
val IosOrangeDark = KCBlue

// Compatibility aliases mapped to the single KC Player palette
val BrandOrange = KCBlue
val BrandOrangeDeep = KCBlueDeep

val KCPureWhite = KCLightSurface
val KCSurfaceSoftLight = KCLightBg
val KCDeepNavy = KCLightText
val KCLavenderGray = KCLightMuted
val KCRowIconLavender = KCLightText
val KCQuickActionSoft = KCLightSurfaceElevated
val KCCobaltBlue = KCBlue
val KCHairlineLight = KCLightBorder
val KCShadowAmbient = Color(0x14000000)

val KCBlack = KCDarkBg
val KCSurface = KCDarkSurface
val KCSurfaceElevated = KCDarkSurfaceElevated
val KCCapsule = KCDarkSurface
val KCWhite = KCDarkText
val KCMuted = KCDarkMuted
val KCCobaltBlueDark = KCBlue
val KCHairlineDark = KCDarkBorder
val KCDivider = KCDarkBorder

// Chrome, Tab Bar & Sheet Tokens
val IosTabBarLight = KCLightBg
val IosTabBarDark = KCDarkBg
val IosTabBarBorderLight = KCLightBorder
val IosTabBarBorderDark = KCDarkBorder

val IosActionSheetLight = KCLightSheet
val IosActionSheetDark = KCDarkSheet
val IosCancelCardLight = KCLightSurface
val IosCancelCardDark = KCDarkSurface
val IosActionDividerLight = KCLightBorder
val IosActionDividerDark = KCDarkBorder

val IosDockBg = KCLightBg
val IosDockBorder = KCLightBorder
val IosMiniPlayerBgLight = KCLightSurface
val IosMiniPlayerBgDark = KCDarkSurface
val IosMiniPlayerBg = KCLightSurface
val IosMiniPlayerBorder = KCLightBorder
val IosSheetBg = KCDarkSheet
val IosGroupedBg = KCDarkSurface
val IosInsetDividerColor = KCDarkBorder
val IosSwitchOffTrack = KCDarkSwitchOff
val IosSwitchOffTrackLight = KCLightSwitchOff
val IosPlaybackAccent = KCBlue

// Legacy Theme Presets (mapped to unified palette)
val CyberCyanPrimary = KCBlue
val CyberCyanBackground = KCLightBg
val CyberCyanSurface = KCLightSurface
val CyberCyanSurfaceVariant = KCLightSurfaceElevated

val AmoledPrimary = KCBlue
val AmoledBackground = KCDarkBg
val AmoledSurface = KCDarkSurface
val AmoledCard = KCDarkSurface
val AmoledSurfaceVariant = KCDarkSurfaceElevated

val SunsetPrimary = KCBlue
val SunsetBackground = KCLightBg
val SunsetSurface = KCLightSurface
val SunsetSurfaceVariant = KCLightSurfaceElevated

val EmeraldPrimary = IosGreenLight
val EmeraldBackground = KCLightBg
val EmeraldSurface = KCLightSurface
val EmeraldSurfaceVariant = KCLightSurfaceElevated

val PurplePrimary = KCBlue
val PurpleBackground = KCLightBg
val PurpleSurface = KCLightSurface
val PurpleSurfaceVariant = KCLightSurfaceElevated

// Status / Badges
val HighResBadgeColor = KCBlue
val LiveBadgeColor = IosRedLight
val VisualizerGreen = IosGreenDark

// Light Mode Tokens
val KcLightBg = KCLightBg
val KcLightSurface = KCLightSheet
val KcLightCard = KCLightSurface
val KcLightCard2 = KCLightSurfaceElevated
val KcLightText = KCLightText
val KcLightMuted = KCLightMuted
val KcLightBorder = KCLightBorder
val KcLightOverlay = KCScrim

// Dark Mode Tokens
val KcDarkBg = KCDarkBg
val KcDarkSurface = KCDarkSheet
val KcDarkCard = KCDarkSurface
val KcDarkCard2 = KCDarkSurfaceElevated
val KcDarkText = KCDarkText
val KcDarkMuted = KCDarkMuted
val KcDarkBorder = KCDarkBorder
val KcDarkOverlay = KCScrim

// Legacy aliases kept for compatibility
val KcPurple = KCBlue
val KcPurpleLight = Color(0xFFEAF1FC)
val KcPurpleDark = KCBlue
val KcLightBackground = KcLightBg
val KcLightSurfaceVariant = KcLightCard2
val KcTextPrimaryLight = KcLightText
val KcTextSecondaryLight = KcLightMuted
val KcDarkBackground = KcDarkBg
val KcDarkSurfaceVariant = KcDarkCard2

val CrimsonAccent = IosRedLight
val CardDark = KcDarkCard
val CardTonalDark = KcDarkCard2
val MutedText = KcDarkMuted
