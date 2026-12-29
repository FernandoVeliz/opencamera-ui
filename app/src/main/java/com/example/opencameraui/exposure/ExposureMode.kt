package com.example.opencameraui.exposure

/** Exposure modes exposed by the fork. */
enum class ExposureMode {
    /** Native Camera2 auto exposure: the device chooses shutter and ISO. */
    AUTO,

    /** User selects shutter speed; the app's ISO controller chooses ISO. */
    SHUTTER_PRIORITY,

    /** User selects ISO; the app's auto-shutter controller chooses shutter speed. */
    ISO_PRIORITY,

    /** User selects both shutter speed and ISO. */
    MANUAL,
}
