package com.example.kpkn.domain.biomechanics.kinematics

import com.example.kpkn.domain.biomechanics.pose.PoseLandmark
import com.example.kpkn.domain.biomechanics.signal.RobustStats
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Segmento del que sale la escala corporal. */
enum class ScaleSegment { LEG, TRUNK, ARM }

/**
 * Escala corporal S (§4, punto 13): la altura corporal en unidades FH, `bodyHeightFh`, deducida del segmento más
 * estable. `segmentLengthFh` es L̂ (P90 de su longitud 2D) y `robustCv` su coeficiente de variación robusto.
 */
data class BodyScale(val bodyHeightFh: Double, val segment: ScaleSegment, val segmentLengthFh: Double, val robustCv: Double)

/** Estima la escala corporal con las proporciones de Drillis–Contini. */
object BodyScaleEstimator {
    /** Fracción de la altura que mide cada segmento (Drillis–Contini): pierna 0,491·H, tronco 0,288·H, brazo 0,332·H. */
    fun ratio(segment: ScaleSegment): Double = when (segment) {
        ScaleSegment.LEG -> 0.491
        ScaleSegment.TRUNK -> 0.288
        ScaleSegment.ARM -> 0.332
    }

    /** Fracción mínima de fotogramas de la ventana en los que el segmento debe medirse. */
    const val MIN_VALID_FRACTION = 0.60

    /** Diferencia de CV por debajo de la cual dos candidatos se consideran igual de estables (0,2 puntos). */
    const val TIE_CV = 0.002

    private const val UPPER_ARM_RATIO = 0.186
    private const val FALLBACK_MIN_VALID_FRACTION = 0.50
    private const val FALLBACK_MAX_CV = 0.25
    private const val DEFAULT_REFERENCE_HEIGHT_M = 1.75
    private const val WORLD_HOMOLOGY_MIN_FRAMES = 5
    private const val MIN_WORLD_SEGMENT_M = 0.12

    /**
     * L̂ = P90 de la longitud 2D de cada candidato (pierna = muslo + pierna baja, tronco = hombro–cadera, brazo =
     * brazo + antebrazo; los seis, lado izquierdo y derecho); se elige el de menor CV robusto (MAD/mediana) entre
     * los que se miden en ≥ 60 % de los fotogramas de [frames]; S = L̂/ratio. Un CV que mejora menos de [TIE_CV] es un
     * empate y gana el orden pierna, tronco y brazo (el más largo pesa menos el ruido).
     *
     * Si ningún segmento fuerte supera el 60 %, aplica respaldos controlados para tumbado/oclusión parcial (banca):
     * 1) tronco o brazo superior con visibilidad débil en ≥ 50 % y CV < 0,25;
     * 2) homología 2D/3D con landmarks «world» en ≥ 5 fotogramas.
     * `null` si ninguno cumple.
     */
    fun estimate(geo: FrameGeometry, frames: IntRange): BodyScale? {
        val first = max(frames.first, 0)
        val last = min(frames.last, geo.frameCount - 1)
        if (last < first) return null
        val n = last - first + 1
        val lengths = DoubleArray(n)
        var best: BodyScale? = null
        for (segment in ScaleSegment.entries) {
            for (side in Side.entries) {
                var valid = 0
                for (k in 0 until n) {
                    val len = segmentLength(geo, first + k, segment, side, weak = false)
                    lengths[k] = len
                    if (!len.isNaN()) valid++
                }
                if (valid < 3 || valid < MIN_VALID_FRACTION * n) continue
                val cv = RobustStats.cv(lengths)
                if (cv.isNaN()) continue
                val current = best
                // Solo gana un candidato posterior si es CLARAMENTE más estable (el orden pierna, tronco, brazo desempata).
                if (current != null && cv >= current.robustCv - TIE_CV) continue
                val lHat = RobustStats.percentile(lengths, 90.0)
                if (!(lHat > 0.0)) continue
                best = BodyScale(lHat / ratio(segment), segment, lHat, cv)
            }
        }
        if (best != null) return best

        // Respaldo 1: tronco o brazo superior con puntos débiles (banca / oclusión de muñecas o piernas).
        var weakBest: BodyScale? = null
        val weakCandidates = listOf(
            Triple(ScaleSegment.TRUNK, ratio(ScaleSegment.TRUNK)) { i: Int, side: Side ->
                geo.distance(i, side.shoulder(), side.hip(), weak = true)
            },
            Triple(ScaleSegment.ARM, UPPER_ARM_RATIO) { i: Int, side: Side ->
                geo.distance(i, side.shoulder(), side.elbow(), weak = true)
            },
        )
        for ((segment, segRatio, measure) in weakCandidates) {
            for (side in Side.entries) {
                var valid = 0
                for (k in 0 until n) {
                    val len = measure(first + k, side)
                    lengths[k] = len
                    if (!len.isNaN()) valid++
                }
                if (valid < 3 || valid < FALLBACK_MIN_VALID_FRACTION * n) continue
                val cv = RobustStats.cv(lengths)
                if (cv.isNaN() || cv >= FALLBACK_MAX_CV) continue
                val current = weakBest
                if (current != null && cv >= current.robustCv - TIE_CV) continue
                val lHat = RobustStats.percentile(lengths, 90.0)
                if (!(lHat > 0.0)) continue
                weakBest = BodyScale(lHat / segRatio, segment, lHat, cv)
            }
        }
        if (weakBest != null) return weakBest

        // Respaldo 2: homología métrica 2D_FH / 3D_world en segmentos del torso/brazo superior.
        return estimateWorldHomology(geo, first, last)
    }

