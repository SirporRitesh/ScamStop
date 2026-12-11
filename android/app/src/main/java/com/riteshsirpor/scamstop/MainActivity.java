package com.riteshsirpor.scamstop;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private final ActivityResultLauncher<String[]> permissionRequest = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), results -> showStatus());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        findViewById(R.id.open_settings).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));
        if (savedInstanceState == null) {
            requestMissingPermissions();
        }
    }

    /** Also covers coming back from system settings. */
    @Override
    protected void onResume() {
        super.onResume();
        showStatus();
    }

    private void requestMissingPermissions() {
        List<String> missing = new ArrayList<>();
        if (!granted(Manifest.permission.RECEIVE_SMS)) {
            missing.add(Manifest.permission.RECEIVE_SMS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!missing.isEmpty()) {
            permissionRequest.launch(missing.toArray(new String[0]));
        }
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(this, permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void showStatus() {
        boolean sms = granted(Manifest.permission.RECEIVE_SMS);
        boolean notifications = NotificationManagerCompat.from(this).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || granted(Manifest.permission.POST_NOTIFICATIONS));
        int message = !sms ? R.string.status_no_sms
                : !notifications ? R.string.status_no_notifications
                : R.string.status_ready;
        ((TextView) findViewById(R.id.status)).setText(message);
        findViewById(R.id.open_settings)
                .setVisibility(sms && notifications ? View.GONE : View.VISIBLE);
    }
}
