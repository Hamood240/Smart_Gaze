/*
 * Based on Google Project Gameface (Apache 2.0).
 * Modified by the Smart Gaze team in 2026 (renamed, extended and commented).
 */
package com.smartgaze.app;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/*
 * [Urdu]
 * Tutorial ka hissa: phone ko stand par kaise rakhna hai.
 */
public class PhoneStandActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_phone_stand);
        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        findViewById(R.id.goHomeButton).setOnClickListener(v -> {

            Intent intent = new Intent(getBaseContext(), MainActivity.class);
            startActivity(intent);
            finish();

        });

        findViewById(R.id.backButton).setOnClickListener(v -> {

            Intent intent = new Intent(getBaseContext(), TutorialActivity.class);
            startActivity(intent);
            finish();

        });

    }
}
