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

import com.google.projectgameface.HomeEdgeSwiper.Edge;
import org.junit.Test;

/** Plain JVM tests on a 1000 x 2000 screen (no service: the swipe itself is not sent). */
public class HomeEdgeSwiperTest {
  private static final int W = 1000;
  private static final int H = 2000;
  private static final long DWELL = ButtonDwellTimer.BUTTON_DWELL_MS;

  private final HomeEdgeSwiper swiper = new HomeEdgeSwiper();

  @Test
  public void edges_areThinStripsAtTheSides() {
    assertEquals(Edge.LEFT, HomeEdgeSwiper.edgeAt(0, 1000, W, H, null));
    assertEquals(Edge.LEFT, HomeEdgeSwiper.edgeAt(60, 1000, W, H, null));
    assertEquals(Edge.RIGHT, HomeEdgeSwiper.edgeAt(1000, 1000, W, H, null));
    assertEquals(Edge.RIGHT, HomeEdgeSwiper.edgeAt(940, 1000, W, H, null));
    assertNull(HomeEdgeSwiper.edgeAt(61, 1000, W, H, null));
    assertNull(HomeEdgeSwiper.edgeAt(500, 1000, W, H, null));
  }

  @Test
  public void edges_leaveTheCornersToBackAndMenu() {
    assertNull(HomeEdgeSwiper.edgeAt(0, 100, W, H, null));
    assertNull(HomeEdgeSwiper.edgeAt(0, 1950, W, H, null));
    assertNull(HomeEdgeSwiper.edgeAt(1000, 100, W, H, null));
    assertEquals(Edge.LEFT, HomeEdgeSwiper.edgeAt(0, 300, W, H, null));
    assertEquals(Edge.LEFT, HomeEdgeSwiper.edgeAt(0, 1700, W, H, null));
  }

  @Test
  public void heldEdge_isALittleWider() {
    assertNull(HomeEdgeSwiper.edgeAt(80, 1000, W, H, null));
    assertEquals(Edge.LEFT, HomeEdgeSwiper.edgeAt(80, 1000, W, H, Edge.LEFT));
    assertEquals(Edge.RIGHT, HomeEdgeSwiper.edgeAt(920, 1000, W, H, Edge.RIGHT));
  }

  @Test
  public void holdingAtEdge_firesAfterDwellTime() {
    ButtonDwellTimer.State s = swiper.update(990, 1000, W, H, 0, true, true);
    assertTrue(s.onButton);
    assertFalse(s.fire);
    s = swiper.update(990, 1000, W, H, DWELL / 2, true, true);
    assertEquals(0.5f, s.progress, 0.01f);
    assertFalse(s.fire);
    s = swiper.update(990, 1000, W, H, DWELL, true, true);
    assertTrue(s.fire);
  }

  @Test
  public void keepHolding_turnsAnotherPage() {
    swiper.update(5, 1000, W, H, 0, true, true);
    assertTrue(swiper.update(5, 1000, W, H, DWELL, true, true).fire);
    // The next hold starts straight away.
    swiper.update(5, 1000, W, H, DWELL + 10, true, true);
    assertFalse(swiper.update(5, 1000, W, H, DWELL + 20, true, true).fire);
    assertTrue(swiper.update(5, 1000, W, H, 2 * DWELL + 10, true, true).fire);
  }

  @Test
  public void notOnHomeScreen_edgesDoNothing() {
    ButtonDwellTimer.State s = swiper.update(990, 1000, W, H, 0, false, true);
    assertFalse(s.onButton);
    s = swiper.update(990, 1000, W, H, 3 * DWELL, false, true);
    assertFalse(s.onButton);
    assertFalse(s.fire);
  }

  @Test
  public void leavingTheEdge_restartsTheHold() {
    swiper.update(990, 1000, W, H, 0, true, true);
    swiper.update(990, 1000, W, H, DWELL - 100, true, true);
    assertFalse(swiper.update(500, 1000, W, H, DWELL - 50, true, true).onButton);
    swiper.update(990, 1000, W, H, DWELL, true, true);
    assertFalse(swiper.update(990, 1000, W, H, DWELL + 100, true, true).fire);
  }

  @Test
  public void faceLost_stopsTheHold() {
    swiper.update(990, 1000, W, H, 0, true, true);
    ButtonDwellTimer.State s = swiper.update(990, 1000, W, H, DWELL, true, false);
    assertFalse(s.fire);
    assertEquals(0f, s.progress, 0f);
  }
}
