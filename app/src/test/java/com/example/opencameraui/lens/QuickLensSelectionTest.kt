package com.example.opencameraui.lens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickLensSelectionTest {
    private val available = listOf("3", "2", "5") // 0.6x, 1x, 3x

    @Test
    fun excludingMiddleLensKeepsWidestToNarrowestOrder() {
        assertEquals(listOf("3", "5"), QuickLensSelection.toggle(available, available, "2", false))
    }

    @Test
    fun includingLensRestoresWidestToNarrowestOrder() {
        assertEquals(listOf("3", "2", "5"), QuickLensSelection.toggle(available, listOf("5", "3"), "2", true))
    }

    @Test
    fun includingAnAlreadyIncludedLensIsStable() {
        assertEquals(listOf("2", "5"), QuickLensSelection.toggle(available, listOf("2", "5"), "2", true))
    }

    @Test
    fun excludingAbsentLensLeavesSelectionUnchanged() {
        assertEquals(listOf("2", "5"), QuickLensSelection.toggle(available, listOf("2", "5"), "3", false))
    }

    @Test
    fun removingLastLensIsRejected() {
        assertNull(QuickLensSelection.toggle(available, listOf("2"), "2", false))
    }

    @Test
    fun unknownLensIsIgnored() {
        assertNull(QuickLensSelection.toggle(available, available, "99", true))
        assertNull(QuickLensSelection.toggle(available, available, "99", false))
    }

    @Test
    fun existingEmptyAssignmentCanIncludeALens() {
        assertEquals(listOf("2"), QuickLensSelection.toggle(available, emptyList(), "2", true))
    }

    @Test
    fun fallbackPrefersPrimaryThenWidest() {
        val ultraWide = QuickLens("3", "0.6x", 95.0, false)
        val primary = QuickLens("2", "1x", 70.0, true)
        val tele = QuickLens("5", "3x", 29.0, false)
        assertEquals(primary, QuickLensSelection.fallbackLens(listOf(ultraWide, primary, tele)))
        assertEquals(ultraWide, QuickLensSelection.fallbackLens(listOf(ultraWide, tele)))
        assertNull(QuickLensSelection.fallbackLens(emptyList()))
    }
}
