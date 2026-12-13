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

  /** Corner buttons while closed; panel, header buttons and first tile while open. */
  private Layout layout() {
    Layout layout = new Layout();
    if (!menu.isOpen()) {
      layout.backButton = new Bounds(0, 0, 83, 83);
      layout.menuButton = new Bounds(0, 1517, 83, 1600);
    } else {
      layout.backButton = new Bounds(0, 0, 83, 83); // under the dimmed screen
      layout.panel = new Bounds(28, 636, 692, 964);
      layout.prevPage = new Bounds(368, 656, 460, 749);
      layout.nextPage = new Bounds(474, 656, 566, 749);
      layout.close = new Bounds(580, 656, 672, 749);
      layout.items = new Bounds[] {new Bounds(49, 763, 247, 945)};
    }
    return layout;
  }

  private TapResult tap(float x, float y) {
    return menu.onTap(x, y, layout(), SLOP);
  }

  @Test
  public void menuHasHomeOnly_onOnePage() {
    assertEquals(1, SideMenuAction.values().length);
    assertEquals(SideMenuAction.HOME, SideMenuAction.values()[0]);
    assertEquals(1, menu.getPageCount());
  }

  @Test
  public void backButton_goesBackWithoutOpeningMenu() {
    TapResult result = tap(40, 40);
    assertTrue(result.consumed);
    assertTrue(result.goBack);
    assertNull(result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void hamburger_opensMenu() {
    TapResult result = tap(40, 1560);
    assertTrue(result.consumed);
    assertFalse(result.goBack);
    assertTrue(menu.isOpen());
  }

  @Test
  public void homeTile_isChosenAndMenuCloses() {
    tap(40, 1560);
    TapResult result = tap(150, 850);
    assertTrue(result.consumed);
    assertEquals(SideMenuAction.HOME, result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void closeButton_closesMenu() {
    tap(40, 1560);
    TapResult result = tap(626, 700);
    assertTrue(result.consumed);
    assertNull(result.action);
    assertFalse(menu.isOpen());
  }

  @Test
  public void pageButtons_doNothingWithOnePage() {
    tap(40, 1560);
    assertFalse(menu.canGoToPreviousPage());
    assertFalse(menu.canGoToNextPage());
    assertTrue(tap(414, 700).consumed);
    assertTrue(tap(520, 700).consumed);
    assertTrue(menu.isOpen());
    assertEquals(0, menu.getPage());
  }

  @Test
  public void tapOnPanelBackground_keepsMenuOpen() {
    tap(40, 1560);
    // Inside the panel, right of the Home tile where the empty grid is.
    TapResult result = tap(500, 850);
    assertTrue(result.consumed);
    assertTrue(menu.isOpen());
  }

  @Test
  public void tapOnDimmedScreen_closesMenuAndDoesNotReachApp() {
    tap(40, 1560);
    TapResult result = tap(360, 1300);
    assertTrue(result.consumed);
    assertFalse(menu.isOpen());
  }

  @Test
  public void backButtonUnderDimmedScreen_onlyClosesMenu() {
    tap(40, 1560);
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
    assertTrue(tap(93, 40).goBack);
  }

  @Test
  public void findTarget_namesWhatIsUnderTheCursor() {
    assertEquals(Target.BACK_BUTTON, menu.findTarget(40, 40, layout(), SLOP).target);
    assertEquals(Target.MENU_BUTTON, menu.findTarget(40, 1560, layout(), SLOP).target);
    assertEquals(Target.NONE, menu.findTarget(360, 800, layout(), SLOP).target);
    menu.setOpen(true);
    assertEquals(Target.CLOSE, menu.findTarget(626, 700, layout(), SLOP).target);
    SideMenuController.Hit home = menu.findTarget(150, 850, layout(), SLOP);
    assertEquals(Target.ITEM, home.target);
    assertEquals(0, home.index);
    assertEquals(Target.PANEL, menu.findTarget(500, 850, layout(), SLOP).target);
  }

  @Test
  public void paging_withManyActions() {
    // 10 actions -> 2 pages (9 + 1).
    SideMenuAction[] many = new SideMenuAction[10];
    java.util.Arrays.fill(many, SideMenuAction.HOME);
    SideMenuController paged = new SideMenuController(many);
    paged.setOpen(true);
    assertEquals(2, paged.getPageCount());
    assertEquals(9, paged.getActionsOnPage().length);
    assertFalse(paged.canGoToPreviousPage());
    assertTrue(paged.changePage(+1));
    assertEquals(1, paged.getActionsOnPage().length);
    assertFalse(paged.changePage(+1));
    assertTrue(paged.changePage(-1));
    // Reopening starts on the first page.
    paged.changePage(+1);
    paged.setOpen(false);
    paged.setOpen(true);
    assertEquals(0, paged.getPage());
  }
}
