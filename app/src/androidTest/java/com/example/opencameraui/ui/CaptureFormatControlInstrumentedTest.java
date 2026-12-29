package com.example.opencameraui.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.opencameraui.capture.CaptureFormat;
import com.example.opencameraui.exposure.ExposureLimit;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.R;
import net.sourceforge.opencamera.preview.Preview;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** On-device smoke test for the visible JPG / RAW / JPG+RAW selector. */
@RunWith(AndroidJUnit4.class)
public class CaptureFormatControlInstrumentedTest {
    private interface FormatPredicate {
        boolean test(Preview preview, CaptureFormatControlView control, SharedPreferences prefs);
    }

    private static <T> T onActivity(ActivityScenario<MainActivity> scenario, Function<MainActivity, T> function) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(activity -> result.set(function.apply(activity)));
        return result.get();
    }

    private static void waitForPreview(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ready = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                return preview.isPreviewStarted() && preview.getCameraController() != null;
            });
            if (ready) {
                Thread.sleep(800);
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Preview did not start");
    }

    private static void waitFor(ActivityScenario<MainActivity> scenario, String label, FormatPredicate predicate)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ok = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                CaptureFormatControlView control = activity.findViewById(R.id.capture_format_control);
                SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity.getApplicationContext());
                return preview.getCameraController() != null && preview.isPreviewStarted()
                        && control.getVisibility() == android.view.View.VISIBLE
                        && predicate.test(preview, control, prefs);
            });
            if (ok) return;
            Thread.sleep(150);
        }
        throw new AssertionError("Timed out waiting for: " + label);
    }

    @Test
    public void selectorSwitchesBetweenJpgRawAndJpgRawAndPersistsUpstreamRawPreference() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPreview(scenario);
            CaptureFormatControlView control = onActivity(scenario, activity -> activity.findViewById(R.id.capture_format_control));
            assertTrue("Capture format selector must be present", control != null);

            // Start from JPG so the test does not depend on previous preference state.
            onActivity(scenario, activity -> control.selectFormat(CaptureFormat.JPG));
            Thread.sleep(1600);
            waitForPreview(scenario);
            waitFor(scenario, "JPG selected", (preview, view, prefs) ->
                    view.getRequestedFormat() == CaptureFormat.JPG
                            && view.getEffectiveFormat() == CaptureFormat.JPG
                            && "preference_raw_no".equals(prefs.getString(CaptureFormat.PREF_KEY, "")));

            // JPG -> RAW reconfigures the RAW-capable capture pipeline.
            assertTrue(onActivity(scenario, activity -> control.selectFormat(CaptureFormat.RAW)));
            Thread.sleep(1500);
            waitForPreview(scenario);
            waitFor(scenario, "RAW selected", (preview, view, prefs) ->
                    view.getRequestedFormat() == CaptureFormat.RAW
                            && view.getEffectiveFormat() == CaptureFormat.RAW
                            && "preference_raw_only".equals(prefs.getString(CaptureFormat.PREF_KEY, "")));

            // RAW <-> JPG+RAW only changes the save policy; no camera restart is required.
            assertTrue(onActivity(scenario, activity -> control.selectFormat(CaptureFormat.JPG_RAW)));
            waitFor(scenario, "JPG+RAW selected", (preview, view, prefs) ->
                    view.getRequestedFormat() == CaptureFormat.JPG_RAW
                            && view.getEffectiveFormat() == CaptureFormat.JPG_RAW
                            && "preference_raw_yes".equals(prefs.getString(CaptureFormat.PREF_KEY, "")));

            assertTrue(onActivity(scenario, activity -> control.selectFormat(CaptureFormat.RAW)));
            waitFor(scenario, "RAW selected again", (preview, view, prefs) ->
                    view.getRequestedFormat() == CaptureFormat.RAW
                            && "preference_raw_only".equals(prefs.getString(CaptureFormat.PREF_KEY, "")));

            // RAW -> JPG disables RAW output again and returns to the plain JPEG pipeline.
            assertTrue(onActivity(scenario, activity -> control.selectFormat(CaptureFormat.JPG)));
            Thread.sleep(1500);
            waitForPreview(scenario);
            waitFor(scenario, "JPG selected again", (preview, view, prefs) ->
                    view.getRequestedFormat() == CaptureFormat.JPG
                            && view.getEffectiveFormat() == CaptureFormat.JPG
                            && "preference_raw_no".equals(prefs.getString(CaptureFormat.PREF_KEY, "")));
            assertEquals(CaptureFormat.values().length, 3);
        }
    }

    @Test
    public void formatSwitchDuringShutterPriorityReappliesLoop() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPreview(scenario);
            CaptureFormatControlView formatControl = onActivity(scenario, activity -> activity.findViewById(R.id.capture_format_control));
            ShutterPriorityControlView exposureControl = onActivity(scenario, activity -> activity.findViewById(R.id.shutter_priority_control));

            // Normalize to JPG and Auto before starting the loop.
            onActivity(scenario, activity -> formatControl.selectFormat(CaptureFormat.JPG));
            Thread.sleep(1500);
            waitForPreview(scenario);
            onActivity(scenario, activity -> {
                exposureControl.selectAuto();
                return null;
            });
            Thread.sleep(400);

            final long shutter = 16_666_667L;
            assertTrue(onActivity(scenario, activity -> exposureControl.selectShutterSpeed(shutter)));
            waitForActiveManualLoop(scenario, "shutter priority active on JPG", shutter);

            // JPG -> RAW reconfigures the camera through setupCamera() on the same controller.
            // The loop must be re-armed against the reconfigured controller instead of being
            // left marked active with a controller that has been reset to auto ISO.
            assertTrue(onActivity(scenario, activity -> formatControl.selectFormat(CaptureFormat.RAW)));
            waitForActiveManualLoop(scenario, "shutter priority re-armed after switching to RAW", shutter);

            // RAW -> JPG reconfigures again in the other direction.
            Thread.sleep(1100);
            assertTrue(onActivity(scenario, activity -> formatControl.selectFormat(CaptureFormat.JPG)));
            waitForActiveManualLoop(scenario, "shutter priority re-armed after switching back to JPG", shutter);

            // Returning to Auto must still deactivate the loop and restore native AE.
            onActivity(scenario, activity -> {
                exposureControl.selectAuto();
                return null;
            });
            long deadline = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < deadline) {
                boolean auto = onActivity(scenario, activity -> {
                    Preview preview = activity.getPreview();
                    return preview.isPreviewStarted() && preview.getCameraController() != null
                            && !preview.isShutterPriorityActive()
                            && !preview.getCameraController().isManualISO();
                });
                if (auto) return;
                Thread.sleep(120);
            }
            throw new AssertionError("Timed out waiting for Auto exposure to restore native AE");
        }
    }

    private static void waitForActiveManualLoop(ActivityScenario<MainActivity> scenario, String label, long shutter)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        String last = "";
        while (System.currentTimeMillis() < deadline) {
            last = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                if (!preview.isPreviewStarted() || preview.getCameraController() == null) return "preview not started";
                if (!preview.isShutterPriorityActive()) return "loop not active";
                if (!preview.getCameraController().isManualISO()) return "controller still on auto ISO";
                if (preview.getCameraController().getISO() <= 0) return "controller ISO is not positive";
                if (preview.getCameraController().getExposureTime() != shutter) return "controller shutter mismatch";
                if (preview.getShutterPriorityShutterTime() != shutter) return "loop shutter mismatch";
                if (!preview.isShutterPriorityConverged() && preview.getShutterPriorityLimit() == ExposureLimit.NONE)
                    return "loop not converged";
                return "ok:" + preview.getCameraController().getISO();
            });
            if (last != null && last.startsWith("ok:")) return;
            Thread.sleep(120);
        }
        throw new AssertionError("Timed out waiting for " + label + " (last=" + last + ")");
    }
}
