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
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/*
 * [Urdu]
 * Voice assistant. Phone par chupchaap "Hey Smart Gaze" ka intezar karta hai (WakeListener,
 * offline). Phrase sunte hi halka sa vibrate karta hai, chalti video ko rok deta hai (audio
 * focus), neeche panel dikhata hai aur SIRF agli ek command sunta hai (Android ka
 * SpeechRecognizer, English aur Urdu). Command ke baad sunna band, video wapas chalti hai, aur
 * phir se "Hey Smart Gaze" ka intezar. Call ya message se pehle ek dafa "yes" / "send" sunta hai.
 * Voice ka switch off ho to bilkul nahi sunta. Main thread par chalta hai.
 */
/**
 * The voice assistant. Waits offline for "Hey Smart Gaze" ({@link WakeListener}); on it, it
 * buzzes, pauses whatever is playing (audio focus), shows a panel and listens for ONE command
 * with Android's speech recogniser (English and Urdu). Then it stops listening, lets the video
 * play again and waits for the phrase again. Calls and messages hear one more answer ("yes" /
 * "send" / "no") first. With the Voice switch off it doesn't listen at all. Main thread only.
 */
final class VoiceAssistant {
  private static final String TAG = "VoiceAssistant";
  /** Debug builds only (adb's shell holds DUMP): run a typed sentence as if it were spoken. */
  private static final String TEST_ACTION = "com.smartgaze.app.VOICE_TEST";
  /** Debug builds only: act as if the wake phrase was heard. */
  private static final String TEST_WAKE = "com.smartgaze.app.VOICE_WAKE";
  /** Debug builds only: speak a sentence aloud (extras "text", optional "lang" like "ur-PK"). */
  private static final String TEST_SPEAK = "com.smartgaze.app.VOICE_SPEAK";
  /** Sent by the Voice screen when its settings change. */
  static final String SETTINGS_CHANGED = "com.smartgaze.app.VOICE_SETTINGS";

  static final String PREFS = "SmartGazeVoice";
  /** Voice on/off (kept under its first name so the saved choice carries over). */
  static final String KEY_ON = "wake_phrase";
  static final String KEY_LANGUAGE = "language";
  static final String LANG_AUTO = "auto";
  static final String LANG_ENGLISH = "en";
  static final String LANG_URDU = "ur";

  private static final long RESULT_SHOWN_MS = 3500;
  private static final long REARM_MS = 700;

  private static final int COLOR_CARD = 0xFFFFFFFF;
  private static final int COLOR_LINE = 0xFFE6E2DA;
  private static final int COLOR_INK = 0xFF1D2A2C;
  private static final int COLOR_INK_2 = 0xFF56625F;
  private static final int COLOR_INK_3 = 0xFF8D9693;
  private static final int COLOR_TEAL = 0xFF3D6F6A;
  private static final int COLOR_SAND = 0xFFC9A66B;

  /** IDLE: waiting for the phrase. COMMAND: hearing one command. ANSWER: hearing yes or no. */
  private enum State {
    IDLE,
    COMMAND,
    ANSWER
  }

  private final Context context;
  private final WindowManager windowManager;
  private final Handler handler = new Handler(Looper.getMainLooper());
  private final VoiceActions actions;
  private final WakeListener wake;
  private final AudioManager audio;
  private Runnable onWindowAdded;

  private State state = State.IDLE;
  private SpeechRecognizer recognizer;
  private Runnable pending;
  private boolean retried;
  private AudioFocusRequest focus;
  private boolean screenOn = true;

  private LinearLayout panel;
  private FrameLayout micCircle;
  private TextView titleView;
  private TextView bodyView;
  private TextView hintView;
  private BroadcastReceiver testReceiver;
  private TextToSpeech tts;

  private final Runnable listenNow = this::listen;
  private final Runnable hidePanelLater = this::hidePanel;
  private final Runnable rearm = this::refresh;

