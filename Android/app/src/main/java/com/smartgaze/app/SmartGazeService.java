/*
 * Copyright 2024 Google LLC
 * Modified by the Smart Gaze team in 2026 (renamed, extended and commented).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.smartgaze.app;

import static java.lang.Math.max;
import static java.lang.Math.round;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Point;
import android.os.Build.VERSION;
import android.os.Build.VERSION_CODES;
import android.os.Handler;
import android.os.Message;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/*
 * [Urdu]
 * Yeh app ka dil hai: Android ki accessibility service jo hamesha background mein chalti hai.
 * Camera se har frame leti hai, FaceTracker se chehra parhwati hai, CursorMover se cursor
 * hilati hai, aur gesture (triple blink, mouth right) aur hold controls ko chalati hai.
 * Har 16 ms par "tick" chalta hai jo screen par sab kuch update karta hai.
 */
/** The cursor service of Smart Gaze app. */
@SuppressLint("UnprotectedReceiver") // All of the broadcasts can only be sent by system.
public class SmartGazeService extends AccessibilityService implements LifecycleOwner {
    private static final String TAG = "SmartGazeService";

    /** Limit UI update rate to 60 fps */
    public static final int TICK_MS = 16;

    /** Limit the FaceLandmark detect rate. */
    private static final int MIN_FRAME_GAP_MS = 30;




    private static final int IMAGE_ANALYZER_WIDTH = 300;
    private static final int IMAGE_ANALYZER_HEIGHT = 400;
    OverlayManager overlays;
    public CursorMover cursorMover;
    private FaceTracker faceTracker;
    public WindowManager windowManager;
    private Handler tickHandler;
    public Point screenSize;

    private ProcessCameraProvider cameraProvider;

    /** Blocking ML operations are performed using this executor */
    private ExecutorService backgroundExecutor;

    private LifecycleRegistry lifecycleRegistry;
    private ListenableFuture<ProcessCameraProvider> cameraProviderFuture;
    private long lastFrameSentMs = 0;
    private BroadcastReceiver setStateReceiver;
    private BroadcastReceiver askStateReceiver;
    private BroadcastReceiver cursorSettingsReceiver;
    private BroadcastReceiver gestureSettingsReceiver;
    private BroadcastReceiver scorePreviewReceiver;

    /** This is state of cursor. */
    public enum ServiceState {
        ENABLE,
        DISABLE,
        /**
         * For user to see themself in config page. Remove buttons and make camera feed static.
         */
        PREVIEW
    }

    private ServiceState serviceState = ServiceState.DISABLE;

    /** Tells the UI when a reel feed (Shorts, Reels, TikTok) opens or closes. */
    private ScreenWatcher screenWatcher;

    /** The setting app may request the float blendshape score. */
    private String previewGestureName = "";

    /** Should we send blendshape score to front-end or not. */
    private boolean sendScores = false;

    /** A face result older than this is "lost": holds must not press with a cursor frozen by that. */
    private static final long FACE_FRESH_MS = 300;

    /** Cursor position when the current triple-blink sequence began (where it will tap). */
    private long blinkTapId = -1;
    private int[] blinkTapPosition = null;

