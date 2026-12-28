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

import android.Manifest;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;
import android.telephony.SubscriptionManager;
import android.util.Log;
import androidx.core.content.ContextCompat;

/*
 * [Urdu]
 * Saved contact (dekh bhaal karne wala) ka number, aur us ko SMS ya call karna.
 */
/**
 * The one saved contact (a carer or family member) that the Action menu's message tiles text
 * and its Call tile rings. The number is set on the Contact settings screen ({@link
 * ContactActivity}) and kept on the phone only.
 */
public final class CaregiverContact {
  private static final String TAG = "CaregiverContact";
  private static final String PREFS = "SmartGazeContact";
  private static final String KEY_NAME = "name";
  private static final String KEY_NUMBER = "number";
  private static final String ACTION_SMS_SENT = "com.smartgaze.app.SMS_SENT";

  /** Fewest digits a number may have (local numbers are rarely shorter). */
  static final int MIN_DIGITS = 5;
  /** Most digits a number may have (the international limit is 15). */
  static final int MAX_DIGITS = 15;

  private CaregiverContact() {}

  // ---------------------------------------------------------------------------------------
  // Saved contact.

  private static SharedPreferences prefs(Context context) {
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  // Saved number.
  /** The saved number, or "" if none. */
  public static String getNumber(Context context) {
    return prefs(context).getString(KEY_NUMBER, "");
  }

  /** The saved name, or "" if none. */
  public static String getName(Context context) {
    return prefs(context).getString(KEY_NAME, "");
  }

  public static boolean hasNumber(Context context) {
    return !getNumber(context).isEmpty();
  }

  // Naam aur number save karo.
  /** Save name and number (the number must already be {@link #normalize normalized}). */
  public static void save(Context context, String name, String number) {
    prefs(context).edit().putString(KEY_NAME, name.trim()).putString(KEY_NUMBER, number).apply();
  }

  // Contact hata do.
  public static void clear(Context context) {
    prefs(context).edit().clear().apply();
  }

  // Number se space/dash hata kar saaf karo; ghalat ho to null.
  /**
   * A typed number made ready to dial: spaces, dashes, dots and brackets removed; a leading
   * "00" is kept as typed, a leading "+" is kept.
   *
   * @return the number, or null if it is not a phone number (letters, too few or too many
   *     digits, "+" anywhere but the start).
   */
  static String normalize(String typed) {
    if (typed == null) {
      return null;
    }
    StringBuilder out = new StringBuilder();
    String s = typed.trim();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c >= '0' && c <= '9') {
        out.append(c);
      } else if (c == '+' && out.length() == 0 && i == s.indexOf('+')) {
        out.append(c);
      } else if (c == ' ' || c == '-' || c == '.' || c == '(' || c == ')') {
        // Formatting only.
      } else {
        return null;
      }
    }
    int digits = out.length() - (out.length() > 0 && out.charAt(0) == '+' ? 1 : 0);
    if (digits < MIN_DIGITS || digits > MAX_DIGITS) {
      return null;
    }
    return out.toString();
  }

  /** The contact as shown to the user: "Name (number)" or just the number. */
  public static String describe(Context context) {
    String name = getName(context);
    String number = getNumber(context);
    return name.isEmpty() ? number : name + " (" + number + ")";
  }

  // ---------------------------------------------------------------------------------------
  // Permissions.

  // Kya SMS ki ijazat hai?
  public static boolean canSendSms(Context context) {
    return granted(context, Manifest.permission.SEND_SMS);
  }

  // Kya call ki ijazat hai?
  public static boolean canCall(Context context) {
    return granted(context, Manifest.permission.CALL_PHONE);
  }

  private static boolean granted(Context context, String permission) {
    return ContextCompat.checkSelfPermission(context, permission)
        == PackageManager.PERMISSION_GRANTED;
  }

  // ---------------------------------------------------------------------------------------
  // Sending. Called from the accessibility service on the main thread; the result is shown
  // as a short banner at the top of the screen ({@link StatusBanner}).

  // Saved number par SMS bhejo.
  /** Text {@code message} to the saved contact. */
  public static void sendSms(Context context, String message) {
    String number = getNumber(context);
    if (number.isEmpty()) {
      toast(context, "Add a contact in Smart Gaze settings first");
      return;
    }
    sendSmsTo(context, number, describe(context), message);
  }

  // Kisi bhi number par SMS bhejo (voice assistant bhi yahi use karta hai).
  /** Texts {@code message} to {@code number}; {@code who} is how the banner names them. */
  public static void sendSmsTo(Context context, String number, String who, String message) {
    if (!canSendSms(context)) {
      toast(context, "Allow SMS for Smart Gaze in its Contact settings");
      return;
    }
    try {
      SmsManager sms = smsManager(context);
      PendingIntent sent = sentIntent(context);
      if (message.length() > 160) {
        java.util.ArrayList<String> parts = sms.divideMessage(message);
        java.util.ArrayList<PendingIntent> sentParts = new java.util.ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
          sentParts.add(i == parts.size() - 1 ? sent : null);
        }
        sms.sendMultipartTextMessage(number, null, parts, sentParts, null);
      } else {
        sms.sendTextMessage(number, null, message, sent, null);
      }
      Log.i(TAG, "SMS queued (" + message.length() + " chars)");
      toast(context, "Sending message to " + who + "…");
    } catch (RuntimeException e) {
      Log.w(TAG, "SMS failed: " + e);
      toast(context, "Could not send the message");
    }
  }

  // Saved number par call karo.
  /** Ring the saved contact. */
  public static void call(Context context) {
    String number = getNumber(context);
    if (number.isEmpty()) {
      toast(context, "Add a contact in Smart Gaze settings first");
      return;
    }
    callNumber(context, number, describe(context));
  }

  // Kisi bhi number par call karo (voice assistant bhi yahi use karta hai).
  /** Rings {@code number}; {@code who} is how the banner names them. */
  public static void callNumber(Context context, String number, String who) {
    // Call ki ijazat yahin check karo (Android ko pakka pata chale ke check hua hai).
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
        != PackageManager.PERMISSION_GRANTED) {
      toast(context, "Allow calls for Smart Gaze in its Contact settings");
      return;
    }
    try {
      TelecomManager telecom = context.getSystemService(TelecomManager.class);
      telecom.placeCall(Uri.fromParts("tel", number, null), new Bundle());
      Log.i(TAG, "Call placed");
      toast(context, "Calling " + who + "…");
    } catch (RuntimeException e) {
      // SecurityException if the permission went away; anything else from the dialer.
      Log.w(TAG, "Call failed: " + e);
      toast(context, "Could not start the call");
    }
  }

  /** The SMS manager for the phone's default SMS SIM (or the only one). */
  @SuppressWarnings("deprecation")
  private static SmsManager smsManager(Context context) {
    int subId = SmsManager.getDefaultSmsSubscriptionId();
    boolean valid = subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      SmsManager sms = context.getSystemService(SmsManager.class);
      return valid ? sms.createForSubscriptionId(subId) : sms;
    }
    return valid ? SmsManager.getSmsManagerForSubscriptionId(subId) : SmsManager.getDefault();
  }

  /** Reports whether the network took the message, once. */
  private static PendingIntent sentIntent(Context context) {
    Context app = context.getApplicationContext();
    BroadcastReceiver receiver =
        new BroadcastReceiver() {
          @Override
          public void onReceive(Context c, Intent intent) {
            try {
              app.unregisterReceiver(this);
            } catch (IllegalArgumentException ignored) {
              // Already gone.
            }
            boolean ok = getResultCode() == android.app.Activity.RESULT_OK;
            Log.i(TAG, "SMS " + (ok ? "sent" : "failed, code " + getResultCode()));
            toast(context, ok ? "Message sent" : "Message not sent (check signal and balance)");
          }
        };
    ContextCompat.registerReceiver(
        app, receiver, new IntentFilter(ACTION_SMS_SENT), ContextCompat.RECEIVER_NOT_EXPORTED);
    Intent intent = new Intent(ACTION_SMS_SENT).setPackage(app.getPackageName());
    return PendingIntent.getBroadcast(
        app,
        (int) (System.currentTimeMillis() & 0x7fffffff),
        intent,
        PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE);
  }

  private static void toast(Context context, String text) {
    StatusBanner.show(context, text);
  }
}
