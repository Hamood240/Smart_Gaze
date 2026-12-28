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
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * [Urdu]
 * Awaaz se bana text ("open WhatsApp", "next reel", "type hello") samajh kar batata hai ke
 * kaunsa kaam karna hai. Sirf samajhta hai, khud kuch nahi karta: kaam VoiceActions karta hai.
 * Angrezi ke saath kuch Roman Urdu alfaz bhi samajhta hai (kholo, wapas, neeche, upar, bhejo).
 * Is mein Android ka koi code nahi, is liye iske tests computer par chal jate hain.
 */
/** Turns one spoken sentence into a command. Pure Java: it decides, {@link VoiceActions} acts. */
public final class VoiceCommand {

  /** What the user asked for. */
  public enum Kind {
    OPEN_APP, // target = app name
    SEARCH, // text = query, app = where (may be null)
    CALL, // target = name or number; null = the saved contact
    SMS, // target = name or number, text = message (null: split target by contact names)
    WHATSAPP_MESSAGE, // as SMS
    WHATSAPP_CALL, // target = name; flag = video call
    WHATSAPP_CHAT, // target = name
    TYPE, // text = words to type; flag = press Send after
    SEND, // press the Send button on screen (or confirm)
    TAP, // target = button or label on screen
    SCROLL_DOWN,
    SCROLL_UP,
    SCROLL_LEFT,
    SCROLL_RIGHT,
    NEXT_REEL,
    PREVIOUS_REEL,
    BACK,
    HOME,
    RECENTS,
    NOTIFICATIONS,
    QUICK_SETTINGS,
    LOCK,
    SCREENSHOT,
    MENU_TILE, // tile = Help, Water, … (texts the saved contact)
    SHOW_HELP, // list what can be said
    YES,
    NO,
    CANCEL, // stop listening
    UNKNOWN // target = what was said
  }

  public final Kind kind;
  public final String target;
  public final String text;
  public final String app;
  public final boolean flag;
  public final MenuTile tile;
  /** The sentence as heard. */
  public final String spoken;

  private VoiceCommand(
      Kind kind, String target, String text, String app, boolean flag, MenuTile tile, String spoken) {
    this.kind = kind;
    this.target = target;
    this.text = text;
    this.app = app;
    this.flag = flag;
    this.tile = tile;
    this.spoken = spoken;
  }

  private static VoiceCommand of(Kind kind, String spoken) {
    return new VoiceCommand(kind, null, null, null, false, null, spoken);
  }

  @Override
  public String toString() {
    return kind + (target != null ? " target=" + target : "") + (text != null ? " text=" + text : "")
        + (app != null ? " app=" + app : "") + (flag ? " flag" : "") + (tile != null ? " " + tile : "");
  }

  // ---------------------------------------------------------------------------------------
  // Rules, tried in order. Each pattern is matched against the whole sentence (any case).

  private interface Build {
    VoiceCommand from(Matcher m, String spoken);
  }

  private static final class Rule {
    final Pattern pattern;
    final Build build;

    Rule(String regex, Build build) {
      this.pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
      this.build = build;
    }
  }

  private static final String SAYING = "(?:\\s*,?\\s+(?:saying|that says|that|say|and say|ki|:)\\s+|\\s*:\\s*)";
  private static final String MSG = "(?:message|text|msg|sms)";
  private static final List<Rule> RULES = new ArrayList<>();

  private static void rule(String regex, Build build) {
    RULES.add(new Rule(regex, build));
  }

  private static Build simple(Kind kind) {
    return (m, s) -> of(kind, s);
  }

  private static VoiceCommand withTarget(Kind kind, String target, String text, String spoken) {
    return new VoiceCommand(kind, trimName(target), text == null ? null : text.trim(), null, false, null, spoken);
  }

