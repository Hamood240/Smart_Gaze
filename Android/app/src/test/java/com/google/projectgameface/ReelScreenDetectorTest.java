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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.projectgameface.ReelScreenDetector.Element;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.Test;

/** Screens as read from the apps on a 1208 x 2644 phone. */
public class ReelScreenDetectorTest {

  private static final class FakeScreen implements ReelScreenDetector.Screen {
    final String pkg;
    final Set<String> ids = new HashSet<>();
    final List<Element> elements = new ArrayList<>();

    FakeScreen(String pkg, String... ids) {
      this.pkg = pkg;
      this.ids.addAll(Arrays.asList(ids));
    }

    FakeScreen with(String description, boolean selected, int height) {
      elements.add(new Element(description, selected, height));
      return this;
    }

    @Override
    public String packageName() {
      return pkg;
    }

    @Override
    public int height() {
      return 2644;
    }

    @Override
    public boolean hasVisibleViewId(String viewId) {
      return ids.contains(viewId);
    }

    @Override
    public List<Element> findVisibleByLabel(String query) {
      List<Element> found = new ArrayList<>();
      for (Element e : elements) {
        if (e.description.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) {
          found.add(e);
        }
      }
      return found;
    }
  }

  private static boolean isReel(FakeScreen screen) {
    return ReelScreenDetector.isReelScreen(screen);
  }

  @Test
  public void youtubeShorts_isReel() {
    assertTrue(isReel(new FakeScreen("com.google.android.youtube",
        "com.google.android.youtube:id/reel_recycler",
        "com.google.android.youtube:id/reel_watch_player")));
  }

  @Test
  public void youtubeHome_isNotReel() {
    // The home feed still has a Shorts progress bar id, which must not count.
    assertFalse(isReel(new FakeScreen("com.google.android.youtube",
        "com.google.android.youtube:id/reel_time_bar",
        "com.google.android.youtube:id/pivot_bar")));
  }

  @Test
  public void instagramReels_isReel() {
    assertTrue(isReel(new FakeScreen("com.instagram.android",
        "com.instagram.android:id/clips_viewer_view_pager")));
  }

  @Test
  public void instagramHome_isNotReel() {
    assertFalse(isReel(new FakeScreen("com.instagram.android",
        "com.instagram.android:id/clips_tab", "com.instagram.android:id/feed_tab")));
  }

  @Test
  public void facebookReelsTabSelected_isReel() {
    assertTrue(isReel(new FakeScreen("com.facebook.katana")
        .with("Home, tab 1 of 6", false, 168)
        .with("Reels, tab 2 of 6", true, 168)));
  }

  @Test
  public void facebookReelOpenedFromFeed_isReel() {
    // Full-screen reel viewer without the tab bar.
    assertTrue(isReel(new FakeScreen("com.facebook.katana").with("Reel", false, 2304)));
  }

  @Test
  public void facebookHome_isNotReel() {
    assertFalse(isReel(new FakeScreen("com.facebook.katana")
        .with("Home, tab 1 of 6", true, 168)
        .with("Reels, tab 2 of 6", false, 168)
        .with("View Haris's reels", false, 90)));
  }

  @Test
  public void facebookSmallReelInFeed_isNotReel() {
    assertFalse(isReel(new FakeScreen("com.facebook.katana").with("Reel", false, 900)));
  }

  @Test
  public void tiktok_isReel() {
    assertTrue(isReel(new FakeScreen("com.zhiliaoapp.musically")));
    assertTrue(isReel(new FakeScreen("com.ss.android.ugc.trill")));
  }

  @Test
  public void otherAppsAndNoApp_areNotReel() {
    assertFalse(isReel(new FakeScreen("com.android.chrome",
        "com.google.android.youtube:id/reel_recycler")));
    assertFalse(isReel(new FakeScreen(null)));
  }
}
