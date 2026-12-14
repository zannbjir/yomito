package org.koitharu.kotatsu.studio

import android.graphics.Matrix
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koitharu.kotatsu.studio.model.CardSlot
import org.koitharu.kotatsu.studio.render.Card3DProjection

@RunWith(AndroidJUnit4::class)
class Card3DProjectionTest {

    private fun slot(yaw: Float = 0f, pitch: Float = 0f, tilt: Float = 0f) = CardSlot(
        cx = 400f, cy = 600f, cardW = 354f, cardH = 556f,
        tiltRad = tilt, yawDeg = yaw, pitchDeg = pitch, depthScale = 1f, progress = 0.5f,
    )

    private fun map(matrix: Matrix, points: FloatArray): FloatArray =
        FloatArray(points.size).also { matrix.mapPoints(it, points) }

    @Test
    fun zeroRotationCentresTheCardOnTheSlot() {
        val out = map(Card3DProjection.transformMatrix(slot()), floatArrayOf(-177f, -278f, 177f, -278f, 177f, 278f, -177f, 278f))
        assertEquals(400f - 177f, out[0], 1f)
        assertEquals(600f - 278f, out[1], 1f)
        assertEquals(400f + 177f, out[2], 1f)
        assertEquals(600f - 278f, out[3], 1f)
        assertEquals(400f + 177f, out[4], 1f)
        assertEquals(600f + 278f, out[5], 1f)
        assertEquals(400f - 177f, out[6], 1f)
        assertEquals(600f + 278f, out[7], 1f)
    }

    @Test
    fun yawNinetyShrinksWidthTowardZero() {
        // A true projective map: at yaw 90 the card is edge-on and its width collapses.
        val out = map(Card3DProjection.transformMatrix(slot(yaw = 90f)), floatArrayOf(-177f, 0f, 177f, 0f))
        val width = out[2] - out[0]
        assertTrue("width at yaw=90 should collapse, was $width", kotlin.math.abs(width) < 40f)
    }

    @Test
    fun yawTwentyNarrowsWidth() {
        val flat = map(Card3DProjection.transformMatrix(slot()), floatArrayOf(-177f, 0f, 177f, 0f))
        val yawed = map(Card3DProjection.transformMatrix(slot(yaw = 20f)), floatArrayOf(-177f, 0f, 177f, 0f))
        val wFlat = flat[2] - flat[0]
        val wYawed = yawed[2] - yawed[0]
        assertTrue("yaw should narrow the card: $wYawed vs $wFlat", wYawed < wFlat * 0.95f)
    }

    @Test
    fun rollRotatesCorners() {
        val out = map(Card3DProjection.transformMatrix(slot(tilt = Math.PI.toFloat() / 4f)), floatArrayOf(0f, -278f))
        val expectedX = 400f - 278f * kotlin.math.sin(Math.PI / 4).toFloat()
        val expectedY = 600f - 278f * kotlin.math.cos(Math.PI / 4).toFloat()
        assertEquals(expectedX, out[0], 2f)
        assertEquals(expectedY, out[1], 2f)
    }

    @Test
    fun rotationIsOrthonormal() {
        val r = Card3DProjection.rotation(0.3f, 20f, -15f)
        // Column 0 is a unit vector.
        val len = kotlin.math.sqrt(r[0] * r[0] + r[1] * r[1] + r[2] * r[2])
        assertEquals(1f, len, 1e-4f)
    }
}
