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

import android.accessibilityservice.AccessibilityService;

/**
 * The tiles in the Action menu, in grid order (left to right, top to bottom, 9 per page).
 *
 * <p>To add a tile: add an entry here with its label, its icon and what it does. The menu
 * builds its grid and pages from this list, so nothing else needs to change. (Back is not
 * here: it has its own button in the top-left corner of the screen.)
 */
public enum SideMenuAction {
  HOME("Home", R.drawable.action_home) {
    @Override
    public void perform(AccessibilityService service) {
      service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
    }
  };

  /** Text under the tile icon. */
  public final String label;

  /** Tile icon. */
  public final int iconRes;

  SideMenuAction(String label, int iconRes) {
    this.label = label;
    this.iconRes = iconRes;
  }

  /** Carries out the action. Called on the main thread. */
  public abstract void perform(AccessibilityService service);
}
