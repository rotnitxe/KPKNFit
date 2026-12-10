package com.example.kpkn.domain.biomechanics.metrics

import com.example.kpkn.domain.biomechanics.kinematics.Side
import com.example.kpkn.domain.biomechanics.kinematics.ViewKind
import com.example.kpkn.domain.biomechanics.pose.PoseLandmark
import com.example.kpkn.domain.biomechanics.profiles.AnalysisProfileId
import com.example.kpkn.domain.biomechanics.profiles.RomAngle
import com.example.kpkn.domain.biomechanics.reps.RepCycle

/**
 * ROM de una serie (§7). [perRepDeg] va por posición de ciclo (`MetricContext.cycles`) y vale NaN donde no hay dato. Las
 * cifras de la serie salen de las repeticiones FULL: [sdDeg] necesita 2, y [trendDeg] y [slopeDegPerRep], al menos
 * `MetricsTuning.romTrendMinFull`.
 *
 * [source] indica si el ángulo proviene de imagen 2D corregida o de 3D «world» aproximado en vistas oblicuas.
 * [perRepVerticalCm], [perRepVerticalPct] y [verticalMeanCm] miden la excursión vertical del punto de barra.
 */
class RomSummary(
    val available: Boolean,
    val perRepDeg: DoubleArray,
    val meanDeg: Double?,
    val sdDeg: Double?,
    val cvPct: Double?,
    val trendDeg: Double?,
    val slopeDegPerRep: Double?,
    val source: RomSource? = null,
    val perRepVerticalCm: DoubleArray = DoubleArray(0),
    val perRepVerticalPct: DoubleArray = DoubleArray(0),
    val verticalMeanCm: Double? = null,
)

/**
 * ROM por repetición y por serie (§7, «ROM»).
 *
 * - **Por repetición:** el rango del ángulo del perfil (`JointAngleSeries`, a 5 Hz) durante la repetición, usando
 *   el suavizado ligero de [MetricsTuning.extremumWindowS] para no aplanar los picos en repeticiones rápidas.
 * - **Por serie:** media, DE, CV y tendencia de las FULL.
 * - **Disponibilidad:** 2D en las vistas métricas del perfil (o RAISE en cualquiera); en vistas `OBLIQUE` o `FRONT`
 *   para rodilla/cadera/codo usa respaldo 3D «world» marcado como [RomSource.WORLD_3D_APPROX].
 */
object RomMetrics {
    fun compute(ctx: MetricContext, calibration: PathCalibration? = null): RomSummary {
        val cycles = ctx.cycles
        val perRep = DoubleArray(cycles.size) { Double.NaN }
        val perRepVertCm = DoubleArray(cycles.size) { Double.NaN }
        val perRepVertPct = DoubleArray(cycles.size) { Double.NaN }
        val verticalMeanCm = computeVerticalBarRom(ctx, calibration, perRepVertCm, perRepVertPct)
        val none = RomSummary(
            available = false,
            perRepDeg = perRep,
            meanDeg = null,
            sdDeg = null,
            cvPct = null,
            trendDeg = null,
            slopeDegPerRep = null,
            source = null,
            perRepVerticalCm = perRepVertCm,
            perRepVerticalPct = perRepVertPct,
            verticalMeanCm = verticalMeanCm,
        )
        val angle = ctx.profile.romAngle ?: return none
        if (cycles.isEmpty() || !ctx.geometryOk) return none

        val use2d = angle == RomAngle.ARM_ELEVATION || ctx.metricViewOk
        val supportsWorld3d = !use2d &&
            angle in setOf(RomAngle.KNEE, RomAngle.HIP, RomAngle.ELBOW) &&
            ctx.view == ViewKind.OBLIQUE &&
            ctx.profile.metricViews.isNotEmpty()
        if (!use2d && !supportsWorld3d) return none

        val romSource = if (use2d) RomSource.IMAGE_2D else RomSource.WORLD_3D_APPROX
        val tuning = ctx.tuning
        val smoothed = HashMap<Side, DoubleArray>()
        val missing = HashSet<Side>()
        fun smoothedOf(side: Side): DoubleArray? {
            smoothed[side]?.let { return it }
            if (side in missing) return null
            val built = if (use2d) {
                JointAngleSeries.build(ctx.prepared, angle, side, tuning)
            } else {
                JointAngleSeries.buildWorld3d(ctx.prepared, angle, side, tuning)
            }
            val sm = built?.let { SeriesMath.movingAverage(it.v, ctx.extremumHalf) }
            if (sm == null) missing.add(side) else smoothed[side] = sm
            return sm
        }
        val front = if (usesFrontLeg(ctx)) frontLegSeries(ctx) else null

        for ((k, cycle) in cycles.withIndex()) {
            val side = sideOf(ctx, cycle, front) ?: continue
            val sm = smoothedOf(side) ?: continue
            val window = ctx.repWindow(cycle, tuning.metrics.repWindowMarginS) ?: continue
            if (SeriesMath.validFraction(sm, window.first, window.last) < tuning.metrics.minWindowValidFraction) continue
            val high = SeriesMath.maxIn(sm, window.first, window.last)
            val low = SeriesMath.minIn(sm, window.first, window.last)
            if (!high.isNaN() && !low.isNaN()) perRep[k] = high - low
        }

        val fullRoms = ArrayList<Double>()
        for ((k, cycle) in cycles.withIndex()) {
            if (cycle.kind == RepKind.FULL && !perRep[k].isNaN()) fullRoms.add(perRep[k])
        }
        val available = perRep.any { !it.isNaN() }
        if (fullRoms.isEmpty()) {
            return RomSummary(
                available = available,
                perRepDeg = perRep,
                meanDeg = null,
                sdDeg = null,
                cvPct = null,
                trendDeg = null,
                slopeDegPerRep = null,
                source = if (available) romSource else null,
                perRepVerticalCm = perRepVertCm,
                perRepVerticalPct = perRepVertPct,
                verticalMeanCm = verticalMeanCm,
            )
        }

        val mean = fullRoms.average()
        val sd = SeriesMath.sampleSd(fullRoms)
        val cv = if (mean > 0.0 && !sd.isNaN()) sd / mean * 100.0 else Double.NaN
        val hasTrend = fullRoms.size >= tuning.metrics.romTrendMinFull
        val trend = if (hasTrend) fullRoms.takeLast(TREND_REPS).average() - fullRoms.take(TREND_REPS).average() else Double.NaN
        val slope = if (hasTrend) SeriesMath.olsSlope(fullRoms) else Double.NaN
        return RomSummary(
            available = available,
            perRepDeg = perRep,
            meanDeg = SeriesMath.finiteOrNull(mean),
            sdDeg = SeriesMath.finiteOrNull(sd),
            cvPct = SeriesMath.finiteOrNull(cv),
            trendDeg = SeriesMath.finiteOrNull(trend),
            slopeDegPerRep = SeriesMath.finiteOrNull(slope),
            source = romSource,
            perRepVerticalCm = perRepVertCm,
            perRepVerticalPct = perRepVertPct,
            verticalMeanCm = verticalMeanCm,
        )
    }

