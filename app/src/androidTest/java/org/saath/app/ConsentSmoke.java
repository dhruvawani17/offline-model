package org.saath.app;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;

final class ConsentSmoke {
    private ConsentSmoke() {}

    static void run(Instrumentation runner) {
        Context target = runner.getTargetContext();
        Activity screen = null;
        int result = Activity.RESULT_CANCELED;
        String stage = "microphone_denied";
        Bundle output = new Bundle();
        try {
            require(denied(target));
            require(android.os.Build.VERSION.SDK_INT >= 29);
            stage = "launcher";
            screen = runner.startActivitySync(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER).setClass(target, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Activity a = screen;
            AtomicBoolean opened = new AtomicBoolean();
            stage = "open_consent";
            runner.runOnMainSync(() -> {
                View root = a.getWindow().getDecorView();
                View label = findText(root, "Start speakerphone check\nManual microphone check · Experimental");
                if (label == null || findText(root, "Android may block the mic during calls. No alert does not mean safe.") == null) return;
                View action = label;
                while (!action.isClickable() && action.getParent() instanceof View) {
                    action = (View) action.getParent();
                }
                Rect visible = new Rect();
                if (!action.getGlobalVisibleRect(visible)
                        || visible.height() < 48 * target.getResources().getDisplayMetrics().density) {
                    action.requestRectangleOnScreen(new Rect(0, 0, action.getWidth(), action.getHeight()), true);
                }
                if (action.getGlobalVisibleRect(visible)
                        && visible.height() >= 48 * target.getResources().getDisplayMetrics().density) {
                    opened.set(action.performClick());
                }
            });
            require(opened.get());
            stage = "dialog_and_cancel";
            long deadline = SystemClock.uptimeMillis() + 60_000;
            boolean cancelled = false;
            do {
                AtomicBoolean tapped = new AtomicBoolean();
                runner.runOnMainSync(() -> {
                    for (View root : WindowInspector.getGlobalWindowViews()) {
                        TextView cancel = findText(root, "Cancel");
                        TextView start = findText(root, "Start microphone");
                        TextView disclosure = findText(root,
                                "Get everyone’s consent before starting. Switching apps or locking the phone stops this microphone check. Android may block it even on speakerphone. No alert does not mean the call is safe. Stop Saath when the call ends.");
                        Rect bounds = new Rect();
                        if (cancel != null && start != null && disclosure != null
                                && cancel.getGlobalVisibleRect(bounds) && start.getGlobalVisibleRect(bounds)) {
                            tapped.set(cancel.performClick());
                            break;
                        }
                    }
                });
                cancelled = tapped.get();
                if (cancelled) break;
                SystemClock.sleep(200);
            } while (SystemClock.uptimeMillis() < deadline);
            require(cancelled && denied(target));
            runner.waitForIdleSync();
            require(denied(target));
            output.putString("consent_smoke", "passed");
            output.putFloat("font_scale", target.getResources().getConfiguration().fontScale);
            result = Activity.RESULT_OK;
        } catch (RuntimeException failure) {
            output.putString("failed_stage", stage);
            output.putString("error_type", failure.getClass().getSimpleName());
        } finally {
            Activity a = screen;
            if (a != null) runner.runOnMainSync(a::finish);
            runner.finish(result, output);
        }
    }

    private static boolean denied(Context target) {
        return target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_DENIED;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText()))
            return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void require(boolean value) {
        if (!value) throw new IllegalStateException("Consent smoke condition failed");
    }
}
