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
import static org.junit.Assert.assertTrue;

import com.smartgaze.app.VoiceCommand.Kind;
import java.util.Arrays;
import org.junit.Test;

/** Commands said in Urdu script, and Roman Urdu ones. */
public class UrduCommandTest {
  private static VoiceCommand p(String s) {
    return VoiceCommand.parse(s);
  }

  @Test
  public void openApps() {
    assertEquals(Kind.OPEN_APP, p("یوٹیوب کھولو").kind);
    assertEquals("youtube", p("یوٹیوب کھولو").target);
    assertEquals("whatsapp", p("واٹس ایپ کھول دو").target);
    assertEquals("settings", p("سیٹنگز اوپن کرو").target);
  }

  @Test
  public void navigationAndReels() {
    assertEquals(Kind.BACK, p("واپس جاؤ").kind);
    assertEquals(Kind.HOME, p("ہوم").kind);
    assertEquals(Kind.NEXT_REEL, p("اگلی ویڈیو").kind);
    assertEquals(Kind.PREVIOUS_REEL, p("پچھلی ویڈیو").kind);
    assertEquals(Kind.SCROLL_DOWN, p("نیچے کرو").kind);
    assertEquals(Kind.LOCK, p("فون لاک کرو").kind);
  }

  @Test
  public void callsAndMessagesKeepTheUrduNameAndText() {
    VoiceCommand call = p("علی کو کال کرو");
    assertEquals(Kind.CALL, call.kind);
    assertEquals("علی", call.target);

    VoiceCommand sms = p("علی کو میسج کرو کہ میں آ رہا ہوں");
    assertEquals(Kind.SMS, sms.kind);
    assertEquals("علی", sms.target);
    assertEquals("میں آ رہا ہوں", sms.text);

    VoiceCommand wa = p("علی کو واٹس ایپ پر میسج کرو کہ سلام");
    assertEquals(Kind.WHATSAPP_MESSAGE, wa.kind);
    assertEquals("علی", wa.target);
    assertEquals("سلام", wa.text);

    VoiceCommand waCall = p("علی کو واٹس ایپ پر ویڈیو کال کرو");
    assertEquals(Kind.WHATSAPP_CALL, waCall.kind);
    assertTrue(waCall.flag);
  }

  @Test
  public void searchTypeAndAnswers() {
    VoiceCommand search = p("یوٹیوب پر بلیاں تلاش کرو");
    assertEquals(Kind.SEARCH, search.kind);
    assertEquals("youtube", search.app);
    assertEquals("بلیاں", search.text);

    VoiceCommand type = p("میں آ رہا ہوں لکھو");
    assertEquals(Kind.TYPE, type.kind);
    assertEquals("میں آ رہا ہوں", type.text);

    assertEquals(Kind.YES, p("ہاں").kind);
    assertEquals(Kind.YES, p("جی ہاں").kind);
    assertEquals(Kind.SEND, p("بھیج دو").kind);
    assertEquals(Kind.NO, p("نہیں").kind);
    assertEquals(Kind.CANCEL, p("بند کرو").kind);
  }

  @Test
  public void helpMessages() {
    assertEquals(MenuTile.WATER, p("مجھے پانی چاہیے").tile);
    assertEquals(MenuTile.FOOD, p("مجھے بھوک لگی ہے").tile);
    assertEquals(MenuTile.HELP, p("مدد").tile);
    assertEquals(MenuTile.WATER, p("mujhe pani chahiye").tile);
  }

  @Test
  public void romanUrduMessages() {
    VoiceCommand sms = p("ali ko message bhejo ki main aa raha hoon");
    assertEquals(Kind.SMS, sms.kind);
    assertEquals("ali", sms.target);
    assertEquals("main aa raha hoon", sms.text);
    assertEquals(Kind.WHATSAPP_MESSAGE, p("ali ko whatsapp par message karo ki salam").kind);
  }

  @Test
  public void speechServiceSpellings() {
    assertEquals(Kind.BACK, p("Piche jao").kind);
    assertEquals(Kind.BACK, p("vapas jao").kind);
    assertEquals(Kind.NEXT_REEL, p("Agali video").kind);
    assertEquals(Kind.OPEN_APP, p("WhatsApp kolo").kind);
    assertEquals(Kind.YES, p("han").kind);
    assertEquals(Kind.NO, p("nahin").kind);
    assertEquals(Kind.NO, p("no cancel it").kind);
    assertEquals(Kind.YES, p("yes send it").kind);
    assertEquals(Kind.NOTIFICATIONS, p("notifications").kind);
    assertEquals(MenuTile.WATER, p("mujhe paani chahiye").tile);
    // The message part keeps its words.
    assertEquals("nahin aa sakta", p("ali ko message bhejo ki nahin aa sakta").text);
  }

  @Test
  public void urduNamesMatchLatinOnes() {
    assertEquals("ali", UrduText.romanize("علی"));
    assertEquals(0, VoiceMatch.best("علی", Arrays.asList("Ali", "Sara")));
    assertFalse(UrduText.hasUrdu("open youtube"));
    assertTrue(UrduText.hasUrdu("یوٹیوب کھولو"));
  }
}
