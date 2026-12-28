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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.smartgaze.app.VoiceCommand.Kind;
import org.junit.Test;

/** Voice commands: what each spoken sentence is understood as. */
public class VoiceCommandTest {

  private static VoiceCommand p(String s) {
    return VoiceCommand.parse(s);
  }

  private static void kind(Kind expected, String... sentences) {
    for (String s : sentences) {
      assertEquals(s, expected, p(s).kind);
    }
  }

  @Test
  public void openApps() {
    VoiceCommand c = p("Open YouTube");
    assertEquals(Kind.OPEN_APP, c.kind);
    assertEquals("YouTube", c.target);
    assertEquals("camera", p("launch the camera app").target);
    assertEquals("WhatsApp", p("WhatsApp kholo").target);
    assertEquals(Kind.OPEN_APP, p("WhatsApp kholo").kind);
    assertEquals("Instagram", p("hey smart gaze, open Instagram please").target);
  }

  @Test
  public void navigation() {
    kind(Kind.BACK, "back", "go back", "wapas");
    kind(Kind.HOME, "home", "go home", "go to home screen");
    kind(Kind.RECENTS, "recent apps", "show recent apps");
    kind(Kind.NOTIFICATIONS, "notifications", "open notifications");
    kind(Kind.QUICK_SETTINGS, "quick settings");
    kind(Kind.LOCK, "lock screen", "lock the phone", "lock");
    kind(Kind.SCREENSHOT, "take a screenshot", "screenshot");
    kind(Kind.CANCEL, "stop", "cancel", "close", "stop listening");
  }

  @Test
  public void reelsAndScrolling() {
    kind(Kind.NEXT_REEL, "next", "next reel", "next video", "agli", "skip");
    kind(Kind.PREVIOUS_REEL, "previous", "previous reel", "pichli video");
    kind(Kind.SCROLL_DOWN, "scroll down", "scroll", "swipe up", "neeche");
    kind(Kind.SCROLL_UP, "scroll up", "swipe down", "upar");
    kind(Kind.SCROLL_RIGHT, "next page", "swipe left", "scroll right");
    kind(Kind.SCROLL_LEFT, "previous page", "swipe right", "scroll left");
  }

  @Test
  public void search() {
    VoiceCommand here = p("search wifi here");
    assertEquals(VoiceCommand.Kind.SEARCH, here.kind);
    assertEquals("wifi", here.text);
    assertEquals("here", here.app);
    assertEquals("here", p("search in this app for blue shoes").app);
    assertEquals("blue shoes", p("search in this app for blue shoes").text);
    VoiceCommand c = p("search for cooking videos on YouTube");
    assertEquals(Kind.SEARCH, c.kind);
    assertEquals("cooking videos", c.text);
    assertEquals("YouTube", c.app);
    c = p("search on YouTube for cats");
    assertEquals("cats", c.text);
    assertEquals("YouTube", c.app);
    c = p("search weather today");
    assertEquals("weather today", c.text);
    assertNull(c.app);
    c = p("YouTube par naat search karo");
    assertEquals("naat", c.text);
    assertEquals("YouTube", c.app);
  }

  @Test
  public void calls() {
    VoiceCommand c = p("call Ali");
    assertEquals(Kind.CALL, c.kind);
    assertEquals("Ali", c.target);
    assertNull(p("call").target);
    assertEquals(Kind.CALL, p("call my caregiver").kind);
    assertNull(p("call my caregiver").target);
    assertEquals("0300 1234567", p("dial 0300 1234567").target);
    assertEquals("Ammi", p("Ammi ko call karo").target);
  }

  @Test
  public void sms() {
    VoiceCommand c = p("send a message to Ali saying I'm on my way");
    assertEquals(Kind.SMS, c.kind);
    assertEquals("Ali", c.target);
    assertEquals("I'm on my way", c.text);
    c = p("text Mom I'll be late");
    assertEquals(Kind.SMS, c.kind);
    assertEquals("Mom I'll be late", c.target);
    assertNull(c.text);
    c = p("send SMS to Ahmed Khan that the meeting is at 5");
    assertEquals("Ahmed Khan", c.target);
    assertEquals("the meeting is at 5", c.text);
  }

  @Test
  public void whatsapp() {
    VoiceCommand c = p("send a WhatsApp message to Ali saying hello");
    assertEquals(Kind.WHATSAPP_MESSAGE, c.kind);
    assertEquals("Ali", c.target);
    assertEquals("hello", c.text);
    c = p("message Sara on WhatsApp saying see you soon");
    assertEquals(Kind.WHATSAPP_MESSAGE, c.kind);
    assertEquals("Sara", c.target);
    assertEquals("see you soon", c.text);
    c = p("WhatsApp Bilal how are you");
    assertEquals(Kind.WHATSAPP_MESSAGE, c.kind);
    assertEquals("Bilal how are you", c.target);
    assertNull(c.text);
    c = p("video call Ali on WhatsApp");
    assertEquals(Kind.WHATSAPP_CALL, c.kind);
    assertEquals("Ali", c.target);
    assertTrue(c.flag);
    c = p("WhatsApp call Ammi");
    assertEquals(Kind.WHATSAPP_CALL, c.kind);
    assertFalse(c.flag);
    c = p("open chat with Ali on WhatsApp");
    assertEquals(Kind.WHATSAPP_CHAT, c.kind);
    assertEquals("Ali", c.target);
  }

  @Test
  public void typingAndTapping() {
    VoiceCommand c = p("type hello how are you");
    assertEquals(Kind.TYPE, c.kind);
    assertEquals("hello how are you", c.text);
    assertFalse(c.flag);
    c = p("type I am fine and send");
    assertEquals("I am fine", c.text);
    assertTrue(c.flag);
    kind(Kind.SEND, "send", "send it", "bhejo");
    c = p("tap on the Settings button");
    assertEquals(Kind.TAP, c.kind);
    assertEquals("Settings", c.target);
    assertEquals("like", p("press like").target);
  }

  @Test
  public void menuTilesAndAnswers() {
    assertEquals(MenuTile.HELP, p("I need help").tile);
    assertEquals(MenuTile.WATER, p("I'm thirsty").tile);
    assertEquals(MenuTile.FOOD, p("I am hungry").tile);
    assertEquals(MenuTile.WASHROOM, p("bathroom").tile);
    assertEquals(MenuTile.MEDICINE, p("I need my medicine").tile);
    kind(Kind.YES, "yes", "okay", "haan");
    kind(Kind.NO, "no", "nahi");
    kind(Kind.SHOW_HELP, "what can I say", "help me");
  }

  @Test
  public void unknown() {
    VoiceCommand c = p("purple elephant dance");
    assertEquals(Kind.UNKNOWN, c.kind);
    assertEquals("purple elephant dance", c.target);
    assertEquals(Kind.UNKNOWN, p("").kind);
  }
}
