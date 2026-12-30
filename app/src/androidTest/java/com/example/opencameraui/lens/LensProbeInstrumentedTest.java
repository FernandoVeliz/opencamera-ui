package com.example.opencameraui.lens;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Rect;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.util.Log;
import android.util.Size;
import android.util.SizeF;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.preview.Preview;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/** Probes logical/physical rear lenses and verifies explicit physical-camera switching. */
@RunWith(AndroidJUnit4.class)
public class LensProbeInstrumentedTest {
    private static final String TAG = "LensProbe";

    private static <T> T onActivity(ActivityScenario<MainActivity> scenario, Function<MainActivity, T> function) {
        AtomicReference<T> result = new AtomicReference<>();
        scenario.onActivity(activity -> result.set(function.apply(activity)));
        return result.get();
    }

    private static String describe(CameraCharacteristics c) {
        float[] focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        float[] aperture = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
        SizeF physical = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        Size pixel = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        Rect active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        float focalMm = focal != null && focal.length > 0 ? focal[0] : -1f;
        float fovX = -1f;
        if (focal != null && focal.length > 0 && physical != null && pixel != null && active != null) {
            float fracX = ((float) active.width()) / ((float) pixel.getWidth());
            fovX = (float) Math.toDegrees(2.0 * Math.atan2(physical.getWidth() * fracX, 2.0 * focal[0]));
        }
        return "focal=" + focalMm + "mm f=" + (aperture != null && aperture.length > 0 ? aperture[0] : -1f)
                + " sensor=" + (physical != null ? physical.getWidth() + "x" + physical.getHeight() : "?")
                + " fovX=" + fovX;
    }

    private static List<String> labels(List<QuickLens> lenses) {
        List<String> labels = new ArrayList<>();
        for (QuickLens lens : lenses) labels.add(lens.getLabel());
        return labels;
    }

    private static List<String> ids(List<QuickLens> lenses) {
        List<String> ids = new ArrayList<>();
        for (QuickLens lens : lenses) ids.add(lens.getPhysicalId());
        return ids;
    }

