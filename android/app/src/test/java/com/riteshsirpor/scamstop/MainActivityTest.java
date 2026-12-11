package com.riteshsirpor.scamstop;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.data.AppDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

    private Application app;

    private AppDatabase db;

    @Before
    public void setUp() {
        app = ApplicationProvider.getApplicationContext();
        db = TestDb.create();
        AppDatabase.setInstance(db);
    }

    @After
    public void tearDown() {
        AppDatabase.setInstance(null);
        db.close();
    }

    private MainActivity launch() {
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    private static String status(MainActivity activity) {
        TextView view = activity.findViewById(R.id.status);
        return view.getText().toString();
    }

    @Test
    public void asksForMissingPermissionsOnLaunch() {
        MainActivity activity = launch();
        assertArrayEquals(new String[]{Manifest.permission.RECEIVE_SMS,
                        Manifest.permission.POST_NOTIFICATIONS},
                shadowOf(activity).getLastRequestedPermission().requestedPermissions);
    }

    @Test
    public void doesNotAskWhenAlreadyGranted() {
        shadowOf(app).grantPermissions(
                Manifest.permission.RECEIVE_SMS, Manifest.permission.POST_NOTIFICATIONS);
        MainActivity activity = launch();

        assertNull(shadowOf(activity).getLastRequestedPermission());
        assertTrue(status(activity).startsWith("ScamStop is checking new messages."));
        assertEquals(View.GONE, activity.findViewById(R.id.open_settings).getVisibility());
    }

    @Test
    public void saysSoWhenSmsPermissionIsDenied() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        MainActivity activity = launch();

        assertTrue(status(activity).contains("cannot check incoming messages"));
        assertEquals(View.VISIBLE, activity.findViewById(R.id.open_settings).getVisibility());
    }

    @Test
    public void saysSoWhenNotificationsAreDenied() {
        shadowOf(app).grantPermissions(Manifest.permission.RECEIVE_SMS);
        MainActivity activity = launch();

        assertTrue(status(activity).contains("Scam warnings are off"));
        assertEquals(View.VISIBLE, activity.findViewById(R.id.open_settings).getVisibility());
    }

    @Test
    public void headerStacksWhenTheSystemFontIsVeryLarge() {
        LinearLayout normal = launch().findViewById(R.id.header);
        assertEquals(LinearLayout.HORIZONTAL, normal.getOrientation());

        RuntimeEnvironment.setFontScale(2.0f);
        LinearLayout large = launch().findViewById(R.id.header);
        assertEquals(LinearLayout.VERTICAL, large.getOrientation());
    }
}
