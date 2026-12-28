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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Matching spoken names to apps and contacts, and phone number forms. */
public class VoiceMatchTest {

  @Test
  public void spokenAppNames_matchTheirLabels() {
    List<String> apps = Arrays.asList("YouTube", "WhatsApp", "Google Maps", "Settings", "Camera");
    assertEquals(0, VoiceMatch.best("you tube", apps));
    assertEquals(1, VoiceMatch.best("whats app", apps));
    assertEquals(2, VoiceMatch.best("maps", apps));
    assertEquals(3, VoiceMatch.best("setting", apps));
    assertEquals(4, VoiceMatch.best("the camera", apps));
    assertEquals(-1, VoiceMatch.best("spotify", apps));
  }

  @Test
  public void exactBeatsPartial() {
    List<String> apps = Arrays.asList("YouTube Music", "YouTube");
    assertEquals(1, VoiceMatch.best("YouTube", apps));
  }

  @Test
  public void nameAndMessage_areSplitByContactName() {
    List<String> names = Arrays.asList("Ali Khan", "Mom", "Sara");
    assertArrayEquals(new String[] {"Mom", "I'll be late"},
        VoiceMatch.splitNameAndMessage("Mom I'll be late", names));
    assertArrayEquals(new String[] {"Ali Khan", "call me back"},
        VoiceMatch.splitNameAndMessage("Ali Khan call me back", names));
    assertNull(VoiceMatch.splitNameAndMessage("nobody here", names));
  }

  @Test
  public void spokenNumbers() {
    assertEquals("03151234567", VoiceMatch.spokenNumber("0315 123 4567"));
    assertEquals("03001234567", VoiceMatch.spokenNumber("zero three zero zero one two three four five six seven"));
    assertEquals("+923001234567", VoiceMatch.spokenNumber("+92 300 1234567"));
    assertNull(VoiceMatch.spokenNumber("Ali"));
    assertNull(VoiceMatch.spokenNumber("123"));
  }

  @Test
  public void whatsAppNumbers_haveTheCountryCode() {
    assertEquals("923001234567", VoiceMatch.toWhatsAppNumber("0300 1234567", "92"));
    assertEquals("923001234567", VoiceMatch.toWhatsAppNumber("+92 300 1234567", "92"));
    assertEquals("923001234567", VoiceMatch.toWhatsAppNumber("0092-300-1234567", "92"));
    assertEquals("92", VoiceMatch.callingCode("pk"));
    assertEquals("91", VoiceMatch.callingCode("IN"));
    assertTrue(VoiceMatch.score("Settings", "Settings") == 100);
  }
}
