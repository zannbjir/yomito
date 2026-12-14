package org.koitharu.kotatsu.studio

import org.junit.Assert.assertEquals
import org.junit.Test
import org.koitharu.kotatsu.studio.model.StudioShape

class StudioShapeTest {

    @Test
    fun storyShapeIsSpecSize() {
        val shape = StudioShape.R9X16
        assertEquals("width", 1080, shape.width)
        assertEquals("height", 1920, shape.height)
        assertEquals("slot count", 4, shape.cardSlots.size)
        assertEquals("cardW", 354f, shape.cardSlots[0].cardW, 0.001f)
        assertEquals("cardH", 556f, shape.cardSlots[0].cardH, 0.001f)
    }

    @Test
    fun feedShapeIsSpecSize() {
        val shape = StudioShape.R4X5
        assertEquals("width", 1080, shape.width)
        assertEquals("height", 1350, shape.height)
        assertEquals("cardW", 324f, shape.cardSlots[0].cardW, 0.001f)
        assertEquals("cardH", 486f, shape.cardSlots[0].cardH, 0.001f)
    }

    @Test
    fun storySlotsMatchSpecExactly() {
        val slots = StudioShape.R9X16.cardSlots
        assertSlot(slots[0], cx = 226f, cy = 486f, tilt = -0.215f, yaw = 14f, pitch = 5f, depth = 1.01f, progress = 0.62f)
        assertSlot(slots[1], cx = 848f, cy = 446f, tilt = 0.112f, yaw = -16f, pitch = 5f, depth = 0.99f, progress = 0.44f)
        assertSlot(slots[2], cx = 248f, cy = 1344f, tilt = 0.098f, yaw = 15f, pitch = -6f, depth = 1.00f, progress = 0.36f)
        assertSlot(slots[3], cx = 852f, cy = 1272f, tilt = -0.158f, yaw = -16f, pitch = -6f, depth = 0.97f, progress = 0.58f)
    }

    @Test
    fun feedSlotsMatchSpecExactly() {
        val slots = StudioShape.R4X5.cardSlots
        assertSlot(slots[0], cx = 214f, cy = 344f, tilt = -0.205f, yaw = 14f, pitch = 5f, depth = 1.01f, progress = 0.62f)
        assertSlot(slots[1], cx = 866f, cy = 316f, tilt = 0.110f, yaw = -16f, pitch = 5f, depth = 0.99f, progress = 0.44f)
        assertSlot(slots[2], cx = 234f, cy = 944f, tilt = 0.095f, yaw = 15f, pitch = -6f, depth = 1.00f, progress = 0.36f)
        assertSlot(slots[3], cx = 854f, cy = 896f, tilt = -0.150f, yaw = -16f, pitch = -6f, depth = 0.97f, progress = 0.58f)
    }

    private fun assertSlot(
        slot: org.koitharu.kotatsu.studio.model.CardSlot,
        cx: Float, cy: Float, tilt: Float, yaw: Float, pitch: Float, depth: Float, progress: Float,
    ) {
        assertEquals(cx, slot.cx, 0.001f)
        assertEquals(cy, slot.cy, 0.001f)
        assertEquals(tilt, slot.tiltRad, 0.001f)
        assertEquals(yaw, slot.yawDeg, 0.001f)
        assertEquals(pitch, slot.pitchDeg, 0.001f)
        assertEquals(depth, slot.depthScale, 0.001f)
        assertEquals(progress, slot.progress, 0.001f)
    }
}
