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


import static androidx.core.math.MathUtils.clamp;

import android.content.Context;

import java.util.ArrayList;

/*
 * [Urdu]
 * Sar (head) ki harkat se cursor hilata hai, mouse ki tarah.
 * Mathe ki jagah pichle frame se kitni badli, us hisaab se cursor chalta hai (speed settings
 * ke saath). Gestures bhi yahin parhe jate hain: triple blink = SELECT, mouth right = CENTER_CURSOR.
 */
/** Turns head movement into cursor movement, and face gestures into actions. */
public class CursorMover {

    private static final String TAG = "CursorMover";

    // Cursor velocity.
    private float velX = 0.f;
    private float velY = 0.f;

    /** Cursor position.*/
    private double cursorPositionX;

    /** Cursor position.*/
    private double cursorPositionY;

    /** While the centre gesture (mouth right) is held, the cursor stays at the centre. */
    private boolean holdingAtCenter = false;

    /** The centre gesture fired and has not been released yet (it fires once per hold). */
    private boolean mouthGestureHeld = false;

    private static final int MAX_BUFFER_SIZE = 100;

    /** Array for storing user face coordinate x coordinate (detected from FaceLandmarks). */
    ArrayList<Float> headXHistory;

    /** Array for storing user face coordinate y coordinate (detected from FaceLandmarks). */
    ArrayList<Float> headYHistory;

    private float lastHeadX = 0.f;
    private float lastHeadY = 0.f;
    private float lastStepX = 0.0f;
    private float lastStepY = 0.0f;

    private int screenWidth = 0;
    private int screenHeight = 0;

    public CursorSettings cursorSettings;

    /** How strong each face gesture must be. */
    GestureSettings gestureSettings;

    /**
     * Calculate cursor movement and keeping track of face action events.
     *
     * @param context Context for open SharedPreference
     */
    public CursorMover(Context context) {
        headXHistory = new ArrayList<>();
        headYHistory = new ArrayList<>();

        // Create cursor movement config and initialize;
        cursorSettings = new CursorSettings(context);
        cursorSettings.reloadAll();

        // Create blendshape event trigger config and initialize;
        gestureSettings = new GestureSettings(context);
        gestureSettings.reloadAll();
    }

    // Upar, neeche, left, right ki alag speed lagata hai.
    /** Scale cursor velocity X, Y with different multiplier in each axis. */
    private float[] applySpeed(float velX, float velY) {
        // Speed multiplier in X axis.
        float multiplierX =
            (velX > 0)
                ? cursorSettings.get(CursorSettings.CursorSetting.RIGHT_SPEED)
                : cursorSettings.get(CursorSettings.CursorSetting.LEFT_SPEED);

        // Speed multiplier in Y axis.
        float multiplierY =
            (velY > 0)
                ? cursorSettings.get(CursorSettings.CursorSetting.DOWN_SPEED)
                : cursorSettings.get(CursorSettings.CursorSetting.UP_SPEED);

        return new float[] {velX * multiplierX, velY * multiplierY};
    }

    // Sar kitni tezi se hil raha hai, woh naapta hai (smoothing ke liye).
    /**
     * Calculate cursor velocity from face coordinate location. Use getVelX() and get getVelY() to
     * receive it.
     */
    private void measureHeadSpeed(float[] faceCoordXy) {
        float faceCoordX = faceCoordXy[0];
        float faceCoordY = faceCoordXy[1];

        headXHistory.add(faceCoordX);
        headYHistory.add(faceCoordY);

        // Calculate speed
        float tempVelX = faceCoordX - lastHeadX;
        float tempVelY = faceCoordY - lastHeadY;

        float[] result = applySpeed(tempVelX, tempVelY);

        this.velX = result[0];
        this.velY = result[1];

        // History
        lastHeadX = faceCoordX;
        lastHeadY = faceCoordY;

        if (headXHistory.size() > MAX_BUFFER_SIZE) {
            headXHistory.remove(0);
            headYHistory.remove(0);
        }
    }

    // Face scores dekh kar batata hai ke koi action karna hai ya nahi.
    /**
     * The action the face gestures ask for this frame: {@link
     * GestureSettings.FaceAction#CENTER_CURSOR} once when the mouth gesture passes its
     * strength (again only after it is released), otherwise NONE.
     *
     * @param faceScores The faceScores array from MediaPipe FaceLandmarks model.
     */
    public GestureSettings.FaceAction readFaceAction(float[] faceScores) {
        return readFaceAction(faceScores, false);
    }