    private fun estimateWorldHomology(geo: FrameGeometry, first: Int, last: Int): BodyScale? {
        val frames = geo.track.frames
        val n = last - first + 1
        val ratios = DoubleArray(n)
        var best: BodyScale? = null
        val pairs = listOf(
            ScaleSegment.TRUNK to { s: Side -> s.shoulder() to s.hip() },
            ScaleSegment.ARM to { s: Side -> s.shoulder() to s.elbow() },
        )
        for ((segment, pairFn) in pairs) {
            for (side in Side.entries) {
                val (a, b) = pairFn(side)
                var valid = 0
                for (k in 0 until n) {
                    val i = first + k
                    val d2d = geo.distance(i, a, b, weak = true)
                    val f = frames[i]
                    val wa = f.world(a)
                    val wb = f.world(b)
                    val r = if (!d2d.isNaN() && wa != null && wb != null) {
                        val dx = (wa.x - wb.x).toDouble()
                        val dy = (wa.y - wb.y).toDouble()
                        val dz = (wa.z - wb.z).toDouble()
                        val d3d = sqrt(dx * dx + dy * dy + dz * dz)
                        if (d3d >= MIN_WORLD_SEGMENT_M) d2d / d3d else Double.NaN
                    } else Double.NaN
                    ratios[k] = r
                    if (!r.isNaN()) valid++
                }
                if (valid < WORLD_HOMOLOGY_MIN_FRAMES || valid < MIN_VALID_FRACTION * n) continue
                val cv = RobustStats.cv(ratios)
                if (cv.isNaN() || cv >= FALLBACK_MAX_CV) continue
                val medRatio = RobustStats.median(ratios)
                if (!(medRatio > 0.0) || !medRatio.isFinite()) continue
                val current = best
                if (current != null && cv >= current.robustCv - TIE_CV) continue
                val bodyHeightFh = medRatio * DEFAULT_REFERENCE_HEIGHT_M
                best = BodyScale(bodyHeightFh, segment, bodyHeightFh * ratio(segment), cv)
            }
        }
        return best
    }

    /** Longitud 2D (FH) del segmento en el fotograma [i], o NaN si falta alguno de sus puntos. */
    private fun segmentLength(geo: FrameGeometry, i: Int, segment: ScaleSegment, side: Side, weak: Boolean): Double = when (segment) {
        ScaleSegment.LEG -> chain(
            geo.distance(i, side.hip(), side.knee(), weak),
            geo.distance(i, side.knee(), side.ankle(), weak),
        )
        ScaleSegment.TRUNK -> geo.distance(i, side.shoulder(), side.hip(), weak)
        ScaleSegment.ARM -> chain(
            geo.distance(i, side.shoulder(), side.elbow(), weak),
            geo.distance(i, side.elbow(), side.wrist(), weak),
        )
    }

    private fun chain(a: Double, b: Double): Double = if (a.isNaN() || b.isNaN()) Double.NaN else a + b
}
