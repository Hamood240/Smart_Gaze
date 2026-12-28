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

import org.junit.Test;

/** "Hey Smart Gaze" detection rules. */
public class WakePhraseTest {
  @Test
  public void wholePhraseCounts() {
    assertTrue(WakePhrase.isWake("hey smart gaze"));
    assertTrue(WakePhrase.isWake("[unk] hey smart gaze"));
    assertTrue(WakePhrase.isWake("okay smart gaze"));
    assertTrue(WakePhrase.isWake("Hi Smart Gaze"));
  }

  @Test
  public void partsAndOtherSpeechDoNot() {
    assertFalse(WakePhrase.isWake("hey smart"));
    assertFalse(WakePhrase.isWake("smart gaze"));
    assertFalse(WakePhrase.isWake("[unk]"));
    assertFalse(WakePhrase.isWake(""));
    assertFalse(WakePhrase.isWake(null));
  }

  @Test
  public void textComesOutOfVoskJson() {
    assertEquals("hey smart", WakePhrase.textOf("{\n  \"partial\" : \"hey smart\"\n}"));
    assertEquals("hey smart gaze", WakePhrase.textOf("{ \"text\" : \"hey smart gaze\" }"));
    assertEquals("", WakePhrase.textOf("{}"));
  }

  @Test
  public void finalResultNeedsConfidentWords() {
    String sure =
        "{\"result\" : [{\"conf\" : 1.0, \"end\" : 1.2, \"start\" : 0.9, \"word\" : \"hey\"},"
            + " {\"conf\" : 0.93, \"end\" : 1.5, \"start\" : 1.2, \"word\" : \"smart\"},"
            + " {\"conf\" : 0.88, \"end\" : 1.9, \"start\" : 1.5, \"word\" : \"gaze\"}],"
            + " \"text\" : \"hey smart gaze\"}";
    String unsure = sure.replace("0.88", "0.31");
    assertTrue(WakePhrase.isConfidentWake(sure));
    assertFalse(WakePhrase.isConfidentWake(unsure));
    assertTrue(WakePhrase.isConfidentWake("{\"text\" : \"hey smart gaze\"}"));
    assertFalse(WakePhrase.isConfidentWake("{\"text\" : \"[unk]\"}"));
  }
}
