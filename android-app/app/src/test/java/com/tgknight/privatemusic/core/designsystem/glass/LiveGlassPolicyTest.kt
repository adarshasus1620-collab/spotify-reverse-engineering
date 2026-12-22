package com.tgknight.privatemusic.core.designsystem.glass

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.tgknight.privatemusic.core.designsystem.GlassQuality
import com.tgknight.privatemusic.core.designsystem.MusicMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveGlassPolicyTest {
    private fun limited(
        api: Int = 33,
        pressure: Int = 0,
        motion: MusicMotion = MusicMotion.STANDARD,
        trial: GlassTrial = GlassTrial.AUTO
    ) = glassPlan(api, true, GlassQuality.LIGHTWEIGHT, 128, 720L * 1600, motion, pressure, trial)

    @Test
    fun legacyHardwareUsesLocalBlurAndOpticalPatches() {
        for (api in 24..30) {
            val plan = limited(api)
            assertTrue(plan.live)
            assertEquals(Diffusion.TAPS, plan.blur)
            assertEquals(Displacement.BANDS, plan.lens)
        }
        for (api in 31..32) {
            assertEquals(Diffusion.PLATFORM, limited(api).blur)
            assertEquals(Displacement.BANDS, limited(api).lens)
        }
    }

    @Test
    fun oneCropCoversBothLensesWithRoomForBlur() {
        val mini = IntRect(24, 1200, 696, 1300)
        val bar = IntRect(24, 1314, 696, 1442)
        val crop = dockCrop(mini, bar, 20, limited())
        assertEquals(IntRect(4, 1180, 716, 1462), crop.area)
        assertEquals(IntSize(178, 70), crop.size)
        assertEquals(0.25f, crop.scaleX, 0.001f)
        assertEquals(IntSize(178, 35), dockCrop(mini, IntRect.Zero, 20, limited()).size)
        assertEquals(IntSize.Zero, dockCrop(IntRect.Zero, IntRect.Zero, 20, limited()).size)
    }

    @Test
    fun memoryAndDimensionsBoundEvenExtremeWindows() {
        for (size in listOf(
            IntSize(1, 1), IntSize(720, 300), IntSize(4096, 4096),
            IntSize(5000, 100), IntSize(96, 10_000), IntSize(7680, 4320)
        )) {
            for (trial in GlassTrial.entries) {
                val plan = limited(trial = trial)
                val sample = sampleSize(size, plan)
                assertTrue(sample.width in 1..512 && sample.height in 1..512)
                assertTrue(sample.width * sample.height * 4 <= 128 * 1024)
            }
        }
        assertEquals(IntSize.Zero, sampleSize(IntSize(320, 70), limited().static("failed")))
    }

    @Test
    fun shaderAndPlatformFailuresKeepLiveContent() {
        val standard = limited().withoutShader()
        assertTrue(standard.live)
        assertEquals(Diffusion.PLATFORM, standard.blur)
        assertEquals(Displacement.BANDS, standard.lens)
        val compatibility = standard.withoutPlatformBlur()
        assertTrue(compatibility.live)
        assertEquals(Diffusion.TAPS, compatibility.blur)
        assertEquals(Displacement.BANDS, compatibility.lens)
    }

    @Test
    fun isolatedStallsAndFirstDrawDoNotChangeQuality() {
        val meter = GlassPressure()
        repeat(140) { assertEquals(0, meter.observe(50_000_000, true)) }
        repeat(120) { assertEquals(0, meter.observe(if (it < 39) 40_000_000 else 12_000_000, false)) }
        repeat(119) { assertEquals(0, meter.observe(35_000_000, false)) }
        assertEquals(1, meter.observe(35_000_000, false))
        repeat(240) { assertEquals(1, meter.observe(10_000_000, false)) }
        repeat(120) { meter.observe(35_000_000, false) }
        assertEquals(2, meter.observe(12_000_000, false))
        assertEquals(listOf(4, 6, 8), (0..2).map { limited(pressure = it).divisor })
        assertTrue(limited(pressure = 2).live)
        assertEquals(0, limited(pressure = 2).lightHz)
    }

    @Test
    fun reducedMotionLeavesTheLiveSourceAndFreezesDecorativeLight() {
        for (motion in listOf(MusicMotion.DISABLED, MusicMotion.REDUCED)) {
            val plan = limited(motion = motion)
            assertEquals(0, plan.lightHz)
            assertTrue(plan.live)
            assertEquals(limited().blur, plan.blur)
        }
    }

    @Test
    fun comparisonModesChangeOnlyTheRequestedStageWithinBudget() {
        assertEquals(Diffusion.NONE, limited(trial = GlassTrial.QUARTER).blur)
        assertEquals(Displacement.NONE, limited(trial = GlassTrial.BLUR).lens)
        assertEquals(Displacement.SHADER, limited(trial = GlassTrial.LENS).lens)
        assertEquals(2, limited(trial = GlassTrial.HALF).divisor)
        assertEquals(4, limited().divisor)
    }
}