    private static void waitForAnyPreview(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ready = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                return preview.isPreviewStarted() && preview.getCameraController() != null;
            });
            if (ready) {
                Thread.sleep(500);
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Initial preview did not start");
    }

    private static void waitForPreview(ActivityScenario<MainActivity> scenario, int cameraIndex, String physicalId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ready = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                String currentPhysical = activity.getApplicationInterface().getCameraIdSPhysicalPref();
                boolean matches = physicalId == null ? currentPhysical == null : physicalId.equals(currentPhysical);
                return preview.isPreviewStarted() && preview.getCameraController() != null
                        && preview.getCameraController().getCameraId() == cameraIndex && matches;
            });
            if (ready) {
                Thread.sleep(1000);
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Camera " + cameraIndex + "/" + physicalId + " did not start preview");
    }

    private static void waitForSelectedLens(ActivityScenario<MainActivity> scenario, String physicalId)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            boolean ok = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                return preview.isPreviewStarted() && preview.getCameraController() != null
                        && physicalId.equals(activity.getSelectedBackLensId());
            });
            if (ok) {
                Thread.sleep(300);
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Timed out waiting for selected lens " + physicalId);
    }

    @Test
    public void probeRearLensesAndSwitchPhysicalCameras() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Thread.sleep(2500);
            CameraManager manager = (CameraManager) InstrumentationRegistryHelper.context(scenario)
                    .getSystemService(Context.CAMERA_SERVICE);
            String[] ids = manager.getCameraIdList();
            int backIndex = -1;
            String[] physicalIds = new String[0];
            for (int i = 0; i < ids.length; i++) {
                CameraCharacteristics c = manager.getCameraCharacteristics(ids[i]);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                java.util.Set<String> physical = c.getPhysicalCameraIds();
                Log.i(TAG, "logical index=" + i + " id=" + ids[i] + " facing=" + facing + " physical=" + physical + " " + describe(c));
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK && physical.size() > 1 && backIndex < 0) {
                    backIndex = i;
                    physicalIds = physical.toArray(new String[0]);
                }
            }
            assertTrue("No logical back camera with physical lenses found", backIndex >= 0);
            for (String physicalId : physicalIds) {
                CameraCharacteristics c = manager.getCameraCharacteristics(physicalId);
                Log.i(TAG, "physical id=" + physicalId + " " + describe(c));
            }

            final int logicalIndex = backIndex;
            final String[] expectedIds = new String[]{"3", "2", "5"};
            final String[] expectedLabels = new String[]{"0.6x", "1x", "3x"};

            waitForAnyPreview(scenario);
            onActivity(scenario, activity -> {
                activity.getPreview().stopShutterPriority();
                activity.resetQuickBackLenses();
                activity.userSwitchToCamera(logicalIndex, null);
                return null;
            });
            waitForPreview(scenario, logicalIndex, null);

            List<QuickLens> defaults = onActivity(scenario, MainActivity::getQuickBackLenses);
            Log.i(TAG, "DEFAULT quick lenses ids=" + ids(defaults) + " labels=" + labels(defaults));
            assertEquals(Arrays.asList(expectedIds), ids(defaults));
            assertEquals(Arrays.asList(expectedLabels), labels(defaults));
            assertEquals("2", onActivity(scenario, MainActivity::getSelectedBackLensId));

            // User assignment: subset plus custom order; empty hides the selector; reset restores defaults.
            onActivity(scenario, activity -> {
                activity.assignQuickBackLenses(Arrays.asList("5", "3", "missing", "5"));
                return null;
            });
            List<QuickLens> assigned = onActivity(scenario, MainActivity::getQuickBackLenses);
            Log.i(TAG, "ASSIGNED quick lenses ids=" + ids(assigned) + " labels=" + labels(assigned));
            assertEquals(Arrays.asList("5", "3"), ids(assigned));
            assertEquals(Arrays.asList("3x", "0.6x"), labels(assigned));

            onActivity(scenario, activity -> {
                activity.assignQuickBackLenses(Collections.emptyList());
                return null;
            });
            assertTrue("Explicit empty assignment should hide quick lenses",
                    onActivity(scenario, MainActivity::getQuickBackLenses).isEmpty());

            onActivity(scenario, activity -> {
                activity.resetQuickBackLenses();
                return null;
            });
            assertEquals(Arrays.asList(expectedIds), ids(onActivity(scenario, MainActivity::getQuickBackLenses)));

            // Quick-lens selection keeps the logical camera open when its zoom range can reach
            // the lens (so pinch-to-zoom keeps working after a manual lens choice), otherwise it
            // falls back to the explicit physical camera. Either way the selected lens must match.
            for (int i = 0; i < physicalIds.length; i++) {
                final String physicalId = physicalIds[i];
                boolean selected = onActivity(scenario, activity -> activity.selectBackLens(physicalId));
                assertTrue("selectBackLens should accept " + physicalId, selected);
                waitForSelectedLens(scenario, physicalId);
                String state = onActivity(scenario, activity -> {
                    Preview preview = activity.getPreview();
                    return "selectedLens=" + activity.getSelectedBackLensId()
                            + " prefPhysical=" + activity.getApplicationInterface().getCameraIdSPhysicalPref()
                            + " cameraIndex=" + preview.getCameraId()
                            + " supportsZoom=" + preview.supportsZoom()
                            + " zoomRatio=" + preview.getZoomRatio()
                            + " isoMax=" + preview.getMaximumISO()
                            + " expMax=" + preview.getMaximumExposureTime();
                });
                Log.i(TAG, "SWITCHED quick lens id=" + physicalId + " -> " + state);
                assertEquals("Selected lens API must report " + physicalId,
                        physicalId, onActivity(scenario, MainActivity::getSelectedBackLensId));
                Thread.sleep(350);
            }
            assertTrue("Unknown lens must be rejected",
                    !onActivity(scenario, activity -> activity.selectBackLens("no-such-lens")));

            // Back to the primary lens on the logical camera.
            boolean primarySelected = onActivity(scenario, activity -> activity.selectBackLens("2"));
            assertTrue("selectBackLens should accept the primary lens", primarySelected);
            waitForSelectedLens(scenario, "2");
            waitForPreview(scenario, logicalIndex, null);

            // Simulate the logical zoom changes that pinch-to-zoom / HAL automatic lens switching
            // performs: the selected lens must follow the current zoom ratio, then return to primary.
            List<QuickLens> lenses = onActivity(scenario, MainActivity::getQuickBackLenses);
            QuickLens primaryLens = null;
            QuickLens telephotoLens = null;
            for (QuickLens lens : lenses) {
                if (lens.isPrimary()) primaryLens = lens;
                else if (telephotoLens == null
                        || lens.getHorizontalFovDegrees() < telephotoLens.getHorizontalFovDegrees()) {
                    telephotoLens = lens;
                }
            }
            assertNotNull("Primary quick lens must exist", primaryLens);
            assertNotNull("Telephoto quick lens must exist", telephotoLens);
            final String primaryLensId = primaryLens.getPhysicalId();
            final String telephotoLensId = telephotoLens.getPhysicalId();
            final double telephotoRelative = QuickLensResolver.relativeZoom(
                    telephotoLens.getHorizontalFovDegrees(), primaryLens.getHorizontalFovDegrees());
            int telephotoIndex = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                int best = 0;
                double bestDiff = Double.MAX_VALUE;
                double target = Math.log(telephotoRelative);
                for (int i = 0; i <= preview.getMaxZoom(); i++) {
                    double diff = Math.abs(Math.log(preview.getZoomRatio(i)) - target);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        best = i;
                    }
                }
                preview.zoomTo(best, false, false);
                return best;
            });
            Log.i(TAG, "zoomTo telephoto lens " + telephotoLensId + " index=" + telephotoIndex);
            waitForSelectedLens(scenario, telephotoLensId);

            int primaryIndex = onActivity(scenario, activity -> {
                Preview preview = activity.getPreview();
                int best = 0;
                double bestDiff = Double.MAX_VALUE;
                for (int i = 0; i <= preview.getMaxZoom(); i++) {
                    double diff = Math.abs(Math.log(preview.getZoomRatio(i)));
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        best = i;
                    }
                }
                preview.zoomTo(best, false, false);
                return best;
            });
            Log.i(TAG, "zoomTo primary lens " + primaryLensId + " index=" + primaryIndex);
            waitForSelectedLens(scenario, primaryLensId);
            assertTrue("Logical back camera must keep zoom support after quick-lens selection",
                    onActivity(scenario, activity -> activity.getPreview().supportsZoom()));

            onActivity(scenario, activity -> {
                activity.userSwitchToCamera(logicalIndex, null);
                return null;
            });
            waitForPreview(scenario, logicalIndex, null);
            Log.i(TAG, "SWITCHED back to logical auto lens");
        }
    }

    private static final class InstrumentationRegistryHelper {
        static Context context(ActivityScenario<MainActivity> scenario) {
            AtomicReference<Context> ref = new AtomicReference<>();
            scenario.onActivity(activity -> ref.set(activity.getApplicationContext()));
            return ref.get();
        }
    }
}
