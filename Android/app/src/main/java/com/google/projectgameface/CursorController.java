/*
 * Copyright 2024 Google LLC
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

package com.google.projectgameface;


import static androidx.core.math.MathUtils.clamp;

import android.content.Context;

import java.util.ArrayList;

/** Turns head movement into cursor movement, and face gestures into actions. */
public class CursorController {

    private static final String TAG = "CursorController";

    // Cursor velocity.
    private float velX = 0.f;
    private float velY = 0.f;

    /** Cursor position.*/
    private double cursorPositionX;

    /** Cursor position.*/
    private double cursorPositionY;

    /** While the centre gesture (mouth right) is held, the cursor stays at the centre. */
    private boolean isRecentering = false;

    /** The centre gesture fired and has not been released yet (it fires once per hold). */
    private boolean resetGestureHeld = false;

    private static final int MAX_BUFFER_SIZE = 100;

    /** Array for storing user face coordinate x coordinate (detected from FaceLandmarks). */
    ArrayList<Float> faceCoordXBuffer;

    /** Array for storing user face coordinate y coordinate (detected from FaceLandmarks). */
    ArrayList<Float> faceCoordYBuffer;

    private float prevX = 0.f;
    private float prevY = 0.f;
    private float prevSmallStepX = 0.0f;
    private float prevSmallStepY = 0.0f;

    private int screenWidth = 0;
    private int screenHeight = 0;

    public CursorMovementConfig cursorMovementConfig;

    /** How strong each face gesture must be. */
    BlendshapeEventTriggerConfig blendshapeEventTriggerConfig;

    /**
     * Calculate cursor movement and keeping track of face action events.
     *
     * @param context Context for open SharedPreference
     */
    public CursorController(Context context) {
        faceCoordXBuffer = new ArrayList<>();
        faceCoordYBuffer = new ArrayList<>();

        // Create cursor movement config and initialize;
        cursorMovementConfig = new CursorMovementConfig(context);
        cursorMovementConfig.updateAllConfigFromSharedPreference();

        // Create blendshape event trigger config and initialize;
        blendshapeEventTriggerConfig = new BlendshapeEventTriggerConfig(context);
        blendshapeEventTriggerConfig.updateAllConfigFromSharedPreference();
    }

    /** Scale cursor velocity X, Y with different multiplier in each axis. */
    private float[] asymmetryScaleXy(float velX, float velY) {
        // Speed multiplier in X axis.
        float multiplierX =
            (velX > 0)
                ? cursorMovementConfig.get(CursorMovementConfig.CursorMovementConfigType.RIGHT_SPEED)
                : cursorMovementConfig.get(CursorMovementConfig.CursorMovementConfigType.LEFT_SPEED);

        // Speed multiplier in Y axis.
        float multiplierY =
            (velY > 0)
                ? cursorMovementConfig.get(CursorMovementConfig.CursorMovementConfigType.DOWN_SPEED)
                : cursorMovementConfig.get(CursorMovementConfig.CursorMovementConfigType.UP_SPEED);

        return new float[] {velX * multiplierX, velY * multiplierY};
    }

    /**
     * Calculate cursor velocity from face coordinate location. Use getVelX() and get getVelY() to
     * receive it.
     */
    private void updateVelocity(float[] faceCoordXy) {
        float faceCoordX = faceCoordXy[0];
        float faceCoordY = faceCoordXy[1];

        faceCoordXBuffer.add(faceCoordX);
        faceCoordYBuffer.add(faceCoordY);

        // Calculate speed
        float tempVelX = faceCoordX - prevX;
        float tempVelY = faceCoordY - prevY;

        float[] result = asymmetryScaleXy(tempVelX, tempVelY);

        this.velX = result[0];
        this.velY = result[1];

        // History
        prevX = faceCoordX;
        prevY = faceCoordY;

        if (faceCoordXBuffer.size() > MAX_BUFFER_SIZE) {
            faceCoordXBuffer.remove(0);
            faceCoordYBuffer.remove(0);
        }
    }

    /**
     * The action the face gestures ask for this frame: {@link
     * BlendshapeEventTriggerConfig.EventType#CURSOR_RESET} once when the mouth gesture passes its
     * strength (again only after it is released), otherwise NONE.
     *
     * @param blendshapes The blendshapes array from MediaPipe FaceLandmarks model.
     */
    public BlendshapeEventTriggerConfig.EventType createCursorEvent(float[] blendshapes) {
        return createCursorEvent(blendshapes, false);
    }

