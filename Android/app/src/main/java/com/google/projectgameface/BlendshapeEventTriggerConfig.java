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
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import androidx.annotation.Nullable;
import com.google.auto.value.AutoValue;

import java.util.HashMap;

/**
 * The face gestures Smart Gaze uses, and how strong each must be.
 *
 * <p>Each action has one fixed gesture: a triple blink selects (taps), tilting the mouth to the
 * right brings the cursor back to the centre. Only the strength is a setting.
 */
public class BlendshapeEventTriggerConfig {
  private static final String TAG = "BlendshapeEventTriggerConfig";
  private static final int PREFERENCE_INT_NOT_FOUND = -1;

  /** Persistent storage on device (Data/data/{app}) */
  SharedPreferences sharedPreferences;

  /** Actions a face gesture can trigger (dispatched in the accessibility service). */
  public enum EventType {
    NONE,
    /** Tap where the cursor is. */
    CURSOR_TOUCH,
    /** Bring the cursor back to the centre of the screen. */
    CURSOR_RESET
  }

  // EventType string name used in the UI.
  public static final HashMap<EventType, String> BEATIFY_EVENT_TYPE_NAME = new HashMap<EventType, String>() {{
    put(EventType.NONE, "None");
    put(EventType.CURSOR_TOUCH, "Select");
    put(EventType.CURSOR_RESET, "Center the cursor");
  }};

  // String for display in the UI only.
  public static final HashMap<Blendshape, String> BEAUTIFY_BLENDSHAPE_NAME = new HashMap<Blendshape, String>() {{
    put(Blendshape.MOUTH_RIGHT, "Mouth right");
    put(Blendshape.TRIPLE_BLINK, "Triple blink");
  }};

  /** The face gestures the app uses and their MediaPipe blendshape index. */
  public enum Blendshape {
    MOUTH_RIGHT(33),
    /**
     * Three quick blinks in a row (see {@link BlinkSequenceDetector}). Not a single MediaPipe
     * score, so it has no array index; its threshold is the eye-blink score that counts as
     * "eyes closed".
     */
    TRIPLE_BLINK(-2);
    public final int value;

    Blendshape(int index) {
      this.value = index;
    }
  }

  /** Default sensitivity (0-100) of the triple blink. */
  public static final int TRIPLE_BLINK_DEFAULT_THRESHOLD_IN_UI = 50;

  /** Default sensitivity (0-100) of the mouth gesture. */
  public static final int MOUTH_DEFAULT_THRESHOLD_IN_UI = 20;

  /**
   * Older versions let the user pick any gesture and saved it as its position in that picker
   * (key {@code <EventType>}). We still write those positions, so a strength saved for a
   * different gesture is not applied to the fixed one.
   */
  private static final int LEGACY_INDEX_MOUTH_RIGHT = 2;
  private static final int LEGACY_INDEX_TRIPLE_BLINK = 9;

  /** The fixed gesture of {@code eventType}, or null for {@link EventType#NONE}. */
  @Nullable
  public static Blendshape gestureFor(EventType eventType) {
    switch (eventType) {
      case CURSOR_TOUCH:
        return Blendshape.TRIPLE_BLINK;
      case CURSOR_RESET:
        return Blendshape.MOUTH_RIGHT;
      default:
        return null;
    }
  }

  /** Default strength (0-100) of {@code eventType}'s gesture. */
  public static int defaultThresholdInUi(EventType eventType) {
    return (gestureFor(eventType) == Blendshape.TRIPLE_BLINK)
        ? TRIPLE_BLINK_DEFAULT_THRESHOLD_IN_UI
        : MOUTH_DEFAULT_THRESHOLD_IN_UI;
  }

  private static int legacyIndex(Blendshape shape) {
    return (shape == Blendshape.TRIPLE_BLINK) ? LEGACY_INDEX_TRIPLE_BLINK : LEGACY_INDEX_MOUTH_RIGHT;
  }

