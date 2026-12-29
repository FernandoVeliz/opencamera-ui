package com.example.opencameraui.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.opencameraui.exposure.ExposureLimit;
import com.example.opencameraui.exposure.IsoOptions;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.R;
import net.sourceforge.opencamera.cameracontroller.CameraController;
import net.sourceforge.opencamera.preview.Preview;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** On-device smoke test for the visible exposure control on the legacy camera screen. */
@RunWith(AndroidJUnit4.class)
public class ShutterPriorityControlInstrumentedTest {
    private static final String TAG = "SpControlTest";
    private static final long SHUTTER_1_60 = 16_666_667L;

    private interface PreviewPredicate {
        boolean test(Preview preview);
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
                Thread.sleep(1200);
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Preview did not start");
    }

    private static boolean waitFor(ActivityScenario<MainActivity> scenario, String label, PreviewPredicate predicate)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ok = onActivity(scenario, activity -> predicate.test(activity.getPreview()));
            if (ok) return true;
            Thread.sleep(120);
        }
        throw new AssertionError("Timed out waiting for: " + label);
    }

    @Test
    public void visibleControlSupportsIndependentShutterAndIsoAutomation() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPreview(scenario);
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(
                    onActivity(scenario, activity -> activity.getApplicationContext()));

            ShutterPriorityControlView control = onActivity(scenario, activity -> activity.findViewById(R.id.shutter_priority_control));
            assertTrue("Exposure control must be present", control != null);

            // Start from full Auto.
            onActivity(scenario, activity -> {
                control.selectAuto();
                control.dismissExposurePanel();
                return null;
            });
            Thread.sleep(500);
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_SHUTTER, false));
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_ISO, false));
            assertFalse(onActivity(scenario, activity -> activity.getPreview().isExposureActive()));

            // The pill opens the exposure sheet.
            onActivity(scenario, activity -> {
                control.showExposurePanel();
                return null;
            });
            Thread.sleep(300);
            assertTrue("Panel should be showing", onActivity(scenario, activity -> control.isPanelShowing()));
            assertTrue("Pill must be visible", onActivity(scenario, activity -> control.getVisibility() == android.view.View.VISIBLE));

            // Shutter manual + ISO Auto -> shutter priority.
            assertTrue(onActivity(scenario, activity -> control.selectShutterSpeed(SHUTTER_1_60)));
            assertFalse(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_SHUTTER, true));
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_ISO, false));
            waitFor(scenario, "shutter priority active and settled", p ->
                    p.isShutterPriorityActive()
                            && (p.isShutterPriorityConverged() || p.getShutterPriorityLimit() != ExposureLimit.NONE));
            final Preview[] sp = new Preview[1];
            final CameraController[] controller = new CameraController[1];
            onActivity(scenario, activity -> {
                sp[0] = activity.getPreview();
                controller[0] = activity.getPreview().getCameraController();
                return null;
            });
            Log.i(TAG, "Shutter priority: shutter=" + sp[0].getShutterPriorityShutterTime()
                    + " iso=" + sp[0].getShutterPriorityIso()
                    + " errorEv=" + sp[0].getShutterPriorityErrorEv()
                    + " converged=" + sp[0].isShutterPriorityConverged()
                    + " limit=" + sp[0].getShutterPriorityLimit());
            assertEquals("Controller and camera shutter must agree", SHUTTER_1_60, controller[0].getExposureTime());
            assertTrue("ISO loop must be controlling ISO", controller[0].isManualISO());
            assertTrue(onActivity(scenario, activity -> control.isPanelShowing()));

            // Also choosing ISO -> full manual (both fixed).
            final int manualIso = IsoOptions.DEFAULT_ISO;
            assertTrue(onActivity(scenario, activity -> control.selectIso(manualIso)));
            assertFalse(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_SHUTTER, true));
            assertFalse(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_ISO, true));
            Thread.sleep(500);
            assertTrue("Full manual must be active", onActivity(scenario, activity -> activity.getPreview().isManualExposureActive()));
            assertTrue(onActivity(scenario, activity -> !activity.getPreview().isShutterPriorityActive()));
            assertTrue(onActivity(scenario, activity -> !activity.getPreview().isIsoPriorityActive()));
            long manualShutterCamera = onActivity(scenario, activity -> activity.getPreview().getCameraController().getExposureTime());
            int manualIsoCamera = onActivity(scenario, activity -> activity.getPreview().getCameraController().getISO());
            assertEquals(SHUTTER_1_60, manualShutterCamera);
            assertEquals(manualIso, manualIsoCamera);
            Log.i(TAG, "Full manual: shutter=" + SHUTTER_1_60 + " iso=" + manualIso);

            // Shutter back to Auto while ISO stays manual -> ISO priority (fixed ISO, auto shutter).
            assertTrue(onActivity(scenario, activity -> control.setShutterAuto(true)));
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_SHUTTER, false));
            assertFalse(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_ISO, true));
            waitFor(scenario, "ISO priority active and settled", p ->
                    p.isIsoPriorityActive()
                            && (p.isIsoPriorityConverged() || p.getIsoPriorityLimit() != ExposureLimit.NONE));
            final Preview[] isoP = new Preview[1];
            final CameraController[] isoController = new CameraController[1];
            onActivity(scenario, activity -> {
                isoP[0] = activity.getPreview();
                isoController[0] = activity.getPreview().getCameraController();
                return null;
            });
            Log.i(TAG, "ISO priority: iso=" + isoController[0].getISO()
                    + " shutter=" + isoP[0].getIsoPriorityShutterTime()
                    + " errorEv=" + isoP[0].getIsoPriorityErrorEv()
                    + " converged=" + isoP[0].isIsoPriorityConverged()
                    + " limit=" + isoP[0].getIsoPriorityLimit());
            assertEquals("Manual ISO must be held in ISO priority", manualIso, isoController[0].getISO());
            assertEquals("Camera shutter must match loop shutter", isoP[0].getIsoPriorityShutterTime(), isoController[0].getExposureTime());
            assertTrue("ISO output must remain fixed while shutter varies", isoController[0].isManualISO());
            assertTrue("ISO priority shutter must stay on the allowed grid", isoP[0].getIsoPriorityShutterTime() >= 125_000L
                    && isoP[0].getIsoPriorityShutterTime() <= 200_000_000L);

            // ISO back to Auto while shutter is already Auto -> native Camera2 AE.
            assertTrue(onActivity(scenario, activity -> control.setIsoAuto(true)));
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_SHUTTER, false));
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_AUTO_ISO, false));
            Thread.sleep(500);
            assertFalse(onActivity(scenario, activity -> activity.getPreview().isExposureActive()));
            assertFalse(onActivity(scenario, activity -> activity.getPreview().isShutterPriorityActive()));
            assertFalse(onActivity(scenario, activity -> activity.getPreview().isIsoPriorityActive()));
            assertFalse("Native auto must not remain in manual ISO", onActivity(scenario, activity -> activity.getPreview().getCameraController().isManualISO()));

            onActivity(scenario, activity -> {
                control.dismissExposurePanel();
                return null;
            });
            Thread.sleep(200);
            assertFalse(onActivity(scenario, activity -> control.isPanelShowing()));
        }
    }
}