    /**
     * Like {@link #createCursorEvent(float[])}, and returns {@link
     * BlendshapeEventTriggerConfig.EventType#CURSOR_TOUCH} when {@code tripleBlinkCompleted}.
     */
    public BlendshapeEventTriggerConfig.EventType createCursorEvent(
        float[] blendshapes, boolean tripleBlinkCompleted) {
        if (tripleBlinkCompleted) {
            return BlendshapeEventTriggerConfig.EventType.CURSOR_TOUCH;
        }

        BlendshapeEventTriggerConfig.BlendshapeAndThreshold reset =
            blendshapeEventTriggerConfig.getAllConfig().get(
                BlendshapeEventTriggerConfig.EventType.CURSOR_RESET);
        if (reset == null || blendshapes == null) {
            return BlendshapeEventTriggerConfig.EventType.NONE;
        }
        int index = reset.shape().value;
        if (index < 0 || index >= blendshapes.length) {
            return BlendshapeEventTriggerConfig.EventType.NONE;
        }
        float score = blendshapes[index];

        if (!resetGestureHeld && score > reset.threshold()) {
            resetGestureHeld = true;
            isRecentering = true;
            return BlendshapeEventTriggerConfig.EventType.CURSOR_RESET;
        }
        if (resetGestureHeld && score <= reset.threshold()) {
            // Released: the cursor follows the head again.
            resetGestureHeld = false;
            isRecentering = false;
        }
        return BlendshapeEventTriggerConfig.EventType.NONE;
    }

    /** Eye-blink score (0..1) that counts as "eyes closed" for the triple blink. */
    public float getTripleBlinkThreshold() {
        BlendshapeEventTriggerConfig.BlendshapeAndThreshold config =
            blendshapeEventTriggerConfig.getAllConfig().get(
                BlendshapeEventTriggerConfig.EventType.CURSOR_TOUCH);
        return (config != null) ? config.threshold() : BlinkSequenceDetector.DEFAULT_CLOSE_THRESHOLD;
    }

    /**
     * Calculate cursor's translation XY and smoothing.
     *
     * @param faceCoordXy User head coordinate x,y from FaceLandmarks tracker.
     * @param gapFrames How many screen frame with no update from FaceLandmarks. Used when calculate
     *     smoothing.
     */
    public float[] getCursorTranslateXY(float[] faceCoordXy, int gapFrames) {
        this.updateVelocity(faceCoordXy);
        int smooth = (int) cursorMovementConfig.get(CursorMovementConfig.CursorMovementConfigType.SMOOTH_POINTER);

        float smallStepX = (smooth * prevSmallStepX + velX / (float) gapFrames) / (smooth + 1);
        float smallStepY = (smooth * prevSmallStepY + velY / (float) gapFrames) / (smooth + 1);

        prevSmallStepX = smallStepX;
        prevSmallStepY = smallStepY;

        return new float[] {smallStepX, smallStepY};
    }

    /**
     * Update internal cursor position.
     * @param headCoordXY User head coordinate.
     * @param gapFrames How many frames we use to wait for the FaceLandmarks model.
     * @param screenWidth Screen size for prevent cursor move out of of the screen.
     * @param screenHeight Screen size for prevent cursor move out of of the screen.
     */
    public void updateInternalCursorPosition(float[] headCoordXY,int gapFrames,
        int screenWidth, int screenHeight
    ){

        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;

        // How far we should move this frame (always worked out, so the head history stays
        // current and the cursor does not jump when the centre gesture is released).
        float[] offsetXY =  this.getCursorTranslateXY(
            headCoordXY,
            gapFrames);

        if (isRecentering) {
            resetCursorToCenter();
            return;
        }

        cursorPositionX += offsetXY[0];
        cursorPositionY += offsetXY[1];

        // Clamp x, y to screen.
        cursorPositionX = clamp(cursorPositionX, 0, screenWidth);
        cursorPositionY = clamp(cursorPositionY, 0, screenHeight);
    }

    public int[] getCursorPositionXY()
    {
        return new int[]{(int) cursorPositionX, (int)cursorPositionY};
    }

    public void resetCursorToCenter()
    {
        cursorPositionX = (double) this.screenWidth / 2;
        cursorPositionY = (double) this.screenHeight / 2;
    }
}
