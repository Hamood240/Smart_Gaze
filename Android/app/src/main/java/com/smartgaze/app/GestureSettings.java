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
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.Nullable;
import com.google.auto.value.AutoValue;

import java.util.HashMap;

/**
 * Smart Gaze ke face gestures aur unki strength.
 *
 * <p>Har action ka ek fixed gesture hai: teen dafa jaldi palak jhapkana (triple blink) se
 * "Select" yaani tap hota hai, aur muh ko right taraf terha karne (mouth right) se cursor
 * screen ke center mein wapas aa jata hai. User sirf strength badal sakta hai, yaani gesture
 * kitna zor se karna hai tab hi chale.
 *
 * <p>The face gestures Smart Gaze uses, and how strong each must be.
 */
public class GestureSettings {
  private static final String TAG = "GestureSettings";

  /** Settings file ka naam (phone ki local storage mein). */
  static final String PREFS = "SmartGazeSettings";

  /** Har action ki strength is key mein save hoti hai: "<ACTION>_strength". */
  private static final String STRENGTH_SUFFIX = "_strength";

  /** Settings ka local data. */
  SharedPreferences sharedPreferences;

  /** Woh kaam jo face gesture se ho sakte hain (service inko chalati hai). */
  public enum FaceAction {
    NONE,
    /** Cursor jahan hai wahan tap karo. */
    SELECT,
    /** Cursor ko screen ke center mein le aao. */
    CENTER_CURSOR
  }

  /** Screen par dikhane ke liye action ke naam. */
  public static final HashMap<FaceAction, String> ACTION_LABELS = new HashMap<FaceAction, String>() {{
    put(FaceAction.NONE, "None");
    put(FaceAction.SELECT, "Select");
    put(FaceAction.CENTER_CURSOR, "Center the cursor");
  }};

  /** Screen par dikhane ke liye gesture ke naam. */
  public static final HashMap<FaceGesture, String> GESTURE_LABELS = new HashMap<FaceGesture, String>() {{
    put(FaceGesture.MOUTH_RIGHT, "Mouth right");
    put(FaceGesture.TRIPLE_BLINK, "Triple blink");
  }};

  /** App ke face gestures aur MediaPipe ke 52 scores mein unka number. */
  public enum FaceGesture {
    /** Muh right taraf: MediaPipe score number 33 (mouthRight). */
    MOUTH_RIGHT(33),
    /**
     * Teen dafa palak jhapkana ({@link TripleBlinkDetector} dekhta hai). Yeh ek score nahi,
     * is liye number -2 hai; iski strength batati hai ke aankh kitni band ho to "band" maani jaye.
     */
    TRIPLE_BLINK(-2);

    /** MediaPipe score ka number (array index). */
    public final int scoreIndex;

    FaceGesture(int scoreIndex) {
      this.scoreIndex = scoreIndex;
    }
  }

  /** Triple blink ki default strength (0-100). */
  public static final int TRIPLE_BLINK_DEFAULT_STRENGTH = 50;

  /** Muh wale gesture ki default strength (0-100). */
  public static final int MOUTH_DEFAULT_STRENGTH = 20;

  /** Action ka fixed gesture batata hai; NONE ka koi gesture nahi (null). */
  @Nullable
  public static FaceGesture gestureOf(FaceAction action) {
    switch (action) {
      case SELECT:
        return FaceGesture.TRIPLE_BLINK;
      case CENTER_CURSOR:
        return FaceGesture.MOUTH_RIGHT;
      default:
        return null;
    }
  }

  /** Action ke gesture ki default strength (0-100). */
  public static int defaultStrength(FaceAction action) {
    return (gestureOf(action) == FaceGesture.TRIPLE_BLINK)
        ? TRIPLE_BLINK_DEFAULT_STRENGTH
        : MOUTH_DEFAULT_STRENGTH;
  }

  /** Save ki hui strength (0-100); agar kuch save nahi to default. */
  public static int savedStrength(SharedPreferences preferences, FaceAction action) {
    if (gestureOf(action) == null) {
      return 0;
    }
    return preferences.getInt(action + STRENGTH_SUFFIX, defaultStrength(action));
  }

  /** Ek gesture aur uski strength (0..1) ka joda. */
  @AutoValue
  abstract static class GestureStrength {
    /**
     * @param gesture Kaunsa face gesture.
     * @param level Gesture ka score is se upar jaye to action chale (0..1).
     */
    static GestureStrength create(FaceGesture gesture, float level) {
      return new AutoValue_GestureSettings_GestureStrength(gesture, level);
    }

    abstract FaceGesture gesture();

    abstract float level();
  }

  private final HashMap<FaceAction, GestureStrength> strengths;

  /**
   * Settings phone ki storage se parh kar banata hai.
   *
   * @param context SharedPreferences kholne ke liye.
   */
  public GestureSettings(Context context) {
    sharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    strengths = new HashMap<>();
    reloadAll();
  }

  /** Har action ka gesture aur strength. */
  public HashMap<FaceAction, GestureStrength> all() {
    return strengths;
  }

  /** Saare actions dobara storage se parho. */
  public void reloadAll() {
    for (FaceAction action : FaceAction.values()) {
      reload(action.name());
    }
  }

  /**
   * Ek action dobara storage se parho (settings screen ne strength badli ho to).
   *
   * @param actionName {@link FaceAction} ka naam, jaise "SELECT".
   */
  public void reload(String actionName) {
    if (sharedPreferences == null) {
      return;
    }
    FaceAction action;
    try {
      action = FaceAction.valueOf(actionName);
    } catch (IllegalArgumentException e) {
      Log.w(TAG, actionName + " is not a FaceAction.");
      return;
    }
    FaceGesture gesture = gestureOf(action);
    if (gesture == null) {
      return;
    }
    float level = (float) savedStrength(sharedPreferences, action) / 100.f;
    strengths.put(action, GestureStrength.create(gesture, level));
  }

  /**
   * Strength save karo aur chalti service ko batao ke dobara parhe.
   *
   * @param action Kis action ka gesture.
   * @param strength 0 se 100 tak.
   */
  static void saveStrength(Context context, FaceAction action, int strength) {
    if (gestureOf(action) == null) {
      return;
    }
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .edit()
        .putInt(action + STRENGTH_SUFFIX, strength)
        .apply();

    Intent intent = new Intent("com.smartgaze.app.RELOAD_GESTURE_SETTINGS");
    intent.putExtra("configName", action.toString());
    context.sendBroadcast(intent);
  }
}
