package com.riteshsirpor.scamstop;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.ui.ConsolePanel;
import com.riteshsirpor.scamstop.ui.GuardianPanel;

import java.util.ArrayList;
import java.util.List;

/**
 * One screen, two views of the same Room data. Both stay inflated, so switching keeps
 * whatever was typed and loses nothing.
 */
public class MainActivity extends AppCompatActivity {

    private static final String STATE_CONSOLE = "console";

    private final ActivityResultLauncher<String[]> permissionRequest = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), results -> showStatus());

    private GuardianPanel guardian;
    private boolean console;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        console = savedInstanceState != null && savedInstanceState.getBoolean(STATE_CONSOLE);

        // Targeting Android 15+ draws under the system bars, so leave room for them.
        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        stackHeaderForHugeText();

        AppDatabase db = AppDatabase.get(this);
        guardian = new GuardianPanel(this, db);
        new ConsolePanel(this, db);

        findViewById(R.id.open_settings).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));
        findViewById(R.id.notif_enable).setOnClickListener(v -> openNotificationAccess());
        findViewById(R.id.mode_toggle).setOnClickListener(v -> {
            console = !console;
            showMode();
        });
        showMode();
        if (savedInstanceState == null) {
            requestMissingPermissions();
        }
    }

    /** At the largest system font the title and the toggle no longer fit side by side. */
    private void stackHeaderForHugeText() {
        if (getResources().getConfiguration().fontScale < 1.5f) {
            return;
        }
        LinearLayout header = findViewById(R.id.header);
        header.setOrientation(LinearLayout.VERTICAL);
        for (int id : new int[]{R.id.title, R.id.mode_toggle}) {
            LinearLayout.LayoutParams lp =
                    (LinearLayout.LayoutParams) findViewById(id).getLayoutParams();
            lp.width = LinearLayout.LayoutParams.MATCH_PARENT;
            lp.weight = 0;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_CONSOLE, console);
    }

    /** Also covers coming back from system settings. */
    @Override
    protected void onResume() {
        super.onResume();
        showStatus();
    }

    private void showMode() {
        findViewById(R.id.guardian_view).setVisibility(console ? View.GONE : View.VISIBLE);
        findViewById(R.id.console_view).setVisibility(console ? View.VISIBLE : View.GONE);

        int background = ContextCompat.getColor(this, console ? R.color.c_bg : R.color.g_bg);
        findViewById(R.id.root).setBackgroundColor(background);
        TextView title = findViewById(R.id.title);
        Button toggle = findViewById(R.id.mode_toggle);
        title.setTextColor(ContextCompat.getColor(this,
                console ? R.color.c_bright : R.color.g_text));
        toggle.setText(console ? R.string.mode_to_guardian : R.string.mode_to_console);
        if (console) {
            title.setTypeface(ResourcesCompat.getFont(this, R.font.jetbrains_mono));
            toggle.setTypeface(ResourcesCompat.getFont(this, R.font.jetbrains_mono));
            toggle.setBackgroundResource(R.drawable.btn_console);
            toggle.setTextColor(ContextCompat.getColor(this, R.color.c_bright));
        } else {
            title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            toggle.setTypeface(android.graphics.Typeface.DEFAULT);
            toggle.setBackgroundResource(R.drawable.btn_guardian);
            toggle.setTextColor(ContextCompat.getColor(this, R.color.g_on_primary));
        }
        var controller = WindowCompat.getInsetsController(getWindow(), findViewById(R.id.root));
        controller.setAppearanceLightStatusBars(!console);
        controller.setAppearanceLightNavigationBars(!console);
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
        boolean notifications = NotificationManagerCompat.from(this).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || granted(Manifest.permission.POST_NOTIFICATIONS));
        guardian.showStatus(granted(Manifest.permission.RECEIVE_SMS), notifications);

        boolean access = hasNotificationAccess();
        findViewById(R.id.notif_card).setVisibility(access ? View.GONE : View.VISIBLE);
        ((TextView) findViewById(R.id.notif_access))
                .setText(access ? R.string.c_notif_granted : R.string.c_notif_off);
    }

    /**
     * Read directly: NotificationManagerCompat caches the list and keeps reporting access
     * after the setting becomes empty.
     */
    private boolean hasNotificationAccess() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), "enabled_notification_listeners");
        if (enabled == null) {
            return false;
        }
        for (String name : enabled.split(":")) {
            ComponentName component = ComponentName.unflattenFromString(name);
            if (component != null && getPackageName().equals(component.getPackageName())) {
                return true;
            }
        }
        return false;
    }

    private void openNotificationAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (ActivityNotFoundException e) {
            // Some devices have no such screen; the feature is optional.
            Toast.makeText(this, R.string.notif_unavailable, Toast.LENGTH_LONG).show();
        }
    }
}
