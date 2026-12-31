package lk.imesh.maxremote;

import android.content.Context;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.MediaCodec;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Surface;

import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** One of the phone's cameras. All camera work happens on its own thread. */
final class CameraSource implements VideoSource {
    private final CameraManager manager;
    private final boolean front;
    private final Consumer<String> failure;
    private final HandlerThread thread = new HandlerThread("camera");
    private final Handler handler;

    // Camera thread only.
    private CameraDevice device;
    private CameraCaptureSession session;
    private Surface target;
    private boolean opening;
    private boolean closed;

    CameraSource(Context context, boolean front, Consumer<String> failure) {
        manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        this.front = front;
        this.failure = failure;
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    private String cameraId() throws CameraAccessException {
        int wanted = front ? CameraCharacteristics.LENS_FACING_FRONT
                : CameraCharacteristics.LENS_FACING_BACK;
        for (String id : manager.getCameraIdList()) {
            Integer facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == wanted) return id;
        }
        throw new IllegalStateException("This phone has no " + (front ? "front" : "back") + " camera");
    }

    /** The largest size the camera offers within the limits, preferring 16:9. */
    @Override public int[] size(int longLimit, int shortLimit) throws Exception {
        StreamConfigurationMap map = manager.getCameraCharacteristics(cameraId())
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size[] sizes = map == null ? null : map.getOutputSizes(MediaCodec.class);
        Size best = null;
        long bestScore = -1;
        if (sizes != null) {
            for (Size s : sizes) {
                if (s.getWidth() > longLimit || s.getHeight() > shortLimit) continue;
                long score = (long) s.getWidth() * s.getHeight();
                if (s.getWidth() * 9 == s.getHeight() * 16) score += 1L << 40;
                if (score > bestScore) {
                    best = s;
                    bestScore = score;
                }
            }
        }
        if (best == null) return new int[]{640, 480};
        return new int[]{best.getWidth(), best.getHeight()};
    }

    @Override public void attach(Surface surface, int width, int height) {
        handler.post(() -> {
            target = surface;
            if (device != null) startSession();
            else if (!opening) open();
        });
    }

    // The activity only starts a camera after the permission has been granted.
    @SuppressWarnings("MissingPermission")
    private void open() {
        opening = true;
        try {
            manager.openCamera(cameraId(), new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice camera) {
                    opening = false;
                    if (closed) {
                        camera.close();
                        return;
                    }
                    device = camera;
                    startSession();
                }
                @Override public void onDisconnected(CameraDevice camera) {
                    camera.close();
                    device = null;
                    opening = false;
                    if (!closed) failure.accept("Another app took the camera");
                }
                @Override public void onError(CameraDevice camera, int error) {
                    camera.close();
                    device = null;
                    opening = false;
                    if (!closed) failure.accept("Camera error " + error);
                }
            }, handler);
        } catch (Exception e) {
            opening = false;
            failure.accept("Could not open the camera: " + e.getMessage());
        }
    }

    private void startSession() {
        Surface surface = target;
        CameraDevice camera = device;
        if (surface == null || camera == null) return;
        try {
            camera.createCaptureSession(Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(CameraCaptureSession ready) {
                            if (closed || surface != target || camera != device) return;
                            session = ready;
                            try {
                                CaptureRequest.Builder request =
                                        camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                                request.addTarget(surface);
                                ready.setRepeatingRequest(request.build(), null, handler);
                            } catch (Exception e) {
                                failure.accept("Could not start the camera: " + e.getMessage());
                            }
                        }
                        @Override public void onConfigureFailed(CameraCaptureSession broken) {
                            if (!closed && surface == target) failure.accept("The camera refused to start");
                        }
                    }, handler);
        } catch (Exception e) {
            failure.accept("Could not start the camera: " + e.getMessage());
        }
    }

    @Override public void detach() {
        CountDownLatch done = new CountDownLatch(1);
        handler.post(() -> {
            target = null;
            closeSession();
            done.countDown();
        });
        try {
            done.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void closeSession() {
        if (session == null) return;
        try {
            session.close();
        } catch (RuntimeException ignored) {
            // The camera is already gone.
        }
        session = null;
    }

    @Override public void close() {
        handler.post(() -> {
            closed = true;
            target = null;
            closeSession();
            if (device != null) device.close();
            device = null;
            thread.quitSafely();
        });
    }
}
