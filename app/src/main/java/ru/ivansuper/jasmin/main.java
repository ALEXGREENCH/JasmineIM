package ru.ivansuper.jasmin;

import android.Manifest;
import ru.ivansuper.jasmin.compat.AndroidCompat;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.os.Process;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;

import ru.ivansuper.jasmin.HistoryTools.ExportImportActivity;
import ru.ivansuper.jasmin.Service.EventTranslator;
import ru.ivansuper.jasmin.Service.jasminSvc;
import ru.ivansuper.jasmin.utils.SystemBarUtils;

/**
 * The main entry point of the application. This activity handles the initial setup,
 * permission checks, and service binding. It displays a splash screen during initialization
 * and then navigates to the appropriate next activity (either profile setup or contact list).
 */
public class main extends Activity implements Handler.Callback {

    private static final int RUNTIME_PERMISSIONS_REQUEST = 112;

    private final Handler handler = new Handler(this);
    private jasminSvc jasminService;
    private LinearLayout splashView;
    private ServiceConnection serviceConnection;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        resources.applyFontScale(this);
        getWindowManager().getDefaultDisplay().getMetrics(resources.dm);
        setContentView(R.layout.main);
        SystemBarUtils.setupTransparentBars(this);

        initializeViews();

        if (resources.service != null) {
            proceedToNextActivity();
            finish();
            return;
        }

        setupServiceConnection();
        checkPermissionsAndStartService();
    }

    private void initializeViews() {
        splashView = findViewById(R.id.splash);
        splashView.setVisibility(View.GONE);

        TextView purchasedText = findViewById(R.id.buyed);
        purchasedText.setText(resources.getString("s_app_bought"));

        TextView loadingText = findViewById(R.id.loading);
        loadingText.setText(resources.getString("s_app_loading"));
    }

    private void setupServiceConnection() {
        serviceConnection = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName componentName, IBinder binder) {
                jasminService = ((jasminSvc.itf) binder).getService();
                resources.service = jasminService;
                new SplashThread().start();
                unbindService(serviceConnection);
            }

            @Override
            public void onServiceDisconnected(ComponentName componentName) {
            }
        };
    }

    /**
     * Asks the runtime permissions the app uses, then starts the service whatever the answers: each
     * one only turns a feature off. Android 13+: notifications (without it the messages and the
     * service icon are not shown) and media for the file browser; READ_EXTERNAL_STORAGE is always
     * refused there, and the service used to wait for it, so the app hung on the splash.
     */
    private void checkPermissionsAndStartService() {
        if (Build.VERSION.SDK_INT >= 23) {
            java.util.ArrayList<String> wanted = new java.util.ArrayList<>();
            if (Build.VERSION.SDK_INT >= 33) {
                wanted.add("android.permission.POST_NOTIFICATIONS");
                wanted.add("android.permission.READ_MEDIA_IMAGES");
                wanted.add("android.permission.READ_MEDIA_VIDEO");
                wanted.add("android.permission.READ_MEDIA_AUDIO");
            } else {
                wanted.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
            wanted.add(Manifest.permission.READ_PHONE_STATE); // call state: quiet sounds during a call
            java.util.ArrayList<String> missing = new java.util.ArrayList<>();
            for (String permission : wanted) {
                if (AndroidCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                    missing.add(permission);
                }
            }
            if (!missing.isEmpty()) {
                AndroidCompat.requestPermissions(this, missing.toArray(new String[0]), RUNTIME_PERMISSIONS_REQUEST);
                return;
            }
        }
        startJasminService();
    }

    private void startJasminService() {
        Intent serviceIntent = new Intent(this, jasminSvc.class);

        AndroidCompat.startService(this, serviceIntent);

        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private void proceedToNextActivity() {
        File profilesFile = new File(resources.dataPath + "profiles.cfg");
        boolean needsProfileSetup = !profilesFile.exists() || profilesFile.length() <= 10;

        if (!profilesFile.exists()) {
            try {
                //noinspection ResultOfMethodCallIgnored
                profilesFile.createNewFile();
            } catch (IOException e) {
                //noinspection CallToPrintStackTrace
                e.printStackTrace();
            }
        }

        launchContactListActivity(needsProfileSetup);
        finish();
    }

    private void prepareProfiles() {
        if (resources.service.profiles == null) {
            resources.service.profiles = new ProfilesManager(resources.service);
            EventTranslator.sendProfilesList();
        }
    }

    private void launchContactListActivity(boolean needsProfileSetup) {
        Intent intent = new Intent(getIntent().getAction())
                .setClass(getApplicationContext(), ContactListActivity.class);

        if (needsProfileSetup) {
            intent.putExtra("no_profiles", true);
        }

        startActivity(intent);
    }

    @Override
    public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        if (android.os.Build.VERSION.SDK_INT < 5 && keyCode == android.view.KeyEvent.KEYCODE_BACK) {
            onBackPressed();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        // Disable back button during initialization
    }

    private class SplashThread extends Thread {
        @Override
        public void run() {
            if (jasminService.firstStart) {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY);
                jasminService.firstStart = false;
                handler.sendEmptyMessage(1);  // Show splash
                SmileysManager.preloadPack();
                prepareProfiles();
            }
            handler.sendEmptyMessage(0);  // Proceed to next activity
        }
    }

    @Override
    public boolean handleMessage(Message msg) {
        switch (msg.what) {
            case 0: // Hide loading and proceed
                dismissConversionDialog();
                proceedToNextActivity();
                break;
            case 1: // Show splash screen
                splashView.setVisibility(View.VISIBLE);
                splashView.bringToFront();
                break;
        }
        return true;
    }

    private void dismissConversionDialog() {
        if (ExportImportActivity.CONVERTING_DIALOG != null) {
            ExportImportActivity.CONVERTING_DIALOG.dismiss();
            ExportImportActivity.CONVERTING_DIALOG = null;
        }
    }

    /** @noinspection NullableProblems*/
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        // Activity's default callback is empty; invoking it would break Donut verification.
        if (requestCode == RUNTIME_PERMISSIONS_REQUEST) {
            startJasminService();
        }
    }
}
