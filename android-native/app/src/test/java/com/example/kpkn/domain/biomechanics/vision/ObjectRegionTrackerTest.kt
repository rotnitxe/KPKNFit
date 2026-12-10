package com.example.kpkn.domain.biomechanics.vision

import com.example.kpkn.domain.biomechanics.bar.BarSampleSource
import com.example.kpkn.domain.biomechanics.bar.PlateSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class ObjectRegionTrackerTest {
    private fun texturedPatchFrame(
        w: Int,
        h: Int,
        cx: Double,
        cy: Double,
        r: Double,
        occluded: Boolean = false,
    ): LumaFrame {
        val data = ByteArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val bg = 35 + ((x * 3 + y * 5) % 12)
                var luma = bg
                if (!occluded) {
                    val dx = x - cx
                    val dy = y - cy
                    if (hypot(dx, dy) <= r) {
                        val ring = if (abs(hypot(dx, dy) - 0.6 * r) < 4.0) 80 else 0
                        val checker = if (((x / 5) + (y / 5)) % 2 == 0) 95 else 25
                        luma = (110 + checker + ring).coerceIn(0, 255)
                    }
                }
                data[y * w + x] = luma.toByte()
            }
        }
        return LumaFrame(w, h, data)
    }

    @Test
    fun tracksMovingObjectThroughTranslationAndOcclusion() {
        val w = 320
        val h = 240
        val r = 24.0
        val seed = PlateSeed(0L, 100f, 120f, r.toFloat(), userConfirmed = false, autoVerified = true)
        val tracker = ObjectRegionTracker(seed, fps = 30f)

        val nccErrors = ArrayList<Double>()
        var occludedSampleSource: BarSampleSource? = null
        var recoveredAfterOcclusion = false

        for (i in 0..24) {
            val tUs = i * 33_333L
            val cx = 100.0 + i * 3.2
            val cy = 120.0 + (i % 5) * 0.5
            val occluded = i in 12..14
            val frame = texturedPatchFrame(w, h, cx, cy, r, occluded = occluded)
            val prior = if (occluded) (cx.toFloat() to cy.toFloat()) else null
            val sample = tracker.track(frame, tUs, prior)
            assertTrue("pos finita en frame $i", sample.cx.isFinite() && sample.cy.isFinite())
            if (i == 13) occludedSampleSource = sample.source
            if (!occluded && sample.source == BarSampleSource.NCC) {
                nccErrors.add(hypot(sample.cx - cx, sample.cy - cy))
                if (i >= 16) recoveredAfterOcclusion = true
            }
        }

        assertTrue("debe rastrear mayoría por NCC (${nccErrors.size})", nccErrors.size >= 18)
        assertTrue("error medio NCC <= 3px (${nccErrors.average()})", nccErrors.average() <= 3.0)
        assertEquals(BarSampleSource.POSE_PRIOR, occludedSampleSource)
        assertTrue("debe re-enganchar tras oclusión", recoveredAfterOcclusion)
    }
}
