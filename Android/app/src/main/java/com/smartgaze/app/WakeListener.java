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

import android.content.Context;
import android.util.Log;
import java.io.IOException;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

/*
 * [Urdu]
 * "Hey Smart Gaze" ka offline intezar. Phone hi par chhota English model (Vosk) chalta hai jo
 * sirf wake phrase pehchanta hai; awaaz phone se bahar nahi jati. Phrase sunte hi mic chhod
 * deta hai (taa ke command sunne wala use kar sake) aur onWake() bulata hai. Reels ya videos
 * ki awaaz "[unk]" ban jati hai aur nazar-andaaz hoti hai. Main thread par chalta hai.
 */
/**
 * Waits for "Hey Smart Gaze" offline, with a small Vosk English model limited to the wake
 * phrases (anything else, such as audio from reels, comes out as "[unk]" and is ignored). On
 * the phrase it frees the microphone and calls {@link Listener#onWake}. Main thread only.
 */
final class WakeListener {
  private static final String TAG = "WakeListener";
  private static final float SAMPLE_RATE = 16000f;

  interface Listener {
    void onWake();
  }

  private final Context context;
  private final Listener listener;
  private Model model;
  private boolean loading;
  private boolean wanted;
  private Recognizer recognizer;
  private SpeechService speech;

  WakeListener(Context context, Listener listener) {
    this.context = context;
    this.listener = listener;
  }

  boolean isListening() {
    return speech != null;
  }

  // Intezar shuru karo (pehli dafa model phone ki storage mein nikalta hai, kuch second lagte hain).
  /** Starts waiting for the phrase. The first time it unpacks the model (a few seconds). */
  void start() {
    wanted = true;
    if (model != null) {
      begin();
      return;
    }
    if (loading) {
      return;
    }
    loading = true;
    LibVosk.setLogLevel(LogLevel.WARNINGS);
    StorageService.unpack(
        context,
        "model-en-us",
        "model",
        loaded -> {
          loading = false;
          model = loaded;
          Log.i(TAG, "Wake model ready");
          if (wanted) {
            begin();
          }
        },
        error -> {
          loading = false;
          Log.e(TAG, "Wake model failed to load: " + error);
        });
  }

  // Intezar band karo aur mic chhod do.
  /** Stops waiting and frees the microphone. */
  void stop() {
    wanted = false;
    end();
  }

  void destroy() {
    stop();
    if (model != null) {
      model.close();
      model = null;
    }
  }

  private void begin() {
    if (speech != null || !VoiceAssistant.micAllowed(context)) {
      return;
    }
    try {
      recognizer = new Recognizer(model, SAMPLE_RATE, WakePhrase.GRAMMAR);
      recognizer.setWords(true);
      speech = new SpeechService(recognizer, SAMPLE_RATE);
      speech.startListening(voskListener);
      Log.i(TAG, "Waiting for the wake phrase");
    } catch (IOException | RuntimeException e) {
      Log.e(TAG, "Could not start listening: " + e);
      end();
    }
  }

  private void end() {
    if (speech != null) {
      speech.stop();
      speech.shutdown();
      speech = null;
    }
    if (recognizer != null) {
      recognizer.close();
      recognizer = null;
    }
  }

  private void heard(String how, String text) {
    if (speech == null) {
      return; // a late result after we already stopped
    }
    Log.i(TAG, "Wake phrase (" + how + "): " + text);
    end();
    listener.onWake();
  }

  private final RecognitionListener voskListener =
      new RecognitionListener() {
        @Override
        public void onPartialResult(String json) {
          String text = WakePhrase.textOf(json);
          if (WakePhrase.isWake(text)) {
            heard("partial", text);
          }
        }

        @Override
        public void onResult(String json) {
          String text = WakePhrase.textOf(json);
          if (!text.isEmpty() && !text.equals("[unk]")) {
            Log.d(TAG, "Heard " + json.replaceAll("\\s+", " "));
          }
          if (WakePhrase.isConfidentWake(json)) {
            heard("final", text);
          }
        }

        @Override
        public void onFinalResult(String json) {}

        @Override
        public void onError(Exception e) {
          Log.w(TAG, "Listener error: " + e);
          end();
          if (wanted) {
            start();
          }
        }

        @Override
        public void onTimeout() {}
      };
}