    /**
     * Like {@link #readFaceAction(float[])}, and returns {@link
     * GestureSettings.FaceAction#SELECT} when {@code tripleBlinkCompleted}.
     */
    public GestureSettings.FaceAction readFaceAction(
        float[] faceScores, boolean tripleBlinkCompleted) {
        if (tripleBlinkCompleted) {
            return GestureSettings.FaceAction.SELECT;
        }

        GestureSettings.GestureStrength reset =
            gestureSettings.all().get(
                GestureSettings.FaceAction.CENTER_CURSOR);
        if (reset == null || faceScores == null) {
            return GestureSettings.FaceAction.NONE;
        }
        int index = reset.gesture().scoreIndex;
        if (index < 0 || index >= faceScores.length) {
            return GestureSettings.FaceAction.NONE;
        }
        float score = faceScores[index];

        if (!mouthGestureHeld && score > reset.level()) {
            mouthGestureHeld = true;
            holdingAtCenter = true;
            return GestureSettings.FaceAction.CENTER_CURSOR;
        }
        if (mouthGestureHeld && score <= reset.level()) {
            // Released: the cursor follows the head again.
            mouthGestureHeld = false;
            holdingAtCenter = false;
        }
        return GestureSettings.FaceAction.NONE;
    }

    // Triple blink ki strength (aankh kitni band ho to "band" maani jaye).
    /** Eye-blink score (0..1) that counts as "eyes closed" for the triple blink. */
    public float tripleBlinkStrength() {
        GestureSettings.GestureStrength config =
            gestureSettings.all().get(
                GestureSettings.FaceAction.SELECT);
        return (config != null) ? config.level() : TripleBlinkDetector.DEFAULT_CLOSE_THRESHOLD;
    }

    // Sar ki is frame ki harkat se cursor ka agla qadam nikalta hai.
    /**
     * Calculate cursor's translation XY and smoothing.
     *
     * @param faceCoordXy User head coordinate x,y from FaceLandmarks tracker.
     * @param gapFrames How many screen frame with no update from FaceLandmarks. Used when calculate
     *     smoothing.
     */
    public float[] stepFromHead(float[] faceCoordXy, int gapFrames) {
        this.measureHeadSpeed(faceCoordXy);
        int smooth = (int) cursorSettings.get(CursorSettings.CursorSetting.SMOOTHING);

        float smallStepX = (smooth * lastStepX + velX / (float) gapFrames) / (smooth + 1);
        float smallStepY = (smooth * lastStepY + velY / (float) gapFrames) / (smooth + 1);

        lastStepX = smallStepX;
        lastStepY = smallStepY;

        return new float[] {smallStepX, smallStepY};
    }

    // Cursor ki nayi jagah nikalta hai aur screen ke andar rakhta hai.
    /**
     * Update internal cursor position.
     * @param headCoordXY User head coordinate.
     * @param gapFrames How many frames we use to wait for the FaceLandmarks model.
     * @param screenWidth Screen size for prevent cursor move out of of the screen.
     * @param screenHeight Screen size for prevent cursor move out of of the screen.
     */
    public void moveCursor(float[] headCoordXY,int gapFrames,
        int screenWidth, int screenHeight
    ){

        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;

        // How far we should move this frame (always worked out, so the head history stays
        // current and the cursor does not jump when the centre gesture is released).
        float[] offsetXY =  this.stepFromHead(
            headCoordXY,
            gapFrames);

        if (holdingAtCenter) {
            centerCursor();
            return;
        }

        cursorPositionX += offsetXY[0];
        cursorPositionY += offsetXY[1];

        // Clamp x, y to screen.
        cursorPositionX = clamp(cursorPositionX, 0, screenWidth);
        cursorPositionY = clamp(cursorPositionY, 0, screenHeight);
    }

    // Cursor abhi screen par kahan hai.
    public int[] getCursorPosition()
    {
        return new int[]{(int) cursorPositionX, (int)cursorPositionY};
    }

    // Cursor ko screen ke beech mein le aata hai.
    public void centerCursor()
    {
        cursorPositionX = (double) this.screenWidth / 2;
        cursorPositionY = (double) this.screenHeight / 2;
    }
}