  static {
    // Stop, yes, no.
    rule("(?:cancel|stop|close|exit|quit|never ?mind|band karo|bas|ruko|bus)(?: listening| voice| it| assistant)?",
        simple(Kind.CANCEL));
    rule("(?:yes|yeah|yep|yup|ok|okay|sure|confirm|do it|go ahead|haan|han|haan ji|ji|ji haan)",
        simple(Kind.YES));
    rule("(?:send|send it|send now|send message|bhejo|bhej do|send kar do|send karo)", simple(Kind.SEND));
    rule("(?:no|nope|nahi|nahin|don'?t|na)", simple(Kind.NO));
    // Longer answers: "no, cancel it", "yes please send it".
    rule("(?:no|nope|nahi|don'?t)\\b.*", simple(Kind.NO));
    rule("(?:yes|yeah|yep|haan)\\b.*", simple(Kind.YES));
    rule("(?:what can i say|commands|show commands|help me|how (?:do i|to) use(?: this| it)?|kya bol sakta hoon)",
        simple(Kind.SHOW_HELP));

    // Phone navigation.
    rule("(?:go )?back|wapas(?: jao)?|peeche(?: jao)?", simple(Kind.BACK));
    rule("(?:go )?(?:to )?(?:the )?home(?: screen| page)?|home par jao|ghar", simple(Kind.HOME));
    rule("(?:show |open )?(?:the )?(?:recent apps?|recents|open apps|switch apps?|all apps open)",
        simple(Kind.RECENTS));
    rule("(?:show |open |pull down )?(?:the |my )?notifications?(?: panel| bar)?", simple(Kind.NOTIFICATIONS));
    rule("(?:show |open )?(?:the )?quick settings", simple(Kind.QUICK_SETTINGS));
    rule("lock(?: the| my)?(?: screen| phone)?|screen lock(?: karo)?|phone lock(?: karo)?", simple(Kind.LOCK));
    rule("(?:take )?(?:a )?screen ?shot", simple(Kind.SCREENSHOT));

    // Reels and scrolling.
    rule("(?:next|agla|agli|aglee|skip)(?: this)?(?: reel| video| short| shorts| post| one| story)?",
        simple(Kind.NEXT_REEL));
    rule("(?:previous|prev|last|pichla|pichli|pichhli)(?: reel| video| short| post| one| story)?|go to (?:the )?previous(?: reel| video)?",
        simple(Kind.PREVIOUS_REEL));
    rule("(?:scroll|move)(?: down)?(?: a bit| more)?|swipe up|neeche|niche|neeche karo|niche karo|neeche scroll karo",
        simple(Kind.SCROLL_DOWN));
    rule("(?:scroll|move) up(?: a bit| more)?|swipe down|upar|oopar|upar karo|upar scroll karo",
        simple(Kind.SCROLL_UP));
    rule("(?:scroll|move) right|swipe left|next page|agla page|next screen", simple(Kind.SCROLL_RIGHT));
    rule("(?:scroll|move) left|swipe right|previous page|pichla page|previous screen", simple(Kind.SCROLL_LEFT));

    // The Action menu's message tiles (they text the saved contact).
    rule("(?:i need |send |i want )?(?:some )?help(?: message)?|madad|bachao", (m, s) -> tile(MenuTile.HELP, s));
    rule("(?:i am in |i'm in |i have |send )?pain(?: message)?|dard(?: ho raha hai)?", (m, s) -> tile(MenuTile.PAIN, s));
    rule("(?:i need |send |i want )?(?:some )?water(?: message)?|i(?: am|'m) thirsty|pani|paani",
        (m, s) -> tile(MenuTile.WATER, s));
    rule("(?:i need |send |i want )?(?:some )?food(?: message)?|i(?: am|'m) hungry|khana|bhook",
        (m, s) -> tile(MenuTile.FOOD, s));
    rule("(?:i need (?:to use )?(?:the )?|send )?(?:washroom|bathroom|toilet|restroom)(?: message)?",
        (m, s) -> tile(MenuTile.WASHROOM, s));
    rule("(?:i need (?:my )?|send )?(?:medicine|medication|meds|dawai|dawa)(?: message)?",
        (m, s) -> tile(MenuTile.MEDICINE, s));

    // WhatsApp (before plain calls and messages, so "on WhatsApp" wins).
    rule("(.+?) ko whatsapp (?:par |pe )?(?:message |msg )?(?:bhejo|karo|kar do|bhej do)(?: ki| ke)? (.+)",
        (m, s) -> withTarget(Kind.WHATSAPP_MESSAGE, m.group(1), m.group(2), s));
    rule("(.+?) ko whatsapp (?:par |pe )?(video |voice )?call (?:karo|kar do|milao)",
        (m, s) -> waCall(m.group(1), m.group(2), s));
    rule("(?:make a |start a )?(video |voice )?call (?:to )?(.+?) (?:on|in|through|using|via) whatsapp",
        (m, s) -> waCall(m.group(2), m.group(1), s));
    rule("whatsapp (video |voice )?call (?:to )?(.+)", (m, s) -> waCall(m.group(2), m.group(1), s));
    rule("(?:send )?(?:a )?whatsapp(?: message)?(?: to)? (.+?)" + SAYING + "(.+)",
        (m, s) -> withTarget(Kind.WHATSAPP_MESSAGE, m.group(1), m.group(2), s));
    rule("(?:send )?(?:a |an )?" + MSG + " (?:to )?(.+?) (?:on|in|through|via) whatsapp" + SAYING + "?(.+)",
        (m, s) -> withTarget(Kind.WHATSAPP_MESSAGE, m.group(1), m.group(2), s));
    rule("(?:send )?(?:a |an )?" + MSG + " on whatsapp to (.+?)" + SAYING + "(.+)",
        (m, s) -> withTarget(Kind.WHATSAPP_MESSAGE, m.group(1), m.group(2), s));
    rule("open (?:the )?(?:chat (?:with |of )?)?(.+?)(?:'s)?(?: chat)? (?:on|in) whatsapp",
        (m, s) -> withTarget(Kind.WHATSAPP_CHAT, m.group(1), null, s));
    rule("open whatsapp chat (?:with |of )?(.+)", (m, s) -> withTarget(Kind.WHATSAPP_CHAT, m.group(1), null, s));
    rule("(?:send )?(?:a )?whatsapp(?: message)? (?:to )?(?!(?:kholo|khol do|open karo|chalao|open)$)(.+)",
        (m, s) -> withTarget(Kind.WHATSAPP_MESSAGE, m.group(1), null, s));

    // Calls and SMS.
    rule("call(?: my)?(?: caregiver| contact| saved contact)?", (m, s) -> withTarget(Kind.CALL, null, null, s));
    rule("(?:call|phone|dial|ring)(?: to)? (.+)", (m, s) -> withTarget(Kind.CALL, m.group(1), null, s));
    rule("(.+?) ko (?:call|phone) (?:karo|kar do|milao)", (m, s) -> withTarget(Kind.CALL, m.group(1), null, s));
    rule("(.+?) ko (?:message|msg|sms|text) (?:bhejo|karo|kar do|bhej do)(?: ki| ke)? (.+)",
        (m, s) -> withTarget(Kind.SMS, m.group(1), m.group(2), s));
    rule("(.+?) ko (?:message|msg|sms|text) (?:bhejo|karo|kar do|bhej do)",
        (m, s) -> withTarget(Kind.SMS, m.group(1), null, s));
    rule("(?:send )?(?:a |an )?" + MSG + "(?: message)? to (.+?)" + SAYING + "(.+)",
        (m, s) -> withTarget(Kind.SMS, m.group(1), m.group(2), s));
    rule("(?:send )?(?:a |an )?" + MSG + "(?: message)? to (.+)", (m, s) -> withTarget(Kind.SMS, m.group(1), null, s));
    rule("(?:text|sms|message) (.+?)" + SAYING + "(.+)", (m, s) -> withTarget(Kind.SMS, m.group(1), m.group(2), s));
    rule("(?:text|sms|message) (.+)", (m, s) -> withTarget(Kind.SMS, m.group(1), null, s));

    // Search.
    rule("(?:search|look up|find|dhoondo)(?: for)? (.+?) (here|in this app|on this screen|in the app|yahan)",
        (m, s) -> search(m.group(1), "here", s));
    rule("(?:search|look up|find|dhoondo) (here|in this app|on this screen|yahan)(?: for)? (.+)",
        (m, s) -> search(m.group(2), "here", s));
    rule("(?:search|look up|find|dhoondo)(?: on| in) (.+?) for (.+)", (m, s) -> search(m.group(2), m.group(1), s));
    rule("(.+?) (?:par|pe|mein|me) (.+?) (?:search|dhoondo)(?: karo)?", (m, s) -> search(m.group(2), m.group(1), s));
    rule("(?:search|google|look up|find|dhoondo)(?: for)? (.+) (?:on|in) (.+)", (m, s) -> search(m.group(1), m.group(2), s));
    rule("(youtube|google|play store|chrome|instagram|facebook|tiktok|maps) search(?: for)? (.+)",
        (m, s) -> search(m.group(2), m.group(1), s));
    rule("(?:search|google|look up|find|dhoondo)(?: for)? (.+)", (m, s) -> search(m.group(1), null, s));
    rule("(.+?) (?:search|dhoondo)(?: karo)?", (m, s) -> search(m.group(1), null, s));

    // Typing.
    rule("(?:type|write|likho|enter)(?: in)? (.+?)(?:,? and send(?: it)?|,? aur bhejo)",
        (m, s) -> new VoiceCommand(Kind.TYPE, null, m.group(1).trim(), null, true, null, s));
    rule("(?:type|write|likho|enter)(?: in)? (.+)",
        (m, s) -> new VoiceCommand(Kind.TYPE, null, m.group(1).trim(), null, false, null, s));

    // Pressing things on screen, then opening apps.
    rule("(?:tap|click|press|select|choose|touch|hit)(?: on)?(?: the)? (.+?)(?: button| tab| icon| option)?",
        (m, s) -> withTarget(Kind.TAP, m.group(1), null, s));
    rule("(.+?) (?:dabao|daba do|press karo|click karo)", (m, s) -> withTarget(Kind.TAP, m.group(1), null, s));
    rule("(?:open|launch|start|run|go to|show)(?: the)?(?: app)? (.+?)(?: app| application)?",
        (m, s) -> withTarget(Kind.OPEN_APP, m.group(1), null, s));
    rule("(.+?) (?:kholo|khol do|open karo|chalao|open)", (m, s) -> withTarget(Kind.OPEN_APP, m.group(1), null, s));
  }

