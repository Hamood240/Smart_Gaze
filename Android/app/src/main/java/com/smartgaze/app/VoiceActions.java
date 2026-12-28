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

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telephony.TelephonyManager;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.core.content.ContextCompat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/*
 * [Urdu]
 * Voice command ka asal kaam yahan hota hai: app kholna, search, call, SMS, WhatsApp,
 * type karna, screen par button dabana, scroll aur phone navigation. Accessibility service
 * ki madad se doosri apps ke andar bhi kaam karta hai (screen ke buttons parh kar unhein
 * dabata hai). Kisi insaan ko call ya message bhejne se pehle hamesha "yes" maangta hai,
 * taa ke ghalat suna hua jumla kisi ko kuch na bhej de. Main thread par chalta hai.
 */
/**
 * Carries out {@link VoiceCommand}s with the accessibility service: opens apps, searches, calls,
 * texts, drives WhatsApp, types, presses on-screen buttons and scrolls. Anything that reaches a
 * person (a call, an SMS, a WhatsApp message) is returned as a question to confirm first. Main
 * thread only.
 */
final class VoiceActions {
  private static final String TAG = "VoiceActions";
  private static final String WHATSAPP = "com.whatsapp";
  private static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";
  private static final String GOOGLE_APP = "com.google.android.googlequicksearchbox";
  private static final String CHROME = "com.android.chrome";
  private static final int MAX_NODES = 3000;

  static final String HELP_TEXT =
      "Try: “open WhatsApp” · “search cats on YouTube” · “call Ali” · “text Ali saying I'm"
          + " coming” · “WhatsApp Ali saying hello” · “type hello and send” · “tap Settings” ·"
          + " “next reel” · “scroll down” · “go back” · “home” · “stop”";

  /** What the assistant shows after a command, and whether it waits for a yes. */
  static final class Outcome {
    final String message;
    /** Non-null: run this when the user says yes or send. */
    final Runnable onConfirm;

    private Outcome(String message, Runnable onConfirm) {
      this.message = message;
      this.onConfirm = onConfirm;
    }

    static Outcome say(String message) {
      return new Outcome(message, null);
    }

    static Outcome ask(String question, Runnable onConfirm) {
      return new Outcome(question, onConfirm);
    }
  }

  /** Reports the result of work that finishes later (a WhatsApp send, an in-app search). */
  interface Reporter {
    void report(String message);
  }

  private final AccessibilityService service;
  private final Reporter reporter;
  private final Handler handler = new Handler(Looper.getMainLooper());

  VoiceActions(AccessibilityService service, Reporter reporter) {
    this.service = service;
    this.reporter = reporter;
  }

