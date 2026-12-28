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
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/*
 * [Urdu]
 * Screen badalne par check karta hai ke ab reels khule hain ya home screen.
 */
/**
 * Watches the app in front and reports when a reel feed opens or closes (see {@link
 * ReelDetector}), and when the home screen (the launcher app) comes to the front or
 * leaves. Fed with the service's accessibility events; main thread only.
 */
public class ScreenWatcher {
  private static final String TAG = "ScreenWatcher";

  /** At most one look at the screen per this many ms (apps send many events while playing). */
  private static final long MIN_CHECK_INTERVAL_MS = 300;

  private final AccessibilityService service;
  private final Consumer<Boolean> onChange;
  private final Consumer<Boolean> onHomeChange;
  /** Packages of the home screen app(s); looked up when the watcher is made. */
  private final Set<String> launcherPackages;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final Runnable check = this::check;

  private boolean checkScheduled = false;
  private long lastCheckTime = 0;
  private boolean onReelScreen = false;
  private boolean onHomeScreen = false;
  /** Package of the focused app window found by the last look, or null. */
  private String focusedPackage = null;

  // For dump(): what the last look at the screen found.
  private int eventCount = 0;
  private int checkCount = 0;
  private String lastWindow = "none yet";
  private String lastError = "none";

  /**
   * @param onChange called with true when a reel feed opens and false when it closes.
   * @param onHomeChange called with true when the home screen comes to the front and false
   *     when it leaves.
   */
  public ScreenWatcher(
      AccessibilityService service, Consumer<Boolean> onChange, Consumer<Boolean> onHomeChange) {
    this.service = service;
    this.onChange = onChange;
    this.onHomeChange = onHomeChange;
    this.launcherPackages = findHomeApps(service);
    Log.i(TAG, "Home screen apps: " + launcherPackages);
  }

  // Phone ke home screen (launcher) apps ka pata lagao.
  /**
   * The default home app, or every installed one if there is no default yet. Our own package
   * is never one (the manifest has no HOME activity).
   */
  private static Set<String> findHomeApps(AccessibilityService service) {
    Set<String> packages = new HashSet<>();
    Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
    PackageManager pm = service.getPackageManager();
    ResolveInfo preferred = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
    if (preferred != null
        && preferred.activityInfo != null
        // "android" is the chooser shown when no default home app is set.
        && !"android".equals(preferred.activityInfo.packageName)) {
      packages.add(preferred.activityInfo.packageName);
      return packages;
    }
    for (ResolveInfo info : pm.queryIntentActivities(home, 0)) {
      if (info.activityInfo != null) {
        packages.add(info.activityInfo.packageName);
      }
    }
    return packages;
  }

  public void onAccessibilityEvent(AccessibilityEvent event) {
    if (event == null) {
      return;
    }
    eventCount++;
    // Our own windows (buttons, menu, cursor) say nothing about the app in front.
    CharSequence pkg = event.getPackageName();
    if (pkg != null && pkg.toString().equals(service.getPackageName())) {
      return;
    }
    switch (event.getEventType()) {
      case AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:
      case AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:
      case AccessibilityEvent.TYPE_WINDOWS_CHANGED:
      case AccessibilityEvent.TYPE_VIEW_SCROLLED:
      case AccessibilityEvent.TYPE_VIEW_SELECTED:
      case AccessibilityEvent.TYPE_VIEW_CLICKED:
        scheduleCheck();
        break;
      default:
    }
  }

  /** Forget the current state (e.g. when the service stops), without reporting it. */
  public void reset() {
    handler.removeCallbacks(check);
    checkScheduled = false;
    onReelScreen = false;
    onHomeScreen = false;
  }

  // Thori der baad screen check karo (har event par nahi).
  private void scheduleCheck() {
    if (checkScheduled) {
      return;
    }
    checkScheduled = true;
    long wait = Math.max(0, lastCheckTime + MIN_CHECK_INTERVAL_MS - SystemClock.uptimeMillis());
    handler.postDelayed(check, wait);
  }

