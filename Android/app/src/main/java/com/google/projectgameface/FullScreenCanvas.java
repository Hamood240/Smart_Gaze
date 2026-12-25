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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Full-screen drawing layer: the tap dot and the hold-to-press ring around the cursor. */
public class FullScreenCanvas extends View {

    private float drawX = 500.f;
    private float drawY = 500.f;

    private final Paint touchCirclePaint;

    private boolean isShowingTouch = false;

    /** Hold-to-press ring around the cursor: 0..1 progress (0 = hidden). */
    private final Paint dwellTrackPaint;
    private final Paint dwellProgressPaint;
    private final RectF dwellRingBounds = new RectF();
    private float dwellProgress = 0.f;

    public FullScreenCanvas(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        touchCirclePaint = new Paint();
        touchCirclePaint.setStyle(Paint.Style.FILL);
        touchCirclePaint.setColor(Color.parseColor("#C9A66B"));

        dwellTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dwellTrackPaint.setStyle(Paint.Style.STROKE);
        dwellTrackPaint.setStrokeWidth(8);
        dwellTrackPaint.setColor(Color.parseColor("#553D6F6A"));

        dwellProgressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dwellProgressPaint.setStyle(Paint.Style.STROKE);
        dwellProgressPaint.setStrokeWidth(8);
        dwellProgressPaint.setStrokeCap(Paint.Cap.ROUND);
        dwellProgressPaint.setColor(Color.parseColor("#3D6F6A"));
    }


    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (isShowingTouch) {
            canvas.drawCircle(drawX, drawY, 25, touchCirclePaint);
            isShowingTouch = false;
            postInvalidateDelayed(30);
        }
        if (dwellProgress > 0.f) {
            canvas.drawOval(dwellRingBounds, dwellTrackPaint);
            canvas.drawArc(dwellRingBounds, -90.f, 360.f * dwellProgress, false, dwellProgressPaint);
        }
    }

    /**
     * Show a ring of {@code radius} px around (x, y) filled to {@code progress} (0..1); 0 hides
     * it.
     */
    public void setDwellProgress(float x, float y, float progress, float radius) {
        float clamped = Math.max(0.f, Math.min(1.f, progress));
        if (clamped == 0.f && dwellProgress == 0.f) {
            return;
        }
        dwellProgress = clamped;
        dwellRingBounds.set(x - radius, y - radius, x + radius, y + radius);
        invalidate();
    }

    public void drawTouchCircle(float x, float y) {
        drawX = x;
        drawY = y;

        invalidate();
        isShowingTouch = true;
    }

}