  /**
   * Saved strength (0-100) of {@code eventType}'s gesture, or its default when none was saved
   * for that gesture.
   */
  public static int thresholdInUi(SharedPreferences preferences, EventType eventType) {
    Blendshape shape = gestureFor(eventType);
    if (shape == null) {
      return 0;
    }
    int savedIndex = preferences.getInt(eventType.toString(), PREFERENCE_INT_NOT_FOUND);
    int saved = preferences.getInt(eventType + "_size", PREFERENCE_INT_NOT_FOUND);
    if (savedIndex != legacyIndex(shape) || saved == PREFERENCE_INT_NOT_FOUND) {
      return defaultThresholdInUi(eventType);
    }
    return saved;
  }

  @AutoValue
  abstract static class BlendshapeAndThreshold {
    /**
     * Blendshape and its threshold value
     *
     * @param shape The blendshape target {@link Blendshape}.
     * @param threshold The threshold for trigger some gesture.
     * @return Value of blendshape event trigger.
     */
    static BlendshapeAndThreshold create(Blendshape shape, float threshold) {

      return new AutoValue_BlendshapeEventTriggerConfig_BlendshapeAndThreshold(shape, threshold);
    }

    abstract Blendshape shape();

    abstract float threshold();
  }

  private final HashMap<EventType, BlendshapeAndThreshold> configMap;

  /**
   * Stores each action's gesture and the strength that triggers it.
   *
   * @param context Context for open SharedPreference in device's local storage.
   */
  public BlendshapeEventTriggerConfig(Context context) {
    Log.i(TAG, "Create BlendshapeEventTriggerConfig.");
    // Create or retrieve SharedPreference.
    sharedPreferences = context.getSharedPreferences("GameFaceLocalConfig", Context.MODE_PRIVATE);

    configMap = new HashMap<>();

    updateAllConfigFromSharedPreference();
  }

  /** Get every EventType-BlendshapeAndThreshold pairs. */
  public HashMap<EventType, BlendshapeAndThreshold> getAllConfig() {
    return configMap;
  }

  public void updateAllConfigFromSharedPreference() {
    Log.i(TAG, "Update all config from local SharedPreference...");
    for (EventType eventType : EventType.values()) {
      updateOneConfigFromSharedPreference(eventType.name());
    }
  }

  /**
   * Update one action's strength from SharedPreference.
   *
   * @param eventTypeString String of {@link EventType} to update, such as "CURSOR_TOUCH".
   */
  public void updateOneConfigFromSharedPreference(String eventTypeString) {
    if (sharedPreferences == null) {
      Log.w(TAG, "sharedPreferences instance does not exist.");
      return;
    }

    EventType eventType;
    try {
      eventType = EventType.valueOf(eventTypeString);
    } catch (IllegalArgumentException e) {
      Log.w(TAG, eventTypeString + " not exist in EventType enum.");
      return;
    }

    Blendshape shape = gestureFor(eventType);
    if (shape == null) {
      return;
    }
    float threshold = (float) thresholdInUi(sharedPreferences, eventType) / 100.f;
    configMap.put(eventType, BlendshapeAndThreshold.create(shape, threshold));
  }

  /**
   * Save the strength of an action's gesture and tell the service to reload it.
   *
   * @param eventType What action's gesture.
   * @param thresholdInUI threshold in UI unit from 0 to 100.
   */
  static void writeThreshold(Context context, EventType eventType, int thresholdInUI) {
    Blendshape shape = gestureFor(eventType);
    if (shape == null) {
      return;
    }
    Log.i(TAG, "writeThreshold: " + eventType + " " + thresholdInUI);

    SharedPreferences preferences = context.getSharedPreferences("GameFaceLocalConfig", Context.MODE_PRIVATE);
    preferences.edit()
        .putInt(eventType.toString(), legacyIndex(shape))
        .putInt(eventType + "_size", thresholdInUI)
        .apply();

    // Tell service to refresh its config.
    Intent intent = new Intent("LOAD_SHARED_CONFIG_GESTURE");
    intent.putExtra("configName", eventType.toString());
    context.sendBroadcast(intent);
  }
}