  // Abhi ki screen dekho aur overlays ko batao.
  private void check() {
    checkScheduled = false;
    lastCheckTime = SystemClock.uptimeMillis();
    checkCount++;
    boolean now;
    try {
      now = isReelFeedNow();
    } catch (RuntimeException e) {
      // The app's window can go away while it is being read.
      Log.w(TAG, "Could not read the screen: " + e.getMessage());
      lastError = e.toString();
      return;
    }
    boolean home = focusedPackage != null && launcherPackages.contains(focusedPackage);
    if (now != onReelScreen) {
      onReelScreen = now;
      Log.i(TAG, "Reel screen " + (now ? "opened" : "closed"));
      onChange.accept(now);
    }
    if (home != onHomeScreen) {
      onHomeScreen = home;
      Log.i(TAG, "Home screen " + (home ? "in front" : "left"));
      onHomeChange.accept(home);
    }
  }

  // Kya is waqt reels khule hain?
  /** Also sets {@link #focusedPackage}. */
  private boolean isReelFeedNow() {
    focusedPackage = null;
    // The app window with input focus. Not "the active window": touching one of our own
    // buttons can make that window active, and the buttons would then hide themselves.
    AccessibilityWindowInfo appWindow = null;
    for (AccessibilityWindowInfo window : service.getWindows()) {
      if (window.isFocused() && window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION) {
        appWindow = window;
        break;
      }
    }
    if (appWindow == null) {
      lastWindow = "no focused app window (" + service.getWindows().size() + " windows)";
      return false;
    }
    AccessibilityNodeInfo root = appWindow.getRoot();
    if (root == null) {
      lastWindow = "focused app window has no content: " + appWindow.getTitle();
      return false;
    }
    CharSequence rootPackage = root.getPackageName();
    focusedPackage = rootPackage == null ? null : rootPackage.toString();
    lastWindow = rootPackage + " (" + appWindow.getTitle() + ")";
    if (focusedPackage != null && launcherPackages.contains(focusedPackage)) {
      // The home screen is never a reel feed; no need to read through it.
      return false;
    }
    Rect windowBounds = new Rect();
    appWindow.getBoundsInScreen(windowBounds);
    return ReelDetector.isReelFeed(new NodeScreen(root, windowBounds.height()));
  }

  /** For {@code adb shell dumpsys activity service .../.SmartGazeService}. */
  public void dump(PrintWriter writer) {
    writer.println("Reel screen watcher:");
    writer.println("  on reel screen: " + onReelScreen);
    writer.println("  on home screen: " + onHomeScreen + " (home apps " + launcherPackages + ")");
    writer.println("  events: " + eventCount + ", checks: " + checkCount
        + ", last check " + (SystemClock.uptimeMillis() - lastCheckTime) + " ms ago");
    writer.println("  last app window: " + lastWindow);
    writer.println("  last error: " + lastError);
  }

  /** {@link ReelDetector.Screen} over a window's accessibility tree. */
  private static final class NodeScreen implements ReelDetector.Screen {
    private final AccessibilityNodeInfo root;
    private final int height;

    NodeScreen(AccessibilityNodeInfo root, int height) {
      this.root = root;
      this.height = height;
    }

    @Override
    public String packageName() {
      CharSequence pkg = root.getPackageName();
      return pkg == null ? null : pkg.toString();
    }

    @Override
    public int height() {
      return height;
    }

    @Override
    public boolean hasVisibleViewId(String viewId) {
      for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByViewId(viewId)) {
        if (node.isVisibleToUser()) {
          return true;
        }
      }
      return false;
    }

    @Override
    public List<ReelDetector.Element> findVisibleByLabel(String query) {
      List<ReelDetector.Element> elements = new ArrayList<>();
      Rect bounds = new Rect();
      for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(query)) {
        if (!node.isVisibleToUser()) {
          continue;
        }
        CharSequence description = node.getContentDescription();
        if (description == null) {
          description = node.getText();
        }
        node.getBoundsInScreen(bounds);
        elements.add(new ReelDetector.Element(
            description == null ? null : description.toString(), node.isSelected(), bounds.height()));
      }
      return elements;
    }
  }
}
