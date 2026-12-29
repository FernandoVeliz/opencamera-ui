package com.example.opencameraui.lens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLensResolverTest {
    // Field-of-view values measured from the Motorola Edge 50 Pro rear logical camera.
    private val ultraWide = LensDescriptor("3", 2.13, 2.2, 95.77973, isPrimary = false)
    private val main = LensDescriptor("2", 5.895, 1.4, 70.013626, isPrimary = true)
    private val telephoto = LensDescriptor("5", 7.06, 2.0, 28.972004, isPrimary = false)

    @Test
    fun relativeZoomMatchesFieldOfViewRatio() {
        assertEquals(1.0, QuickLensResolver.relativeZoom(70.013626, 70.013626), 1.0e-9)
        assertEquals(0.63307, QuickLensResolver.relativeZoom(95.77973, 70.013626), 1.0e-4)
        assertEquals(2.71092, QuickLensResolver.relativeZoom(28.972004, 70.013626), 1.0e-4)
    }

    @Test
    fun labelsAreDerivedFromRelativeOpticalZoom() {
        assertEquals("0.6x", QuickLensResolver.labelFor(95.77973, 70.013626))
        assertEquals("1x", QuickLensResolver.labelFor(70.013626, 70.013626))
        assertEquals("3x", QuickLensResolver.labelFor(28.972004, 70.013626))
        assertEquals("1x", QuickLensResolver.labelFor(95.77973, 70.013626, isPrimary = true))
    }

    @Test
    fun commonMarketingValuesSnapWithinToleranceAndOthersStayDecimal() {
        assertEquals("0.5x", QuickLensResolver.labelFor(111.4, 70.0)) // ~0.50x
        assertEquals("5x", QuickLensResolver.labelFor(16.1, 70.0)) // ~4.95x
        assertEquals("1.3x", QuickLensResolver.labelFor(56.0, 70.0)) // ~1.25x, not close to 1x or 2x
        assertEquals("8x", QuickLensResolver.labelFor(10.0, 70.0)) // ~8.0x, too far from 5x and 10x
    }

    @Test
    fun defaultSelectionShowsEveryLensWidestToNarrowest() {
        val resolved = QuickLensResolver.resolve(listOf(telephoto, ultraWide, main))

        assertEquals(listOf("0.6x", "1x", "3x"), resolved.map { it.label })
        assertEquals(listOf("3", "2", "5"), resolved.map { it.physicalId })
        assertTrue(resolved[1].isPrimary)
    }

    @Test
    fun savedAssignmentSelectsSubsetAndKeepsItsOrder() {
        val resolved = QuickLensResolver.resolve(listOf(ultraWide, main, telephoto), listOf("5", "3"))

        assertEquals(listOf("3x", "0.6x"), resolved.map { it.label })
        assertEquals(listOf("5", "3"), resolved.map { it.physicalId })
    }

    @Test
    fun labelsStillUseThePrimaryLensWhenPrimaryIsNotInTheQuickSet() {
        val resolved = QuickLensResolver.resolve(listOf(ultraWide, main, telephoto), listOf("3", "5"))

        assertEquals(listOf("0.6x", "3x"), resolved.map { it.label })
    }

    @Test
    fun duplicatesAndUnknownIdsAreIgnoredInSavedAssignment() {
        val resolved = QuickLensResolver.resolve(
            listOf(ultraWide, main, telephoto),
            listOf("5", "5", "missing", "2", "3"),
        )

        assertEquals(listOf("5", "2", "3"), resolved.map { it.physicalId })
    }

    @Test
    fun explicitEmptyAssignmentShowsNoQuickLenses() {
        val resolved = QuickLensResolver.resolve(listOf(ultraWide, main, telephoto), emptyList())

        assertTrue(resolved.isEmpty())
    }

    @Test
    fun staleNonEmptyAssignmentFallsBackToDefaults() {
        val resolved = QuickLensResolver.resolve(
            listOf(ultraWide, main, telephoto),
            listOf("old-a", "old-b"),
        )

        assertEquals(listOf("3", "2", "5"), resolved.map { it.physicalId })
    }

    @Test
    fun primaryFallsBackToSecondWidestLensWhenNoneIsFlagged() {
        val noPrimary = listOf(
            ultraWide.copy(isPrimary = false),
            main.copy(isPrimary = false),
            telephoto.copy(isPrimary = false),
        )

        val resolved = QuickLensResolver.resolve(noPrimary)

        assertEquals(listOf("0.6x", "1x", "3x"), resolved.map { it.label })
        assertTrue(resolved[1].isPrimary)
    }

    @Test
    fun singleLensResolvesAsPrimary() {
        val resolved = QuickLensResolver.resolve(listOf(main))

        assertEquals(1, resolved.size)
        assertEquals("1x", resolved[0].label)
    }

    @Test
    fun emptyLensListResolvesToEmpty() {
        assertTrue(QuickLensResolver.resolve(emptyList()).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun relativeZoomRejectsInvalidFieldOfView() {
        QuickLensResolver.relativeZoom(0.0, 70.0)
    }
}
