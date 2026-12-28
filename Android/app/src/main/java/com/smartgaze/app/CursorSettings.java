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
import android.content.SharedPreferences;
import android.util.Log;
import java.util.HashMap;
import java.util.Map;

/*
 * [Urdu]
 * Cursor ki settings: chaaron taraf ki speed aur smoothing, phone ki storage mein.
 */
/** Store cursor movement config such as speed or smoothing value. */
class CursorSettings {

  public enum CursorSetting {
    UP_SPEED,
    DOWN_SPEED,
    RIGHT_SPEED,
    LEFT_SPEED,
    SMOOTHING
  }

  private static final String TAG = "CursorSettings";
  private static final int PREFERENCE_INT_NOT_FOUND = -1;

  /** Persistent storage on device (Data/data/{app}) */
  SharedPreferences sharedPreferences;

  /** Raw int value, same as the UI's slider. */
  private final Map<CursorSetting, Integer> sliderValues;

  public static final class Defaults {
    public static final int DEFAULT_SPEED = 3;
    public static final int SMOOTHING = 1;

    private Defaults() {}
  }

  /** Multiply raw int value from UI to real usable float value. */
  public static final class Multiplier {
    public static final float UP_SPEED = 175.f;
    public static final float DOWN_SPEED = 175.f;
    public static final float RIGHT_SPEED = 175.f;
    public static final float LEFT_SPEED = 175.f;
    public static final float SMOOTHING = 5.f;

    private Multiplier() {}
  }

  /**
   * Stores cursor configs such as LEFT_SPEED or SMOOTHING.
   *
   * @param context Context for open SharedPreference in device's local storage.
   */
  public CursorSettings(Context context) {

    Log.i(TAG, "Create CursorSettings.");

    // Create or retrieve SharedPreference.
    sharedPreferences = context.getSharedPreferences("SmartGazeSettings", Context.MODE_PRIVATE);

    // Initialize default slider values.
    sliderValues = new HashMap<>();
    for (CursorSetting type : CursorSetting.values()) {
      sliderValues.put(type, defaultSliderValue(type));
    }
  }

  // Pehli dafa slider ki value.
  /** Slider position a setting starts at before the user changes it. */
  static int defaultSliderValue(CursorSetting type) {
    return (type == CursorSetting.SMOOTHING)
        ? Defaults.SMOOTHING
        : Defaults.DEFAULT_SPEED;
  }

  // Slider ki nayi value save karo.
  /**
   * Set config with the raw value from UI or SharedPreference.
   *
   * @param configName Name of the target config such as "UP_SPEED" or "SMOOTHING"
   * @param rawValueFromUi Slider value.
   */
  public void setSliderValue(String configName, int rawValueFromUi) {
    try {
      CursorSetting targetConfig = CursorSetting.valueOf(configName);
      sliderValues.put(targetConfig, rawValueFromUi);
    } catch (IllegalArgumentException e) {
      Log.w(TAG, configName + " is not exist in CursorSetting enum.");
    }
  }

  // Setting ki value (speed ke hisaab se).
  /**
   * Get the config and also apply UI-multiplier value.
   *
   * @param targetConfig Config to get.
   * @return Action value of cursor.
   */
  public float get(CursorSetting targetConfig) {
    int rawValue = (sliderValues.get(targetConfig) != null) ? sliderValues.get(targetConfig) : 0;
    float multiplier;
    switch (targetConfig) {
      case UP_SPEED:
        multiplier = Multiplier.UP_SPEED;
        break;
      case DOWN_SPEED:
        multiplier = Multiplier.DOWN_SPEED;
        break;
      case RIGHT_SPEED:
        multiplier = Multiplier.RIGHT_SPEED;
        break;
      case LEFT_SPEED:
        multiplier = Multiplier.LEFT_SPEED;
        break;
      case SMOOTHING:
        multiplier = Multiplier.SMOOTHING;
        break;
      default:
        multiplier = 0.f;
    }
    return (float) rawValue * multiplier;
  }

  // Sab settings dobara parho.
  /** Update and overwrite value from SharedPreference. */
  public void reloadAll() {
    Log.i(TAG, "Update all config from local SharedPreference...");
    for (CursorSetting configType : CursorSetting.values()) {
      reload(configType.name());
    }
  }

  /**
   * Update cursor movement config from SharedPreference (persistent storage on device).
   *
   * @param configName String of {@link CursorSettings}.
   */
  public void reload(String configName) {
    Log.i(TAG, "reload: " + configName);

    if (sharedPreferences == null) {
      Log.w(TAG, "sharedPreferences instance does not exist.");
      return;
    }

    int configValueInUi = sharedPreferences.getInt(configName, PREFERENCE_INT_NOT_FOUND);
    if (configValueInUi == PREFERENCE_INT_NOT_FOUND) {
      Log.i(TAG, "Key " + configName + " not found in SharedPreference, keep using default value.");
      return;
    }
    setSliderValue(configName, configValueInUi);
    Log.i(TAG, "Set raw value to: " + configValueInUi);
  }
}