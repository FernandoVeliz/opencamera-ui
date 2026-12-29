package com.example.opencameraui.lens

/** Pure assignment rules for the quick-lens row and its Edit sheet. */
object QuickLensSelection {
    /**
     * Applies an include/exclude toggle to the quick-lens assignment.
     *
     * The result keeps [availableIds] order (widest to narrowest on the camera), ignores IDs the
     * camera does not expose, and returns null for an unknown lens or an attempt to remove the
     * last assigned lens. [currentIds] may be empty, which happens when a legacy preference has
     * an explicit empty assignment.
     */
    @JvmStatic
    fun toggle(
        availableIds: List<String>,
        currentIds: List<String>,
        physicalId: String,
        included: Boolean,
    ): List<String>? {
        if (physicalId !in availableIds) return null
        val current = currentIds.toSet()
        if (!included && physicalId in current && current.size <= 1) return null
        val next = if (included) current + physicalId else current - physicalId
        return availableIds.filter { it in next }
    }

    /**
     * Lens to switch to when the active lens is hidden from the quick row: the primary (1x) lens
     * if it is still shown, otherwise the widest remaining lens.
     */
    @JvmStatic
    fun fallbackLens(remaining: List<QuickLens>): QuickLens? {
        return remaining.firstOrNull { it.isPrimary } ?: remaining.firstOrNull()
    }
}
