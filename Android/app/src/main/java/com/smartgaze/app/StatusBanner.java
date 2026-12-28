/*
 * Copyright 2026 Smart Gaze team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.smartgaze.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

/*
 * [Urdu]
 * Screen ke upar chhota banner jo "Message sent", "Calling..." jaise paigham dikhata hai.
 */
/**
 * A short message at the top of the screen ("Message sent", "Calling …"). From the
 * accessibility service it is drawn as our own overlay, because a phone can hide an app's
 * toasts (Infinix does when the app's notifications are off); elsewhere it is a toast. Main
 * thread only.
 */
public final class StatusBanner {
  private static final String TAG = "StatusBanner";
  private static final long SHOW_MS = 3500;
  private static final int COLOR_BG = 0xF21D2A2C; // ink, nearly opaque
  private static final int COLOR_TEXT = 0xFFFFFFFF;

  private static final Handler handler = new Handler(Looper.getMainLooper());
  private static TextView current;
  private static WindowManager currentWm;
  private static final Runnable hide = StatusBanner::hideNow;

  private StatusBanner() {}

  // Banner thori der ke liye dikhao.
  public static void show(Context context, String text) {
    if (!(context instanceof AccessibilityService)) {
      Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_LONG).show();
      return;
    }
    handler.removeCallbacks(hide);
    if (current != null) {
      current.setText(text);
      handler.postDelayed(hide, SHOW_MS);
      return;
    }
    float density = context.getResources().getDisplayMetrics().density;
    TextView view = new TextView(context);
    view.setText(text);
    view.setTextColor(COLOR_TEXT);
    view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
    view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    view.setGravity(Gravity.CENTER);
    int padX = Math.round(22 * density);
    int padY = Math.round(13 * density);
    view.setPadding(padX, padY, padX, padY);
    view.setMaxWidth(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.86f));
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(COLOR_BG);
    bg.setCornerRadius(100 * density);
    view.setBackground(bg);

    WindowManager.LayoutParams params =
        new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
    // Below the status bar and clear of the camera box and Back button.
    params.y = Math.round(84 * density);
    WindowManager wm = context.getSystemService(WindowManager.class);
    try {
      wm.addView(view, params);
    } catch (RuntimeException e) {
      Log.w(TAG, "Could not show banner: " + e.getMessage());
      return;
    }
    current = view;
    currentWm = wm;
    view.setAlpha(0f);
    view.animate().alpha(1f).setDuration(150).start();
    handler.postDelayed(hide, SHOW_MS);
  }

  // Banner foran chhupao.
  private static void hideNow() {
    if (current == null) {
      return;
    }
    try {
      currentWm.removeView(current);
    } catch (RuntimeException e) {
      Log.w(TAG, "Banner already gone");
    }
    current = null;
    currentWm = null;
  }
}
