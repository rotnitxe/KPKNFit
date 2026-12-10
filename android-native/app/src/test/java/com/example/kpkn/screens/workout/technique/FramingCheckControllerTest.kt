package com.example.kpkn.screens.workout.technique

import android.graphics.Bitmap
import com.example.kpkn.data.media.pose.DetectedPose
import com.example.kpkn.domain.biomechanics.pose.PoseEngineInfo
import com.example.kpkn.data.media.pose.PoseEstimator
import com.example.kpkn.data.media.pose.RgbaFrame
import com.example.kpkn.domain.biomechanics.framing.FramingCheckStatus
import com.example.kpkn.domain.biomechanics.framing.FramingSpec
import com.example.kpkn.domain.biomechanics.kinematics.ViewKind
import com.example.kpkn.domain.biomechanics.pose.LandmarkSample
import com.example.kpkn.domain.biomechanics.pose.PoseLandmark
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import com.example.kpkn.domain.biomechanics.testing.SynthCamera
import com.example.kpkn.domain.biomechanics.vision.SampledPath
import com.example.kpkn.domain.biomechanics.vision.SceneOptions
import com.example.kpkn.domain.biomechanics.vision.SyntheticPlateFrames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FramingCheckControllerTest {

    private val sideSpec = FramingSpec(
        preferredViews = setOf(ViewKind.SIDE),
        needsPlate = false,
        needsFeet = true,
        needsFace = true,
    )

    private fun createGoodPose(): DetectedPose {
        val samples = MutableList(33) { LandmarkSample(Float.NaN, Float.NaN, 0f, 0f, 0f) }

        fun p(x: Float, y: Float, vis: Float = 0.95f) = LandmarkSample(x, y, 0f, vis, 0.99f)

        // Atleta de pie y de lado ocupando ~78 % del alto (top 0.12, foot 0.90)
        samples[PoseLandmark.NOSE.mp] = p(0.52f, 0.12f)
        samples[PoseLandmark.LEFT_EAR.mp] = p(0.50f, 0.13f)
        samples[PoseLandmark.RIGHT_EAR.mp] = p(0.50f, 0.13f)
        samples[PoseLandmark.LEFT_SHOULDER.mp] = p(0.51f, 0.28f)
        samples[PoseLandmark.RIGHT_SHOULDER.mp] = p(0.49f, 0.28f)
        samples[PoseLandmark.LEFT_HIP.mp] = p(0.51f, 0.52f)
        samples[PoseLandmark.RIGHT_HIP.mp] = p(0.49f, 0.52f)
        samples[PoseLandmark.LEFT_KNEE.mp] = p(0.53f, 0.72f)
        samples[PoseLandmark.RIGHT_KNEE.mp] = p(0.47f, 0.72f)
        samples[PoseLandmark.LEFT_ANKLE.mp] = p(0.50f, 0.88f)
        samples[PoseLandmark.RIGHT_ANKLE.mp] = p(0.50f, 0.88f)
        samples[PoseLandmark.LEFT_HEEL.mp] = p(0.48f, 0.90f)
        samples[PoseLandmark.RIGHT_HEEL.mp] = p(0.48f, 0.90f)
        samples[PoseLandmark.LEFT_FOOT_INDEX.mp] = p(0.56f, 0.90f)
        samples[PoseLandmark.RIGHT_FOOT_INDEX.mp] = p(0.56f, 0.90f)

        return DetectedPose(image = samples, world = emptyList())
    }

    private class FakePoseEstimator(private val result: List<DetectedPose>) : PoseEstimator {
        override val engine: PoseEngineInfo = PoseEngineInfo("fake", "test", "CPU")
        override fun estimate(frame: RgbaFrame, timestampMs: Long): List<DetectedPose> = result
        override fun close() {}
    }

    private class ThrowingPoseEstimator : PoseEstimator {
        override val engine: PoseEngineInfo = PoseEngineInfo("fake", "test", "CPU")
        override fun estimate(frame: RgbaFrame, timestampMs: Long): List<DetectedPose> =
            throw IllegalStateException("estimator failed")
        override fun close() {}
    }

    private class BlockingPoseEstimator(
        private val entered: CountDownLatch,
        private val release: CountDownLatch,
        private val result: List<DetectedPose>,
    ) : PoseEstimator {
        override val engine: PoseEngineInfo = PoseEngineInfo("fake", "test", "CPU")
        override fun estimate(frame: RgbaFrame, timestampMs: Long): List<DetectedPose> {
            entered.countDown()
            check(release.await(3, TimeUnit.SECONDS)) { "el test no liberó la inferencia" }
            return result
        }
        override fun close() {}
    }

    @Test
    fun framingCheckThreeOkStreakProducesOkVerdict() = runTest {
        val testScope = TestScope(testScheduler)
        val fakeEstimator = FakePoseEstimator(listOf(createGoodPose()))

        val controller = FramingCheckController(
            scope = testScope,
            spec = sideSpec,
            gravityRollProvider = { 0f },
            externalEstimator = fakeEstimator,
        )

        val testBitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)

        try {
            assertEquals("Antes de evaluar debe estar comprobando", FramingCheckStatus.CHECKING, controller.status.value)

            // Evaluación 1: sin problemas, racha 1 < 3 -> ok = false
            val v1 = controller.processBitmap(testBitmap)
            assertTrue("v1 no debería tener problemas", v1.issues.isEmpty())
            assertFalse("1er OK aún no debe poner ok=true", v1.ok)
            assertEquals(FramingCheckStatus.EVALUATED, controller.status.value)

            // Evaluación 2: sin problemas, racha 2 < 3 -> ok = false
            val v2 = controller.processBitmap(testBitmap)
            assertTrue("v2 no debería tener problemas", v2.issues.isEmpty())
            assertFalse("2do OK aún no debe poner ok=true", v2.ok)

            // Evaluación 3: sin problemas, racha 3 >= 3 -> ok = true
            val v3 = controller.processBitmap(testBitmap)
            assertTrue("v3 no debería tener problemas", v3.issues.isEmpty())
            assertTrue("3er OK consecutivo debe poner ok=true", v3.ok)
            assertEquals("StateFlow debe reflejar el veredicto OK", true, controller.verdict.value.ok)
        } finally {
            testBitmap.recycle()
            controller.close()
        }
    }

    @Test
    fun estimatorFailureIsDeclaredUnavailable() = runTest {
        val testScope = TestScope(testScheduler)
        val controller = FramingCheckController(
            scope = testScope,
            spec = sideSpec,
            gravityRollProvider = { 0f },
            externalEstimator = ThrowingPoseEstimator(),
        )

        val testBitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)

        try {
            val verdict = controller.processBitmap(testBitmap)
            assertFalse("Un fallo no puede inventar una aprobación", verdict.ok)
            assertEquals(
                "El fallo del estimador debe distinguirse de «comprobando»",
                FramingCheckStatus.UNAVAILABLE,
                controller.status.value,
            )
        } finally {
            testBitmap.recycle()
            controller.close()
        }
    }

    @Test
    fun late_result_from_a_replaced_preview_cannot_publish_its_verdict() = runTest {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val controller = FramingCheckController(
            scope = this,
            spec = sideSpec,
            gravityRollProvider = { 0f },
            externalEstimator = BlockingPoseEstimator(entered, release, listOf(createGoodPose())),
        )
        val bitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        try {
            val oldGeneration = controller.beginSamplingGeneration()
            val oldInference = async(Dispatchers.Default) {
                controller.processBitmapForGeneration(bitmap, oldGeneration)
            }
            assertTrue("la inferencia vieja empieza", entered.await(2, TimeUnit.SECONDS))

            controller.stop()
            controller.beginSamplingGeneration()
            release.countDown()
            withTimeout(4_000L) { oldInference.await() }

            assertEquals("el controlador espera una muestra de la nueva vista", FramingCheckStatus.CHECKING, controller.status.value)
            assertFalse(controller.verdict.value.ok)
            assertNull("el encuadre de la lente previa no aparece", controller.verdict.value.view)
        } finally {
            release.countDown()
            bitmap.recycle()
            controller.close()
        }
    }

    @Test
    fun previewSnapshotPublishesLandmarksAndClearOnStopAndDetectsPlateNearRealWrists() = runTest {
        val testScope = TestScope(testScheduler)
        val poseWithWrists = createGoodPose().let { base ->
            val lm = base.image.toMutableList()
            lm[PoseLandmark.LEFT_WRIST.mp] = LandmarkSample(0.45f, 0.42f, 0f, 0.95f, 0.99f)
            lm[PoseLandmark.RIGHT_WRIST.mp] = LandmarkSample(0.55f, 0.42f, 0f, 0.95f, 0.99f)
            DetectedPose(lm, base.world)
        }
        val specPlate = FramingSpec(
            preferredViews = setOf(ViewKind.SIDE),
            needsPlate = true,
            needsFeet = true,
            needsFace = true,
        )
        val controller = FramingCheckController(
            scope = testScope,
            spec = specPlate,
            gravityRollProvider = { 0f },
            externalEstimator = FakePoseEstimator(listOf(poseWithWrists)),
            plateDiameterMmProvider = { 450 },
        )

        val params = SyntheticPlateFrames.params(
            7L,
            SceneOptions(width = 360, height = 640, radiusPx = 65.0, contrast = 60.0, noiseSigma = 1.5, rackBars = false, distractor = false),
        )
        val scene = SyntheticPlateFrames.scene(
            params,
            SampledPath(doubleArrayOf(0.0, 1.0), doubleArrayOf(162.0, 162.0), doubleArrayOf(268.8, 268.8)),
        )
        val luma = scene.frame(0.0, 0).data
        val bmp = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888)
        val argb = IntArray(360 * 640) { i ->
            val v = luma[i].toInt() and 0xFF
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        bmp.setPixels(argb, 0, 360, 0, 0, 360, 640)

        try {
            controller.processBitmap(bmp)
            val snap = controller.previewSnapshot.value
            assertTrue("previewSnapshot debe publicar landmarks", snap.landmarks.isNotEmpty())
            assertTrue("previewSnapshot debe detectar candidato de disco", snap.plateCandidate != null)
            controller.stop()
            assertTrue("stop debe limpiar previewSnapshot", controller.previewSnapshot.value.landmarks.isEmpty())
            assertNull("stop debe limpiar plateCandidate", controller.previewSnapshot.value.plateCandidate)
        } finally {
            bmp.recycle()
            controller.close()
        }
    }
}
