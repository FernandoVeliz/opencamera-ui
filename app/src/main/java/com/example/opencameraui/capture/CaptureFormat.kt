package com.example.opencameraui.capture

/**
 * Explicit saved-output format for still capture.
 *
 * The [prefValue]s are the upstream Open Camera raw preference values, so the fork's quick format
 * control and the legacy Settings screen stay in sync, and ImageSaver's existing RAW-only handling
 * (capture JPEG for thumbnail, save only DNG) continues to work.
 */
enum class CaptureFormat(
    val prefValue: String,
    val label: String,
    val savesJpeg: Boolean,
    val savesRaw: Boolean,
) {
    JPG("preference_raw_no", "JPG", savesJpeg = true, savesRaw = false),
    RAW("preference_raw_only", "RAW", savesJpeg = false, savesRaw = true),
    JPG_RAW("preference_raw_yes", "JPG+RAW", savesJpeg = true, savesRaw = true);

    companion object {
        /** Same key as upstream PreferenceKeys.RawPreferenceKey. */
        const val PREF_KEY = "preference_raw"

        @JvmStatic
        fun fromPref(value: String?): CaptureFormat =
            entries.firstOrNull { it.prefValue == value } ?: JPG

        /**
         * Format actually saved for the current camera/mode. RAW requests fall back to JPG when
         * the active lens lacks RAW support or the current photo mode does not allow RAW.
         */
        @JvmStatic
        fun effective(requested: CaptureFormat, rawSupported: Boolean, rawAllowed: Boolean): CaptureFormat =
            if (requested.savesRaw && !(rawSupported && rawAllowed)) JPG else requested

        /**
         * True when moving between the two formats requires reconfiguring the Camera2 session
         * (turning RAW output on or off). RAW <-> JPG+RAW both use the RAW-capable pipeline and
         * only need ImageSaver's save policy to change.
         */
        @JvmStatic
        fun requiresRawPipelineChange(previous: CaptureFormat, next: CaptureFormat): Boolean =
            previous.savesRaw != next.savesRaw
    }
}
