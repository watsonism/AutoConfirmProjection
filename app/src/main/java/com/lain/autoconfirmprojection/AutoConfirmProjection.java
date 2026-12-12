package com.lain.autoconfirmprojection;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;

import java.lang.reflect.Method;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class AutoConfirmProjection implements IXposedHookLoadPackage {

    private static final String TAG = "AutoConfirmProj";
    private static final String TARGET_PKG = "com.microsoft.appmanager";
    private static final String SYSTEM_UI = "com.android.systemui";

    private static final String EXTRA_PACKAGE_NAME = "android.media.projection.EXTRA_PACKAGE_NAME";
    private static final String EXTRA_UID = "android.media.projection.EXTRA_UID";
    private static final String EXTRA_APP_TOKEN = "android.media.projection.EXTRA_APP_TOKEN";
    private static final String EXTRA_MEDIA_PROJECTION = "android.media.projection.EXTRA_MEDIA_PROJECTION";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!lpparam.packageName.equals(SYSTEM_UI)) return;

        XposedBridge.log(TAG + ": hooking " + SYSTEM_UI);

        try {
            Class<?> clazz = XposedHelpers.findClass(
                "com.oplus.systemui.media.BackStageMediaProjectionActivity",
                lpparam.classLoader
            );

            XposedHelpers.findAndHookMethod(clazz, "onCreate", Bundle.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        Activity activity = (Activity) param.thisObject;
                        Intent intent = activity.getIntent();

                        String pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME);
                        if (pkg == null || !pkg.equals(TARGET_PKG)) return;

                        XposedBridge.log(TAG + ": intercepting request from " + pkg);

                        boolean success = tryReflectionPath(activity, intent, pkg, lpparam.classLoader);

                        if (!success) {
                            XposedBridge.log(TAG + ": reflection failed, scheduling fallback click");
                            scheduleFallbackClick(activity);
                        }
                    }
                }
            );

        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook failed: " + t.getMessage());
        }
    }

    private boolean tryReflectionPath(Activity activity, Intent intent, String pkg, ClassLoader cl) {
        int uid = intent.getIntExtra(EXTRA_UID, -1);
        Object appToken = intent.getParcelableExtra(EXTRA_APP_TOKEN);

        if (uid < 0 || appToken == null) {
            XposedBridge.log(TAG + ": missing uid or appToken");
            return false;
        }

        try {
            MediaProjectionManager mpm = (MediaProjectionManager)
                activity.getSystemService(Context.MEDIA_PROJECTION_SERVICE);

            Method createProjection = null;
            for (Method m : mpm.getClass().getDeclaredMethods()) {
                if (m.getName().equals("createProjection")) {
                    createProjection = m;
                    break;
                }
            }

            if (createProjection == null) {
                XposedBridge.log(TAG + ": createProjection not found");
                return false;
            }

            createProjection.setAccessible(true);

            Object projection;
            try {
                Class<?> configClass = XposedHelpers.findClass(
                    "android.media.projection.MediaProjectionConfig", cl
                );
                Object config = XposedHelpers.callStaticMethod(
                    configClass, "createConfigForDefaultDisplay"
                );
                projection = createProjection.invoke(mpm, pkg, uid, appToken, config);
            } catch (Exception e) {
                projection = createProjection.invoke(mpm, pkg, uid, appToken);
            }

            if (projection == null) {
                XposedBridge.log(TAG + ": createProjection returned null");
                return false;
            }

            Object binder = XposedHelpers.callMethod(projection, "asBinder");

            Intent result = new Intent();
            result.putExtra(EXTRA_MEDIA_PROJECTION, (Parcelable) binder);

            activity.setResult(Activity.RESULT_OK, result);
            activity.finish();

            XposedBridge.log(TAG + ": auto-confirmed via reflection for " + pkg);
            return true;

        } catch (Exception e) {
            XposedBridge.log(TAG + ": reflection failed: " + e.getMessage());
            return false;
        }
    }

    private void scheduleFallbackClick(Activity activity) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                View decorView = activity.getWindow().getDecorView();

                View btn = decorView.findViewById(android.R.id.button1);
                if (btn != null && btn.isShown()) {
                    btn.performClick();
                    XposedBridge.log(TAG + ": fallback clicked android.R.id.button1");
                    return;
                }

                boolean clicked = clickByText(decorView);
                if (clicked) return;

                try {
                    Method getDialog = activity.getClass().getMethod("getDialog");
                    Object dialog = getDialog.invoke(activity);
                    if (dialog instanceof AlertDialog) {
                        AlertDialog ad = (AlertDialog) dialog;
                        Button positive = ad.getButton(AlertDialog.BUTTON_POSITIVE);
                        if (positive != null) {
                            positive.performClick();
                            XposedBridge.log(TAG + ": fallback clicked AlertDialog.BUTTON_POSITIVE");
                        }
                    }
                } catch (Exception ignored) {}

            } catch (Exception e) {
                XposedBridge.log(TAG + ": fallback click failed: " + e.getMessage());
            }
        }, 500);
    }

    private boolean clickByText(View view) {
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (clickByText(vg.getChildAt(i))) return true;
            }
        }

        if (view instanceof Button) {
            Button btn = (Button) view;
            String text = btn.getText().toString().trim();
            if (text.equalsIgnoreCase("Start now") ||
                text.equalsIgnoreCase("立即开始") ||
                text.equalsIgnoreCase("Start") ||
                text.equalsIgnoreCase("开始")) {
                if (btn.isShown()) {
                    btn.performClick();
                    XposedBridge.log(TAG + ": fallback clicked button: " + text);
                    return true;
                }
            }
        }

        return false;
    }
}