  private static VoiceCommand tile(MenuTile tile, String spoken) {
    return new VoiceCommand(Kind.MENU_TILE, null, null, null, false, tile, spoken);
  }

  private static VoiceCommand waCall(String target, String type, String spoken) {
    boolean video = type != null && type.trim().equalsIgnoreCase("video");
    return new VoiceCommand(Kind.WHATSAPP_CALL, trimName(target), null, null, video, null, spoken);
  }

  private static VoiceCommand search(String query, String app, String spoken) {
    return new VoiceCommand(
        Kind.SEARCH, null, query.trim(), app == null ? null : trimName(app), false, null, spoken);
  }

  /** Drops "the", "my" and a trailing "'s" or "please" from a spoken name. */
  private static String trimName(String name) {
    if (name == null) {
      return null;
    }
    String n = name.trim().replaceAll("(?i)^(?:the|my|to) ", "").replaceAll("(?i)(?:'s| please)$", "");
    return n.trim();
  }

  // ---------------------------------------------------------------------------------------

  // Jumla samjho aur command banao.
  /** Reads one sentence. Never null: what isn't understood comes back as {@link Kind#UNKNOWN}. */
  public static VoiceCommand parse(String heard) {
    String spoken = heard == null ? "" : heard.trim();
    // Urdu script: command words become the Roman ones the rules know.
    String s = tidy(UrduText.toCommand(spoken));
    if (s.isEmpty()) {
      return of(Kind.UNKNOWN, spoken);
    }
    for (Rule rule : RULES) {
      Matcher m = rule.pattern.matcher(s);
      if (m.matches()) {
        VoiceCommand c = rule.build.from(m, spoken);
        if (c != null) {
          return c;
        }
      }
    }
    return new VoiceCommand(Kind.UNKNOWN, s, null, null, false, null, spoken);
  }

