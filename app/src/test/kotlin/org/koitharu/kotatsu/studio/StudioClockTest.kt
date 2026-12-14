package org.koitharu.kotatsu.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.koitharu.kotatsu.studio.model.MotionSettings
import org.koitharu.kotatsu.studio.model.StudioShape
import org.koitharu.kotatsu.studio.motion.StudioClock
import kotlin.math.PI
import kotlin.math.sin

class StudioClockTest {

    private val shape = StudioShape.R9X16
    private val motion = MotionSettings.DEFAULT

    @Test
    fun cameraFollowsTheSpecFormula() {
        // camX = 7.5 * sin(2*pi*t/9.2): the 9.2s period does not divide the 3.6s cycle,
        // so camera values are continuous across cycles rather than repeating.
        val at0 = StudioClock.frame(0f, shape, motion)
        assertEquals(0f, at0.camX, 0.001f)
        val at1 = StudioClock.frame(1f, shape, motion)
        assertEquals(7.5f * sin(2f * PI.toFloat() * 1f / 9.2f), at1.camX, 0.01f)
        val at36 = StudioClock.frame(3.6f, shape, motion)
        assertTrue("camera is continuous, not cycle-locked", kotlin.math.abs(at36.camX - at0.camX) > 1f)
    }

    @Test
    fun zoomStaysInSpecRange() {
        for (i in 0..360) {
            val zoom = StudioClock.frame(i / 100f, shape, motion).camZoom
            assertTrue("zoom $zoom out of range at $i", zoom in 1.022f..1.036f)
        }
    }

    @Test
    fun glareSweepRepeatsEveryCycle() {
        val a = StudioClock.frame(0f, shape, motion)
        val b = StudioClock.frame(MotionSettings.CYCLE_SECONDS, shape, motion)
        assertEquals(a.glarePhase, b.glarePhase, 1e-4f)
        assertEquals(a.starGlint, b.starGlint, 1e-4f)
    }

    @Test
    fun cardSwayRepeatsEveryCycle() {
        val a = StudioClock.frame(0.7f, shape, motion)
        val b = StudioClock.frame(0.7f + MotionSettings.CYCLE_SECONDS, shape, motion)
        assertEquals(a.cardSway.size, 4)
        for (i in 0 until 4) {
            assertEquals(a.cardSway[i].first, b.cardSway[i].first, 1e-3f)
            assertEquals(a.cardSway[i].second, b.cardSway[i].second, 1e-3f)
            assertEquals(a.dTilt[i], b.dTilt[i], 1e-3f)
        }
    }

    @Test
    fun sixteenBokehMotesRiseAndWrap() {
        val frame = StudioClock.frame(0.3f, shape, motion)
        assertEquals(16, frame.bokeh.size)
        val later = StudioClock.frame(1.3f, shape, motion)
        // Motes rise: each one's y is smaller after a second, unless it wrapped.
        var risen = 0
        frame.bokeh.forEachIndexed { i, mote ->
            if (later.bokeh[i].y != mote.y) risen++
        }
        assertEquals(16, risen)
        // Deterministic: same t, same motes (preview and export must match).
        val again = StudioClock.frame(0.3f, shape, motion)
        assertEquals(frame.bokeh, again.bokeh)
    }

    @Test
    fun cutoutParallaxUsesSpecFactors() {
        val frame = StudioClock.frame(2f, shape, motion)
        assertEquals(-frame.camX * motion.parallaxX, frame.cutoutX, 0.001f)
        assertEquals(-frame.camY * motion.parallaxY, frame.cutoutY, 0.001f)
    }
}
