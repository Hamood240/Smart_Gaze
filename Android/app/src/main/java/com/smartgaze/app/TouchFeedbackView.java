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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/*
 * [Urdu]
 * Poori screen par ek transparent layer jo tap ka nishan aur hold ring banati hai.
 */
/** Full-screen drawing layer: the tap dot and the hold-to-press ring around the cursor. */
public class TouchFeedbackView extends View {

    private float drawX = 500.f;
    private float drawY = 500.f;

    private final Paint touchCirclePaint;

    private boolean isShowingTouch = false;

    /** Hold-to-press ring around the cursor: 0..1 progress (0 = hidden). */
    private final Paint ringTrackPaint;
    private final Paint ringPaint;
    private final RectF ringBounds = new RectF();
    private float ringProgress = 0.f;

    public TouchFeedbackView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        touchCirclePaint = new Paint();
        touchCirclePaint.setStyle(Paint.Style.FILL);
        touchCirclePaint.setColor(Color.parseColor("#C9A66B"));

        ringTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringTrackPaint.setStyle(Paint.Style.STROKE);
        ringTrackPaint.setStrokeWidth(8);
        ringTrackPaint.setColor(Color.parseColor("#553D6F6A"));

        ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(8);
        ringPaint.setStrokeCap(Paint.Cap.ROUND);
        ringPaint.setColor(Color.parseColor("#3D6F6A"));
    }


    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (isShowingTouch) {
            canvas.drawCircle(drawX, drawY, 25, touchCirclePaint);
            isShowingTouch = false;
            postInvalidateDelayed(30);
        }
        if (ringProgress > 0.f) {
            canvas.drawOval(ringBounds, ringTrackPaint);
            canvas.drawArc(ringBounds, -90.f, 360.f * ringProgress, false, ringPaint);
        }
    }

    // Hold ring kitni bhari hai (0 = chhupi, 1 = poori).
    /**
     * Show a ring of {@code radius} px around (x, y) filled to {@code progress} (0..1); 0 hides
     * it.
     */
    public void setHoldProgress(float x, float y, float progress, float radius) {
        float clamped = Math.max(0.f, Math.min(1.f, progress));
        if (clamped == 0.f && ringProgress == 0.f) {
            return;
        }
        ringProgress = clamped;
        ringBounds.set(x - radius, y - radius, x + radius, y + radius);
        invalidate();
    }

    // Tap wali jagah par gol nishan.
    public void drawTapDot(float x, float y) {
        drawX = x;
        drawY = y;

        invalidate();
        isShowingTouch = true;
    }

}