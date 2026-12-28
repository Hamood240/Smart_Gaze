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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/*
 * [Urdu]
 * Urdu (Urdu rasm-ul-khat) mein boli gayi command ko woh Roman alfaaz bana deta hai jo
 * VoiceCommand pehle se samajhta hai: "یوٹیوب کھولو" → "youtube kholo", "علی کو کال کرو" →
 * "علی ko call karo". Naam aur message ka text Urdu hi mein rehta hai (message waise hi jata
 * hai). Naam milane ke liye romanize() Urdu huroof ko Angrezi huroof mein likhta hai
 * ("علی" → "ali"). Saada Java, is liye test ho sakta hai.
 */
/**
 * Turns a command spoken in Urdu script into the Roman words {@link VoiceCommand} already reads
 * ("یوٹیوب کھولو" → "youtube kholo"). Names and message text stay as they were. {@link
 * #romanize} spells Urdu letters in Latin ones so names can be matched ("علی" → "ali"). Pure
 * Java, unit tested.
 */
final class UrduText {
  private UrduText() {}

  /** Urdu phrase → the Roman words the parser knows. Longest phrases are replaced first. */
  private static final String[][] WORDS = {
    // Apps.
    {"یو ٹیوب", "youtube"}, {"یوٹیوب", "youtube"}, {"واٹس ایپ", "whatsapp"}, {"واٹس اپ", "whatsapp"},
    {"وٹس ایپ", "whatsapp"}, {"واٹساپ", "whatsapp"}, {"انسٹاگرام", "instagram"}, {"انسٹا", "insta"},
    {"فیس بک", "facebook"}, {"فیسبک", "facebook"}, {"ٹک ٹاک", "tiktok"}, {"سنیپ چیٹ", "snapchat"},
    {"سیٹنگز", "settings"}, {"سیٹنگ", "settings"}, {"ترتیبات", "settings"}, {"کیمرہ", "camera"},
    {"کیمرا", "camera"}, {"گیلری", "gallery"}, {"تصویریں", "photos"}, {"کروم", "chrome"},
    {"گوگل", "google"}, {"میپس", "maps"}, {"نقشہ", "maps"}, {"پلے اسٹور", "play store"},
    {"پلے سٹور", "play store"}, {"کیلکولیٹر", "calculator"}, {"گھڑی", "clock"}, {"کیلنڈر", "calendar"},
    {"جی میل", "gmail"}, {"میسجز", "messages"}, {"کانٹیکٹس", "contacts"}, {"ڈائلر", "dialer"},
    // Opening.
    {"اوپن کر دو", "open karo"}, {"اوپن کرو", "open karo"}, {"اوپن کریں", "open karo"},
    {"کھول دو", "khol do"}, {"کھولیں", "kholo"}, {"کھولو", "kholo"}, {"چلا دو", "chalao"},
    {"چلائیں", "chalao"}, {"چلاؤ", "chalao"},
    // Calls and messages ("کو" = ko).
    {"ویڈیو کال", "video call"}, {"وائس کال", "voice call"}, {"کال ملاؤ", "call karo"},
    {"کال کر دو", "call karo"}, {"کال کرو", "call karo"}, {"کال کریں", "call karo"},
    {"فون ملاؤ", "call karo"}, {"فون کرو", "call karo"}, {"فون کریں", "call karo"},
    {"میسج بھیج دو", "message bhejo"}, {"میسج بھیجو", "message bhejo"}, {"میسج کر دو", "message karo"},
    {"میسج کرو", "message karo"}, {"میسج کریں", "message karo"}, {"پیغام بھیجو", "message bhejo"},
    {"ایس ایم ایس", "sms"}, {"میسج", "message"}, {"پیغام", "message"}, {"کال", "call"}, {"کو", "ko"},
    {"کر دو", "karo"}, {"کرو", "karo"}, {"کریں", "karo"},
    // Navigation and scrolling.
    {"واپس جاؤ", "wapas"}, {"پیچھے جاؤ", "wapas"}, {"واپس", "wapas"}, {"ہوم اسکرین", "home"},
    {"ہوم پر جاؤ", "home"}, {"ہوم", "home"}, {"اگلی ویڈیو", "agli"}, {"اگلی ریل", "agli"},
    {"اگلا", "agla"}, {"اگلی", "agli"}, {"پچھلی ویڈیو", "pichli"}, {"پچھلا", "pichla"},
    {"پچھلی", "pichli"}, {"نیچے کرو", "neeche"}, {"نیچے", "neeche"}, {"اوپر کرو", "upar"},
    {"اوپر", "upar"}, {"اسکرول", "scroll"}, {"سکرول", "scroll"}, {"اسکرین لاک کرو", "lock screen"},
    {"فون لاک کرو", "lock screen"}, {"لاک کرو", "lock screen"}, {"اسکرین شاٹ", "screenshot"},
    {"سکرین شاٹ", "screenshot"}, {"نوٹیفکیشن", "notifications"}, {"نوٹیفیکیشن", "notifications"},
    // Search, typing, pressing.
    {"تلاش کرو", "search karo"}, {"تلاش کریں", "search karo"}, {"سرچ کرو", "search karo"},
    {"سرچ کریں", "search karo"}, {"ڈھونڈو", "dhoondo"}, {"پر", "par"}, {"پہ", "pe"}, {"میں", "mein"},
    {"دبا دو", "dabao"}, {"دبائیں", "dabao"}, {"دباؤ", "dabao"}, {"کلک کرو", "dabao"},
    {"کلک کریں", "dabao"},
    // Answers and stopping.
    {"بھیج دو", "bhejo"}, {"بھیجو", "bhejo"}, {"بھیجیں", "bhejo"}, {"سینڈ کرو", "bhejo"},
    {"جی ہاں", "haan"}, {"ہاں جی", "haan"}, {"ٹھیک ہے", "haan"}, {"ہاں", "haan"}, {"جی", "haan"},
    {"رہنے دو", "nahi"}, {"نہیں", "nahi"}, {"بند کرو", "band karo"}, {"رک جاؤ", "band karo"},
    {"بس", "bas"},
    // The help messages.
    {"پیاس لگی ہے", "pani"}, {"بھوک لگی ہے", "khana"}, {"درد ہو رہا ہے", "dard"}, {"مدد", "madad"},
    {"بچاؤ", "bachao"}, {"درد", "dard"}, {"پانی", "pani"}, {"کھانا", "khana"}, {"بھوک", "bhook"},
    {"دوائی", "dawai"}, {"دوا", "dawai"}, {"واش روم", "washroom"}, {"باتھ روم", "washroom"},
    {"ٹوائلٹ", "washroom"},
  };