  VoiceAssistant(android.accessibilityservice.AccessibilityService service, WindowManager windowManager) {
    this.context = service;
    this.windowManager = windowManager;
    this.actions = new VoiceActions(service, this::reportLater);
    this.wake = new WakeListener(service, this::onWakePhrase);
    this.audio = service.getSystemService(AudioManager.class);
    IntentFilter filter = new IntentFilter();
    filter.addAction(Intent.ACTION_SCREEN_OFF);
    filter.addAction(Intent.ACTION_SCREEN_ON);
    ContextCompat.registerReceiver(context, systemReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
    ContextCompat.registerReceiver(
        context, settingsReceiver, new IntentFilter(SETTINGS_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED);
    if ((service.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
      registerTestReceiver();
    }
    refresh();
  }

  void setOnWindowAdded(Runnable onWindowAdded) {
    this.onWindowAdded = onWindowAdded;
  }

  static boolean micAllowed(Context context) {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
        == PackageManager.PERMISSION_GRANTED;
  }

  private SharedPreferences prefs() {
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  // Voice assistant on hai? (main screen aur Voice screen ka switch)
  /** The Voice on/off switch (main screen and Voice screen). Off = no listening at all. */
  static boolean isOn(Context context) {
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true);
  }

  static void setOn(Context context, boolean on) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply();
    context.sendBroadcast(new Intent(SETTINGS_CHANGED).setPackage(context.getPackageName()));
  }

  static String language(Context context) {
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, LANG_AUTO);
  }

  // Wake phrase ka intezar chalao ya roko (setting, mic ki ijazat aur screen ke hisaab se).
  /** Runs or stops the wake listener to match the setting, the mic permission and the screen. */
  void refresh() {
    if (!isOn(context) && state != State.IDLE) {
      finish(null); // switched off mid-command: stop at once
    }
    boolean want = state == State.IDLE && screenOn && micAllowed(context) && isOn(context);
    if (want) {
      wake.start();
    } else {
      wake.stop();
    }
  }

  void destroy() {
    finish(null);
    wake.destroy();
    unregister(systemReceiver);
    unregister(settingsReceiver);
    if (testReceiver != null) {
      unregister(testReceiver);
      testReceiver = null;
    }
    if (tts != null) {
      tts.shutdown();
      tts = null;
    }
  }

  private void unregister(BroadcastReceiver receiver) {
    try {
      context.unregisterReceiver(receiver);
    } catch (IllegalArgumentException ignored) {
      // Not registered.
    }
  }

  private final BroadcastReceiver systemReceiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
          screenOn = Intent.ACTION_SCREEN_ON.equals(intent.getAction());
          if (!screenOn && state != State.IDLE) {
            finish(null);
          }
          refresh();
        }
      };

  private final BroadcastReceiver settingsReceiver =
      new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
          refresh();
        }
      };

  // ---------------------------------------------------------------------------------------
  // One turn: the phrase, one command, maybe one answer, then back to waiting.

  private void onWakePhrase() {
    if (state != State.IDLE || !isOn(context)) {
      return;
    }
    buzz();
    listenForCommand();
  }

  // Ek command suno: video roko, panel dikhao, recogniser chalao.
  private void listenForCommand() {
    if (!micAllowed(context)) {
      StatusBanner.show(context, "Allow the microphone for voice commands");
      Intent intent = new Intent(context, VoiceActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      context.startActivity(intent);
      return;
    }
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      StatusBanner.show(context, "Speech recognition isn't available on this phone");
      return;
    }
    wake.stop(); // free the microphone for the recogniser
    state = State.COMMAND;
    pending = null;
    retried = false;
    pausePlayback();
    showPanel();
    setState("Listening…", "Say a command, like “open WhatsApp” or “یوٹیوب کھولو”");
    // Let the wake listener let go of the microphone first.
    handler.postDelayed(listenNow, 250);
  }

  // Turn khatam: sunna band, video wapas, kuch der baad panel chhupao, phir se intezar.
  /** Ends the turn: stops listening, lets playback resume, hides the panel soon, re-arms. */
  private void finish(String message) {
    state = State.IDLE;
    pending = null;
    handler.removeCallbacks(listenNow);
    if (recognizer != null) {
      try {
        recognizer.cancel();
        recognizer.destroy();
      } catch (RuntimeException e) {
        Log.w(TAG, "Recognizer stop: " + e);
      }
      recognizer = null;
    }
    resumePlayback();
    if (message != null && panel != null) {
      setMicLive(false);
      setBody(message);
      setHint("Say “Hey Smart Gaze” for the next command");
      handler.removeCallbacks(hidePanelLater);
      handler.postDelayed(hidePanelLater, RESULT_SHOWN_MS);
    } else {
      hidePanel();
      if (message != null) {
        StatusBanner.show(context, message);
      }
    }
    handler.removeCallbacks(rearm);
    handler.postDelayed(rearm, REARM_MS);
  }

  // ---------------------------------------------------------------------------------------
  // Listening (one utterance).

  private void listen() {
    if (state == State.IDLE) {
      return;
    }
    if (recognizer == null) {
      recognizer = SpeechRecognizer.createSpeechRecognizer(context);
      recognizer.setRecognitionListener(listener);
    }
    try {
      Log.i(TAG, "Listening for " + (state == State.ANSWER ? "an answer" : "a command"));
      recognizer.startListening(recognizerIntent());
    } catch (RuntimeException e) {
      Log.w(TAG, "startListening failed: " + e);
      finish("Voice couldn't start the microphone");
    }
  }

  private Intent recognizerIntent() {
    Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
    intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
    intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
    intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName());
    String lang = language(context);
    if (LANG_URDU.equals(lang)) {
      intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
    } else if (LANG_ENGLISH.equals(lang)) {
      intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
    } else {
      // Both: English first, Urdu allowed too (each recogniser honours what it supports).
      intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US");
      intent.putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", new String[] {"ur-PK"});
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true);
        intent.putStringArrayListExtra(
            RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
            new ArrayList<>(Arrays.asList("en-US", "ur-PK")));
      }
    }
    return intent;
  }

  private final RecognitionListener listener =
      new RecognitionListener() {
        @Override
        public void onReadyForSpeech(Bundle params) {
          setMicLive(true);
          setTitle(state == State.ANSWER ? "Say yes or no" : "Listening…");
        }

        @Override
        public void onBeginningOfSpeech() {}

        @Override
        public void onRmsChanged(float rmsdB) {
          if (micCircle != null) {
            float s = 1f + Math.max(0f, Math.min(rmsdB, 10f)) / 30f;
            micCircle.setScaleX(s);
            micCircle.setScaleY(s);
          }
        }

        @Override
        public void onBufferReceived(byte[] buffer) {}

        @Override
        public void onEndOfSpeech() {
          setMicLive(false);
          setTitle("Working…");
        }

        @Override
        public void onError(int error) {
          setMicLive(false);
          onRecognizerError(error);
        }

        @Override
        public void onResults(Bundle results) {
          setMicLive(false);
          retried = false;
          ArrayList<String> heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
          Log.i(TAG, "Recognised: " + heard);
          onHeard(heard);
        }

        @Override
        public void onPartialResults(Bundle partial) {
          ArrayList<String> heard = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
          if (heard != null && !heard.isEmpty() && !heard.get(0).isEmpty()) {
            setBody("“" + heard.get(0) + "”");
          }
        }

        @Override
        public void onEvent(int eventType, Bundle params) {}
      };

  private void onRecognizerError(int error) {
    Log.i(TAG, "Recognizer error " + error);
    if (state == State.IDLE) {
      return;
    }
    switch (error) {
      case SpeechRecognizer.ERROR_NO_MATCH:
      case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
        finish(state == State.ANSWER ? "No answer, so nothing was sent" : "I didn't hear a command");
        return;
      case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
        finish("Allow the microphone for voice commands");
        return;
      case SpeechRecognizer.ERROR_CLIENT:
      case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
        if (!retried) {
          retried = true;
          if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
          }
          handler.postDelayed(listenNow, 400);
          return;
        }
        finish("The speech service is busy. Try again.");
        return;
      default:
        finish("The speech service had a problem (error " + error + "). Try again.");
    }
  }

  // Suna hua text: pehla jumla jo samajh aaye, warna pehla.
  private void onHeard(List<String> heard) {
    if (heard == null || heard.isEmpty()) {
      finish("I didn't hear a command");
      return;
    }
    VoiceCommand chosen = null;
    for (String h : heard) {
      VoiceCommand c = VoiceCommand.parse(h);
      if (c.kind != VoiceCommand.Kind.UNKNOWN) {
        chosen = c;
        break;
      }
    }
    handle(chosen != null ? chosen : VoiceCommand.parse(heard.get(0)));
  }

  // Command chalao, ya pichle sawal ka jawab (yes / no) samjho.
  private void handle(VoiceCommand c) {
    Log.i(TAG, "Heard: " + c.spoken + " -> " + c);
    setTitle("“" + c.spoken + "”");
    if (c.kind == VoiceCommand.Kind.CANCEL) {
      finish("Okay, cancelled");
      return;
    }
    if (state == State.ANSWER && pending != null) {
      Runnable confirmed = pending;
      pending = null;
      if (c.kind == VoiceCommand.Kind.YES || c.kind == VoiceCommand.Kind.SEND) {
        finish("On it…");
        confirmed.run();
      } else {
        finish("Cancelled. Nothing was sent.");
      }
      return;
    }
    // The video stays paused while the command runs, then playback is let go in finish().
    VoiceActions.Outcome outcome = actions.run(c);
    if (outcome.onConfirm != null) {
      pending = outcome.onConfirm;
      state = State.ANSWER;
      setState("Please confirm", outcome.message);
      handler.postDelayed(listenNow, 300);
    } else {
      finish(outcome.message);
    }
  }

  private void reportLater(String message) {
    if (panel != null) {
      setBody(message);
      handler.removeCallbacks(hidePanelLater);
      handler.postDelayed(hidePanelLater, RESULT_SHOWN_MS);
    } else {
      StatusBanner.show(context, message);
    }
  }

  // ---------------------------------------------------------------------------------------
  // Pausing what plays while a command is heard, and a short buzz on the wake phrase.

  // Chalti video/reel ko rok do (audio focus), taa ke recogniser sirf user ko sune.
  private void pausePlayback() {
    if (audio == null || focus != null) {
      return;
    }
    focus =
        new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(
                new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build())
            .setOnAudioFocusChangeListener(change -> {})
            .build();
    int result = audio.requestAudioFocus(focus);
    Log.i(TAG, "Audio focus " + (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ? "taken" : "refused"));
  }

  private void resumePlayback() {
    if (audio != null && focus != null) {
      audio.abandonAudioFocusRequest(focus);
      focus = null;
    }
  }

  private void buzz() {
    Vibrator vibrator = context.getSystemService(Vibrator.class);
    if (vibrator != null && vibrator.hasVibrator()) {
      vibrator.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE));
    }
  }


  // ---------------------------------------------------------------------------------------
  // The panel.

  private int dp(float v) {
    return Math.round(TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v, context.getResources().getDisplayMetrics()));
  }

  private void showPanel() {
    handler.removeCallbacks(hidePanelLater);
    if (panel != null) {
      return;
    }
    panel = new LinearLayout(context);
    panel.setOrientation(LinearLayout.HORIZONTAL);
    panel.setGravity(Gravity.CENTER_VERTICAL);
    panel.setPadding(dp(18), dp(16), dp(20), dp(16));
    GradientDrawable card = new GradientDrawable();
    card.setColor(COLOR_CARD);
    card.setCornerRadius(dp(24));
    card.setStroke(dp(1), COLOR_LINE);
    panel.setBackground(card);
    panel.setElevation(dp(6));

    micCircle = new FrameLayout(context);
    GradientDrawable circle = new GradientDrawable();
    circle.setShape(GradientDrawable.OVAL);
    circle.setColor(COLOR_TEAL);
    micCircle.setBackground(circle);
    ImageView mic = new ImageView(context);
    mic.setImageResource(R.drawable.sg_ic_mic);
    micCircle.addView(mic, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
    panel.addView(micCircle, new LinearLayout.LayoutParams(dp(52), dp(52)));

    LinearLayout texts = new LinearLayout(context);
    texts.setOrientation(LinearLayout.VERTICAL);
    LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    textsParams.leftMargin = dp(16);
    panel.addView(texts, textsParams);

    titleView = text(17, COLOR_INK, true);
    bodyView = text(15, COLOR_INK_2, false);
    bodyView.setMaxLines(5);
    titleView.setMaxLines(2);
    hintView = text(12.5f, COLOR_INK_3, false);
    hintView.setText("Say “stop” to cancel · “what can I say” for ideas");
    texts.addView(titleView);
    LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    bodyParams.topMargin = dp(3);
    texts.addView(bodyView, bodyParams);
    LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    hintParams.topMargin = dp(8);
    texts.addView(hintView, hintParams);

    int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
    WindowManager.LayoutParams params =
        new WindowManager.LayoutParams(
            Math.round(screenWidth * 0.92f),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
    params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
    // Above the navigation bar and the menu corner button.
    params.y = dp(150);
    try {
      windowManager.addView(panel, params);
    } catch (RuntimeException e) {
      Log.w(TAG, "Could not show the voice panel: " + e);
      panel = null;
      return;
    }
    panel.setAlpha(0f);
    panel.animate().alpha(1f).setDuration(150).start();
    if (onWindowAdded != null) {
      onWindowAdded.run();
    }
  }

  private TextView text(float sp, int color, boolean bold) {
    TextView t = new TextView(context);
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
    t.setTextColor(color);
    t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    return t;
  }

  private void hidePanel() {
    if (panel == null) {
      return;
    }
    try {
      windowManager.removeView(panel);
    } catch (RuntimeException e) {
      Log.w(TAG, "Voice panel already gone");
    }
    panel = null;
    micCircle = null;
    titleView = null;
    bodyView = null;
    hintView = null;
  }

  private void setState(String title, String body) {
    setTitle(title);
    setBody(body);
  }

  private void setTitle(String title) {
    if (titleView != null) {
      titleView.setText(title);
    }
  }

  private void setBody(String body) {
    if (bodyView != null) {
      bodyView.setText(body);
    }
  }

  private void setMicLive(boolean live) {
    if (micCircle == null) {
      return;
    }
    ((GradientDrawable) micCircle.getBackground()).setColor(live ? COLOR_TEAL : COLOR_SAND);
    if (!live) {
      micCircle.setScaleX(1f);
      micCircle.setScaleY(1f);
    }
  }


  private void setHint(String hint) {
    if (hintView != null) {
      hintView.setText(hint);
    }
  }

  // ---------------------------------------------------------------------------------------
  // Debug builds only (receivers need DUMP, which only adb's shell has):
  //   adb shell am broadcast -a com.smartgaze.app.VOICE_TEST --es text "'open youtube'"
  //   adb shell am broadcast -a com.smartgaze.app.VOICE_WAKE
  //   adb shell am broadcast -a com.smartgaze.app.VOICE_SPEAK --es text "'hey smart gaze'"

  private void registerTestReceiver() {
    testReceiver =
        new BroadcastReceiver() {
          @Override
          public void onReceive(Context c, Intent intent) {
            String action = intent.getAction();
            if (!isOn(context) && !TEST_SPEAK.equals(action)) {
              Log.i(TAG, "Voice is off: test ignored");
              return;
            }
            if (TEST_WAKE.equals(action)) {
              Log.i(TAG, "Test wake");
              onWakePhrase();
              return;
            }
            String text = intent.getStringExtra("text");
            if (text == null) {
              return;
            }
            if (TEST_SPEAK.equals(action)) {
              speak(text, intent.getStringExtra("lang"));
              return;
            }
            Log.i(TAG, "Test sentence: " + text);
            if (state == State.IDLE) {
              wake.stop();
              state = State.COMMAND;
              showPanel();
            }
            handle(VoiceCommand.parse(text));
          }
        };
    IntentFilter filter = new IntentFilter(TEST_ACTION);
    filter.addAction(TEST_WAKE);
    filter.addAction(TEST_SPEAK);
    ContextCompat.registerReceiver(
        context, testReceiver, filter, Manifest.permission.DUMP, null, ContextCompat.RECEIVER_EXPORTED);
  }

  // Test ke liye: jumla phone ke speaker se bolo (mic use sun le).
  private void speak(String text, String lang) {
    Locale locale = lang == null ? Locale.US : Locale.forLanguageTag(lang);
    if (tts == null) {
      tts =
          new TextToSpeech(
              context,
              status -> {
                if (status == TextToSpeech.SUCCESS) {
                  speakNow(text, locale);
                }
              });
    } else {
      speakNow(text, locale);
    }
  }

  private void speakNow(String text, Locale locale) {
    int ok = tts.setLanguage(locale);
    Log.i(TAG, "Speaking (" + locale + ", " + ok + "): " + text);
    Bundle params = new Bundle();
    params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
    tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, "test");
  }
}
