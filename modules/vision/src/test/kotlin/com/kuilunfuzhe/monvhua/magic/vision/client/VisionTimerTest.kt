package com.kuilunfuzhe.monvhua.magic.vision.client

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VisionTimerTest {
    @Test
    fun onlySceneBoundariesResetClientState() {
        val state = ClientVisionState
        try {
            state.scene(true)
            state.isOp = true
            state.suppressTellraw(10)
            state.scene(true)
            assertTrue(state.isTellrawSuppressed())
            state.scene(false)
            assertFalse(state.isTellrawSuppressed())
            assertTrue(state.isOp)
        } finally {
            state.disconnect()
        }
    }

    @Test
    fun chargesCompleteOnceAndLockUntilRelease() {
        for ((ticks, actual) in mapOf(1 to 1, 10 to 10, 30 to 30, 60 to 61, 1200 to 1201)) {
            val charge = Charge<String>()
            charge.start("target", ticks)
            repeat(actual - 1) { assertFalse(charge.advance()) }
            assertEquals("target", charge.target)
            assertTrue(charge.advance())
            assertTrue(charge.locked)
            assertNull(charge.target)
            assertFalse(charge.advance())
            assertThrows(IllegalStateException::class.java) { charge.start("target", ticks) }
            charge.release()
            charge.start("other", ticks)
            assertEquals(0f, charge.progress)
        }
    }

    @Test
    fun cancellingClearsTargetAndPartialProgress() {
        val charge = Charge<String>()
        assertThrows(IllegalArgumentException::class.java) { charge.start("target", 0) }
        charge.start("target", 2)
        assertFalse(charge.advance())
        assertEquals(0.5f, charge.progress)
        charge.release()
        assertNull(charge.target)
        assertFalse(charge.locked)
        assertFalse(charge.advance())
        assertEquals(0f, charge.progress)
    }

    @Test
    fun secondsAreRoundedUpAndNoticesAreRateLimited() {
        val cooldown = Cooldown()
        cooldown.beginSeconds(2)
        assertEquals(2, cooldown.notice())
        repeat(19) {
            cooldown.tick()
            assertNull(cooldown.notice())
        }
        cooldown.tick()
        assertEquals(1, cooldown.notice())
        repeat(19) { cooldown.tick() }
        assertFalse(cooldown.ready)
        cooldown.tick()
        assertTrue(cooldown.ready)
        assertNull(cooldown.notice())
        cooldown.beginSeconds(1)
        assertEquals(1, cooldown.notice())
    }

    @Test
    fun minuteConversionAndDisconnectReset() {
        val cooldown = Cooldown()
        cooldown.beginMinutes(6)
        assertEquals(360, cooldown.seconds)
        cooldown.beginMinutes(Int.MAX_VALUE)
        assertTrue(cooldown.seconds > 0)
        cooldown.beginSeconds(-1)
        assertTrue(cooldown.ready)
        cooldown.beginSeconds(10)
        cooldown.clear()
        assertTrue(cooldown.ready)
        assertNull(cooldown.notice())
    }
}
