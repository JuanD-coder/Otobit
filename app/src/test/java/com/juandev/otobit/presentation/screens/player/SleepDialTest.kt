package com.juandev.otobit.presentation.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepDialTest {
    @Test fun theDialStartsAtTheTop_goesClockwise_inStepsOfFive() {
        assertEquals(30, dialMinutes(x = 1f, y = 0f, current = 25))
        assertEquals(60, dialMinutes(x = 0f, y = 1f, current = 55))
        assertEquals(90, dialMinutes(x = -1f, y = 0f, current = 85))
        assertEquals(15, dialMinutes(x = 1f, y = -1f, current = 20))
    }

    @Test fun itNeverJumpsOverTheTop() {
        assertEquals(120, dialMinutes(x = 0.1f, y = -1f, current = 115))
        assertEquals(5, dialMinutes(x = -0.1f, y = -1f, current = 10))
    }

    @Test fun aTapGoesWhereItIs_howeverFar() {
        assertEquals(100, dialMinutes(x = -0.866f, y = -0.5f, current = null))
        assertEquals(15, dialMinutes(x = 1f, y = -1f, current = null))
    }

    @Test fun buttonsStayInRange() {
        assertEquals(120, clampSleep(125)); assertEquals(5, clampSleep(0)); assertEquals(35, clampSleep(35))
    }
}