  /** Words that only make a request polite ("مجھے پانی چاہیے"): dropped. */
  private static final String[] FILLERS = {
    "مجھے", "چاہیے", "چاہئے", "پلیز", "براہ کرم", "ذرا", "کر دیں", "دیں",
  };

  private static final List<String[]> SORTED = new ArrayList<>();

  static {
    for (String[] w : WORDS) {
      SORTED.add(w);
    }
    for (String f : FILLERS) {
      SORTED.add(new String[] {f, ""});
    }
    Collections.sort(SORTED, (a, b) -> b[0].length() - a[0].length());
  }

  // Text mein Urdu huroof hain?
  /** Whether {@code s} has Arabic-script (Urdu) letters. */
  static boolean hasUrdu(String s) {
    if (s == null) {
      return false;
    }
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c >= '\u0600' && c <= '\u06FF') {
        return true;
      }
    }
    return false;
  }

  // Arabi aur Urdu shakal ke huroof ek jaise karo, aeraab hatao, Urdu ginti ko 0-9 banao.
  /** Same letter forms (Arabic ي/ك/ه → Urdu ی/ک/ہ), no diacritics, Urdu digits → 0-9. */
  static String normalize(String s) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if ((c >= '\u064B' && c <= '\u065F') || c == '\u0670') {
        continue; // diacritics
      }
      if (c == '\u064A' || c == '\u0649') {
        c = '\u06CC';
      } else if (c == '\u0643') {
        c = '\u06A9';
      } else if (c == '\u0647') {
        c = '\u06C1';
      } else if (c >= '\u06F0' && c <= '\u06F9') {
        c = (char) ('0' + (c - '\u06F0'));
      } else if (c >= '\u0660' && c <= '\u0669') {
        c = (char) ('0' + (c - '\u0660'));
      } else if (c == '\u06D4' || c == '\u061F' || c == '\u060C' || c == '\u061B') {
        c = ' '; // ۔ ؟ ، ؛
      }
      out.append(c);
    }
    return out.toString().replaceAll("\\s+", " ").trim();
  }

  // Urdu command ko Roman alfaaz mein badlo; "کہ" ke baad wala message waise hi rehne do.
  /**
   * The sentence with Urdu command words turned into Roman ones. Text after "کہ" (that) is the
   * message to send and stays as it is; "… لکھو" (type …) keeps what is to be typed too.
   */
  static String toCommand(String spoken) {
    if (!hasUrdu(spoken)) {
      return spoken;
    }
    String s = normalize(spoken);
    // "X لکھو" / "X ٹائپ کرو": type X, X as said.
    for (String verb : new String[] {" ٹائپ کر دو", " ٹائپ کرو", " ٹائپ کریں", " لکھ دو", " لکھو", " لکھیں"}) {
      if (s.endsWith(verb) && s.length() > verb.length()) {
        return "type " + s.substring(0, s.length() - verb.length()).trim();
      }
    }
    String message = null;
    int ki = indexOfWord(s, "کہ");
    if (ki > 0) {
      message = s.substring(ki + 2).trim();
      s = s.substring(0, ki).trim();
    }
    String command = replaceWords(s);
    return message == null || message.isEmpty() ? command : command + " ki " + message;
  }

  private static String replaceWords(String s) {
    String padded = " " + s + " ";
    for (String[] w : SORTED) {
      String from = " " + w[0] + " ";
      String to = w[1].isEmpty() ? " " : " " + w[1] + " ";
      while (padded.contains(from)) {
        padded = padded.replace(from, to);
      }
    }
    return padded.replaceAll("\\s+", " ").trim();
  }

  private static int indexOfWord(String s, String word) {
    String padded = " " + s + " ";
    int i = padded.indexOf(" " + word + " ");
    return i < 0 ? -1 : i; // index in s of the word (padding shifts by one, the leading space)
  }

  // Urdu huroof ko Angrezi huroof mein likho (naam milane ke liye).
  /** Urdu letters spelled in Latin ones, for matching names ("علی" → "ali"). */
  static String romanize(String s) {
    if (!hasUrdu(s)) {
      return s;
    }
    String n = normalize(s);
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < n.length(); i++) {
      char c = n.charAt(i);
      boolean wordStart = i == 0 || n.charAt(i - 1) == ' ';
      out.append(letter(c, wordStart));
    }
    return out.toString().replaceAll("\\s+", " ").trim();
  }

  private static String letter(char c, boolean wordStart) {
    switch (c) {
      case 'ا': case 'آ': case 'أ': case 'ع': return "a";
      case 'ب': return "b";
      case 'پ': return "p";
      case 'ت': case 'ٹ': case 'ط': return "t";
      case 'ث': case 'س': case 'ص': return "s";
      case 'ج': return "j";
      case 'چ': return "ch";
      case 'ح': case 'ہ': case 'ھ': case 'ۃ': return "h";
      case 'خ': return "kh";
      case 'د': case 'ڈ': return "d";
      case 'ذ': case 'ز': case 'ض': case 'ظ': return "z";
      case 'ر': case 'ڑ': return "r";
      case 'ژ': return "zh";
      case 'ش': return "sh";
      case 'غ': return "gh";
      case 'ف': return "f";
      case 'ق': return "q";
      case 'ک': return "k";
      case 'گ': return "g";
      case 'ل': return "l";
      case 'م': return "m";
      case 'ن': case 'ں': return "n";
      case 'و': case 'ؤ': return wordStart ? "w" : "o";
      case 'ی': case 'ئ': return wordStart ? "y" : "i";
      case 'ے': return "e";
      case 'ء': return "";
      default: return String.valueOf(c);
    }
  }
}
