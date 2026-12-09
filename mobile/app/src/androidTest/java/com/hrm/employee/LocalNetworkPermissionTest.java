package com.hrm.employee;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.UiAutomation;
import android.app.Instrumentation;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import android.widget.EditText;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
public class LocalNetworkPermissionTest {
    private void choosePermission(String buttonId) {
        UiAutomation automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        AccessibilityServiceInfo info = automation.getServiceInfo();
        info.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        automation.setServiceInfo(info);
        long deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if (root != null) {
                List<AccessibilityNodeInfo> buttons = root.findAccessibilityNodeInfosByViewId(
                        "com.android.permissioncontroller:id/" + buttonId);
                for (AccessibilityNodeInfo button : buttons) {
                    if (button.isVisibleToUser() && button.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                        return;
                }
            }
            SystemClock.sleep(100);
        }
        fail("Local network permission dialog did not offer " + buttonId);
    }

    private void waitForError(ActivityScenario<MainActivity> scenario, String expected) {
        long deadline = SystemClock.elapsedRealtime() + 20000;
        AtomicBoolean ready = new AtomicBoolean();
        while (SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(a -> {
                TextView error = a.findViewById(R.id.loginError);
                ready.set(error != null && error.getVisibility() == View.VISIBLE
                        && error.getText().toString().contains(expected));
            });
            if (ready.get()) return;
            SystemClock.sleep(100);
        }
        fail("Expected login error containing: " + expected);
    }

    @Test
    public void denialExplainsPermissionAndGrantResumesLogin() {
        assumeTrue(Build.VERSION.SDK_INT >= 37);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(context.getResources().getBoolean(R.bool.api_requires_local_network_permission));
        // Run on a fresh installation, or revoke the permission before starting instrumentation.
        assumeTrue(context.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")
                != PackageManager.PERMISSION_GRANTED);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(
                () -> ((HrmApplication) context.getApplicationContext()).clearSession());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                ((EditText) a.findViewById(R.id.loginUsername)).setText("android-permission-" + UUID.randomUUID());
                ((EditText) a.findViewById(R.id.loginPassword)).setText("invalid-test-only");
                a.findViewById(R.id.loginButton).performClick();
            });
            choosePermission("permission_deny_button");
            waitForError(scenario, "Cần cho phép truy cập mạng nội bộ");
            scenario.onActivity(a -> {
                assertTrue(a.findViewById(R.id.loginButton).isEnabled());
                a.findViewById(R.id.loginButton).performClick();
            });
            choosePermission("permission_allow_button");
            waitForError(scenario, "Tên đăng nhập hoặc mật khẩu không đúng");
            assertEquals(PackageManager.PERMISSION_GRANTED,
                    context.checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK"));
            scenario.onActivity(a -> assertTrue(a.findViewById(R.id.loginButton).isEnabled()));
        }
    }

    @Test
    public void employeeLoginReachesHome() {
        String username = InstrumentationRegistry.getArguments().getString("employeeUsername");
        String password = InstrumentationRegistry.getArguments().getString("employeePassword");
        assumeTrue(username != null && password != null);
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        instrumentation.runOnMainSync(() -> ((HrmApplication) context.getApplicationContext()).clearSession());
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(EmployeeActivity.class.getName(), null, false);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                ((EditText) a.findViewById(R.id.loginUsername)).setText(username);
                ((EditText) a.findViewById(R.id.loginPassword)).setText(password);
                a.findViewById(R.id.loginButton).performClick();
            });
            Activity home = instrumentation.waitForMonitorWithTimeout(monitor, 20000);
            assertNotNull("Employee login must open the home screen", home);
            HrmApplication session = (HrmApplication) context.getApplicationContext();
            assertNotNull(session.token());
            assertEquals("EMPLOYEE", session.profile().optString("role"));
            assertEquals(username, session.profile().optString("username"));
            instrumentation.runOnMainSync(home::finish);
        } finally {
            instrumentation.removeMonitor(monitor);
            instrumentation.runOnMainSync(() -> ((HrmApplication) context.getApplicationContext()).clearSession());
        }
    }
}
