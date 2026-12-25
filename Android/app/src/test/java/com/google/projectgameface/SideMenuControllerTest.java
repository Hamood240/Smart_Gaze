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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.projectgameface.SideMenuController.Bounds;
import com.google.projectgameface.SideMenuController.Layout;
import com.google.projectgameface.SideMenuController.TapResult;
import com.google.projectgameface.SideMenuController.Target;
import org.junit.Test;

/** Plain JVM tests, using the reference layout of a 720 x 1600 screen. */
public class SideMenuControllerTest {
  private static final float SLOP = 12;

  private final SideMenuController menu = new SideMenuController(SideMenuAction.values());

  /**
   * Corner buttons while closed. While open: a card whose first two tiles (Call, Help) are
   * laid out, centred on screen, and a round close button under it.
   */
  private Layout layout() {
    Layout layout = new Layout();
    if (!menu.isOpen()) {
      layout.backButton = new Bounds(0, 0, 83, 83);
      layout.menuButton = new Bounds(0, 1517, 83, 1600);
    } else {
      layout.backButton = new Bounds(0, 0, 83, 83); // under the dimmed screen
      layout.panel = new Bounds(128, 620, 592, 868);
      layout.items =
          new Bounds[] {new Bounds(152, 644, 352, 844), new Bounds(368, 644, 568, 844)};
      layout.close = new Bounds(318, 896, 402, 980);
    }
    return layout;
  }

  private TapResult tap(float x, float y) {
    return menu.onTap(x, y, layout(), SLOP);
  }

  @Test
  public void menuTiles_inGridOrder() {
    assertArrayEquals(
        new SideMenuAction[] {
          SideMenuAction.CALL,
          SideMenuAction.HELP,
          SideMenuAction.PAIN,
          SideMenuAction.WATER,
          SideMenuAction.FOOD,
          SideMenuAction.WASHROOM,
          SideMenuAction.MEDICINE,
          SideMenuAction.HOME,
          SideMenuAction.LOCK_SCREEN
        },
        menu.getActions());
  }

  @Test
  public void messageTiles_carryTheirText_othersDoNot() {
    assertEquals("Smart Gaze: I need help. Please come now.", SideMenuAction.HELP.message);
    assertEquals("Smart Gaze: I need water, please.", SideMenuAction.WATER.message);
    for (SideMenuAction action :
        new SideMenuAction[] {
          SideMenuAction.HELP, SideMenuAction.PAIN, SideMenuAction.WATER,
          SideMenuAction.FOOD, SideMenuAction.WASHROOM, SideMenuAction.MEDICINE
        }) {
      assertTrue(action.message.startsWith(SideMenuAction.MESSAGE_PREFIX));
      assertTrue(action.message.length() <= 160); // one SMS
    }
    assertNull(SideMenuAction.CALL.message);
    assertNull(SideMenuAction.HOME.message);
    assertNull(SideMenuAction.LOCK_SCREEN.message);
  }

  @Test
  public void tapOnBackButton_doesNothingButDoesNotReachApp() {
    TapResult result = tap(40, 40);
    assertTrue(result.consumed);
    assertFalse(result.goBack);
    assertNull(result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void tapOnMenuButton_doesNotOpenMenu() {
    TapResult result = tap(40, 1560);
    assertTrue(result.consumed);
    assertFalse(menu.isOpen());
  }

  @Test
  public void dwellOnBackButton_goesBack() {
    TapResult result = menu.onCornerDwell(Target.BACK_BUTTON);
    assertTrue(result.consumed);
    assertTrue(result.goBack);
    assertFalse(menu.isOpen());
  }

  @Test
  public void dwellOnMenuButton_opensMenu() {
    TapResult result = menu.onCornerDwell(Target.MENU_BUTTON);
    assertTrue(result.consumed);
    assertFalse(result.goBack);
    assertTrue(menu.isOpen());
  }

  @Test
  public void dwellOnCornerButtons_doesNothingWhileMenuOpen() {
    menu.setOpen(true);
    TapResult result = menu.onCornerDwell(Target.BACK_BUTTON);
    assertFalse(result.goBack);
    assertTrue(menu.isOpen());
  }

  @Test
  public void callTile_isChosenAndMenuCloses() {
    menu.setOpen(true);
    TapResult result = tap(250, 744);
    assertTrue(result.consumed);
    assertEquals(SideMenuAction.CALL, result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void helpTile_isChosenAndMenuCloses() {
    menu.setOpen(true);
    TapResult result = tap(468, 744);
    assertTrue(result.consumed);
    assertEquals(SideMenuAction.HELP, result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void closeButton_closesMenu() {
    menu.setOpen(true);
    TapResult result = tap(360, 938);
    assertTrue(result.consumed);
    assertNull(result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void tapOnCardBackground_keepsMenuOpen() {
    menu.setOpen(true);
    // Inside the card's bottom-left padding, clear of the tiles' slop.
    TapResult result = tap(132, 862);
    assertTrue(result.consumed);
    assertTrue(menu.isOpen());
  }

  @Test
  public void tapOnDimmedScreen_closesMenuAndDoesNotReachApp() {
    menu.setOpen(true);
    TapResult result = tap(360, 1300);
    assertTrue(result.consumed);
    assertFalse(menu.isOpen());
  }

  @Test
  public void backButtonUnderDimmedScreen_onlyClosesMenu() {
    menu.setOpen(true);
    TapResult result = tap(40, 40);
    assertTrue(result.consumed);
    assertFalse(result.goBack);
    assertFalse(menu.isOpen());
  }

  @Test
  public void tapElsewhereWhileClosed_passesThrough() {
    TapResult result = tap(360, 800);
    assertFalse(result.consumed);
    assertFalse(result.goBack);
  }

  @Test
  public void slightMiss_stillHitsCornerButton() {
    // 10 px right of the Back button, inside the 12 px slop.
    assertEquals(Target.BACK_BUTTON, menu.findTarget(93, 40, layout(), SLOP).target);
  }

  @Test
  public void findTarget_namesWhatIsUnderTheCursor() {
    assertEquals(Target.BACK_BUTTON, menu.findTarget(40, 40, layout(), SLOP).target);
    assertEquals(Target.MENU_BUTTON, menu.findTarget(40, 1560, layout(), SLOP).target);
    assertEquals(Target.NONE, menu.findTarget(360, 800, layout(), SLOP).target);
    menu.setOpen(true);
    assertEquals(Target.CLOSE, menu.findTarget(360, 938, layout(), SLOP).target);
    SideMenuController.Hit first = menu.findTarget(250, 744, layout(), SLOP);
    assertEquals(Target.ITEM, first.target);
    assertEquals(0, first.index);
    SideMenuController.Hit second = menu.findTarget(468, 744, layout(), SLOP);
    assertEquals(Target.ITEM, second.target);
    assertEquals(1, second.index);
    assertEquals(Target.PANEL, menu.findTarget(132, 862, layout(), SLOP).target);
  }

  @Test
  public void everyTileIsInOneGrid() {
    SideMenuAction[] many = new SideMenuAction[10];
    java.util.Arrays.fill(many, SideMenuAction.HOME);
    SideMenuController big = new SideMenuController(many);
    big.setOpen(true);
    assertEquals(10, big.getActions().length);
  }
}
