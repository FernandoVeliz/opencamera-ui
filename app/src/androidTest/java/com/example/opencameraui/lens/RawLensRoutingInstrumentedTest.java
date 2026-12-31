package com.example.opencameraui.lens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.opencameraui.capture.CaptureFormat;
import com.example.opencameraui.ui.CaptureFormatControlView;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.R;
import net.sourceforge.opencamera.preview.Preview;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * On-device check that RAW uses each rear lens's physical camera while JPG keeps the
 * logical-camera zoom path (and pinch-to-zoom).
 */
@RunWith(AndroidJUnit4.class)
public class RawLensRoutingInstrumentedTest {
    private static final String TAG = "RawLensRoutingTest";

    private static <T> T onActivity(ActivityScenario<MainActivity> scenario, Function<MainActivity, T> function) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(activity -> result.set(function.apply(activity)));
        return result.get();
    }

    private interface StatePredicate {
        boolean test(MainActivity activity, Preview preview, CaptureFormatControlView formats);
    }

    private static void waitFor(ActivityScenario<MainActivity> scenario, String label, StatePredicate predicate)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        String last = "";
        while (System.currentTimeMillis() < deadline) {
            last = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                CaptureFormatControlView formats = activity.findViewById(R.id.capture_format_control);
                if (!preview.isPreviewStarted() || preview.getCameraController() == null || formats == null)
                    return "preview not ready";
                if (!predicate.test(activity, preview, formats)) {
                    return "selected=" + activity.getSelectedBackLensId()
                            + " prefPhysical=" + activity.getApplicationInterface().getCameraIdSPhysicalPref()
                            + " requested=" + formats.getRequestedFormat()
                            + " effective=" + formats.getEffectiveFormat()
                            + " zoom=" + preview.getZoomRatio()
                            + " supportsZoom=" + preview.supportsZoom();
                }
                return "ok";
            });
            if ("ok".equals(last)) {
                Thread.sleep(350);
                return;
            }
            Thread.sleep(150);
        }
        throw new AssertionError("Timed out waiting for: " + label + " (last=" + last + ")");
    }

    private static void selectFormat(ActivityScenario<MainActivity> scenario, CaptureFormat format)
            throws InterruptedException {
        CaptureFormatControlView control = onActivity(scenario, activity -> activity.findViewById(R.id.capture_format_control));
        assertNotNull("Format control must exist", control);
        assertTrue("Format " + format + " should be accepted", onActivity(scenario, activity -> control.selectFormat(format)));
        Thread.sleep(1800);
    }

    @Test
    public void rawRoutesNonPrimaryLensesToPhysicalCamerasAndJpgRestoresZoom() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onActivity(scenario, activity -> {
                activity.resetQuickBackLenses();
                activity.userSwitchToCamera(0, null);
                return null;
            });
            waitFor(scenario, "logical back camera ready", (activity, preview, formats) ->
                    activity.getSelectedBackLensId() != null);

            // Known Edge 50 Pro physical IDs: 3 = 0.6x ultra-wide, 2 = 1x primary, 5 = 3x telephoto.
            selectFormat(scenario, CaptureFormat.JPG);
            waitFor(scenario, "JPG selected on logical camera", (activity, preview, formats) ->
                    formats.getEffectiveFormat() == CaptureFormat.JPG
                            && activity.getApplicationInterface().getCameraIdSPhysicalPref() == null);

            // JPG keeps the logical camera open and zooms to 0.6x (pinch zoom stays available).
            assertTrue(onActivity(scenario, activity -> activity.selectBackLens("3")));
            waitFor(scenario, "JPG 0.6x via logical zoom", (activity, preview, formats) ->
                    "3".equals(activity.getSelectedBackLensId())
                            && activity.getApplicationInterface().getCameraIdSPhysicalPref() == null
                            && preview.supportsZoom());
            Log.i(TAG, "JPG 0.6x selected via logical zoom");

            // JPG -> RAW moves the selected 0.6x lens onto its physical RAW-capable camera.
            selectFormat(scenario, CaptureFormat.RAW);
            waitFor(scenario, "RAW switches selected 0.6x lens to physical camera 3", (activity, preview, formats) ->
                    "3".equals(activity.getSelectedBackLensId())
                            && "3".equals(activity.getApplicationInterface().getCameraIdSPhysicalPref())
                            && formats.getEffectiveFormat() == CaptureFormat.RAW);
            Log.i(TAG, "RAW 0.6x uses physical camera 3");

            // RAW + 1x returns to the logical/main camera (main-sensor DNG, pinch zoom available).
            assertTrue(onActivity(scenario, activity -> activity.selectBackLens("2")));
            waitFor(scenario, "RAW 1x back on logical camera", (activity, preview, formats) ->
                    "2".equals(activity.getSelectedBackLensId())
                            && activity.getApplicationInterface().getCameraIdSPhysicalPref() == null
                            && preview.supportsZoom()
                            && formats.getEffectiveFormat() == CaptureFormat.RAW);
            Log.i(TAG, "RAW 1x uses logical camera");

            // RAW + 3x opens the telephoto physical camera while staying in RAW.
            assertTrue(onActivity(scenario, activity -> activity.selectBackLens("5")));
            waitFor(scenario, "RAW switches 3x lens to physical camera 5", (activity, preview, formats) ->
                    "5".equals(activity.getSelectedBackLensId())
                            && "5".equals(activity.getApplicationInterface().getCameraIdSPhysicalPref())
                            && formats.getEffectiveFormat() == CaptureFormat.RAW);
            Log.i(TAG, "RAW 3x uses physical camera 5");

            // RAW -> JPG returns to the logical camera zoomed to the selected 3x lens.
            selectFormat(scenario, CaptureFormat.JPG);
            waitFor(scenario, "RAW to JPG restores logical zoom at 3x", (activity, preview, formats) ->
                    "5".equals(activity.getSelectedBackLensId())
                            && activity.getApplicationInterface().getCameraIdSPhysicalPref() == null
                            && preview.supportsZoom()
                            && formats.getEffectiveFormat() == CaptureFormat.JPG);
            Log.i(TAG, "JPG 3x restored on logical camera with zoom");

            // JPG -> JPG+RAW also routes the non-primary lens to its physical camera.
            selectFormat(scenario, CaptureFormat.JPG_RAW);
            waitFor(scenario, "JPG+RAW switches selected 3x lens to physical camera 5", (activity, preview, formats) ->
                    "5".equals(activity.getSelectedBackLensId())
                            && "5".equals(activity.getApplicationInterface().getCameraIdSPhysicalPref())
                            && formats.getEffectiveFormat() == CaptureFormat.JPG_RAW);

            // And JPG+RAW -> JPG restores logical zoom; switching back to 1x stays logical.
            selectFormat(scenario, CaptureFormat.JPG);
            waitFor(scenario, "JPG+RAW to JPG restores logical zoom", (activity, preview, formats) ->
                    "5".equals(activity.getSelectedBackLensId())
                            && activity.getApplicationInterface().getCameraIdSPhysicalPref() == null
                            && preview.supportsZoom()
                            && formats.getEffectiveFormat() == CaptureFormat.JPG);
            assertTrue(onActivity(scenario, activity -> activity.selectBackLens("2")));
            waitFor(scenario, "primary lens selected", (activity, preview, formats) ->
                    "2".equals(activity.getSelectedBackLensId())
                            && activity.getApplicationInterface().getCameraIdSPhysicalPref() == null);
            assertNull("No physical camera should be active at end",
                    onActivity(scenario, activity -> activity.getApplicationInterface().getCameraIdSPhysicalPref()));
            assertEquals(CaptureFormat.JPG,
                    onActivity(scenario, activity -> ((CaptureFormatControlView) activity.findViewById(
                            R.id.capture_format_control)).getRequestedFormat()));
        }
    }
}
