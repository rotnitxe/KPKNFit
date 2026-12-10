package com.example.kpkn.domain.workout

import com.example.kpkn.data.models.CompletedSet
import com.example.kpkn.data.models.PlannedRomTarget
import com.example.kpkn.data.models.RomScaleMode
import kotlin.math.roundToInt

/**
 * Pure domain catalog and formatting helpers for programmable ROM targets (#13).
 * No `android.*` imports.
 */
object RomTargetCatalog {
    data class QualitativePreset(val label: String, val approxPercent: Int)

    val qualitativePresets: List<QualitativePreset> = listOf(
        QualitativePreset("Parcial corto", 35),
        QualitativePreset("Media repetición", 55),
        QualitativePreset("Hasta la paralela", 75),
        QualitativePreset("Rompiendo paralela", 90),
        QualitativePreset("Completo / Profundo", 100),
    )

    fun defaultForMode(mode: RomScaleMode): PlannedRomTarget = when (mode) {
        RomScaleMode.DEGREES -> PlannedRomTarget(mode = RomScaleMode.DEGREES, numericValue = 90)
        RomScaleMode.QUALITATIVE -> PlannedRomTarget(
            mode = RomScaleMode.QUALITATIVE,
            numericValue = 2,
            label = qualitativePresets[2].label,
        )
        RomScaleMode.SCALE_1_10 -> PlannedRomTarget(mode = RomScaleMode.SCALE_1_10, numericValue = 8)
        RomScaleMode.PERCENT -> PlannedRomTarget(mode = RomScaleMode.PERCENT, numericValue = 100)
    }

    fun format(target: PlannedRomTarget): String = when (target.mode) {
        RomScaleMode.DEGREES -> "${(target.numericValue ?: 90).coerceIn(15, 180)}°"
        RomScaleMode.QUALITATIVE -> {
            val custom = target.label?.takeIf { it.isNotBlank() }
            if (custom != null) custom
            else qualitativePresets[(target.numericValue ?: 2).coerceIn(0, qualitativePresets.lastIndex)].label
        }
        RomScaleMode.SCALE_1_10 -> "${(target.numericValue ?: 8).coerceIn(1, 10)}/10"
        RomScaleMode.PERCENT -> "${(target.numericValue ?: LiveRom.MAX).coerceIn(LiveRom.MIN, LiveRom.MAX)}%"
    }

    fun toApproxPercent(target: PlannedRomTarget): Int = when (target.mode) {
        RomScaleMode.DEGREES -> (((target.numericValue ?: 90).coerceIn(15, 180) / 140f) * 100f).roundToInt().coerceIn(LiveRom.MIN, LiveRom.MAX)
        RomScaleMode.QUALITATIVE -> {
            val idx = target.numericValue?.coerceIn(0, qualitativePresets.lastIndex)
            val matched = idx?.let { qualitativePresets[it] }
                ?: qualitativePresets.firstOrNull { it.label.equals(target.label, ignoreCase = true) }
            matched?.approxPercent ?: 80
        }
        RomScaleMode.SCALE_1_10 -> ((target.numericValue ?: 8).coerceIn(1, 10) * 10).coerceIn(LiveRom.MIN, LiveRom.MAX)
        RomScaleMode.PERCENT -> (target.numericValue ?: LiveRom.MAX).coerceIn(LiveRom.MIN, LiveRom.MAX)
    }

    fun sliderFraction(target: PlannedRomTarget): Float = when (target.mode) {
        RomScaleMode.DEGREES -> (((target.numericValue ?: 90).coerceIn(15, 180) - 15f) / 165f).coerceIn(0f, 1f)
        RomScaleMode.QUALITATIVE -> {
            val idx = (target.numericValue ?: qualitativePresets.indexOfFirst {
                it.label.equals(target.label, ignoreCase = true)
            }.takeIf { it >= 0 } ?: 2).coerceIn(0, qualitativePresets.lastIndex)
            idx.toFloat() / qualitativePresets.lastIndex.toFloat()
        }
        RomScaleMode.SCALE_1_10 -> (((target.numericValue ?: 8).coerceIn(1, 10) - 1f) / 9f).coerceIn(0f, 1f)
        RomScaleMode.PERCENT -> LiveRom.fraction(target.numericValue ?: LiveRom.MAX)
    }

    fun fromFraction(mode: RomScaleMode, fraction: Float): PlannedRomTarget {
        val f = fraction.coerceIn(0f, 1f)
        return when (mode) {
            RomScaleMode.DEGREES -> {
                val snapped = (((15f + f * 165f) / 5f).roundToInt() * 5).coerceIn(15, 180)
                PlannedRomTarget(mode = RomScaleMode.DEGREES, numericValue = snapped)
            }
            RomScaleMode.QUALITATIVE -> {
                val idx = (f * qualitativePresets.lastIndex).roundToInt().coerceIn(0, qualitativePresets.lastIndex)
                PlannedRomTarget(
                    mode = RomScaleMode.QUALITATIVE,
                    numericValue = idx,
                    label = qualitativePresets[idx].label,
                )
            }
            RomScaleMode.SCALE_1_10 -> {
                val scale = (1f + f * 9f).roundToInt().coerceIn(1, 10)
                PlannedRomTarget(mode = RomScaleMode.SCALE_1_10, numericValue = scale)
            }
            RomScaleMode.PERCENT -> {
                val pct = LiveRom.snap(LiveRom.MIN + f * (LiveRom.MAX - LiveRom.MIN))
                PlannedRomTarget(mode = RomScaleMode.PERCENT, numericValue = pct)
            }
        }
    }
}

/** Etiqueta de ROM registrada para historial, resúmenes y tarjeta en vivo. */
fun CompletedSet.displayRomLabel(): String? =
    recordedRomTarget?.let { RomTargetCatalog.format(it) }
        ?: rom?.let { "${it.coerceIn(0, 100)}%" }

/** Porcentaje equivalente (10..100) para métricas y gráficos de progreso de ROM. */
fun CompletedSet.effectiveRomPercent(): Int? =
    recordedRomTarget?.let { RomTargetCatalog.toApproxPercent(it).coerceIn(LiveRom.MIN, LiveRom.MAX) }
        ?: rom?.coerceIn(LiveRom.MIN, LiveRom.MAX)