    private fun computeVerticalBarRom(
        ctx: MetricContext,
        calibration: PathCalibration?,
        perRepCmOut: DoubleArray,
        perRepPctOut: DoubleArray,
    ): Double? {
        val barY = ctx.barYSmooth ?: return null
        val cycles = ctx.cycles
        if (cycles.isEmpty()) return null
        val excursionsBh = DoubleArray(cycles.size) { Double.NaN }
        var refFullMax = 0.0
        for ((k, cycle) in cycles.withIndex()) {
            val w = ctx.repWindow(cycle, 0.0) ?: continue
            if (SeriesMath.validFraction(barY, w.first, w.last) < ctx.tuning.metrics.minWindowValidFraction) continue
            val high = SeriesMath.maxIn(barY, w.first, w.last)
            val low = SeriesMath.minIn(barY, w.first, w.last)
            if (high.isNaN() || low.isNaN()) continue
            val exc = high - low
            if (exc > 0.0) {
                excursionsBh[k] = exc
                if (cycle.kind == RepKind.FULL && exc > refFullMax) refFullMax = exc
            }
        }
        val ref = if (refFullMax > 0.0) refFullMax else excursionsBh.filter { !it.isNaN() }.maxOrNull() ?: return null
        val s = ctx.bodyHeightFh
        val cmPerBhV = if (calibration != null && s != null && s > 0.0) {
            s * calibration.frameHeightPx * calibration.metersPerPxV * 100.0
        } else Double.NaN
        val fullCms = ArrayList<Double>()
        for (k in cycles.indices) {
            val exc = excursionsBh[k]
            if (exc.isNaN()) continue
            perRepPctOut[k] = (exc / ref * 100.0).coerceIn(0.0, 200.0)
            if (!cmPerBhV.isNaN()) {
                val cm = exc * cmPerBhV
                perRepCmOut[k] = cm
                if (cycles[k].kind == RepKind.FULL) fullCms.add(cm)
            }
        }
        return if (fullCms.isEmpty()) null else SeriesMath.finiteOrNull(fullCms.average())
    }

    /** La tendencia compara las medias de las [TREND_REPS] últimas y las [TREND_REPS] primeras FULL. */
    private const val TREND_REPS = 2

    /** Zancada y subida al cajón: la rodilla que se mide es la delantera (§5). */
    private fun usesFrontLeg(ctx: MetricContext): Boolean =
        ctx.profile.id == AnalysisProfileId.LUNGE || ctx.profile.id == AnalysisProfileId.STEP_UP

    /**
     * Lado cuyo ángulo se mide en [cycle]: en zancada y subida al cajón, el del tobillo adelantado (según la orientación f) en
     * el giro; en los demás, el lado del ciclo (conteo por lado), el único lado fiable o el cercano a la cámara.
     */
    private fun sideOf(ctx: MetricContext, cycle: RepCycle, front: MetricSeries?): Side? {
        if (front != null) {
            val ph = ctx.phasesOf(cycle)
            val v = if (ph != null) {
                front.valueAt((ph.turnStartUs + ph.turnEndUs) / 2)
            } else {
                front.v.getOrElse(cycle.peak) { Double.NaN }
            }
            if (!v.isNaN()) return if (v >= 0.0) Side.LEFT else Side.RIGHT
        }
        return ctx.workSideOf(cycle)
    }

    /** f·(X_tobillo izquierdo − X_tobillo derecho): positivo si el pie izquierdo va por delante de donde mira el atleta. */
    private fun frontLegSeries(ctx: MetricContext): MetricSeries {
        val geo = ctx.prepared.geo
        val f = ctx.facing.toDouble()
        val raw = DoubleArray(ctx.prepared.track.frames.size) { Double.NaN }
        for (i in raw.indices) {
            val l = geo.point(i, PoseLandmark.LEFT_ANKLE, weak = true) ?: continue
            val r = geo.point(i, PoseLandmark.RIGHT_ANKLE, weak = true) ?: continue
            raw[i] = f * (l.x - r.x)
        }
        return MetricSeriesBuilder.fromFrames(ctx.prepared, raw, ctx.tuning)
    }
}
