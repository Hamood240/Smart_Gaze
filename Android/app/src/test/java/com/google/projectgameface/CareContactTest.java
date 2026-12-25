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
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Plain JVM tests of how a typed number is checked and cleaned up. */
public class CareContactTest {
  @Test
  public void localNumber_keptAsIs() {
    assertEquals("03001234567", CareContact.normalize("03001234567"));
  }

  @Test
  public void formatting_isRemoved() {
    assertEquals("03001234567", CareContact.normalize(" 0300 123-4567 "));
    assertEquals("03001234567", CareContact.normalize("(0300) 123.4567"));
  }

  @Test
  public void internationalNumber_keepsPlus() {
    assertEquals("+923001234567", CareContact.normalize("+92 300 1234567"));
    assertEquals("00923001234567", CareContact.normalize("0092 300 1234567"));
  }

  @Test
  public void notANumber_isRefused() {
    assertNull(CareContact.normalize(null));
    assertNull(CareContact.normalize(""));
    assertNull(CareContact.normalize("abc"));
    assertNull(CareContact.normalize("0300-CALL-ME"));
    assertNull(CareContact.normalize("123")); // too short
    assertNull(CareContact.normalize("1234567890123456")); // 16 digits: too long
    assertNull(CareContact.normalize("92+3001234567")); // + in the middle
    assertNull(CareContact.normalize("++923001234567"));
  }
}
