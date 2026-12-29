package com.example.opencameraui.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.example.opencameraui.capture.CaptureFormat;
import com.example.opencameraui.exposure.ExposureLimit;
import com.example.opencameraui.lens.QuickLens;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.R;
import net.sourceforge.opencamera.preview.Preview;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** On-device smoke test for the visible rear-lens row and Quick lenses assignment sheet. */
@RunWith(AndroidJUnit4.class)
public class QuickLensControlInstrumentedTest {
    private static final String TAG = "QuickLensControlTest";

    private interface Check {
        boolean test(MainActivity activity, Preview preview, QuickLensControlView control);
    }

    private static <T> T onActivity(ActivityScenario<MainActivity> scenario, Function<MainActivity, T> function) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(activity -> result.set(function.apply(activity)));
        return result.get();
    }

    private static void waitFor(ActivityScenario<MainActivity> scenario, String label, Check check)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ok = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                QuickLensControlView control = activity.findViewById(R.id.quick_lens_control);
                return control != null && check.test(activity, preview, control);
            });
            if (ok) return;
            Thread.sleep(120);
        }
        throw new AssertionError("Timed out waiting for: " + label);
    }

    private static List<String> ids(List<QuickLens> lenses) {
        java.util.ArrayList<String> ids = new java.util.ArrayList<>();
        for (QuickLens lens : lenses) ids.add(lens.getPhysicalId());
        return ids;
    }

    private static List<String> labels(List<QuickLens> lenses) {
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        for (QuickLens lens : lenses) labels.add(lens.getLabel());
        return labels;
    }

    @Test
    public void quickLensRowSwitchesLensesAndSheetAssignsSubsetWithAtLeastOneKept() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            // Start from a clean default on the logical back camera.
            onActivity(scenario, activity -> {
                activity.resetQuickBackLenses();
                activity.userSwitchToCamera(0, null);
                return null;
            });
            waitFor(scenario, "back camera preview and quick row", (activity, preview, control) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && activity.getSelectedBackLensId() != null
                            && control.getVisibility() == android.view.View.VISIBLE);

            List<QuickLens> available = onActivity(scenario, MainActivity::getAvailableBackQuickLenses);
            List<QuickLens> defaults = onActivity(scenario, MainActivity::getQuickBackLenses);
            Log.i(TAG, "available=" + labels(available) + " ids=" + ids(available));
            Log.i(TAG, "defaults=" + labels(defaults) + " ids=" + ids(defaults));
            assertTrue("Logical back camera should expose at least two physical lenses", available.size() >= 2);
            assertEquals("Default quick lenses should include every available lens", available.size(), defaults.size());
            assertEquals("Default quick lenses should be ordered widest to narrowest", ids(available), ids(defaults));

            QuickLensControlView control = onActivity(scenario, activity -> activity.findViewById(R.id.quick_lens_control));

            // Sheet opens; row hides while the translucent sheet is visible.
            onActivity(scenario, activity -> {
                control.showLensSheet();
                return null;
            });
            Thread.sleep(350);
            assertTrue("Lens sheet should be showing", onActivity(scenario, activity -> control.isLensSheetShowing()));
            assertFalse("Quick row should be hidden while the sheet is open",
                    onActivity(scenario, activity -> control.getVisibility() == android.view.View.VISIBLE));

            // Hide every non-active lens. The active lens stays visible so there is no implicit
            // switch while toggling.
            final String activeId = onActivity(scenario, MainActivity::getSelectedBackLensId);
            assertNotNull("A back lens should be active", activeId);
            for (QuickLens lens : available) {
                if (lens.getPhysicalId().equals(activeId)) continue;
                final String hiddenId = lens.getPhysicalId();
                assertTrue("Hiding " + hiddenId + " should be accepted",
                        onActivity(scenario, activity -> control.setLensIncluded(hiddenId, false)));
                assertFalse("Hidden lens must disappear from quick row",
                        onActivity(scenario, activity -> ids(activity.getQuickBackLenses()).contains(hiddenId)));
            }
            assertEquals("Only the active lens should remain assigned",
                    java.util.Collections.singletonList(activeId),
                    ids(onActivity(scenario, MainActivity::getQuickBackLenses)));
            assertFalse("Removing the final quick lens must be rejected",
                    onActivity(scenario, activity -> control.setLensIncluded(activeId, false)));
            int remainingLenses = onActivity(scenario, activity -> activity.getQuickBackLenses().size());
            assertEquals("One lens must remain in the quick row", 1, remainingLenses);

            // Reset restores all lenses, widest to narrowest.
            onActivity(scenario, activity -> {
                control.resetLensDefaults();
                return null;
            });
            assertEquals("Reset must restore every available lens", ids(available),
                    ids(onActivity(scenario, MainActivity::getQuickBackLenses)));

            // Close the sheet and confirm the quick row returns.
            onActivity(scenario, activity -> {
                control.dismissLensSheet();
                return null;
            });
            waitFor(scenario, "quick row restored after sheet dismissal", (activity, preview, view) ->
                    !view.isLensSheetShowing() && view.getVisibility() == android.view.View.VISIBLE);

            String foundPrimary = null;
            for (QuickLens lens : available) if (lens.isPrimary()) foundPrimary = lens.getPhysicalId();
            assertNotNull("A primary lens must exist", foundPrimary);
            final String primaryId = foundPrimary;
            String foundOther = null;
            for (QuickLens lens : available) {
                if (!lens.isPrimary()) { foundOther = lens.getPhysicalId(); break; }
            }
            assertNotNull("A non-primary lens must exist", foundOther);
            final String otherId = foundOther;

            // Switch to a non-primary lens through the quick row.
            boolean acceptedOther = onActivity(scenario, activity -> {
                if (otherId.equals(activity.getSelectedBackLensId())) return true;
                return control.selectLens(otherId);
            });
            assertTrue("Quick row should accept selecting " + otherId, acceptedOther);
            Thread.sleep(1000);
            waitFor(scenario, "switched to non-primary lens " + otherId, (activity, preview, view) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && otherId.equals(activity.getSelectedBackLensId())
                            && otherId.equals(view.getSelectedLensId())
                            && view.getVisibility() == android.view.View.VISIBLE);
            Thread.sleep(350); // let the switch settle guard clear

            // Hiding the active lens from the sheet removes it from the assignment, and once the
            // sheet closes the row falls back to the primary lens (still shown).
            onActivity(scenario, activity -> {
                control.showLensSheet();
                return null;
            });
            Thread.sleep(300);
            assertTrue("Lens sheet should reopen", onActivity(scenario, activity -> control.isLensSheetShowing()));
            assertTrue("Hiding the active lens should be accepted",
                    onActivity(scenario, activity -> control.setLensIncluded(otherId, false)));
            assertFalse("Hiding the active lens removes it from the assignment",
                    onActivity(scenario, activity -> ids(activity.getQuickBackLenses()).contains(otherId)));
            onActivity(scenario, activity -> {
                control.dismissLensSheet();
                return null;
            });
            waitFor(scenario, "active-lens hide falls back to primary", (activity, preview, view) ->
                    !view.isLensSheetShowing() && view.getVisibility() == android.view.View.VISIBLE
                            && preview.isPreviewStarted() && preview.getCameraController() != null
                            && primaryId.equals(activity.getSelectedBackLensId())
                            && primaryId.equals(view.getSelectedLensId()));
            Log.i(TAG, "Hiding active lens " + otherId + " fell back to primary " + primaryId);

            // Restore defaults before testing lens switching with a live exposure loop.
            onActivity(scenario, activity -> {
                control.resetLensDefaults();
                return null;
            });
            waitFor(scenario, "defaults restored after fallback", (activity, preview, view) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && ids(activity.getQuickBackLenses()).equals(ids(available)));

            // Put the engine into shutter priority so lens switches are tested with a live loop.
            final long shutter1_60 = 16_666_667L;
            ShutterPriorityControlView exposureControl = onActivity(scenario, activity -> activity.findViewById(R.id.shutter_priority_control));
            onActivity(scenario, activity -> {
                exposureControl.selectAuto();
                return null;
            });
            Thread.sleep(300);
            assertTrue(onActivity(scenario, activity -> exposureControl.selectShutterSpeed(shutter1_60)));
            waitFor(scenario, "shutter priority active on default rear lens", (activity, preview, view) ->
                    preview.isShutterPriorityActive()
                            && (preview.isShutterPriorityConverged() || preview.getShutterPriorityLimit() != ExposureLimit.NONE));

            // Switch lenses through the quick row: another physical lens (ultra-wide on Edge 50 Pro),
            // then primary. The requested shutter-priority loop must re-arm on each new lens and
            // use that lens's own ISO range.
            boolean accepted = onActivity(scenario, activity -> control.selectLens(otherId));
            assertTrue("Quick row should accept selecting " + otherId, accepted);
            final String targetOther = otherId;
            Thread.sleep(1200);
            waitFor(scenario, "switched to lens " + targetOther + " with shutter priority active", (activity, preview, view) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && targetOther.equals(activity.getSelectedBackLensId())
                            && targetOther.equals(view.getSelectedLensId())
                            && preview.isShutterPriorityActive()
                            && preview.getShutterPriorityShutterTime() == shutter1_60
                            && (preview.isShutterPriorityConverged() || preview.getShutterPriorityLimit() != ExposureLimit.NONE));
            int otherIsoMax = onActivity(scenario, activity -> activity.getPreview().getMaximumISO());
            int otherIso = onActivity(scenario, activity -> activity.getPreview().getCameraController().getISO());
            Log.i(TAG, "Switched via quick row to " + targetOther + " isoMax=" + otherIsoMax + " activeIso=" + otherIso
                    + " shutter=" + onActivity(scenario, activity -> activity.getPreview().getShutterPriorityShutterTime()));
            assertTrue("Active ISO must not exceed the new lens maximum", otherIso <= otherIsoMax);

            // Wait out the settle window, then switch back to primary using the row.
            Thread.sleep(400);
            boolean acceptedPrimary = onActivity(scenario, activity -> control.selectLens(primaryId));
            assertTrue("Quick row should accept selecting primary " + primaryId, acceptedPrimary);
            Thread.sleep(1200);
            waitFor(scenario, "switched back to primary lens with shutter priority active", (activity, preview, view) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && primaryId.equals(activity.getSelectedBackLensId())
                            && primaryId.equals(view.getSelectedLensId())
                            && preview.isShutterPriorityActive()
                            && preview.getShutterPriorityShutterTime() == shutter1_60
                            && (preview.isShutterPriorityConverged() || preview.getShutterPriorityLimit() != ExposureLimit.NONE));
            Log.i(TAG, "Switched back to primary lens with shutter priority active, isoMax="
                    + onActivity(scenario, activity -> activity.getPreview().getMaximumISO()));

            // Capture format selection survives a camera switch within the same RAW-capable lens
            // set: select RAW, switch to the other lens, and verify the selector still reports RAW.
            CaptureFormatControlView formatControl = onActivity(scenario, activity -> activity.findViewById(R.id.capture_format_control));
            onActivity(scenario, activity -> formatControl.selectFormat(CaptureFormat.JPG));
            Thread.sleep(1500);
            waitFor(scenario, "JPG selected before format switch check", (activity, preview, view) -> {
                CaptureFormatControlView formats = activity.findViewById(R.id.capture_format_control);
                return preview.isPreviewStarted() && preview.getCameraController() != null
                        && formats.getEffectiveFormat() == CaptureFormat.JPG
                        && "preference_raw_no".equals(android.preference.PreferenceManager
                                .getDefaultSharedPreferences(activity.getApplicationContext())
                                .getString(CaptureFormat.PREF_KEY, ""));
            });
            assertTrue("RAW should be selectable on the primary lens",
                    onActivity(scenario, activity -> formatControl.selectFormat(CaptureFormat.RAW)));
            Thread.sleep(1500);
            waitFor(scenario, "RAW selected before lens switch", (activity, preview, view) -> {
                CaptureFormatControlView formats = activity.findViewById(R.id.capture_format_control);
                return preview.isPreviewStarted() && preview.getCameraController() != null
                        && formats.getRequestedFormat() == CaptureFormat.RAW
                        && formats.getEffectiveFormat() == CaptureFormat.RAW;
            });
            Thread.sleep(400);
            assertTrue("Quick row should accept switching lens with RAW selected",
                    onActivity(scenario, activity -> control.selectLens(otherId)));
            Thread.sleep(1200);
            waitFor(scenario, "RAW selection survives switch to " + otherId, (activity, preview, view) -> {
                CaptureFormatControlView formats = activity.findViewById(R.id.capture_format_control);
                return preview.isPreviewStarted() && preview.getCameraController() != null
                        && otherId.equals(activity.getSelectedBackLensId())
                        && formats.getEffectiveFormat() == CaptureFormat.RAW
                        && "preference_raw_only".equals(android.preference.PreferenceManager
                                .getDefaultSharedPreferences(activity.getApplicationContext())
                                .getString(CaptureFormat.PREF_KEY, ""));
            });
            Log.i(TAG, "RAW format survived switch to lens " + otherId);

            // Leave the selector and exposure in a neutral state before switching to the front camera.
            onActivity(scenario, activity -> {
                exposureControl.selectAuto();
                return null;
            });
            Thread.sleep(300);
            onActivity(scenario, activity -> formatControl.selectFormat(CaptureFormat.JPG));
            Thread.sleep(1500);
            waitFor(scenario, "JPG restored at end of format check", (activity, preview, view) -> {
                CaptureFormatControlView formats = activity.findViewById(R.id.capture_format_control);
                return preview.isPreviewStarted() && preview.getCameraController() != null
                        && formats.getEffectiveFormat() == CaptureFormat.JPG;
            });

            // Front camera: the back-lens quick row must disappear.
            onActivity(scenario, activity -> {
                activity.userSwitchToCamera(1, null);
                return null;
            });
            waitFor(scenario, "front camera hides quick lens row", (activity, preview, view) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && activity.getSelectedBackLensId() == null
                            && view.getVisibility() == android.view.View.GONE);
            Log.i(TAG, "Quick lens row hidden on front camera");

            // Return to the logical back camera and defaults.
            onActivity(scenario, activity -> {
                activity.resetQuickBackLenses();
                activity.userSwitchToCamera(0, null);
                return null;
            });
            waitFor(scenario, "quick row restored on back camera", (activity, preview, view) ->
                    preview.isPreviewStarted() && preview.getCameraController() != null
                            && activity.getSelectedBackLensId() != null
                            && view.getVisibility() == android.view.View.VISIBLE);
        }
    }
}
