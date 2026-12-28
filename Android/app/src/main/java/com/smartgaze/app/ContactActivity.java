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
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import java.util.Map;

/*
 * [Urdu]
 * Contact screen: naam aur phone number save ya edit karo, aur SMS/call ki ijazat do.
 */
/** Contact settings: save or change the number the Action menu texts and calls. */
public class ContactActivity extends AppCompatActivity {
  private static final String[] PERMISSIONS = {
    Manifest.permission.SEND_SMS, Manifest.permission.CALL_PHONE
  };

  private EditText nameField;
  private EditText numberField;
  private TextView errorText;
  private TextView savedTitle;
  private TextView savedStatus;
  private View permissionsButton;
  private View removeButton;

  private final ActivityResultLauncher<String[]> permissionRequest =
      registerForActivityResult(
          new ActivityResultContracts.RequestMultiplePermissions(), this::onPermissionResult);

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_contact);
    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    getSupportActionBar().setTitle("Contact");

    nameField = findViewById(R.id.contactName);
    numberField = findViewById(R.id.contactNumber);
    errorText = findViewById(R.id.contactError);
    savedTitle = findViewById(R.id.contactSavedTitle);
    savedStatus = findViewById(R.id.contactSavedStatus);
    permissionsButton = findViewById(R.id.contactPermissions);
    removeButton = findViewById(R.id.contactRemove);

    nameField.setText(CaregiverContact.getName(this));
    numberField.setText(CaregiverContact.getNumber(this));

    findViewById(R.id.contactSave).setOnClickListener(v -> save());
    permissionsButton.setOnClickListener(v -> askPermissions());
    removeButton.setOnClickListener(
        v -> {
          CaregiverContact.clear(this);
          nameField.setText("");
          numberField.setText("");
          Toast.makeText(this, "Contact removed", Toast.LENGTH_SHORT).show();
          refresh();
        });
  }

  @Override
  protected void onResume() {
    super.onResume();
    // Permissions may have been changed in the phone's settings meanwhile.
    refresh();
  }

  @Override
  public boolean onSupportNavigateUp() {
    finish();
    return true;
  }

  // Form ka number check karke save karo.
  private void save() {
    String number = CaregiverContact.normalize(numberField.getText().toString());
    if (number == null) {
      errorText.setVisibility(View.VISIBLE);
      numberField.requestFocus();
      return;
    }
    errorText.setVisibility(View.GONE);
    CaregiverContact.save(this, nameField.getText().toString(), number);
    numberField.setText(number);
    hideKeyboard();
    Toast.makeText(this, "Contact saved", Toast.LENGTH_SHORT).show();
    refresh();
    if (!allGranted()) {
      askPermissions();
    }
  }

  // Screen par saved contact aur ijazat ki haalat dikhao.
  private void refresh() {
    boolean has = CaregiverContact.hasNumber(this);
    savedTitle.setText(has ? CaregiverContact.describe(this) : "No contact yet");
    boolean sms = CaregiverContact.canSendSms(this);
    boolean call = CaregiverContact.canCall(this);
    String status;
    if (!has) {
      status = "Messages and calls are off until you add one";
    } else if (sms && call) {
      status = "Ready: messages and calls go to this number";
    } else if (sms) {
      status = "Messages ready. Calls need permission";
    } else if (call) {
      status = "Calls ready. Messages need permission";
    } else {
      status = "Needs permission to send messages and call";
    }
    savedStatus.setText(status);
    permissionsButton.setVisibility(has && !(sms && call) ? View.VISIBLE : View.GONE);
    removeButton.setVisibility(has ? View.VISIBLE : View.GONE);
  }

  private boolean allGranted() {
    return CaregiverContact.canSendSms(this) && CaregiverContact.canCall(this);
  }

  // SMS aur call ki ijazat maango.
  private void askPermissions() {
    // Once refused for good, Android stops asking: send the user to the app's settings.
    boolean refusedForGood = false;
    for (String p : PERMISSIONS) {
      if (getSharedPreferences("SmartGazeContact", MODE_PRIVATE).getBoolean("asked_" + p, false)
          && !ActivityCompat.shouldShowRequestPermissionRationale(this, p)
          && !(p.equals(Manifest.permission.SEND_SMS)
              ? CaregiverContact.canSendSms(this)
              : CaregiverContact.canCall(this))) {
        refusedForGood = true;
      }
    }
    if (refusedForGood) {
      Toast.makeText(this, "Turn on SMS and Phone under Permissions", Toast.LENGTH_LONG).show();
      startActivity(
          new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
              .setData(Uri.fromParts("package", getPackageName(), null)));
      return;
    }
    permissionRequest.launch(PERMISSIONS);
  }

  private void onPermissionResult(Map<String, Boolean> result) {
    android.content.SharedPreferences.Editor edit =
        getSharedPreferences("SmartGazeContact", MODE_PRIVATE).edit();
    for (String p : PERMISSIONS) {
      edit.putBoolean("asked_" + p, true);
    }
    edit.apply();
    refresh();
  }

  private void hideKeyboard() {
    InputMethodManager imm = getSystemService(InputMethodManager.class);
    if (imm != null && getCurrentFocus() != null) {
      imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
    }
    numberField.clearFocus();
    nameField.clearFocus();
  }
}
