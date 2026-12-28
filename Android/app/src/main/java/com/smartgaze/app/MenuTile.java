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
import android.os.Build;

/*
 * [Urdu]
 * Action menu ke tiles: Call, Help, Pain, Water, Food, Washroom, Medicine, Home, Lock screen.
 * Message wale tiles saved contact ko SMS bhejte hain; Call unko phone karta hai.
 */
/**
 * The tiles in the Action menu, in grid order (left to right, top to bottom, 3 per row).
 *
 * <p>To add a tile: add an entry here with its label, its icon and what it does. A tile made
 * with a message texts that message to the saved contact ({@link CaregiverContact}). The menu builds
 * its grid from this list, so nothing else needs to change. (Back is not here: it has its own
 * button in the top-left corner of the screen.) Tiles a phone cannot do return false from
 * {@link #isAvailable()} and are left out.
 */
public enum MenuTile {
  /** Rings the saved contact. */
  CALL("Call", R.drawable.action_call) {
    // Is tile ka kaam karo.
    @Override
    public void perform(AccessibilityService service) {
      CaregiverContact.call(service);
    }
  },

  HELP("Help", R.drawable.action_help, "I need help. Please come now."),
  PAIN("Pain", R.drawable.action_pain, "I am in pain. Please come."),
  WATER("Water", R.drawable.action_water, "I need water, please."),
  FOOD("Food", R.drawable.action_food, "I am hungry. I need food, please."),
  WASHROOM("Washroom", R.drawable.action_washroom, "I need to use the washroom. Please come."),
  MEDICINE("Medicine", R.drawable.action_medicine, "I need my medicine, please."),

  HOME("Home", R.drawable.action_home) {
    @Override
    public void perform(AccessibilityService service) {
      service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
    }
  },

  /** Turns the screen off and locks the phone (Android 9+). */
  LOCK_SCREEN("Lock screen", R.drawable.action_lock) {
    // Kya yeh tile is phone par chal sakta hai (maslan Lock ke liye Android 9+).
    @Override
    public boolean isAvailable() {
      return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
    }

    @Override
    public void perform(AccessibilityService service) {
      if (isAvailable()) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
      }
    }
  };

  /** Put in front of every message, so the contact knows where it came from. */
  public static final String MESSAGE_PREFIX = "Smart Gaze: ";

  /** Text under the tile icon. */
  public final String label;

  /** Tile icon. */
  public final int iconRes;

  /** For a message tile, the text sent to the saved contact (with the prefix); else null. */
  public final String message;

  MenuTile(String label, int iconRes) {
    this(label, iconRes, null);
  }

  MenuTile(String label, int iconRes, String message) {
    this.label = label;
    this.iconRes = iconRes;
    this.message = message == null ? null : MESSAGE_PREFIX + message;
  }

  /** Whether this phone can do it; tiles that cannot are not shown. */
  public boolean isAvailable() {
    return true;
  }

  /** Carries out the action. Called on the main thread. A message tile texts the contact. */
  public void perform(AccessibilityService service) {
    if (message != null) {
      CaregiverContact.sendSms(service, message);
    }
  }

  /** The tiles this phone can do, in grid order. */
  public static MenuTile[] available() {
    java.util.List<MenuTile> list = new java.util.ArrayList<>();
    for (MenuTile action : values()) {
      if (action.isAvailable()) {
        list.add(action);
      }
    }
    return list.toArray(new MenuTile[0]);
  }
}
