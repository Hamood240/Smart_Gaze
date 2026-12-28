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

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * [Urdu]
 * "Hey Smart Gaze" pehchanne ke qaide. Offline listener sirf in jumlon (aur "[unk]" yani
 * "kuch aur") mein se chunta hai; yahan check hota hai ke suna hua text wake phrase hai ya nahi,
 * aur agar result mein har lafz ka yaqeen (confidence) diya ho to woh kaafi hai ya nahi.
 * Saada Java, is liye test ho sakta hai.
 */
/**
 * The wake phrase rules. The offline listener only chooses between {@link #GRAMMAR}'s phrases
 * and "[unk]" (anything else); this decides whether what it heard counts as "Hey Smart Gaze".
 * Pure Java, unit tested.
 */
final class WakePhrase {
  private WakePhrase() {}

  /** The phrases the offline listener may hear, as Vosk grammar JSON. */
  static final String GRAMMAR = "[\"hey smart gaze\", \"hi smart gaze\", \"okay smart gaze\", \"[unk]\"]";

  /** Below this, a word in a final result is too unsure to count. */
  static final double MIN_CONFIDENCE = 0.55;

  private static final Pattern PHRASE = Pattern.compile("\\b(?:hey|hi|okay) smart gaze\\b");
  private static final Pattern TEXT = Pattern.compile("\"(?:partial|text)\"\\s*:\\s*\"([^\"]*)\"");
  private static final Pattern WORD =
      Pattern.compile("\\{[^{}]*?\"conf\"\\s*:\\s*([0-9.eE+-]+)[^{}]*?\"word\"\\s*:\\s*\"([^\"]*)\"[^{}]*\\}");

  // Text mein poora wake phrase hai?
  /** Whether {@code text} contains the whole wake phrase. */
  static boolean isWake(String text) {
    return text != null && PHRASE.matcher(text.toLowerCase(java.util.Locale.ROOT)).find();
  }

  // Vosk ke JSON se "partial" ya "text" nikalo.
  /** The "partial" or "text" value of a Vosk result, or "" if there is none. */
  static String textOf(String json) {
    if (json == null) {
      return "";
    }
    Matcher m = TEXT.matcher(json);
    return m.find() ? m.group(1) : "";
  }

  // Final result: phrase bhi ho aur "smart" aur "gaze" dono ka yaqeen kaafi ho.
  /**
   * For a final result: true when it holds the phrase and "smart" and "gaze" were heard with
   * enough confidence. A result without word confidences counts on the text alone.
   */
  static boolean isConfidentWake(String json) {
    if (!isWake(textOf(json))) {
      return false;
    }
    Matcher m = WORD.matcher(json);
    while (m.find()) {
      String word = m.group(2);
      if ((word.equals("smart") || word.equals("gaze")) && Double.parseDouble(m.group(1)) < MIN_CONFIDENCE) {
        return false;
      }
    }
    return true;
  }
}
