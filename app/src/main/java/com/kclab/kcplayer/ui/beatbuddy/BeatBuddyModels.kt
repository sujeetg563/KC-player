package com.kclab.kcplayer.ui.beatbuddy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class BeatBuddyCharacter(val key: String, val displayName: String) {
    DOG("DOG", "Dog"),
    CAT("CAT", "Cat"),
    ROBOT("ROBOT", "Robot");

    fun next(): BeatBuddyCharacter = entries[(ordinal + 1) % entries.size]

    fun previous(): BeatBuddyCharacter = entries[(ordinal - 1 + entries.size) % entries.size]

    fun theme(): BeatBuddyCharacterTheme = when (this) {
        DOG -> BeatBuddyCharacterTheme(
            primaryAccent = Color(0xFFF59E0B),      // Warm golden honey amber
            secondaryAccent = Color(0xFFFFCA64),    // Soft sunlit cream-gold
            onAccent = Color(0xFF1F1304),
            playButtonCornerDp = 32f                // Cozy plush circle
        )
        CAT -> BeatBuddyCharacterTheme(
            primaryAccent = Color(0xFFEC4899),      // Velvet rose-pink
            secondaryAccent = Color(0xFFC084FC),    // Soft lavender glow
            onAccent = Color.White,
            playButtonCornerDp = 24f                // Sleek feline squircle-pill
        )
        ROBOT -> BeatBuddyCharacterTheme(
            primaryAccent = Color(0xFF06B6D4),      // Electric cyan
            secondaryAccent = Color(0xFF38BDF8),    // Crisp holo-sky
            onAccent = Color(0xFF041A21),
            playButtonCornerDp = 16f                // Crisp beveled tech module
        )
    }

    companion object {
        fun fromKey(key: String?): BeatBuddyCharacter {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DOG
        }
    }
}

data class BeatBuddyCharacterTheme(
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val onAccent: Color,
    val playButtonCornerDp: Float
)

enum class BeatBuddyReaction {
    NONE,
    SPIN,
    WAVE,
    JUMP
}

/**
 * Distinct full-body dance routines automatically sequenced and crossfaded in real time
 * according to the song's rhythm, bass drops, vocal mids, and bright treble energy.
 */
enum class BeatBuddyDanceStyle {
    BOUNCE_STEP,
    ARM_WAVE_GROOVE,
    SIDE_SHUFFLE,
    CLAP_AND_SWING,
    DISCO_POINT,
    HAPPY_HOP_TWIST
}

data class BeatBuddyPalette(
    val accentColor: Color,
    val secondaryGlow: Color
)

/**
 * Damped full-body choreography state produced by [BeatBuddyAudioDriver] and consumed by [BeatBuddyGLRenderer].
 * Provides independent left/right arm gestures, visible stepping footwork, counter-tilted torso,
 * lagged head/ears, and 3-stage flowing tail follow-through.
 */
class BeatBuddyChoreographyState {
    var bass: Float = 0f
    var mid: Float = 0f
    var treble: Float = 0f
    var beatImpulse: Float = 0f
    var tempoFactor: Float = 1f
    var dancePhase: Float = 0f
    var idlePhase: Float = 0f
    var activeBlend: Float = 0f
    var reaction: BeatBuddyReaction = BeatBuddyReaction.NONE
    var reactionProgress: Float = 0f

    // Root body motion
    var bodyHopY: Float = 0f
    var hipSway: Float = 0f
    var hipTwist: Float = 0f
    var chestTilt: Float = 0f
    var chestPitch: Float = 0f
    var headLagNod: Float = 0f
    var headLagTilt: Float = 0f
    var headLagYaw: Float = 0f
    var earLagFlop: Float = 0f

    // Independent expressive arms (automatic varied hand moves synced to music)
    var leftArmSwing: Float = 0f
    var rightArmSwing: Float = 0f
    var leftArmLift: Float = 10f
    var rightArmLift: Float = 10f
    var leftArmInward: Float = 0f
    var rightArmInward: Float = 0f
    var leftElbowBend: Float = 24f
    var rightElbowBend: Float = 24f

