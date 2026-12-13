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

/**
 * State of the on-screen navigation buttons and the Action menu, and what a cursor tap does.
 *
 * <p>While the menu is closed there are two corner buttons: Back (top-left) and the hamburger
 * (bottom-left), which opens the menu. While it is open the screen is dimmed and the menu has
 * a close button, previous/next page buttons and a grid of {@link SideMenuAction} tiles.
 *
 * <p>Pure logic with caller-supplied screen bounds, so it can be unit tested.
 */
public class SideMenuController {

  /** Tiles per page: a 3 x 3 grid. */
  public static final int ITEMS_PER_PAGE = 9;

  /** What a point on screen is over. */
  public enum Target {
    NONE,
    BACK_BUTTON,
    MENU_BUTTON,
    CLOSE,
    PREV_PAGE,
    NEXT_PAGE,
    /** A tile; see {@link Hit#index}. */
    ITEM,
    /** Inside the open menu but not on a button. */
    PANEL
  }

  /** A rectangle in screen pixels. */
  public static final class Bounds {
    public final float left;
    public final float top;
    public final float right;
    public final float bottom;

    public Bounds(float left, float top, float right, float bottom) {
      this.left = left;
      this.top = top;
      this.right = right;
      this.bottom = bottom;
    }

    /** Whether (x, y) is inside, allowing {@code slop} pixels of miss on every side. */
    boolean contains(float x, float y, float slop) {
      return x >= left - slop && x <= right + slop && y >= top - slop && y <= bottom + slop;
    }

    float distanceSqToCenter(float x, float y) {
      float dx = x - (left + right) / 2.f;
      float dy = y - (top + bottom) / 2.f;
      return dx * dx + dy * dy;
    }
  }

  /** Where everything is on screen right now. Null for anything not shown. */
  public static final class Layout {
    public Bounds backButton;
    public Bounds menuButton;
    public Bounds panel;
    public Bounds close;
    public Bounds prevPage;
    public Bounds nextPage;
    /** Tiles on the current page, in order. */
    public Bounds[] items;
  }

  /** What a point is over. */
  public static final class Hit {
    public final Target target;
    /** For {@link Target#ITEM}: index of the tile on the current page; otherwise -1. */
    public final int index;

    Hit(Target target, int index) {
      this.target = target;
      this.index = index;
    }
  }

  /** What a tap did. */
  public static final class TapResult {
    /** The tap was on the buttons or menu and must not reach the app underneath. */
    public final boolean consumed;
    /** The Back button was tapped. */
    public final boolean goBack;
    /** A tile was chosen, or null. */
    public final SideMenuAction action;

    TapResult(boolean consumed, boolean goBack, SideMenuAction action) {
      this.consumed = consumed;
      this.goBack = goBack;
      this.action = action;
    }
  }

  private static final Hit NO_HIT = new Hit(Target.NONE, -1);
  private static final TapResult PASS_THROUGH = new TapResult(false, false, null);
  private static final TapResult CONSUMED = new TapResult(true, false, null);
  private static final TapResult GO_BACK = new TapResult(true, true, null);

  private final SideMenuAction[] actions;
  private boolean open = false;
  private int page = 0;

  public SideMenuController(SideMenuAction[] actions) {
    this.actions = actions.clone();
  }

  public boolean isOpen() {
    return open;
  }

  /** Open on the first page, or close. */
  public void setOpen(boolean open) {
    this.open = open;
    if (open) {
      page = 0;
    }
  }

  public int getPage() {
    return page;
  }

  public int getPageCount() {
    return Math.max(1, (actions.length + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
  }

  public boolean canGoToPreviousPage() {
    return page > 0;
  }

  public boolean canGoToNextPage() {
    return page < getPageCount() - 1;
  }

  /** Move one page back (delta -1) or on (+1) if there is one; returns whether it moved. */
  public boolean changePage(int delta) {
    if (!open || (delta < 0 ? !canGoToPreviousPage() : !canGoToNextPage())) {
      return false;
    }
    page += delta < 0 ? -1 : 1;
    return true;
  }

  /** The tiles on the current page, in order. */
  public SideMenuAction[] getActionsOnPage() {
    int start = page * ITEMS_PER_PAGE;
    int count = Math.max(0, Math.min(ITEMS_PER_PAGE, actions.length - start));
    SideMenuAction[] onPage = new SideMenuAction[count];
    System.arraycopy(actions, start, onPage, 0, count);
    return onPage;
  }

  /**
   * What (x, y) is over. Only buttons that are on screen in the current state count: the
   * corner buttons while closed, the menu's buttons and tiles while open. {@code slopPx} is
   * how far outside a button still counts, since a face-driven cursor is less exact than a
   * finger; when that makes two buttons match, the one whose centre is closest wins.
   */
  public Hit findTarget(float x, float y, Layout layout, float slopPx) {
    Hit best = NO_HIT;
    float[] bestDistance = {Float.MAX_VALUE};
    if (!open) {
      best = closer(best, bestDistance, layout.backButton, Target.BACK_BUTTON, -1, x, y, slopPx);
      best = closer(best, bestDistance, layout.menuButton, Target.MENU_BUTTON, -1, x, y, slopPx);
      return best;
    }
    best = closer(best, bestDistance, layout.close, Target.CLOSE, -1, x, y, slopPx);
    best = closer(best, bestDistance, layout.prevPage, Target.PREV_PAGE, -1, x, y, slopPx);
    best = closer(best, bestDistance, layout.nextPage, Target.NEXT_PAGE, -1, x, y, slopPx);
    if (layout.items != null) {
      int count = Math.min(layout.items.length, getActionsOnPage().length);
      for (int i = 0; i < count; i++) {
        best = closer(best, bestDistance, layout.items[i], Target.ITEM, i, x, y, slopPx);
      }
    }
    if (best.target == Target.NONE && layout.panel != null && layout.panel.contains(x, y, 0)) {
      return new Hit(Target.PANEL, -1);
    }
    return best;
  }

  private static Hit closer(
      Hit best, float[] bestDistance, Bounds bounds, Target target, int index,
      float x, float y, float slop) {
    if (bounds == null || !bounds.contains(x, y, slop)) {
      return best;
    }
    float distance = bounds.distanceSqToCenter(x, y);
    if (distance < bestDistance[0]) {
      bestDistance[0] = distance;
      return new Hit(target, index);
    }
    return best;
  }

  /**
   * A tap at (x, y).
   *
   * <ul>
   *   <li>Closed: Back goes back; the hamburger opens the menu; anything else goes to the app.
   *   <li>Open: close, previous and next page do that; a tile is chosen and the menu closes;
   *       a tap elsewhere in the menu does nothing; a tap on the dimmed screen closes the menu.
   *       Nothing reaches the app while the menu is open.
   * </ul>
   */
  public TapResult onTap(float x, float y, Layout layout, float slopPx) {
    Hit hit = findTarget(x, y, layout, slopPx);
    if (!open) {
      switch (hit.target) {
        case BACK_BUTTON:
          return GO_BACK;
        case MENU_BUTTON:
          setOpen(true);
          return CONSUMED;
        default:
          return PASS_THROUGH;
      }
    }
    switch (hit.target) {
      case PREV_PAGE:
        changePage(-1);
        return CONSUMED;
      case NEXT_PAGE:
        changePage(+1);
        return CONSUMED;
      case ITEM:
        SideMenuAction action = getActionsOnPage()[hit.index];
        setOpen(false);
        return new TapResult(true, false, action);
      case PANEL:
        return CONSUMED;
      case CLOSE:
      default:
        setOpen(false);
        return CONSUMED;
    }
  }
}