  // Command ke hisaab se kaam karo.
  /** Does what the command says, or returns the question to confirm first. */
  Outcome run(VoiceCommand c) {
    Log.i(TAG, "Run " + c);
    switch (c.kind) {
      case OPEN_APP:
        return openApp(c.target);
      case SEARCH:
        return search(c.text, c.app);
      case CALL:
        return call(c.target);
      case SMS:
        return sms(c.target, c.text);
      case WHATSAPP_MESSAGE:
        return whatsAppMessage(c.target, c.text);
      case WHATSAPP_CALL:
        return whatsAppCall(c.target, c.flag);
      case WHATSAPP_CHAT:
        return whatsAppChat(c.target);
      case TYPE:
        return type(c.text, c.flag);
      case SEND:
        return Outcome.say(pressSend());
      case TAP:
        {
          String tapped = tap(c.target, VoiceMatch.GOOD);
          return Outcome.say(tapped != null ? "Tapped “" + tapped + "”" : "I can't see “" + c.target + "” on the screen");
        }
      case SCROLL_DOWN:
        swipe(0, -1, 250);
        return Outcome.say("Scrolled down");
      case SCROLL_UP:
        swipe(0, 1, 250);
        return Outcome.say("Scrolled up");
      case SCROLL_RIGHT:
        swipe(-1, 0, 300);
        return Outcome.say("Next page");
      case SCROLL_LEFT:
        swipe(1, 0, 300);
        return Outcome.say("Previous page");
      case NEXT_REEL:
        swipe(0, -1, 200);
        return Outcome.say("Next");
      case PREVIOUS_REEL:
        swipe(0, 1, 200);
        return Outcome.say("Previous");
      case BACK:
        return global(AccessibilityService.GLOBAL_ACTION_BACK, "Back");
      case HOME:
        return global(AccessibilityService.GLOBAL_ACTION_HOME, "Home");
      case RECENTS:
        return global(AccessibilityService.GLOBAL_ACTION_RECENTS, "Recent apps");
      case NOTIFICATIONS:
        return global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Notifications");
      case QUICK_SETTINGS:
        return global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "Quick settings");
      case LOCK:
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          return global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Locking the phone");
        }
        return Outcome.say("This phone can't be locked this way");
      case SCREENSHOT:
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          return global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Screenshot taken");
        }
        return Outcome.say("This phone can't take screenshots this way");
      case MENU_TILE:
        return menuTile(c.tile);
      case SHOW_HELP:
        return Outcome.say(HELP_TEXT);
      case YES:
      case NO:
        return Outcome.say("Nothing to confirm. " + HELP_TEXT);
      case UNKNOWN:
      default:
        {
          // A button's name said on its own ("Settings", "Like") presses it.
          String tapped = c.target == null ? null : tap(c.target, 85);
          if (tapped != null) {
            return Outcome.say("Tapped “" + tapped + "”");
          }
          return Outcome.say("Sorry, I didn't get “" + c.spoken + "”. Say “what can I say” for ideas.");
        }
    }
  }

  // ---------------------------------------------------------------------------------------
  // Apps.

  private static final class App {
    final String label;
    final String pkg;

    App(String label, String pkg) {
      this.label = label;
      this.pkg = pkg;
    }
  }

  /** Other names people say for common apps, and the labels to look for. */
  private static final String[][] ALIASES = {
    {"insta", "Instagram"}, {"fb", "Facebook"}, {"yt", "YouTube"},
    {"gallery", "Gallery", "Photos"}, {"photos", "Photos", "Gallery"},
    {"browser", "Chrome"}, {"internet", "Chrome"}, {"google chrome", "Chrome"},
    {"dialer", "Phone"}, {"dial pad", "Phone"}, {"messages", "Messages"}, {"sms", "Messages"},
    {"store", "Play Store"}, {"google play", "Play Store"}, {"snap", "Snapchat"},
    {"alarm", "Clock"}, {"music", "YouTube Music", "Music"}, {"email", "Gmail"},
    {"mail", "Gmail"}, {"files", "Files", "File Manager"}, {"map", "Maps"}
  };

  // Phone ki sab apps (jo launcher mein nazar aati hain).
  private List<App> apps() {
    PackageManager pm = service.getPackageManager();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    List<App> apps = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
      String pkg = ri.activityInfo.packageName;
      if (seen.add(pkg) && !pkg.equals(service.getPackageName())) {
        apps.add(new App(ri.loadLabel(pm).toString(), pkg));
      }
    }
    return apps;
  }

  // Bole hue naam wali app dhoondo.
  private App findApp(String name) {
    if (name == null) {
      return null;
    }
    List<App> apps = apps();
    List<String> labels = new ArrayList<>();
    for (App a : apps) {
      labels.add(a.label);
    }
    int i = VoiceMatch.best(name, labels);
    if (i >= 0) {
      return apps.get(i);
    }
    String said = VoiceMatch.clean(name);
    for (String[] alias : ALIASES) {
      if (alias[0].equals(said)) {
        for (int k = 1; k < alias.length; k++) {
          i = VoiceMatch.best(alias[k], labels);
          if (i >= 0) {
            return apps.get(i);
          }
        }
      }
    }
    return null;
  }

  private Outcome openApp(String name) {
    App app = findApp(name);
    if (app == null) {
      // Maybe it is a button or tab on this screen ("open Settings tab", "open chats").
      String tapped = tap(name, VoiceMatch.GOOD);
      if (tapped != null) {
        return Outcome.say("Tapped “" + tapped + "”");
      }
      return Outcome.say("I couldn't find an app called “" + name + "”");
    }
    return launch(app.pkg) ? Outcome.say("Opening " + app.label) : Outcome.say("Couldn't open " + app.label);
  }

  private boolean launch(String pkg) {
    Intent intent = service.getPackageManager().getLaunchIntentForPackage(pkg);
    if (intent == null) {
      return false;
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
    try {
      service.startActivity(intent);
      return true;
    } catch (RuntimeException e) {
      Log.w(TAG, "Launch failed: " + e);
      return false;
    }
  }

  private boolean installed(String pkg) {
    try {
      service.getPackageManager().getPackageInfo(pkg, 0);
      return true;
    } catch (PackageManager.NameNotFoundException e) {
      return false;
    }
  }

  /** Opens a link, in {@code pkg} if that app is installed, else in whatever handles it. */
  private boolean view(String uri, String pkg) {
    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    if (pkg != null && installed(pkg)) {
      intent.setPackage(pkg);
    }
    try {
      service.startActivity(intent);
      return true;
    } catch (ActivityNotFoundException e) {
      if (intent.getPackage() != null) {
        return view(uri, null);
      }
      Log.w(TAG, "Nothing opens " + uri);
      return false;
    } catch (RuntimeException e) {
      Log.w(TAG, "View failed: " + e);
      return false;
    }
  }

  // ---------------------------------------------------------------------------------------
  // Search.

  private Outcome search(String query, String app) {
    if (app == null) {
      return webSearch(query);
    }
    String where = VoiceMatch.clean(app);
    if (where.equals("here") || where.equals("this app") || where.equals("app") || where.equals("this")
        || where.equals("this screen") || where.equals("yahan")) {
      findSearchBoxAndType(query, null, 0, false);
      return Outcome.say("Searching for “" + query + "” here");
    }
    if (VoiceMatch.score(app, "YouTube") >= 80) {
      view("https://www.youtube.com/results?search_query=" + Uri.encode(query), "com.google.android.youtube");
      return Outcome.say("Searching YouTube for “" + query + "”");
    }
    if (VoiceMatch.score(app, "Play Store") >= 80 || where.equals("store")) {
      view("market://search?q=" + Uri.encode(query), "com.android.vending");
      return Outcome.say("Searching Play Store for “" + query + "”");
    }
    if (where.equals("google") || where.equals("chrome") || where.equals("internet") || where.equals("web")
        || where.equals("browser")) {
      return webSearch(query);
    }
    if (VoiceMatch.score(app, "Maps") >= 80 || VoiceMatch.score(app, "Google Maps") >= 80) {
      view("geo:0,0?q=" + Uri.encode(query), "com.google.android.apps.maps");
      return Outcome.say("Finding “" + query + "” on Maps");
    }
    App target = findApp(app);
    if (target != null) {
      launch(target.pkg);
      handler.postDelayed(() -> findSearchBoxAndType(query, target.pkg, 0, false), 1800);
      return Outcome.say("Opening " + target.label + " to search for “" + query + "”");
    }
    // "search for things in the house": "in …" was part of the query, not an app.
    return webSearch(query + " in " + app);
  }

  // Web search: Google app mein (taa ke "kaunsi app?" wala sawal na aaye), warna browser mein.
  private Outcome webSearch(String query) {
    Intent intent = new Intent(Intent.ACTION_WEB_SEARCH)
        .putExtra(SearchManager.QUERY, query)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    boolean started = false;
    if (installed(GOOGLE_APP)) {
      try {
        service.startActivity(intent.setPackage(GOOGLE_APP));
        started = true;
      } catch (RuntimeException e) {
        Log.w(TAG, "Google app search failed: " + e);
      }
    }
    if (!started) {
      String url = "https://www.google.com/search?q=" + Uri.encode(query);
      if (!view(url, CHROME)) {
        return Outcome.say("No app here can search the web");
      }
    }
    return Outcome.say("Searching for “" + query + "”");
  }

  // App ke andar search: search box dhoondo (na mile to search button dabao), phir likho.
  /**
   * Types {@code query} into the app's search box and submits it. If there is no box yet, presses
   * a search button once and looks again. Retries for a few seconds while the app opens.
   */
  private void findSearchBoxAndType(String query, String pkg, int attempt, boolean pressedButton) {
    AccessibilityNodeInfo root = service.getRootInActiveWindow();
    boolean rightApp = root != null && (pkg == null || pkg.equals(String.valueOf(root.getPackageName())));
    if (rightApp) {
      AccessibilityNodeInfo box = findEditable(root);
      if (box != null) {
        // Tap the box first: on some phones it is only a shortcut that opens the real
        // search page. Then type into whichever box has the focus.
        click(box);
        handler.postDelayed(() -> typeSearch(query), 700);
        return;
      }
      if (!pressedButton) {
        AccessibilityNodeInfo button = findByLabel(root, "search", 70);
        if (button != null && click(button)) {
          handler.postDelayed(() -> findSearchBoxAndType(query, pkg, attempt + 1, true), 800);
          return;
        }
      }
    }
    if (attempt < 8) {
      handler.postDelayed(() -> findSearchBoxAndType(query, pkg, attempt + 1, pressedButton), 500);
    } else {
      reporter.report("I couldn't find a search box here");
    }
  }

  private void typeSearch(String query) {
    AccessibilityNodeInfo root = service.getRootInActiveWindow();
    AccessibilityNodeInfo box = root == null ? null : findEditable(root);
    if (box == null || !setText(box, query)) {
      reporter.report("I couldn't type in the search box");
      return;
    }
    handler.postDelayed(() -> submit(box), 300);
    reporter.report("Searched for “" + query + "”");
  }

  private void submit(AccessibilityNodeInfo box) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
    }
  }

  // ---------------------------------------------------------------------------------------
  // People: contacts, calls, SMS, WhatsApp.

  private static final class Person {
    final String name;
    final String number;

    Person(String name, String number) {
      this.name = name;
      this.number = number;
    }

    String label() {
      return name == null || name.isEmpty() || name.equals(number) ? number : name + " (" + number + ")";
    }
  }

  boolean contactsAllowed() {
    return ContextCompat.checkSelfPermission(service, Manifest.permission.READ_CONTACTS)
        == PackageManager.PERMISSION_GRANTED;
  }

  // Phone ke contacts (naam + number); ijazat na ho to sirf saved contact.
  private List<Person> people() {
    List<Person> people = new ArrayList<>();
    if (CaregiverContact.hasNumber(service)) {
      String name = CaregiverContact.getName(service);
      people.add(new Person(name.isEmpty() ? "my contact" : name, CaregiverContact.getNumber(service)));
    }
    if (!contactsAllowed()) {
      return people;
    }
    Set<String> seen = new HashSet<>();
    String[] cols = {
      ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER
    };
    try (Cursor cursor = service.getContentResolver().query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols, null, null, null)) {
      while (cursor != null && cursor.moveToNext()) {
        String name = cursor.getString(0);
        String number = cursor.getString(1);
        if (name != null && number != null && seen.add(name.toLowerCase(Locale.ROOT))) {
          people.add(new Person(name, number));
        }
      }
    } catch (RuntimeException e) {
      Log.w(TAG, "Contacts read failed: " + e);
    }
    return people;
  }

  // Bola hua naam ya number kis insaan ka hai.
  private Person findPerson(String spoken) {
    if (spoken == null) {
      return null;
    }
    String number = VoiceMatch.spokenNumber(spoken);
    if (number != null) {
      return new Person(null, number);
    }
    String said = VoiceMatch.clean(spoken);
    if ((said.equals("caregiver") || said.equals("contact") || said.equals("saved contact"))
        && CaregiverContact.hasNumber(service)) {
      return new Person(CaregiverContact.getName(service), CaregiverContact.getNumber(service));
    }
    List<Person> people = people();
    List<String> names = new ArrayList<>();
    for (Person p : people) {
      names.add(p.name);
    }
    int i = VoiceMatch.best(spoken, names);
    return i >= 0 ? people.get(i) : null;
  }

  private List<String> names() {
    List<String> names = new ArrayList<>();
    for (Person p : people()) {
      names.add(p.name);
    }
    return names;
  }

  private Outcome notFound(String who) {
    if (!contactsAllowed()) {
      return Outcome.say("I can't find “" + who + "”. Allow contacts on Smart Gaze’s Voice screen to reach people by name.");
    }
    return Outcome.say("I can't find “" + who + "” in your contacts");
  }

  private Outcome call(String target) {
    if (target == null) {
      if (!CaregiverContact.hasNumber(service)) {
        return Outcome.say("Add a contact in Smart Gaze settings first");
      }
      String who = CaregiverContact.describe(service);
      return Outcome.ask("Call " + who + "? Say yes.", () -> CaregiverContact.call(service));
    }
    Person p = findPerson(target);
    if (p == null) {
      return notFound(target);
    }
    return Outcome.ask("Call " + p.label() + "? Say yes.",
        () -> CaregiverContact.callNumber(service, p.number, p.label()));
  }

  /** Splits "Ali I'm coming" into a person and a message, using the contact names. */
  private String[] personAndMessage(String target, String text) {
    if (text != null) {
      return new String[] {target, text};
    }
    return target == null ? null : VoiceMatch.splitNameAndMessage(target, names());
  }

  private Outcome sms(String target, String text) {
    String[] split = personAndMessage(target, text);
    if (split == null || split[1].isEmpty()) {
      return Outcome.say("Say who and what, like “text Ali saying I'm coming”");
    }
    Person p = findPerson(split[0]);
    if (p == null) {
      return notFound(split[0]);
    }
    String message = split[1];
    return Outcome.ask("Text " + p.label() + ": “" + message + "”. Say send.",
        () -> CaregiverContact.sendSmsTo(service, p.number, p.label(), message));
  }

  private String whatsAppPackage() {
    if (installed(WHATSAPP)) {
      return WHATSAPP;
    }
    return installed(WHATSAPP_BUSINESS) ? WHATSAPP_BUSINESS : null;
  }

  private String whatsAppNumber(String number) {
    TelephonyManager tm = service.getSystemService(TelephonyManager.class);
    String iso = tm == null ? null : tm.getSimCountryIso();
    return VoiceMatch.toWhatsAppNumber(number, VoiceMatch.callingCode(iso));
  }

  private Outcome whatsAppMessage(String target, String text) {
    String pkg = whatsAppPackage();
    if (pkg == null) {
      return Outcome.say("WhatsApp isn't installed");
    }
    String[] split = personAndMessage(target, text);
    if (split == null || split[1].isEmpty()) {
      return Outcome.say("Say who and what, like “WhatsApp Ali saying hello”");
    }
    Person p = findPerson(split[0]);
    if (p == null) {
      return notFound(split[0]);
    }
    String message = split[1];
    String num = whatsAppNumber(p.number);
    return Outcome.ask("WhatsApp " + p.label() + ": “" + message + "”. Say send.", () -> {
      view("whatsapp://send?phone=" + num + "&text=" + Uri.encode(message), pkg);
      clickWhenShown(pkg, new String[] {pkg + ":id/send"}, new String[] {"Send"},
          "Sent on WhatsApp to " + p.label(), "WhatsApp opened, but I couldn't press Send", 0, null);
    });
  }

  private Outcome whatsAppCall(String target, boolean video) {
    String pkg = whatsAppPackage();
    if (pkg == null) {
      return Outcome.say("WhatsApp isn't installed");
    }
    Person p = findPerson(target);
    if (p == null) {
      return notFound(target);
    }
    String num = whatsAppNumber(p.number);
    String kind = video ? "video call" : "call";
    return Outcome.ask("WhatsApp " + kind + " " + p.label() + "? Say yes.", () -> {
      view("whatsapp://send?phone=" + num, pkg);
      String[] labels = video ? new String[] {"Video call"} : new String[] {"Voice call", "Audio call", "Call"};
      // WhatsApp may then ask "Start voice call?": press its Call button too.
      Runnable confirmDialog = () -> clickWhenShown(pkg, new String[] {"android:id/button1"},
          new String[] {"Call", "Start call"}, null, null, 12, null);
      clickWhenShown(pkg, null, labels, "WhatsApp " + kind + " to " + p.label(),
          "WhatsApp opened, but I couldn't start the call", 0, confirmDialog);
    });
  }

  private Outcome whatsAppChat(String target) {
    String pkg = whatsAppPackage();
    if (pkg == null) {
      return Outcome.say("WhatsApp isn't installed");
    }
    Person p = findPerson(target);
    if (p == null) {
      return notFound(target);
    }
    view("whatsapp://send?phone=" + whatsAppNumber(p.number), pkg);
    return Outcome.say("Opening chat with " + p.label());
  }

  // Jab app khul jaye to us ka button (Send, Call) dabao; kuch der tak koshish karta hai.
  /**
   * Waits for {@code pkg} to be in front, then presses the first node with one of the view ids
   * or labels. Tries every 400 ms, up to 20 times (counting from {@code attempt}).
   */
  private void clickWhenShown(String pkg, String[] ids, String[] labels, String done, String failed,
      int attempt, Runnable after) {
    AccessibilityNodeInfo root = service.getRootInActiveWindow();
    if (root != null && pkg.equals(String.valueOf(root.getPackageName()))) {
      AccessibilityNodeInfo node = null;
      if (ids != null) {
        for (String id : ids) {
          List<AccessibilityNodeInfo> found = root.findAccessibilityNodeInfosByViewId(id);
          for (AccessibilityNodeInfo n : found) {
            if (n.isVisibleToUser()) {
              node = n;
              break;
            }
          }
          if (node != null) {
            break;
          }
        }
      }
      if (node == null && labels != null) {
        for (String label : labels) {
          node = findByLabel(root, label, 100);
          if (node != null) {
            break;
          }
        }
      }
      if (node != null && click(node)) {
        if (done != null) {
          reporter.report(done);
        }
        if (after != null) {
          handler.postDelayed(after, 600);
        }
        return;
      }
    }
    if (attempt < 20) {
      handler.postDelayed(() -> clickWhenShown(pkg, ids, labels, done, failed, attempt + 1, after), 400);
    } else if (failed != null) {
      reporter.report(failed);
    }
  }

  private Outcome menuTile(MenuTile tile) {
    if (!CaregiverContact.hasNumber(service)) {
      return Outcome.say("Add a contact in Smart Gaze settings first");
    }
    return Outcome.ask("Send “" + tile.label + "” to " + CaregiverContact.describe(service) + "? Say yes.",
        () -> tile.perform(service));
  }

  // ---------------------------------------------------------------------------------------
  // Typing and pressing things on screen.

  private Outcome type(String text, boolean thenSend) {
    AccessibilityNodeInfo root = service.getRootInActiveWindow();
    AccessibilityNodeInfo box = root == null ? null : findEditable(root);
    if (box == null) {
      return Outcome.say("I can't see a text box here");
    }
    CharSequence now = box.getText();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && box.isShowingHintText()) {
      now = null;
    }
    String before = now == null ? "" : now.toString();
    String joined = before.isEmpty() ? text : before + (before.endsWith(" ") ? "" : " ") + text;
    if (!setText(box, joined)) {
      return Outcome.say("I couldn't type here");
    }
    if (thenSend) {
      handler.postDelayed(() -> reporter.report(pressSend()), 500);
      return Outcome.say("Typed “" + text + "”, sending…");
    }
    return Outcome.say("Typed “" + text + "”");
  }

  // Screen par Send ka button dabao; na mile to keyboard ka Enter.
  private String pressSend() {
    AccessibilityNodeInfo root = service.getRootInActiveWindow();
    if (root == null) {
      return "I can't see the screen right now";
    }
    for (AccessibilityNodeInfo n : visibleNodes(root)) {
      CharSequence id = n.getViewIdResourceName();
      if (id != null && id.toString().endsWith(":id/send") && click(n)) {
        return "Sent";
      }
    }
    for (String label : new String[] {"Send", "Send message", "Send SMS"}) {
      AccessibilityNodeInfo n = findByLabel(root, label, 100);
      if (n != null && click(n)) {
        return "Sent";
      }
    }
    AccessibilityNodeInfo box = findEditable(root);
    if (box != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        && box.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId())) {
      return "Pressed enter";
    }
    return "I can't see a Send button";
  }

  // Bole hue naam wala button ya likha hua hissa screen par dhoond kar dabao.
  /** Presses what on screen best matches {@code label}; returns its text, or null if nothing. */
  private String tap(String label, int minScore) {
    if (label == null) {
      return null;
    }
    AccessibilityNodeInfo root = service.getRootInActiveWindow();
    if (root == null) {
      return null;
    }
    AccessibilityNodeInfo node = findByLabel(root, label, minScore);
    if (node == null) {
      return null;
    }
    String shown = labelOf(node);
    return click(node) ? shown : null;
  }

  private static String labelOf(AccessibilityNodeInfo n) {
    CharSequence t = n.getText();
    if (t != null && t.length() > 0) {
      return t.toString();
    }
    CharSequence d = n.getContentDescription();
    return d == null ? "" : d.toString();
  }

  /** The visible node whose text or description best matches {@code label}, or null. */
  private static AccessibilityNodeInfo findByLabel(AccessibilityNodeInfo root, String label, int minScore) {
    AccessibilityNodeInfo best = null;
    int bestScore = minScore - 1;
    for (AccessibilityNodeInfo n : visibleNodes(root)) {
      int s = 0;
      CharSequence t = n.getText();
      CharSequence d = n.getContentDescription();
      if (t != null && t.length() > 0 && t.length() < 80) {
        s = VoiceMatch.score(label, t.toString());
      }
      if (d != null && d.length() > 0 && d.length() < 80) {
        s = Math.max(s, VoiceMatch.score(label, d.toString()));
      }
      // Prefer a button over a long text that merely contains the word.
      if (s > bestScore || (s == bestScore && best != null && n.isClickable() && !best.isClickable())) {
        bestScore = s;
        best = n;
      }
    }
    return best;
  }

  private static List<AccessibilityNodeInfo> visibleNodes(AccessibilityNodeInfo root) {
    List<AccessibilityNodeInfo> out = new ArrayList<>();
    ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
    queue.add(root);
    while (!queue.isEmpty() && out.size() < MAX_NODES) {
      AccessibilityNodeInfo n = queue.poll();
      if (n == null) {
        continue;
      }
      if (n.isVisibleToUser()) {
        out.add(n);
      }
      for (int i = 0; i < n.getChildCount(); i++) {
        AccessibilityNodeInfo child = n.getChild(i);
        if (child != null) {
          queue.add(child);
        }
      }
    }
    return out;
  }

  /** The focused text box, or else the first visible one. */
  private static AccessibilityNodeInfo findEditable(AccessibilityNodeInfo root) {
    AccessibilityNodeInfo focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    if (focused != null && focused.isEditable()) {
      return focused;
    }
    for (AccessibilityNodeInfo n : visibleNodes(root)) {
      if (n.isEditable()) {
        return n;
      }
    }
    return null;
  }

  private static boolean setText(AccessibilityNodeInfo box, String text) {
    box.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
    Bundle args = new Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
    return box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
  }

  // Node dabao: khud clickable na ho to us ka clickable parent; warna us jagah tap.
  private boolean click(AccessibilityNodeInfo node) {
    AccessibilityNodeInfo c = node;
    while (c != null && !c.isClickable()) {
      c = c.getParent();
    }
    if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
      return true;
    }
    Rect r = new Rect();
    node.getBoundsInScreen(r);
    if (r.isEmpty()) {
      return false;
    }
    return service.dispatchGesture(TouchGestures.tapGesture(r.exactCenterX(), r.exactCenterY(), 0, 50), null, null);
  }

  // ---------------------------------------------------------------------------------------
  // Scrolling and phone navigation.

  /** Swipes the finger by (dx, dy) screen fractions' direction: dy = -1 moves it up (scroll down). */
  private void swipe(int dx, int dy, int durationMs) {
    DisplayMetrics m = service.getResources().getDisplayMetrics();
    float w = m.widthPixels;
    float h = m.heightPixels;
    float x;
    float y;
    float ox = 0;
    float oy = 0;
    if (dy != 0) {
      x = w / 2f;
      y = dy < 0 ? h * 0.70f : h * 0.30f;
      oy = dy * h * 0.40f;
    } else {
      y = h / 2f;
      x = dx < 0 ? w * 0.85f : w * 0.15f;
      ox = dx * w * 0.70f;
    }
    service.dispatchGesture(TouchGestures.swipeGesture(x, y, ox, oy, durationMs), null, null);
  }

  private Outcome global(int action, String said) {
    return service.performGlobalAction(action) ? Outcome.say(said) : Outcome.say("That didn't work here");
  }

  /** For the Voice screen: whether {@code context} may read contacts. */
  static boolean canReadContacts(Context context) {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
        == PackageManager.PERMISSION_GRANTED;
  }
}
