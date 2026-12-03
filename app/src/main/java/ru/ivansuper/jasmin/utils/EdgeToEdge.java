package ru.ivansuper.jasmin.utils;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.Application;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;

/**
 * Android 15+ (target 35) draws every activity under the status and navigation bars, and from
 * Android 16 an app can no longer opt out; adjustResize no longer shrinks the window for the
 * keyboard either. The legacy layouts expect neither, so each activity's content is padded by
 * the bars, the display cutout and the keyboard, which gives the old look back.
 */
public final class EdgeToEdge {
    private EdgeToEdge() {}

    public static void install(Application app) {
        if (Build.VERSION.SDK_INT >= 35) {
            Api35.install(app);
        }
    }

    @TargetApi(35)
    private static final class Api35 {
        static void install(Application app) {
            app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityPostCreated(Activity activity, Bundle savedInstanceState) {
                    pad(activity);
                }

                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                }

                @Override
                public void onActivityStarted(Activity activity) {
                }

                @Override
                public void onActivityResumed(Activity activity) {
                }

                @Override
                public void onActivityPaused(Activity activity) {
                }

                @Override
                public void onActivityStopped(Activity activity) {
                }

                @Override
                public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                }
            });
        }

        static void pad(Activity activity) {
            View content = activity.findViewById(android.R.id.content);
            if (content == null) {
                return;
            }
            // replaces SystemBarUtils' listener, which knew only the top and bottom bars
            content.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    android.graphics.Insets bars = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                    v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                    return WindowInsets.CONSUMED;
                }
            });
            content.requestApplyInsets();
        }
    }
}
