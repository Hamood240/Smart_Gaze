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
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import java.util.Map;

/*
 * [Urdu]
 * Voice screen: mic aur contacts ki ijazat do, "Hey Smart Gaze" on/off karo, command ki
 * zubaan chuno (English, Urdu ya dono), aur dekho ke kya kya bol sakte ho.
 */
/** Voice assistant settings: microphone and contacts permissions, and example commands. */
public class VoiceActivity extends AppCompatActivity {
  private static final String[] PERMISSIONS = {
    Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS
  };
  private static final String PREFS = "SmartGazeVoice";

  private androidx.appcompat.widget.SwitchCompat wakeSwitch;
  private TextView statusTitle;
  private TextView status;
  private Button permissionsButton;

  private final ActivityResultLauncher<String[]> permissionRequest =
      registerForActivityResult(
          new ActivityResultContracts.RequestMultiplePermissions(), this::onPermissionResult);

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_voice);
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    getSupportActionBar().setTitle("Voice");
    statusTitle = findViewById(R.id.voiceStatusTitle);
    status = findViewById(R.id.voiceStatus);
    permissionsButton = findViewById(R.id.voicePermissions);
    permissionsButton.setOnClickListener(v -> askPermissions());

    // "Hey Smart Gaze" on/off.
    wakeSwitch = findViewById(R.id.voiceWakeSwitch);
    wakeSwitch.setChecked(VoiceAssistant.isOn(this));
    wakeSwitch.setOnCheckedChangeListener((button, on) -> {
      VoiceAssistant.setOn(this, on);
      if (on && !VoiceAssistant.micAllowed(this)) {
        askPermissions();
      }
    });

    // Command language.
    android.widget.RadioGroup language = findViewById(R.id.voiceLanguage);
    String lang = VoiceAssistant.language(this);
    language.check(
        VoiceAssistant.LANG_ENGLISH.equals(lang) ? R.id.voiceLangEnglish
            : VoiceAssistant.LANG_URDU.equals(lang) ? R.id.voiceLangUrdu
            : R.id.voiceLangAuto);
    language.setOnCheckedChangeListener((group, id) -> {
      String chosen = id == R.id.voiceLangEnglish ? VoiceAssistant.LANG_ENGLISH
          : id == R.id.voiceLangUrdu ? VoiceAssistant.LANG_URDU
          : VoiceAssistant.LANG_AUTO;
      getSharedPreferences(VoiceAssistant.PREFS, MODE_PRIVATE)
          .edit().putString(VoiceAssistant.KEY_LANGUAGE, chosen).apply();
    });
    checkUrdu(language);
  }

  // Phone ki speech service Urdu (Urdu huroof) samajhti hai? Na samjhe to "Urdu only" band.
  /** Greys out "Urdu only" when the phone's speech service can't recognise Urdu. */
  private void checkUrdu(android.widget.RadioGroup group) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        && android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
      checkUrduNow(group);
    }
  }

  @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.TIRAMISU)
  private void checkUrduNow(android.widget.RadioGroup group) {
    android.widget.RadioButton urdu = findViewById(R.id.voiceLangUrdu);
    android.speech.SpeechRecognizer recognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(this);
    Intent intent = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
    recognizer.checkRecognitionSupport(intent, getMainExecutor(),
        new android.speech.RecognitionSupportCallback() {
          @Override
          public void onSupportResult(android.speech.RecognitionSupport support) {
            java.util.List<String> all = new java.util.ArrayList<>();
            all.addAll(support.getInstalledOnDeviceLanguages());
            all.addAll(support.getOnlineLanguages());
            all.addAll(support.getSupportedOnDeviceLanguages());
            boolean hasUrdu = false;
            for (String l : all) {
              if (l.toLowerCase(java.util.Locale.ROOT).startsWith("ur")) {
                hasUrdu = true;
              }
            }
            android.util.Log.i("VoiceActivity", "Speech languages: " + all.size() + ", Urdu: " + hasUrdu);
            if (!hasUrdu) {
              markUrduMissing(group, urdu);
            }
            recognizer.destroy();
          }

          @Override
          public void onError(int error) {
            android.util.Log.i("VoiceActivity", "Language check failed: " + error);
            recognizer.destroy();
          }
        });
  }

  private void markUrduMissing(android.widget.RadioGroup group, android.widget.RadioButton urdu) {
    urdu.setEnabled(false);
    urdu.setText("Urdu only (اردو): this phone's speech service has no Urdu");
    if (group.getCheckedRadioButtonId() == R.id.voiceLangUrdu) {
      group.check(R.id.voiceLangAuto);
    }
  }

  // Service ko batao ke settings badal gayi hain (wake listener chalao ya roko).
  private void tellService() {
    sendBroadcast(new Intent(VoiceAssistant.SETTINGS_CHANGED).setPackage(getPackageName()));
  }

  @Override
  protected void onResume() {
    super.onResume();
    wakeSwitch.setChecked(VoiceAssistant.isOn(this)); // may have changed on the main screen
    refresh();
    tellService(); // the mic may have been allowed in the phone's settings meanwhile
  }

  @Override
  public boolean onSupportNavigateUp() {
    finish();
    return true;
  }

  // Screen par ijazat ki haalat dikhao.
  private void refresh() {
    boolean mic = VoiceAssistant.micAllowed(this);
    boolean contacts = VoiceActions.canReadContacts(this);
    statusTitle.setText(mic ? "Voice is ready" : "Microphone off");
    if (mic && contacts) {
      status.setText("Microphone and contacts allowed");
    } else if (mic) {
      status.setText("Allow contacts to call and text people by name");
    } else {
      status.setText("Voice needs the microphone");
    }
    permissionsButton.setVisibility(mic && contacts ? Button.GONE : Button.VISIBLE);
  }

  // Mic aur contacts ki ijazat maango; pehle mana ki ho to app ki settings kholo.
  private void askPermissions() {
    boolean refusedForGood = false;
    for (String p : PERMISSIONS) {
      boolean granted =
          p.equals(Manifest.permission.RECORD_AUDIO)
              ? VoiceAssistant.micAllowed(this)
              : VoiceActions.canReadContacts(this);
      if (!granted
          && getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("asked_" + p, false)
          && !ActivityCompat.shouldShowRequestPermissionRationale(this, p)) {
        refusedForGood = true;
      }
    }
    if (refusedForGood) {
      Toast.makeText(this, "Turn on Microphone and Contacts under Permissions", Toast.LENGTH_LONG).show();
      startActivity(
          new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
              .setData(Uri.fromParts("package", getPackageName(), null)));
      return;
    }
    permissionRequest.launch(PERMISSIONS);
  }

  private void onPermissionResult(Map<String, Boolean> result) {
    tellService();
    android.content.SharedPreferences.Editor edit = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
    for (String p : PERMISSIONS) {
      edit.putBoolean("asked_" + p, true);
    }
    edit.apply();
    refresh();
  }
}
