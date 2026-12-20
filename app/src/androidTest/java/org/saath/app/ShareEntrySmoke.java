package org.saath.app;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Synthetic native ACTION_SEND smoke. Never enables or attempts microphone capture. */
final class ShareEntrySmoke {
    private ShareEntrySmoke() {}

    static void run(Instrumentation runner, boolean recreate) {
        Bundle output = new Bundle();
        Activity shared = null, clean = null;
        String stage = "microphone_denied";
        int result = Activity.RESULT_CANCELED;
        try {
            Context target = runner.getTargetContext();
            require(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_DENIED);
            stage = "share_result";
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "The library opens at ten tomorrow.");
            shared = launch(runner, target, send);
            Activity sharedView = shared;
            await(runner, () -> find(sharedView.getWindow().getDecorView(), "Check result") != null
                    && find(sharedView.getWindow().getDecorView(), "Done") != null);
            if (recreate) {
                stage = "recreate_share";
                shared = recreate(runner, sharedView);
                Activity restored = shared;
                await(runner, () -> {
                    View root = restored.getWindow().getDecorView();
                    return find(root, "This check wasn’t kept. Share the item again to recheck.") != null
                            && find(root, "Done") != null && find(root, "Check result") == null;
                });
            }
            stage = "done_finishes";
            Activity doneView = shared;
            onMain(runner, () -> require(find(doneView.getWindow().getDecorView(), "Done").performClick()));
            await(runner, doneView::isDestroyed);
            stage = "clean_relaunch";
            clean = launch(runner, target, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER));
            Activity cleanView = clean;
            await(runner, () -> find(cleanView.getWindow().getDecorView(), "Try a practice check") != null);
            onMain(runner, () -> {
                View root = cleanView.getWindow().getDecorView();
                require(find(root, "Check result") == null && find(root, "Done") == null);
                require(target.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_DENIED);
            });
            output.putString("share_entry_smoke", "passed");
            result = Activity.RESULT_OK;
        } catch (RuntimeException failure) {
            output.putString("failed_stage", stage);
            output.putString("error_type", failure.getClass().getSimpleName());
        } finally {
            Activity first = shared, second = clean;
            onMain(runner, () -> {
                if (first != null && !first.isFinishing()) first.finish();
                if (second != null && !second.isFinishing()) second.finish();
            });
            runner.finish(result, output);
        }
    }

    private static Activity recreate(Instrumentation runner, Activity original) {
        Application app = original.getApplication();
        AtomicReference<Activity> next = new AtomicReference<>();
        Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle state) {
                if (a != original && a instanceof MainActivity) next.set(a);
            }
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
            @Override public void onActivityDestroyed(Activity a) {}
        };
        try {
            onMain(runner, () -> {
                app.registerActivityLifecycleCallbacks(lifecycle);
                original.recreate();
            });
            await(runner, () -> original.isDestroyed() && next.get() != null);
            return next.get();
        } finally {
            onMain(runner, () -> app.unregisterActivityLifecycleCallbacks(lifecycle));
        }
    }

    private static Activity launch(Instrumentation runner, Context target, Intent intent) {
        intent.setClass(target, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return runner.startActivitySync(intent);
    }

    private static void await(Instrumentation runner, BooleanSupplier ready) {
        long deadline = SystemClock.uptimeMillis() + 90_000;
        do {
            AtomicBoolean observed = new AtomicBoolean();
            onMain(runner, () -> observed.set(ready.getAsBoolean()));
            if (observed.get()) return;
            SystemClock.sleep(200);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new IllegalStateException("UI state timed out");
    }

    private static void onMain(Instrumentation runner, Runnable job) {
        java.util.concurrent.atomic.AtomicReference<RuntimeException> failure =
                new java.util.concurrent.atomic.AtomicReference<>();
        runner.runOnMainSync(() -> {
            try { job.run(); } catch (RuntimeException problem) { failure.set(problem); }
        });
        if (failure.get() != null) throw failure.get();
    }

    private static void require(boolean condition) {
        if (!condition) throw new IllegalStateException("Smoke condition failed");
    }

    private static TextView find(View view, String label) {
        if (view instanceof TextView && label.contentEquals(((TextView) view).getText()))
            return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup children = (ViewGroup) view;
            for (int i = 0; i < children.getChildCount(); i++) {
                TextView match = find(children.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }
}