    // Settings screens ke messages (broadcasts) sunne ke liye receivers register karta hai.
    @SuppressLint({"UnspecifiedRegisterReceiverFlag", "ObsoleteSdkInt"})
    private void registerReceivers() {

        // Initialize the broadcast receiver
        cursorSettingsReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String configName = intent.getStringExtra("configName");
                    cursorMover.cursorSettings.reload(configName);
                }
            };

        gestureSettingsReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String configName = intent.getStringExtra("configName");
                    cursorMover.gestureSettings.reload(
                        configName);
                }
            };

        setStateReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    int receivedEnumValue = intent.getIntExtra("state", -1);
                    Log.i(TAG, "setStateReceiver: " + ServiceState.values()[receivedEnumValue]);

                    // Target state to be changing.
                    switch (ServiceState.values()[receivedEnumValue]) {
                        case ENABLE:
                            enableService();
                            break;
                        case DISABLE:
                            disableService();
                            break;
                        case PREVIEW:
                            enterPreviewMode();
                            break;
                    }
                }
            };

        askStateReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String state = intent.getStringExtra("state");
                    sendServiceState(state);
                }
            };

        scorePreviewReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    sendScores = intent.getBooleanExtra("enable", false);
                    previewGestureName = intent.getStringExtra("gestureName");
                }
            };

        if (VERSION.SDK_INT >= VERSION_CODES.TIRAMISU) {
            registerReceiver(
                setStateReceiver, new IntentFilter("com.smartgaze.app.SET_SERVICE_STATE"), RECEIVER_EXPORTED);
            registerReceiver(
                askStateReceiver,
                new IntentFilter("com.smartgaze.app.ASK_SERVICE_STATE"),
                RECEIVER_EXPORTED);
            registerReceiver(
                cursorSettingsReceiver,
                new IntentFilter("com.smartgaze.app.RELOAD_CURSOR_SETTINGS"),
                RECEIVER_EXPORTED);
            registerReceiver(
                gestureSettingsReceiver,
                new IntentFilter("com.smartgaze.app.RELOAD_GESTURE_SETTINGS"),
                RECEIVER_EXPORTED);
            registerReceiver(
                scorePreviewReceiver, new IntentFilter("com.smartgaze.app.SCORE_PREVIEW"), RECEIVER_EXPORTED);
            registerReceiver(
                overlays.flyInWindowReceiver,
                new IntentFilter("com.smartgaze.app.CAMERA_BOX_IN"),
                RECEIVER_EXPORTED);
            registerReceiver(
                overlays.flyOutWindowReceiver,
                new IntentFilter("com.smartgaze.app.CAMERA_BOX_OUT"),
                RECEIVER_EXPORTED);
        } else {
            registerReceiver(setStateReceiver, new IntentFilter("com.smartgaze.app.SET_SERVICE_STATE"));
            registerReceiver(askStateReceiver, new IntentFilter("com.smartgaze.app.ASK_SERVICE_STATE"));
            registerReceiver(cursorSettingsReceiver, new IntentFilter("com.smartgaze.app.RELOAD_CURSOR_SETTINGS"));
            registerReceiver(
                gestureSettingsReceiver, new IntentFilter("com.smartgaze.app.RELOAD_GESTURE_SETTINGS"));
            registerReceiver(scorePreviewReceiver, new IntentFilter("com.smartgaze.app.SCORE_PREVIEW"));
            registerReceiver(
                overlays.flyInWindowReceiver, new IntentFilter("com.smartgaze.app.CAMERA_BOX_IN"));
            registerReceiver(
                overlays.flyOutWindowReceiver, new IntentFilter("com.smartgaze.app.CAMERA_BOX_OUT"));
        }
    }

    /** Get current service state. */
    public ServiceState getServiceState() {
        return serviceState;
    }

    // Service shuru hote hi: camera, face tracker, cursor aur overlays tayyar karo.
    /**
     * One-time service setup. This will run immediately after user toggle grant Accessibility
     *
     * <p>permission.
     */
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "onCreate");
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);

        windowManager = ContextCompat.getSystemService(this, WindowManager.class);

        cursorMover = new CursorMover(this);
        overlays = new OverlayManager(this, windowManager);
        // Show the reel up/down buttons while a reel feed is open in the app in front,
        // and turn home screen pages from its edges while the home screen is in front.
        screenWatcher =
            new ScreenWatcher(
                this, overlays::setReelFeedOpen, overlays::setHomeScreenOpen);

        screenSize = new Point();
        windowManager.getDefaultDisplay().getRealSize(screenSize);

        lifecycleRegistry = new LifecycleRegistry(this::getLifecycle);
        lifecycleRegistry.setCurrentState(Lifecycle.State.CREATED);
        lifecycleRegistry.setCurrentState(Lifecycle.State.STARTED);

        registerReceivers();

        // Initialize our background executor
        backgroundExecutor = Executors.newSingleThreadExecutor();

        backgroundExecutor.execute(
            () -> {
                faceTracker = new FaceTracker();
                faceTracker.setFrontCameraOrientation(CameraStarter.checkFrontCameraOrientation(this));
                faceTracker.setRotation(windowManager.getDefaultDisplay().getRotation());
                faceTracker.setLens(CameraStarter.frontLensMm(this));
                faceTracker.start();
                faceTracker.init(this);
            });

        startFrameAnalysis();

        // Initialize the Handler
        tickHandler = new Handler();
        tickHandler.postDelayed(tick, 0);
    }

    /** Set image property to match the MediaPipe model. - Using RGBA 8888. - Lowe the resolution. */
    private ImageAnalysis imageAnalyzer =
        new ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setResolutionSelector(
                new ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        new ResolutionStrategy(
                            new Size(IMAGE_ANALYZER_WIDTH, IMAGE_ANALYZER_HEIGHT),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build())
            .build();

    /**
     * Tick function of the service. This function runs every {@value TICK_MS}
     *
     * <p>Milliseconds. 1. Update cursor location on screen. 2. Dispatch event. 2. Change status icon.
     */
    private final Runnable tick =
        new Runnable() {
            @Override
            public void run() {
                if (faceTracker == null) {
                    // Back-off.
                    tickHandler.postDelayed(this, SmartGazeService.TICK_MS);
                    return;
                }

                switch (serviceState) {
                    case PREVIEW:
                        if (sendScores) {
                            sendGestureScore();
                        }
                    case ENABLE:
                        // Use for smoothing.
                        int gapFrames =
                            round(max(((float) faceTracker.frameGapMs / (float) TICK_MS), 1.0f));

                        cursorMover.moveCursor(
                            faceTracker.getHeadPosition(),
                            gapFrames,screenSize.x,screenSize.y
                        );


                        // Actually update the UI cursor image.
                        overlays.moveCursorImage(
                            cursorMover.getCursorPosition()
                            );
                        overlays.highlightUnderCursor(cursorMover.getCursorPosition());

                        prepareTripleBlink();
                        handleFaceAction();
                        updateHoldControls();

                        overlays.drawHeadDot(
                            faceTracker.getHeadPosition(),
                            faceTracker.modelInputWidth,
                            faceTracker.modelInputHeight);

                        overlays.showTimings(
                            faceTracker.preprocessTimeMs,
                            faceTracker.mediapipeTimeMs);
                        break;

                    default:
                        break;
                }

                DistanceAlert.Level distance =
                    faceTracker != null ? faceTracker.distanceAlert.level() : DistanceAlert.Level.NO_FACE;
                overlays.updateFaceStatusIcon(isFaceInView(), distance);
                if (faceTracker != null) {
                    overlays.showDistance(distance, faceTracker.distanceAlert.cm());
                }

                tickHandler.postDelayed(this, SmartGazeService.TICK_MS);
            }
        };

    // Camera ka har frame face tracker ko bhejta hai (bohat jaldi wale frames chhor deta hai).
    /** Assign function to image analyzer to send it to MediaPipe */
    private void startFrameAnalysis() {
        imageAnalyzer.setAnalyzer(
            backgroundExecutor,
            imageProxy -> {
                if ((SystemClock.uptimeMillis() - lastFrameSentMs) > MIN_FRAME_GAP_MS) {

                    // Create a new message and attach image.
                    Message msg = Message.obtain();
                    msg.obj = imageProxy;

                    if ((faceTracker != null) && (faceTracker.getHandler() != null)) {
                        // Send message to the thread to process.
                        faceTracker.getHandler().sendMessage(msg);
                        lastFrameSentMs = SystemClock.uptimeMillis();
                    }

                } else {
                    // It will be closed by FaceLandmarkHelper.
                    imageProxy.close();
                }
            });
    }

    // Gesture strength screen ko live score bhejta hai taa ke bar hil sake.
    /** Send out blendshape score for visualize in setting page.*/
    private void sendGestureScore() {
        if (!sendScores) {
            return;
        }

        // Get float score of the requested blendshape.
        try {
            GestureSettings.FaceGesture enumValue =
                GestureSettings.FaceGesture.valueOf(previewGestureName);

            float[] faceScores = faceTracker.getFaceScores();
            float score;
            if (enumValue == GestureSettings.FaceGesture.TRIPLE_BLINK) {
                // Show the eye-blink score, which the triple-blink sensitivity applies to.
                score = TripleBlinkDetector.eyesClosedScore(faceScores);
            } else if (enumValue.scoreIndex >= 0 && enumValue.scoreIndex < faceScores.length) {
                score = faceScores[enumValue.scoreIndex];
            } else {
                return;
            }
            Intent intent = new Intent(previewGestureName);
            intent.putExtra("score", score);
            sendBroadcast(intent);
        } catch (IllegalArgumentException e) {
            Log.w(TAG, "No FaceGesture named " + previewGestureName);
        }
    }

    // Batata hai ke service on hai, off hai ya preview mode mein.
    private void sendServiceState(String state) {
        Intent intent;
        if (state.equals("main")) {
            intent = new Intent("com.smartgaze.app.SERVICE_STATE");
        } else {
            intent = new Intent("com.smartgaze.app.SERVICE_STATE_FOR_GESTURES");
        }
        intent.putExtra("state", serviceState.ordinal());
        sendBroadcast(intent);
    }

    /** Called from startService in MainActivity. After user click the "Start" button. */
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "onStartCommand");
        overlays.cameraBoxView.findViewById(R.id.popBtn).setBackground(null);

        return START_STICKY;
    }

    // Preview mode: camera chalta hai magar cursor kuch tap nahi karta (strength screen ke liye).
    /**
     * Enter {@link ServiceState#PREVIEW} state.
     * For binding gesture size page.
     * Remove buttons and make camera feed static.
     */
    public void enterPreviewMode() {
        Log.i(TAG, "enterPreviewMode");
        switch (serviceState) {
            case DISABLE:
                enableService();
                break;
            default:
                break;
        }
        serviceState = ServiceState.PREVIEW;
        overlays.setCameraBoxDraggable(false);
    }

    // Face control on: camera aur overlays dikhao, cursor chalao.
    /** Enable Smart Gaze service. */
    public void enableService() {
        Log.i(TAG, "enableService, current: "+serviceState);

        switch (serviceState) {
            case ENABLE:
                return;


            case DISABLE:
                //Start camera.
                cameraProviderFuture = ProcessCameraProvider.getInstance(this);
                cameraProviderFuture.addListener(
                        () -> {
                            try {
                                cameraProvider = cameraProviderFuture.get();
                                CameraStarter.bindPreview(
                                        cameraProvider, overlays.innerCameraImageView, imageAnalyzer, this);
                            } catch (ExecutionException | InterruptedException e) {
                                Log.e(TAG, "cameraProvider failed to get provider future: " + e.getMessage());
                            }
                        },
                        ContextCompat.getMainExecutor(this));

                faceTracker.resumeThread();
                startFrameAnalysis();

            case PREVIEW:
                break;
            default:
        }

        overlays.showAllWindows();
        overlays.placeCameraBox();
        overlays.setCameraBoxDraggable(true);


        serviceState = ServiceState.ENABLE;

    }

    // Face control off: camera band, overlays chhupao.
    /** Disable Smart Gaze service. */
    public void disableService() {
        Log.i(TAG, "disableService");
        switch (serviceState) {
            case ENABLE:
            case PREVIEW:
                // The voice assistant keeps waiting for "Hey Smart Gaze": it works without
                // face control too.
                overlays.hideAllWindows();
                overlays.setCameraBoxDraggable(true);

                // Drop any half-done triple blink (the detector resets itself on its own
                // thread once disabled).
                faceTracker.tripleBlinkDetector.setEnabled(false);

                // stop the service functions.
                faceTracker.pauseThread();
                imageAnalyzer.clearAnalyzer();

                // Stop camera.
                cameraProviderFuture = ProcessCameraProvider.getInstance(this);
                cameraProviderFuture.addListener(
                    () -> {
                        try {
                            cameraProvider = cameraProviderFuture.get();
                            cameraProvider.unbindAll();
                        } catch (ExecutionException | InterruptedException e) {
                            Log.e(TAG, "cameraProvider failed to get provider future: " + e.getMessage());
                        }
                    },
                    ContextCompat.getMainExecutor(this));
                serviceState = ServiceState.DISABLE;

                break;
            default:
                break;
        }
    }

    // Service band hote waqt sab cheezein saaf karo.
    /** Destroy Smart Gaze service and unregister broadcasts. */
    @Override
    public void onDestroy() {
        Log.i(TAG, "onDestroy");
        disableService();
        if (overlays.voice != null) {
            overlays.voice.destroy();
        }
        disableSelf();
        // Unregister when the service is destroyed
        unregisterReceiver(setStateReceiver);
        unregisterReceiver(cursorSettingsReceiver);
        unregisterReceiver(gestureSettingsReceiver);
        unregisterReceiver(askStateReceiver);
        unregisterReceiver(scorePreviewReceiver);
        unregisterReceiver(overlays.flyInWindowReceiver);
        unregisterReceiver(overlays.flyOutWindowReceiver);

        super.onDestroy();
    }



    // Gesture se mila action chalata hai: SELECT par tap, CENTER_CURSOR par cursor center.
    /** Function for perform {@link GestureSettings.FaceAction} actions. */
    private void handleFaceAction() {
        // A triple blink that finished since the last tick (each one is reported once).
        long completedTripleBlink = faceTracker.tripleBlinkDetector.takeCompletedTripleBlink();
        boolean tripleBlinkCompleted = completedTripleBlink >= 0;

        // Check what event to dispatch: the triple blink selects, the mouth gesture centres.
        GestureSettings.FaceAction event =
            cursorMover.readFaceAction(
                faceTracker.getFaceScores(), tripleBlinkCompleted);
        if (event == GestureSettings.FaceAction.NONE) {
            return;
        }

        // A triple blink acts where the cursor was when the first blink began, so head drift
        // during the blinks does not move the tap.
        int[] positionOverride = null;
        if (event == GestureSettings.FaceAction.SELECT
            && completedTripleBlink == blinkTapId) {
            positionOverride = blinkTapPosition;
        }

        ActionRunner.performAction(
            this,
            cursorMover,
            overlays,
            event,
            positionOverride);
    }

    // Triple blink shuru hote hi cursor ki jagah yaad rakhta hai, taa ke tap wahin ho.
    /**
     * Keeps the triple-blink detector in step with the user's settings, and remembers where
     * the cursor was when a new blink sequence began.
     */
    private void prepareTripleBlink() {
        TripleBlinkDetector detector = faceTracker.tripleBlinkDetector;
        detector.setEnabled(true);
        detector.setEyesClosedLevel(cursorMover.tripleBlinkStrength());

        if (detector.isBlinking()) {
            long sequenceId = detector.currentBlinkId();
            if (sequenceId != blinkTapId) {
                blinkTapId = sequenceId;
                blinkTapPosition = cursorMover.getCursorPosition();
            }
        }
    }

    // Hold controls (Back, menu, reel buttons, home edges) ka timer aur ring update karta hai.
    /**
     * Hold to press: Back, the menu button, the reel buttons and the home screen's edges work
     * when the cursor is held on them for {@link HoldTimer#HOLD_TIME_MS}.
     */
    private void updateHoldControls() {
        long nowMs = SystemClock.uptimeMillis();
        boolean active =
            serviceState == ServiceState.ENABLE
                && faceTracker.hasRecentFace(nowMs, FACE_FRESH_MS);
        overlays.updateHoldControls(cursorMover.getCursorPosition(), nowMs, active);
    }

    // Kya chehra abhi camera mein nazar aa raha hai?
    private Boolean isFaceInView() {
        if (faceTracker == null) {
            return false;
        }
        return faceTracker.isFaceVisible;
    }




    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        Log.d(TAG, "onConfigurationChanged");
        super.onConfigurationChanged(newConfig);


        // Temporary hide UIs while screen is rotating.
        overlays.hideAllWindows();

        windowManager.getDefaultDisplay().getRealSize(screenSize);


        // Rotate mediapipe input.
        if (windowManager != null && faceTracker != null) {
            int newRotation = windowManager.getDefaultDisplay().getRotation();
            faceTracker.setRotation(newRotation);
        }

        switch (serviceState)  {
            case ENABLE:
            case PREVIEW:
                overlays.showAllWindows();
                overlays.showCameraBox();
                break;
            case DISABLE:
                break;

        }


    }

    // Screen badle to ScreenWatcher ko batao (reel ya home screen pehchanne ke liye).
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (screenWatcher != null) {
            screenWatcher.onAccessibilityEvent(event);
        }
    }

    @Override
    public void onInterrupt() {}

    /** {@code adb shell dumpsys activity service com.smartgaze.app/.SmartGazeService} */
    @Override
    protected void dump(java.io.FileDescriptor fd, java.io.PrintWriter writer, String[] args) {
        writer.println("Service state: " + serviceState);
        writer.println("Side menu shown: " + (overlays != null && overlays.actionMenu.isShown()));
        writer.println("Reel buttons shown: " + (overlays != null && overlays.reelButtons.isShown()));
        if (screenWatcher != null) {
            screenWatcher.dump(writer);
        }
    }

    @NonNull
    @Override
    public Lifecycle getLifecycle() {
        return lifecycleRegistry;
    }
}
