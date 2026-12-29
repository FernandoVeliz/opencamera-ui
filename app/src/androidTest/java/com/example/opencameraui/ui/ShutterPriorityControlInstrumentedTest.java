package com.example.opencameraui.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.opencameraui.exposure.ExposureLimit;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.R;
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

    @Test
    public void visibleControlOpensPanelAndSwitchesAutoAndShutterPriority() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            waitForPreview(scenario);
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(
                    onActivity(scenario, activity -> activity.getApplicationContext()));

            ShutterPriorityControlView control = onActivity(scenario, activity -> activity.findViewById(R.id.shutter_priority_control));
            assertTrue("Exposure control must be present", control != null);

            // Start from Auto so the test does not depend on prior app state.
            onActivity(scenario, activity -> {
                control.selectAuto();
                control.dismissExposurePanel();
                return null;
            });
            Thread.sleep(400);
            assertFalse(onActivity(scenario, activity -> activity.getPreview().isShutterPriorityActive()));
            assertFalse(prefs.getBoolean(ShutterPriorityControlView.KEY_ENABLED, true));

            // The pill opens the exposure panel.
            onActivity(scenario, activity -> {
                control.showExposurePanel();
                return null;
            });
            Thread.sleep(300);
            assertTrue("Panel should be showing after tapping the pill", onActivity(scenario, activity -> control.isPanelShowing()));

            // Choosing a shutter speed enables shutter priority and persists the choice.
            boolean accepted = onActivity(scenario, activity -> control.selectShutterSpeed(SHUTTER_1_60));
            assertTrue("1/60 s should be accepted on a manual-capable camera", accepted);
            assertTrue(prefs.getBoolean(ShutterPriorityControlView.KEY_ENABLED, false));
            assertTrue(prefs.getLong(ShutterPriorityControlView.KEY_SHUTTER_NS, -1L) == SHUTTER_1_60);

            long deadline = System.currentTimeMillis() + 15_000;
            boolean settled = false;
            while (System.currentTimeMillis() < deadline) {
                settled = onActivity(scenario, activity -> {
                    Preview p = activity.getPreview();
                    return p.isShutterPriorityActive()
                            && (p.isShutterPriorityConverged() || p.getShutterPriorityLimit() != ExposureLimit.NONE);
                });
                if (settled) break;
                Thread.sleep(120);
            }
            assertTrue("Shutter priority should activate and either converge or report a limit", settled);
            final Preview[] live = new Preview[1];
            onActivity(scenario, activity -> {
                live[0] = activity.getPreview();
                return null;
            });
            Log.i(TAG, "Active: shutter=" + live[0].getShutterPriorityShutterTime()
                    + " iso=" + live[0].getShutterPriorityIso()
                    + " errorEv=" + live[0].getShutterPriorityErrorEv()
                    + " converged=" + live[0].isShutterPriorityConverged()
                    + " limit=" + live[0].getShutterPriorityLimit());
            assertTrue("Controller and camera must agree on the held shutter",
                    onActivity(scenario, activity -> activity.getPreview().getShutterPriorityShutterTime()
                            == activity.getPreview().getCameraController().getExposureTime()));
            assertTrue("Panel stays open while adjusting and shows live state", onActivity(scenario, activity -> control.isPanelShowing()));
            assertTrue("Pill must be visible", onActivity(scenario, activity -> control.getVisibility() == android.view.View.VISIBLE));

            // Switching back to Auto restores native AE and clears the persisted active flag.
            onActivity(scenario, activity -> {
                control.selectAuto();
                return null;
            });
            Thread.sleep(500);
            assertFalse("Auto must stop shutter priority", onActivity(scenario, activity -> activity.getPreview().isShutterPriorityActive()));
            assertFalse("Auto must stop waiting for a baseline", onActivity(scenario, activity -> activity.getPreview().isShutterPriorityWaitingForBaseline()));
            assertFalse(prefs.getBoolean(ShutterPriorityControlView.KEY_ENABLED, true));
            assertFalse("Already-selected camera auto mode must not be in manual ISO", onActivity(scenario, activity -> activity.getPreview().getCameraController().isManualISO()));

            onActivity(scenario, activity -> {
                control.dismissExposurePanel();
                return null;
            });
            Thread.sleep(200);
            assertFalse(onActivity(scenario, activity -> control.isPanelShowing()));
        }
    }
}
