package com.example.kpkn.domain.biomechanics.vision

import com.example.kpkn.domain.biomechanics.bar.BarSample
import com.example.kpkn.domain.biomechanics.bar.BarSampleSource
import com.example.kpkn.domain.biomechanics.bar.PlateSeed
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Rastreador puro Kotlin para seguir cualquier objeto/implemento marcado por el usuario (agarre de polea,
 * carro de prensa/hack, pila de placas o mancuerna) mediante plantilla NCC + filtro de Kalman de velocidad constante.
 */
class ObjectRegionTracker(
    private val seed: PlateSeed,
    @Suppress("UNUSED_PARAMETER") fps: Float,
    private val minPeak: Double = 0.55,
    private val secondPeakRatio: Double = 0.90,
    private val maxStepPerSecRadii: Double = 14.0,
) {
    private val cfg = PlateTrackerConfig(
        nccMinPeak = minPeak,
        nccSecondPeakRatio = secondPeakRatio,
        nccTemplateRadii = 2.0,
    )
    private val ncc = Ncc(cfg)
    private val kf = ConstantVelocityKalman()
    private val halfBox = max(12.0, seed.r.toDouble())
    private var initialized = false
    private var lastTUs = seed.tUs
    private var lastMeasUs = seed.tUs
    private var lastAcceptedX = seed.cx.toDouble()
    private var lastAcceptedY = seed.cy.toDouble()

    /** Reinicia la posición/plantilla desde el primer fotograma recibido en la dirección de seguimiento. */
    fun track(frame: LumaFrame, tUs: Long, priorPx: Pair<Float, Float>? = null): BarSample {
        if (!initialized) {
            initialized = true
            lastTUs = tUs
            lastMeasUs = tUs
            lastAcceptedX = seed.cx.toDouble()
            lastAcceptedY = seed.cy.toDouble()
            kf.reset(lastAcceptedX, lastAcceptedY, 0.0, 0.0, max(2.0, 0.1 * halfBox), 6.0 * halfBox)
            ncc.capture(frame, lastAcceptedX, lastAcceptedY, halfBox)
            val q = if (ncc.hasTemplate) 1.0f else 0.2f
            val src = if (ncc.hasTemplate) BarSampleSource.NCC else BarSampleSource.PREDICTED
            return BarSample(tUs, seed.cx, seed.cy, seed.r, 1.0f, q, src)
        }

        val dt = ((tUs - lastTUs) / MICROS).coerceIn(-2.0, 2.0)
        lastTUs = tUs
        kf.predict(dt, 18.0 * halfBox)

        val searchHalf = min(5.5 * halfBox, max(1.8 * halfBox, 1.8 * halfBox + 3.0 * kf.positionSigma))
        if (ncc.hasTemplate && ncc.match(frame, kf.x, kf.y, searchHalf, halfBox)) {
            val peak = ncc.peak
            val unambiguous = ncc.second < secondPeakRatio * peak
            val dtMeas = abs(tUs - lastMeasUs) / MICROS
            val jumpLimit = max(2.0 * halfBox, maxStepPerSecRadii * halfBox * max(dtMeas, 0.033))
            val dist = hypot(ncc.centerX - lastAcceptedX, ncc.centerY - lastAcceptedY)
            if (peak >= minPeak && unambiguous && dist <= jumpLimit) {
                val sigma = max(1.0, 0.08 * halfBox * (1.3 - peak))
                kf.update(ncc.centerX, ncc.centerY, sigma)
                lastMeasUs = tUs
                lastAcceptedX = ncc.centerX
                lastAcceptedY = ncc.centerY
                return BarSample(
                    tUs = tUs,
                    cx = ncc.centerX.toFloat(),
                    cy = ncc.centerY.toFloat(),
                    r = halfBox.toFloat(),
                    axisRatio = 1.0f,
                    quality = peak.toFloat().coerceIn(0f, 1f),
                    source = BarSampleSource.NCC,
                )
            }
        }

        if (priorPx != null && priorPx.first.isFinite() && priorPx.second.isFinite()) {
            kf.update(priorPx.first.toDouble(), priorPx.second.toDouble(), 0.35 * halfBox)
            return BarSample(tUs, kf.x.toFloat(), kf.y.toFloat(), halfBox.toFloat(), 1.0f, 0.25f, BarSampleSource.POSE_PRIOR)
        }

        return BarSample(tUs, kf.x.toFloat(), kf.y.toFloat(), halfBox.toFloat(), 1.0f, 0.1f, BarSampleSource.PREDICTED)
    }

    private companion object {
        const val MICROS = 1_000_000.0
    }
}
