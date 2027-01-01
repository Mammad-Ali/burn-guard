package com.mammadali.burnguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarsTest {
    private val portrait = Area(0, 0, 1080, 2340)
    private val landscape = Area(0, 0, 2340, 1080)
    private val statusBar = SystemWindow(Area(0, 0, 1080, 90), false)
    private val buttons = SystemWindow(Area(0, 2205, 1080, 2340), false)

    @Test
    fun `finds both bars with three buttons`() {
        val bars = findBars(portrait, listOf(statusBar, buttons), 90, 135)
        assertEquals(Area(0, 0, 1080, 90), bars.status)
        assertEquals(Area(0, 2205, 1080, 2340), bars.nav)
    }

    @Test
    fun `uses the inset for the gesture handle`() {
        val bars = findBars(portrait, listOf(statusBar), 90, 48)
        assertEquals(Area(0, 2292, 1080, 2340), bars.nav)
    }

    @Test
    fun `covers nothing in full-screen video`() {
        assertEquals(Bars(), findBars(portrait, emptyList(), 90, 48))
    }

    @Test
    fun `covers nothing while the shade is open`() {
        val shade = SystemWindow(portrait, true)
        assertEquals(Bars(shadeOpen = true), findBars(portrait, listOf(shade, statusBar, buttons), 90, 135))
    }

    @Test
    fun `finds the buttons on the side in landscape`() {
        val status = SystemWindow(Area(0, 0, 2340, 70), false)
        val side = SystemWindow(Area(2205, 0, 2340, 1080), false)
        val bars = findBars(landscape, listOf(status, side), 70, 0)
        assertEquals(side.area, bars.nav)
        assertEquals(Area(0, 0, 2205, 70), bars.status)
    }

    @Test
    fun `covers do not overlap when the buttons are on the left`() {
        val status = SystemWindow(Area(0, 0, 2340, 70), false)
        val side = SystemWindow(Area(0, 0, 135, 1080), false)
        val bars = findBars(landscape, listOf(status, side), 70, 0)
        assertEquals(side.area, bars.nav)
        assertEquals(Area(135, 0, 2340, 70), bars.status)
    }

    @Test
    fun `ignores small system windows like the edge panel handle`() {
        val handle = SystemWindow(Area(1050, 700, 1080, 1000), false)
        val bars = findBars(portrait, listOf(handle), 90, 48)
        assertNull(bars.status)
        assertNull(bars.nav)
    }

    @Test
    fun `half dimming saves most of the light`() {
        assertEquals(0.78f, lightSaved(0.5f), 0.01f)
        assertEquals(0f, lightSaved(0f), 0f)
    }
}