    // Independent visible dance steps (footwork: lift, side-step, stride, knee bend, twist)
    var leftStepLift: Float = 0f
    var rightStepLift: Float = 0f
    var leftStepOutX: Float = 0f
    var rightStepOutX: Float = 0f
    var leftStepPitch: Float = 0f
    var rightStepPitch: Float = 0f
    var leftKneeBend: Float = 0f
    var rightKneeBend: Float = 0f
    var leftFootYaw: Float = 0f
    var rightFootYaw: Float = 0f

    // 3-stage cascaded flowing tail wave
    var tailLagBase: Float = 0f
    var tailLagMid: Float = 0f
    var tailLagTip: Float = 0f
}

suspend fun extractAlbumArtPalette(
    context: Context,
    artworkUri: String?,
    fallbackAccent: Color
): BeatBuddyPalette = withContext(Dispatchers.IO) {
    val defaultPalette = buildPaletteFromAccent(fallbackAccent)
    if (artworkUri.isNullOrBlank()) return@withContext defaultPalette

    val bitmap = loadSmallArtworkBitmap(context, artworkUri) ?: return@withContext defaultPalette
    try {
        val hsv = FloatArray(3)
        val hueBuckets = IntArray(12)
        val hueSatSums = FloatArray(12)
        val hueValSums = FloatArray(12)
        val hueExactSums = FloatArray(12)

        val stepX = (bitmap.width / 18).coerceAtLeast(1)
        val stepY = (bitmap.height / 18).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (AndroidColor.alpha(pixel) > 140) {
                    AndroidColor.colorToHSV(pixel, hsv)
                    val sat = hsv[1]
                    val value = hsv[2]
                    if (sat > 0.22f && value > 0.18f && value < 0.96f) {
                        val bucket = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                        val weight = (sat * sat * (0.5f + value)).coerceAtLeast(0.1f)
                        hueBuckets[bucket] += (weight * 100f).toInt().coerceAtLeast(1)
                        hueSatSums[bucket] += sat
                        hueValSums[bucket] += value
                        hueExactSums[bucket] += hsv[0]
                    }
                }
                x += stepX
            }
            y += stepY
        }

        var bestBucket = -1
        var bestScore = 0
        for (i in hueBuckets.indices) {
            if (hueBuckets[i] > bestScore) {
                bestScore = hueBuckets[i]
                bestBucket = i
            }
        }

        if (bestBucket < 0) return@withContext defaultPalette

        val sampleCount = (hueSatSums[bestBucket] / 0.5f).coerceAtLeast(1f)
        val dominantHue = (hueExactSums[bestBucket] / sampleCount).coerceIn(0f, 360f)
        val primaryHsv = floatArrayOf(
            dominantHue,
            0.78f,
            0.96f
        )
        val secondaryHsv = floatArrayOf(
            (dominantHue + 42f) % 360f,
            0.72f,
            0.92f
        )
        BeatBuddyPalette(
            accentColor = Color(AndroidColor.HSVToColor(primaryHsv)),
            secondaryGlow = Color(AndroidColor.HSVToColor(secondaryHsv))
        )
    } catch (_: Exception) {
        defaultPalette
    } finally {
        bitmap.recycle()
    }
}

fun buildPaletteFromAccent(accent: Color): BeatBuddyPalette {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(accent.toArgb(), hsv)
    val primary = Color(
        AndroidColor.HSVToColor(
            floatArrayOf(hsv[0], hsv[1].coerceIn(0.65f, 0.92f), hsv[2].coerceIn(0.84f, 1.0f))
        )
    )
    val secondary = Color(
        AndroidColor.HSVToColor(
            floatArrayOf((hsv[0] + 45f) % 360f, 0.72f, 0.92f)
        )
    )
    return BeatBuddyPalette(accentColor = primary, secondaryGlow = secondary)
}

private fun loadSmallArtworkBitmap(context: Context, uriString: String): Bitmap? {
    return try {
        val uri = Uri.parse(uriString)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openUriStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        if (maxDim <= 0) return null

        var sampleSize = 1
        while (maxDim / sampleSize > 64) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        openUriStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    } catch (_: Exception) {
        null
    }
}

private fun openUriStream(context: Context, uri: Uri) = when (uri.scheme?.lowercase()) {
    "content", "android.resource" -> context.contentResolver.openInputStream(uri)
    "file" -> uri.path?.let { File(it).takeIf { f -> f.exists() }?.inputStream() }
    null -> File(uri.toString()).takeIf { it.exists() }?.inputStream()
    else -> null
}
