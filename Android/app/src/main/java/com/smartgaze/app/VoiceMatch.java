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

import java.util.List;
import java.util.Locale;

/*
 * [Urdu]
 * Bola hua naam (app, contact, button) asal naamon se milata hai. Awaaz se likha text
 * kabhi thora ghalat hota hai ("you tube", "whats app"), is liye yeh milta julta naam bhi
 * dhoond leta hai. Phone numbers ko WhatsApp wale international format mein bhi badalta hai.
 * Is mein Android ka koi code nahi, is liye iske tests computer par chal jate hain.
 */
/** Fuzzy matching of spoken names to app, contact and button labels. Pure Java. */
final class VoiceMatch {
  /** A score at or above this counts as the same name. */
  static final int GOOD = 70;

  private VoiceMatch() {}

  // Chhote huroof, sirf harf aur number, ek space.
  /** Lower case, letters and digits only, single spaces. */
  static String clean(String s) {
    if (s == null) {
      return "";
    }
    String lower = s.toLowerCase(Locale.ROOT);
    StringBuilder out = new StringBuilder();
    boolean space = false;
    for (int i = 0; i < lower.length(); i++) {
      char c = lower.charAt(i);
      if (Character.isLetterOrDigit(c)) {
        out.append(c);
        space = false;
      } else if (!space && out.length() > 0) {
        out.append(' ');
        space = true;
      }
    }
    String result = out.toString().trim();
    return result.startsWith("the ") ? result.substring(4) : result;
  }

  // Do naam kitne milte hain: 100 = bilkul ek jaise, 0 = bilkul nahi.
  /** How alike a spoken name and a label are, 0 (not at all) to 100 (the same). */
  static int score(String spoken, String label) {
    // Urdu said, Latin label (or the other way): compare both in Latin letters.
    if (spoken != null && label != null && UrduText.hasUrdu(spoken) != UrduText.hasUrdu(label)) {
      spoken = UrduText.romanize(spoken);
      label = UrduText.romanize(label);
    }
    String a = clean(spoken);
    String b = clean(label);
    if (a.isEmpty() || b.isEmpty()) {
      return 0;
    }
    if (a.equals(b)) {
      return 100;
    }
    String ca = a.replace(" ", "");
    String cb = b.replace(" ", "");
    if (ca.equals(cb)) {
      return 95; // "you tube" = "YouTube"
    }
    if ((" " + b + " ").startsWith(" " + a + " ") && a.length() >= 3) {
      return 85; // "google" ~ "Google Maps"
    }
    if ((" " + b + " ").contains(" " + a + " ") && a.length() >= 3) {
      return 80;
    }
    int d = distance(ca, cb);
    if (d <= 1 && ca.length() >= 4) {
      return 78;
    }
    if (d <= 2 && ca.length() >= 7) {
      return 72;
    }
    if (cb.contains(ca) && ca.length() >= 4) {
      return 70;
    }
    return 0;
  }

  // Sab se acha milne wala naam; koi kaafi acha na mile to -1.
  /** Index of the best label for the spoken name, or -1 if none scores {@link #GOOD}. */
  static int best(String spoken, List<String> labels) {
    int bestIndex = -1;
    int bestScore = GOOD - 1;
    for (int i = 0; i < labels.size(); i++) {
      int s = score(spoken, labels.get(i));
      if (s > bestScore) {
        bestScore = s;
        bestIndex = i;
      }
    }
    return bestIndex;
  }

  // "Ali main aa raha hoon" ko naam ("Ali") aur paigham mein todta hai.
  /**
   * Splits "Ali Khan I'm on my way" into the longest leading name found in {@code names} and the
   * rest. Returns null if no leading words (up to 4) match a name.
   */
  static String[] splitNameAndMessage(String rest, List<String> names) {
    String[] words = rest.trim().split("\\s+");
    for (int n = Math.min(4, words.length - 1); n >= 1; n--) {
      StringBuilder head = new StringBuilder();
      for (int i = 0; i < n; i++) {
        head.append(i == 0 ? "" : " ").append(words[i]);
      }
      for (String name : names) {
        if (score(head.toString(), name) >= 80) {
          StringBuilder tail = new StringBuilder();
          for (int i = n; i < words.length; i++) {
            tail.append(i == n ? "" : " ").append(words[i]);
          }
          return new String[] {head.toString(), tail.toString()};
        }
      }
    }
    return null;
  }

  // Bola hua number ("zero three one five ...") ya likha number; number na ho to null.
  /** A phone number said aloud ("0300 1234567" or "zero three one five …"), or null. */
  static String spokenNumber(String spoken) {
    if (spoken == null) {
      return null;
    }
    String[] words = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};
    String s = " " + spoken.toLowerCase(Locale.ROOT).replace("oh ", "zero ") + " ";
    for (int i = 0; i < words.length; i++) {
      s = s.replace(" " + words[i] + " ", " " + i + " ");
      s = s.replace(" " + words[i] + " ", " " + i + " ");
    }
    StringBuilder digits = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c >= '0' && c <= '9') {
        digits.append(c);
      } else if (c == '+' && digits.length() == 0) {
        digits.append(c);
      } else if (c != ' ' && c != '-' && c != '.' && c != '(' && c != ')') {
        return null;
      }
    }
    int count = digits.length() - (digits.length() > 0 && digits.charAt(0) == '+' ? 1 : 0);
    return count >= 7 && count <= 15 ? digits.toString() : null;
  }

  // WhatsApp ke liye number: country code ke saath, + ke baghair (03001234567 -> 923001234567).
  /**
   * The number in the form WhatsApp links need: country code first, digits only. A local number
   * starting with 0 gets {@code countryCode} in place of the 0.
   */
  static String toWhatsAppNumber(String number, String countryCode) {
    StringBuilder d = new StringBuilder();
    for (char c : number.toCharArray()) {
      if (c >= '0' && c <= '9') {
        d.append(c);
      }
    }
    String digits = d.toString();
    if (number.trim().startsWith("+")) {
      return digits;
    }
    if (digits.startsWith("00")) {
      return digits.substring(2);
    }
    if (digits.startsWith("0") && countryCode != null && !countryCode.isEmpty()) {
      return countryCode + digits.substring(1);
    }
    return digits;
  }

  // Calling code SIM ke mulk se (sirf aam mulk); pata na ho to "92" (Pakistan).
  /** Calling code for a SIM country (ISO, lower case). Unknown → "92" (Pakistan). */
  static String callingCode(String iso) {
    if (iso == null) {
      return "92";
    }
    switch (iso.toLowerCase(Locale.ROOT)) {
      case "in":
        return "91";
      case "us":
      case "ca":
        return "1";
      case "gb":
        return "44";
      case "ae":
        return "971";
      case "sa":
        return "966";
      case "bd":
        return "880";
      case "af":
        return "93";
      case "cn":
        return "86";
      case "tr":
        return "90";
      default:
        return "92";
    }
  }

  /** Levenshtein edit distance. */
  private static int distance(String a, String b) {
    int[] prev = new int[b.length() + 1];
    int[] cur = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) {
      prev[j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      cur[0] = i;
      for (int j = 1; j <= b.length(); j++) {
        int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
      }
      int[] t = prev;
      prev = cur;
      cur = t;
    }
    return prev[b.length()];
  }
}
