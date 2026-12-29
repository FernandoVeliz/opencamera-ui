package com.example.opencameraui.exposure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.cameracontroller.CameraController;
import net.sourceforge.opencamera.preview.Preview;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * On-device validation of shutter-priority auto ISO. Requires a physical camera with manual
 * sensor support; run explicitly against the installed debug build.
 */
@RunWith(AndroidJUnit4.class)
public class ShutterPriorityInstrumentedTest {
    private static final String TAG = "ShutterPriorityTest";
    private static final long TIMEOUT_MS = 20_000;

    private static final class Snapshot {
        boolean active;
        boolean converged;
        int iso;
        int controllerIso;
        long controllerExposure;
        long shutter;
        double errorEv;
        double targetLuma;
        double measuredLuma;
        double baselineLuma;
        boolean waitingForBaseline;
        ExposureLimit limit;
    }

    private static <T> T onActivity(ActivityScenario<MainActivity> scenario, Function<MainActivity, T> function) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(activity -> result.set(function.apply(activity)));
        return result.get();
    }

    private static Snapshot snapshot(ActivityScenario<MainActivity> scenario) {
        return onActivity(scenario, activity -> {
            Preview preview = activity.getPreview();
            Snapshot state = new Snapshot();
            state.active = preview.isShutterPriorityActive();
            state.converged = preview.isShutterPriorityConverged();
            state.iso = preview.getShutterPriorityIso();
            state.errorEv = preview.getShutterPriorityErrorEv();
            state.targetLuma = preview.getShutterPriorityTargetLuma();
            state.measuredLuma = preview.getShutterPriorityMeasuredLuma();
            state.baselineLuma = preview.getShutterPriorityBaselineLuma();
            state.waitingForBaseline = preview.isShutterPriorityWaitingForBaseline();
            state.limit = preview.getShutterPriorityLimit();
            state.shutter = preview.getShutterPriorityShutterTime();
            CameraController controller = preview.getCameraController();
            if (controller != null) {
                state.controllerIso = controller.getISO();
                state.controllerExposure = controller.getExposureTime();
            }
            return state;
        });
    }

    private static void waitForPreview(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            boolean ready = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                return preview.isPreviewStarted() && preview.getCameraController() != null;
            });
            if (ready) {
                Thread.sleep(1500); // let native AE settle and produce capture results
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Preview did not start in time");
    }

    private static long waitForAutoExposure(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            Long exposure = onActivity(scenario, activity -> {
                CameraController controller = activity.getPreview().getCameraController();
                if (controller != null && controller.captureResultHasIso() && controller.captureResultHasExposureTime()) {
                    return controller.captureResultExposureTime();
                }
                return null;
            });
            if (exposure != null && exposure > 0) {
                return exposure;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("No auto-exposure capture result in time");
    }

    private static Snapshot waitForConvergence(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        Snapshot state = snapshot(scenario);
        while (System.currentTimeMillis() < deadline) {
            state = snapshot(scenario);
            // A scene can be too bright/dark for the fixed shutter regardless of ISO. In that case
            // the loop is "settled" once ISO reaches a device boundary and a range warning is set.
            final int iso = state.iso;
            boolean atIsoBoundary = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                return iso <= preview.getMinimumISO() || iso >= preview.getMaximumISO();
            });
            boolean settledAtLimit = state.limit != ExposureLimit.NONE && atIsoBoundary;
            if (state.active && (state.converged || settledAtLimit)) {
                return state;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Shutter priority did not converge in time: errorEv=" + state.errorEv
                + " iso=" + state.iso + " limit=" + state.limit + " active=" + state.active
                + " waitingForBaseline=" + state.waitingForBaseline
                + " measuredLuma=" + state.measuredLuma + " targetLuma=" + state.targetLuma);
    }

    @Test
    public void shutterPriorityConvergesAndRespondsToEv() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPreview(scenario);

            boolean supports = onActivity(scenario, activity -> activity.getPreview().supportsShutterPriority());
            assertTrue("Camera must support shutter priority", supports);

            // Make sure each run starts without a mode left over from a previous test.
            onActivity(scenario, activity -> {
                activity.getPreview().stopShutterPriority();
                return null;
            });
            Thread.sleep(1500);

            int autoIso = onActivity(scenario, activity -> {
                CameraController controller = activity.getPreview().getCameraController();
                return controller != null && controller.captureResultHasIso() ? controller.captureResultIso() : -1;
            });
            long autoExposure = waitForAutoExposure(scenario);

            long isoMin = onActivity(scenario, activity -> (long) activity.getPreview().getMinimumISO());
            long isoMax = onActivity(scenario, activity -> (long) activity.getPreview().getMaximumISO());
            long expMin = onActivity(scenario, activity -> activity.getPreview().getMinimumExposureTime());
            long expMax = onActivity(scenario, activity -> activity.getPreview().getMaximumExposureTime());
            long shutter = Math.max(expMin, Math.min(expMax, autoExposure));

            Log.i(TAG, "native auto: iso=" + autoIso + " exposureNs=" + autoExposure
                    + " using shutterNs=" + shutter + " isoRange=" + isoMin + ".." + isoMax);
            assertTrue("Capture info must be valid", autoIso > 0 && shutter > 0);

            boolean started = onActivity(scenario, activity -> activity.getPreview().startShutterPriority(shutter, 0.0));
            assertTrue("Shutter priority should start", started);

            Snapshot base = waitForConvergence(scenario);
            Thread.sleep(1200);
            Snapshot settled = snapshot(scenario);
            Log.i(TAG, "SP settled: iso=" + settled.iso + " controllerIso=" + settled.controllerIso
                    + " errorEv=" + settled.errorEv + " target=" + settled.targetLuma
                    + " measuredLuma=" + settled.measuredLuma + " baselineLuma=" + settled.baselineLuma
                    + " limit=" + settled.limit + " shutter=" + settled.shutter
                    + " camExposure=" + settled.controllerExposure + " active=" + settled.active
                    + " converged=" + settled.converged);

            assertTrue("Shutter priority must be active", settled.active);
            assertEquals("Shutter must be held", shutter, settled.shutter);
            assertEquals("Camera exposure must match the fixed shutter", shutter, settled.controllerExposure);
            assertEquals("Controller ISO must match the reported ISO", settled.iso, settled.controllerIso);
            assertTrue("ISO must stay within the device range", settled.iso >= isoMin && settled.iso <= isoMax);
            assertEquals("Exposure should be inside range at the native auto shutter", ExposureLimit.NONE, settled.limit);
            assertTrue("Shutter priority should converge", settled.converged);
            assertTrue("Converged error should be within tolerance: " + settled.errorEv, Math.abs(settled.errorEv) <= 0.25);

            // Negative EV lowers the target and ISO; returning to 0 EV must raise it back.
            // This works even in a dim scene where native AE is already at maximum ISO.
            assertTrue(onActivity(scenario, activity -> activity.getPreview().startShutterPriority(shutter, -1.5)));
            Snapshot low = waitForConvergence(scenario);
            Thread.sleep(800);
            low = snapshot(scenario);
            Log.i(TAG, "SP -1.5EV: iso=" + low.iso + " errorEv=" + low.errorEv + " target=" + low.targetLuma
                    + " measuredLuma=" + low.measuredLuma + " limit=" + low.limit + " converged=" + low.converged
                    + " shutter=" + low.controllerExposure);
            assertEquals("Shutter must remain fixed for negative EV", shutter, low.controllerExposure);
            assertTrue("Negative EV should lower ISO below the base result unless already at min",
                    low.iso < settled.iso || low.limit == ExposureLimit.TOO_BRIGHT || low.iso == isoMin);
            assertTrue("Negative EV target must be below the 0 EV target", low.targetLuma < settled.targetLuma);

            assertTrue(onActivity(scenario, activity -> activity.getPreview().startShutterPriority(shutter, 0.0)));
            Snapshot backToZero = waitForConvergence(scenario);
            Thread.sleep(800);
            backToZero = snapshot(scenario);
            Log.i(TAG, "SP 0EV again: iso=" + backToZero.iso + " errorEv=" + backToZero.errorEv
                    + " target=" + backToZero.targetLuma + " measuredLuma=" + backToZero.measuredLuma
                    + " limit=" + backToZero.limit + " converged=" + backToZero.converged
                    + " shutter=" + backToZero.controllerExposure);
            assertEquals("Shutter must remain fixed when returning to 0 EV", shutter, backToZero.controllerExposure);
            assertTrue("Returning to 0 EV must not select a lower ISO than negative EV (" + backToZero.iso + " vs " + low.iso + ")",
                    backToZero.iso >= low.iso);

            onActivity(scenario, activity -> {
                activity.getPreview().stopShutterPriority();
                return null;
            });
            boolean activeAfterStop = snapshot(scenario).active;
            assertTrue("Stop must deactivate shutter priority", !activeAfterStop);
        }
    }

    @Test
    public void stillCaptureHoldsIsoAndKeepsShutterPriorityActive() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPreview(scenario);
            onActivity(scenario, activity -> {
                activity.getPreview().stopShutterPriority();
                return null;
            });
            Thread.sleep(1200);

            long autoExposure = waitForAutoExposure(scenario);
            long expMin = onActivity(scenario, activity -> activity.getPreview().getMinimumExposureTime());
            long expMax = onActivity(scenario, activity -> activity.getPreview().getMaximumExposureTime());
            final long shutter = Math.max(expMin, Math.min(expMax, autoExposure));

            assertTrue(onActivity(scenario, activity -> activity.getPreview().startShutterPriority(shutter, 0.0)));
            Snapshot before = waitForConvergence(scenario);
            Thread.sleep(600);
            before = snapshot(scenario);
            Log.i(TAG, "CAPTURE before: iso=" + before.iso + " errorEv=" + before.errorEv + " shutter=" + before.shutter);

            // Trigger the normal shutter action (autofocus + still capture + save).
            onActivity(scenario, activity -> {
                activity.clickedTakePhoto(null);
                return null;
            });

            boolean sawFrozen = false;
            long deadline = System.currentTimeMillis() + 10_000;
            while (System.currentTimeMillis() < deadline) {
                Boolean frozen = onActivity(scenario, activity -> activity.getPreview().isShutterPriorityFrozenForCapture());
                if (Boolean.TRUE.equals(frozen)) {
                    sawFrozen = true;
                    Snapshot during = snapshot(scenario);
                    Log.i(TAG, "CAPTURE frozen: iso=" + during.iso + " shutter=" + during.shutter
                            + " controllerIso=" + during.controllerIso + " camExposure=" + during.controllerExposure
                            + " active=" + during.active);
                    assertEquals("Shutter must be held during capture", shutter, during.controllerExposure);
                    assertEquals("Controller exposure must stay at the shutter", shutter, during.shutter);
                    assertEquals("ISO must be held during capture", before.iso, during.iso);
                    break;
                }
                Thread.sleep(15);
            }
            assertTrue("Capture should freeze the ISO loop before taking the photo", sawFrozen);

            deadline = System.currentTimeMillis() + 20_000;
            Snapshot after = snapshot(scenario);
            while (System.currentTimeMillis() < deadline) {
                boolean done = onActivity(scenario, activity -> {
                    Preview preview = activity.getPreview();
                    boolean stillBusy = preview.isTakingPhotoOrOnTimer() || preview.isShutterPriorityFrozenForCapture();
                    return !stillBusy && preview.isPreviewStarted();
                });
                after = snapshot(scenario);
                if (done) break;
                Thread.sleep(100);
            }
            Log.i(TAG, "CAPTURE after: iso=" + after.iso + " errorEv=" + after.errorEv + " shutter=" + after.shutter
                    + " camExposure=" + after.controllerExposure + " active=" + after.active
                    + " converged=" + after.converged + " frozen="
                    + onActivity(scenario, activity -> activity.getPreview().isShutterPriorityFrozenForCapture()));

            assertTrue("Shutter priority must remain active after capture", after.active);
            assertEquals("Shutter must still be held after capture", shutter, after.controllerExposure);
            assertTrue("Loop must resume after capture",
                    !onActivity(scenario, activity -> activity.getPreview().isShutterPriorityFrozenForCapture()));

            onActivity(scenario, activity -> {
                activity.getPreview().stopShutterPriority();
                return null;
            });
        }
    }
}
