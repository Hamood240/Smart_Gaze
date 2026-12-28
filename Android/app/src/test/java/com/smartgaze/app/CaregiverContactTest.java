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
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Plain JVM tests of how a typed number is checked and cleaned up. */
public class CaregiverContactTest {
  @Test
  public void localNumber_keptAsIs() {
    assertEquals("03001234567", CaregiverContact.normalize("03001234567"));
  }

  @Test
  public void formatting_isRemoved() {
    assertEquals("03001234567", CaregiverContact.normalize(" 0300 123-4567 "));
    assertEquals("03001234567", CaregiverContact.normalize("(0300) 123.4567"));
  }

  @Test
  public void internationalNumber_keepsPlus() {
    assertEquals("+923001234567", CaregiverContact.normalize("+92 300 1234567"));
    assertEquals("00923001234567", CaregiverContact.normalize("0092 300 1234567"));
  }

  @Test
  public void notANumber_isRefused() {
    assertNull(CaregiverContact.normalize(null));
    assertNull(CaregiverContact.normalize(""));
    assertNull(CaregiverContact.normalize("abc"));
    assertNull(CaregiverContact.normalize("0300-CALL-ME"));
    assertNull(CaregiverContact.normalize("123")); // too short
    assertNull(CaregiverContact.normalize("1234567890123456")); // 16 digits: too long
    assertNull(CaregiverContact.normalize("92+3001234567")); // + in the middle
    assertNull(CaregiverContact.normalize("++923001234567"));
  }
}
