package com.touchx.framegen.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {

    @Test
    fun steadySixtyIsSmooth() {
        val stats = FrameAnalyzer.analyze(DoubleArray(120) { 1000.0 / 60 }, 60f)!!
        assertEquals(Verdict.SMOOTH, stats.verdict)
        assertEquals(60.0, stats.averageFps, 0.1)
        assertEquals(0, stats.hitches)
    }

    @Test
    fun steadyThirtyIsNotCalledStutter() {
        val stats = FrameAnalyzer.analyze(DoubleArray(120) { 1000.0 / 30 }, 60f)!!
        assertEquals(Verdict.STEADY_BUT_SLOW, stats.verdict)
    }

    @Test
    fun alternatingFrameTimesAreUneven() {
        val stats = FrameAnalyzer.analyze(DoubleArray(120) { if (it % 2 == 0) 16.7 else 33.3 }, 60f)!!
        assertEquals(Verdict.UNEVEN, stats.verdict)
    }

    @Test
    fun tooFewFramesGivesNothing() {
        assertNull(FrameAnalyzer.analyze(DoubleArray(5) { 16.7 }, 60f))
    }

    @Test
    fun parserSkipsHeaderAndPendingFrames() {
        val dump = "16666666\n0\t0\t0\n1\t200\t3\n1\t100\t3\n1\t${Long.MAX_VALUE}\t3\n"
        assertArrayEquals(longArrayOf(100L, 200L), LatencyParser.presentTimes(dump))
    }

    @Test
    fun collectorDropsHistoryAndJoinsOverlaps() {
        val collector = FrameCollector(100)
        collector.add(longArrayOf(10, 20, 30))
        collector.add(longArrayOf(20, 30, 40, 55))
        collector.add(longArrayOf(200, 210))
        assertArrayEquals(longArrayOf(10, 15, 10), collector.intervalsNanos())
    }

    @Test
    fun packageAndLayerRules() {
        assertTrue(ShellRules.isValidPackage("com.example.game"))
        assertFalse(ShellRules.isValidPackage("com.example; reboot"))
        assertTrue(ShellRules.layerBelongsTo("SurfaceView[com.a.game/com.a.Main](BLAST)#0", "com.a.game"))
        assertFalse(ShellRules.layerBelongsTo("com.a.gamepro/com.a.Main#0", "com.a.game"))
    }

    @Test
    fun readsDownscaleState() {
        val dump = "ChangeId(168419799; name=DOWNSCALED; disabled; packageOverrides={com.a.game=true})\n" +
            "ChangeId(176926829; name=DOWNSCALE_70; disabled; packageOverrides={com.a.game=true})\n"
        assertEquals("70", ShellRules.downscaleState(dump, "com.a.game"))
        assertEquals("OFF", ShellRules.downscaleState(dump, "com.b.game"))
        assertEquals("UNKNOWN", ShellRules.downscaleState("", "com.a.game"))
    }

    @Test
    fun interpolationMovesBetweenStates() {
        val sample = Interpolation.sample(0.15, 10, 2.0)
        assertEquals(0.1, sample.held, 1e-9)
        assertEquals(0.05, sample.blended, 1e-9)
    }
}