  /** Roman Urdu spellings the speech service uses → the ones the rules expect. */
  private static final String[][] SPELLINGS = {
    {"piche|pichhe|peechay|peechey|pichay", "peeche"},
    {"vapas|wapis|vapis|wapass|wapsi", "wapas"},
    {"kolo|khulo|kholdo|kholo do", "kholo"},
    {"jaao|jaon|jayo|jaaon", "jao"},
    {"agali|agle|aglay|agala", "agli"},
    {"pichle|pichhla|pichhle|pichala", "pichla"},
    {"niche|neechay|nichay|neechey", "neeche"},
    {"oopar|opar|uper|oopur", "upar"},
    {"kro|kardo|kar do|krdo|kariye|karen", "karo"},
    {"bhejdo|bhej do|bhejiye|bhejein", "bhejo"},
    {"han|haa|haanji|haan ji|ha ji", "haan"},
    {"nai|nahin|nahee|nahi ji", "nahi"},
    {"paani|panni", "pani"},
    {"khaana|khanna", "khana"},
    {"davai|dawaai|dawayi|dawa", "dawai"},
    {"bund|bandh", "band"},
  };

  // Roman Urdu ke mukhtalif hijje ek jaise karo; message ka hissa ("ki …") waise hi rehne do.
  /** Same spelling for common Roman Urdu words, before any "ki" / "saying" message part. */
  static String romanUrduSpellings(String s) {
    Matcher sep = Pattern.compile("(?i) (?:ki|kay|ke|saying|that) ").matcher(s);
    String head = sep.find() ? s.substring(0, sep.start()) : s;
    String tail = s.substring(head.length());
    for (String[] w : SPELLINGS) {
      head = head.replaceAll("(?i)\\b(?:" + w[0] + ")\\b", w[1]);
    }
    return head + tail;
  }

  /** Drops the wake words, "please" and end punctuation. */
  static String tidy(String spoken) {
    String s = spoken.trim().replaceAll("[.!?]+$", "").trim();
    s = s.replaceAll("(?i)^(?:hey |ok |okay )?smart ?gaze[, ]*", "");
    s = s.replaceAll("(?i)^(?:please |can you |could you |would you |kindly |zara )+", "");
    s = s.replaceAll("(?i)(?:,? please| plz| zara)$", "");
    s = romanUrduSpellings(s);
    // "mujhe pani chahiye" → "pani".
    s = s.replaceAll("(?i)^(?:mujhe|mujhay|mjhe) ", "");
    s = s.replaceAll("(?i) (?:chahiye|chahie|chahye|chaahiye|chaiye)$", "");
    return s.trim();
  }
}
