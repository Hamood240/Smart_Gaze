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

import java.util.List;

/*
 * [Urdu]
 * Pehchanta hai ke screen par YouTube Shorts, Instagram, Facebook ya TikTok reels khule hain.
 */
/**
 * Decides whether the app in front is showing a full-screen short-video feed (YouTube Shorts,
 * Instagram Reels, Facebook Reels, TikTok), where the reel up/down buttons are shown.
 *
 * <p>The markers were read from the apps' screens (December 2026). Apps change their layouts,
 * so if one stops being recognised, look at its screen again (e.g. {@code adb shell dumpsys
 * activity top}) and update the markers here.
 *
 * <p>Pure logic over a {@link Screen}, so it can be unit tested.
 */
public final class ReelDetector {

  /** What the detector needs to know about the app window in front. */
  public interface Screen {
    /** Package of the app in front. */
    String packageName();

    /** Height of the app window, in px. */
    int height();

    /** Whether a view with this full resource name (package:id/name) is visible. */
    boolean hasVisibleViewId(String viewId);

    /** Visible elements whose text or description contains {@code query} (any case). */
    List<Element> findVisibleByLabel(String query);
  }

  /** A visible element found by label. */
  public static final class Element {
    public final String description;
    public final boolean selected;
    public final int height;

    public Element(String description, boolean selected, int height) {
      this.description = description;
      this.selected = selected;
      this.height = height;
    }
  }

  static final String YOUTUBE = "com.google.android.youtube";
  static final String INSTAGRAM = "com.instagram.android";
  static final String FACEBOOK = "com.facebook.katana";
  /** TikTok has different package names by region and edition. */
  static final String[] TIKTOK = {
    "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"
  };

  /** YouTube Shorts player (from the Shorts tab or a short opened anywhere). */
  static final String[] YOUTUBE_SHORTS_IDS = {
    YOUTUBE + ":id/reel_recycler", YOUTUBE + ":id/reel_watch_player"
  };

  /** Instagram Reels viewer (Reels tab, or a reel opened from the feed). */
  static final String INSTAGRAM_REELS_ID = INSTAGRAM + ":id/clips_viewer_view_pager";

  /**
   * Facebook hides its view names, so it is recognised by what it tells accessibility: the
   * "Reels, tab 2 of 6" tab being selected, or the full-screen element labelled "Reel".
   */
  static final String FACEBOOK_REELS_TAB_PREFIX = "Reels, tab";
  static final String FACEBOOK_REEL_LABEL = "Reel";

  /** The "Reel" element must cover at least this much of the window to be the reel viewer. */
  static final float FACEBOOK_REEL_MIN_HEIGHT_FRACTION = 0.5f;

  private ReelDetector() {}

  // Kya yeh screen reels/shorts wali hai?
  public static boolean isReelFeed(Screen screen) {
    String pkg = screen.packageName();
    if (pkg == null) {
      return false;
    }
    switch (pkg) {
      case YOUTUBE:
        for (String id : YOUTUBE_SHORTS_IDS) {
          if (screen.hasVisibleViewId(id)) {
            return true;
          }
        }
        return false;
      case INSTAGRAM:
        return screen.hasVisibleViewId(INSTAGRAM_REELS_ID);
      case FACEBOOK:
        return isFacebookReels(screen);
      default:
        // TikTok's main screen is its video feed. (Not checked on a device: TikTok was not
        // installed on the test phone.)
        for (String tiktok : TIKTOK) {
          if (tiktok.equals(pkg)) {
            return true;
          }
        }
        return false;
    }
  }

  // Facebook reels ki khaas pehchaan.
  private static boolean isFacebookReels(Screen screen) {
    List<Element> elements = screen.findVisibleByLabel(FACEBOOK_REEL_LABEL);
    if (elements == null) {
      return false;
    }
    for (Element element : elements) {
      String description = element.description;
      if (description == null) {
        continue;
      }
      if (element.selected && description.startsWith(FACEBOOK_REELS_TAB_PREFIX)) {
        return true;
      }
      if (description.equalsIgnoreCase(FACEBOOK_REEL_LABEL)
          && element.height >= screen.height() * FACEBOOK_REEL_MIN_HEIGHT_FRACTION) {
        return true;
      }
    }
    return false;
  }
}
