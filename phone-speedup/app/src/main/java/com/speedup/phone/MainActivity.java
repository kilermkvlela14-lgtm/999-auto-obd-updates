package com.speedup.phone;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private static final int SHIZUKU_REQUEST = 7;
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final int GREEN = 0xFF00E08A;
    private static final int BG = 0xFF0F1115;
    private static final int CARD = 0xFF1A1D24;
    private static final int MUTED = 0xFF9AA3B2;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService bg = Executors.newSingleThreadExecutor();
    private final ArrayDeque<Runnable> steps = new ArrayDeque<>();

    private SharedPreferences prefs;
    private TextView status, turboState;
    private Button turboSetup, startBtn;
    private LinearLayout log;
    private ScrollView logScroll;

    private boolean running, waitingForReturn, startAfterPermission, turbo;
    private long freedBytes;
    private int appsRemoved;

    private final Shizuku.OnBinderReceivedListener binderReceived = () -> ui.post(this::refreshTurbo);
    private final Shizuku.OnBinderDeadListener binderDead = () -> ui.post(this::refreshTurbo);
    private final Shizuku.OnRequestPermissionResultListener permissionResult = (code, result) ->
            ui.post(() -> {
                refreshTurbo();
                if (startAfterPermission) {
                    startAfterPermission = false;
                    beginRun();
                }
            });

    // ------------------------------------------------------------------ UI

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("speedup", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        buildUi();
        Shizuku.addBinderReceivedListenerSticky(binderReceived);
        Shizuku.addBinderDeadListener(binderDead);
        Shizuku.addRequestPermissionResultListener(permissionResult);
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceived);
        Shizuku.removeBinderDeadListener(binderDead);
        Shizuku.removeRequestPermissionResultListener(permissionResult);
        bg.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTurbo();
        if (waitingForReturn) {
            waitingForReturn = false;
            ui.postDelayed(this::next, 500);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(24), dp(20), dp(12));

        root.addView(text("Speed Up", 30, Color.WHITE, true));
        TextView device = text(Build.MANUFACTURER.toUpperCase() + " " + Build.MODEL
                + " · Android " + Build.VERSION.RELEASE, 13, MUTED, false);
        root.addView(device);

        // Turbo card
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(rounded(CARD, 14));
        card.setPadding(dp(16), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(18);
        turboState = text("", 15, Color.WHITE, true);
        card.addView(turboState, new LinearLayout.LayoutParams(0, -2, 1));
        turboSetup = new Button(this);
        turboSetup.setText("Set up");
        turboSetup.setAllCaps(false);
        turboSetup.setTextColor(BG);
        turboSetup.setBackground(rounded(GREEN, 10));
        turboSetup.setOnClickListener(v -> showTurboSetup());
        card.addView(turboSetup, new LinearLayout.LayoutParams(dp(96), dp(40)));
        root.addView(card, cardLp);

        // Start button
        startBtn = new Button(this);
        startBtn.setText("START");
        startBtn.setTextSize(30);
        startBtn.setTypeface(Typeface.DEFAULT_BOLD);
        startBtn.setTextColor(BG);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(GREEN);
        startBtn.setBackground(circle);
        startBtn.setOnClickListener(v -> onStartPressed());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(dp(200), dp(200));
        btnLp.gravity = Gravity.CENTER_HORIZONTAL;
        btnLp.topMargin = dp(28);
        root.addView(startBtn, btnLp);

        status = text("Tap START to speed up your phone.", 16, Color.WHITE, false);
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(-1, -2);
        stLp.topMargin = dp(20);
        root.addView(status, stLp);

        logScroll = new ScrollView(this);
        log = new LinearLayout(this);
        log.setOrientation(LinearLayout.VERTICAL);
        log.setPadding(0, dp(8), 0, dp(8));
        logScroll.addView(log);
        root.addView(logScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView undo = text("Undo changes", 14, MUTED, false);
        undo.setGravity(Gravity.CENTER);
        undo.setPadding(0, dp(10), 0, dp(6));
        undo.setOnClickListener(v -> showUndo());
        root.addView(undo, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
    }

    private TextView logLine(String s, int color) {
        TextView t = text(s, 15, color, false);
        t.setPadding(0, dp(5), 0, dp(5));
        log.addView(t);
        logScroll.post(() -> logScroll.fullScroll(View.FOCUS_DOWN));
        return t;
    }

    // -------------------------------------------------------------- Turbo

    private boolean shizukuRunning() {
        try {
            return Shizuku.pingBinder() && !Shizuku.isPreV11();
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean turboReady() {
        try {
            return shizukuRunning()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    private void refreshTurbo() {
        if (turboReady()) {
            turboState.setText("⚡ Turbo mode: ON");
            turboState.setTextColor(GREEN);
            turboSetup.setVisibility(View.GONE);
        } else if (shizukuRunning()) {
            turboState.setText("Turbo mode: ready (tap START, then Allow)");
            turboState.setTextColor(Color.WHITE);
            turboSetup.setVisibility(View.GONE);
        } else {
            turboState.setText("Turbo mode: OFF");
            turboState.setTextColor(Color.WHITE);
            turboSetup.setVisibility(View.VISIBLE);
        }
    }

    private boolean installed(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void showTurboSetup() {
        boolean have = installed(SHIZUKU_PKG);
        String msg = "Turbo mode lets Speed Up do everything automatically: remove Samsung "
                + "bloatware, turn off animations, clear every app's cache and re-optimize "
                + "all apps. It uses the free app Shizuku. One-time setup, no computer:\n\n"
                + "1. Install Shizuku (button below).\n\n"
                + "2. Turn on Developer options: Settings → About phone → Software "
                + "information → tap \"Build number\" 7 times.\n\n"
                + "3. Connect to Wi-Fi.\n\n"
                + "4. Open Shizuku → under \"Start via Wireless debugging\" tap Pairing and "
                + "follow its steps (you type a code into a notification).\n\n"
                + "5. In Shizuku tap Start.\n\n"
                + "6. Come back here, tap START, then tap Allow.\n\n"
                + "After the phone restarts, open Shizuku and tap Start again.";
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Set up Turbo mode")
                .setMessage(msg)
                .setNegativeButton("Close", null)
                .setNeutralButton("Developer options", (d, w) ->
                        tryStart(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)));
        if (have) {
            b.setPositiveButton("Open Shizuku", (d, w) ->
                    tryStart(getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG)));
        } else {
            b.setPositiveButton("Get Shizuku", (d, w) -> {
                if (!tryStart(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("market://details?id=" + SHIZUKU_PKG)))) {
                    tryStart(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://play.google.com/store/apps/details?id=" + SHIZUKU_PKG)));
                }
            });
        }
        b.show();
    }

    private boolean tryStart(Intent i) {
        if (i == null) return false;
        try {
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- Run

    private void onStartPressed() {
        if (running) return;
        if (shizukuRunning() && !turboReady()) {
            startAfterPermission = true;
            Shizuku.requestPermission(SHIZUKU_REQUEST);
            return;
        }
        if (!turboReady()) {
            new AlertDialog.Builder(this)
                    .setTitle("Turbo mode is off")
                    .setMessage("Basic mode will guide you through Android's own cleanup "
                            + "screens. For the biggest speed boost, set up Turbo mode first "
                            + "(about 5 minutes, one time).")
                    .setPositiveButton("Continue in Basic", (d, w) -> beginRun())
                    .setNegativeButton("Set up Turbo", (d, w) -> showTurboSetup())
                    .show();
            return;
        }
        beginRun();
    }

    private void beginRun() {
        running = true;
        turbo = turboReady();
        freedBytes = 0;
        appsRemoved = 0;
        log.removeAllViews();
        startBtn.setEnabled(false);
        startBtn.setText("…");
        steps.clear();

        if (turbo) {
            steps.add(this::stepGrantUsageAccess);
            steps.add(this::stepBloat);
            steps.add(this::stepAnimations);
            steps.add(this::stepUnusedApps);
            steps.add(this::stepCaches);
            steps.add(this::stepCloseBackground);
            steps.add(this::stepOptimizeApps);
            steps.add(this::stepSystemUpdate);
        } else {
            steps.add(this::stepAskUsageAccess);
            steps.add(this::stepUnusedApps);
            steps.add(this::stepDeviceCare);
            steps.add(this::stepStorage);
            steps.add(this::stepSystemUpdate);
        }
        steps.add(this::stepDone);
        next();
    }

    private void next() {
        Runnable r = steps.poll();
        if (r != null) r.run();
    }

    /** Runs work off the main thread, shows its result, then moves on. */
    private void work(String label, Callable<String> job) {
        status.setText(label + "…");
        TextView line = logLine("•  " + label + "…", MUTED);
        bg.execute(() -> {
            String result;
            boolean ok = true;
            try {
                result = job.call();
            } catch (Exception e) {
                ok = false;
                result = "failed";
            }
            final String r = result;
            final boolean good = ok;
            ui.post(() -> {
                line.setText((good ? "✓  " : "✗  ") + label + (r.isEmpty() ? "" : " — " + r));
                line.setTextColor(good ? Color.WHITE : 0xFFFF6B6B);
                next();
            });
        });
    }

    /** Opens another screen and continues when the user comes back. */
    private void openAndWait(Intent i, String label, String hint) {
        if (i != null) {
            try {
                logLine("✓  " + label, Color.WHITE);
                status.setText(hint);
                Toast.makeText(this, hint, Toast.LENGTH_LONG).show();
                waitingForReturn = true;
                startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                waitingForReturn = false;
                log.removeViewAt(log.getChildCount() - 1);
            }
        }
        logLine("–  " + label + " — not available on this phone", MUTED);
        next();
    }

    private static long freeSpace() {
        return new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes();
    }

    private String size(long bytes) {
        return Formatter.formatShortFileSize(this, Math.max(0, bytes));
    }

    // -------------------------------------------------------- Turbo steps

    private void stepGrantUsageAccess() {
        if (hasUsageAccess()) {
            next();
            return;
        }
        work("Allowing app-usage check",
                () -> Shell.run("appops set " + getPackageName() + " GET_USAGE_STATS allow").ok()
                        ? "" : "skipped");
    }

    private void stepBloat() {
        work("Removing bloatware", () -> {
            Set<String> present = new HashSet<>();
            for (String l : Shell.run("pm list packages").out.split("\n")) {
                present.add(l.replace("package:", "").trim());
            }
            Set<String> removed = new HashSet<>(prefs.getStringSet("removed", new HashSet<>()));
            int n = 0;
            for (String pkg : Bloat.PACKAGES) {
                if (!present.contains(pkg)) continue;
                if (Shell.run("pm uninstall -k --user 0 " + pkg).out.contains("Success")) {
                    removed.add(pkg);
                    n++;
                }
            }
            prefs.edit().putStringSet("removed", removed).apply();
            return n == 0 ? "already clean" : n + " apps removed";
        });
    }

    private void stepAnimations() {
        work("Turning off animations", () -> {
            Shell.run("settings put global window_animation_scale 0");
            Shell.run("settings put global transition_animation_scale 0");
            Shell.run("settings put global animator_duration_scale 0");
            return "";
        });
    }

    private void stepCaches() {
        work("Clearing all app caches", () -> {
            long before = freeSpace();
            Shell.run("pm trim-caches 999999999999999");
            long gained = freeSpace() - before;
            freedBytes += Math.max(0, gained);
            return size(gained) + " freed";
        });
    }

    private void stepCloseBackground() {
        work("Closing background apps", () -> {
            Shell.run("am kill-all");
            return "";
        });
    }

    private void stepOptimizeApps() {
        status.setText("Optimizing apps… this can take a few minutes. Keep this screen open.");
        work("Re-optimizing all apps (can take a few minutes)", () -> {
            Shell.Result r = Shell.run("cmd package bg-dexopt-job");
            return r.ok() ? "" : "skipped";
        });
    }

    // -------------------------------------------------------- Basic steps

    private void stepAskUsageAccess() {
        if (hasUsageAccess()) {
            next();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Find apps you never use")
                .setMessage("On the next screen, find Speed Up and turn on "
                        + "\"Allow usage tracking\", then come back.")
                .setCancelable(false)
                .setPositiveButton("OK", (d, w) -> openAndWait(
                        new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                        "Usage access", "Turn on Speed Up, then come back"))
                .setNegativeButton("Skip", (d, w) -> next())
                .show();
    }

    private void stepDeviceCare() {
        openAndWait(getPackageManager().getLaunchIntentForPackage("com.samsung.android.lool"),
                "Device care", "Tap \"Optimize now\", then come back");
    }

    private void stepStorage() {
        openAndWait(new Intent(StorageManager.ACTION_MANAGE_STORAGE),
                "Storage cleanup", "Delete files you don't need, then come back");
    }

    // ------------------------------------------------------- Shared steps

    private static final class Candidate {
        String pkg, label;
        long bytes;
        boolean never;
    }

    private boolean hasUsageAccess() {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        int mode = Build.VERSION.SDK_INT >= 29
                ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName())
                : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(), getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    private Set<String> protectedApps() {
        Set<String> keep = new HashSet<>();
        keep.add(getPackageName());
        keep.add(SHIZUKU_PKG);
        try {
            String ime = Settings.Secure.getString(getContentResolver(),
                    Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null) keep.add(ime.split("/")[0]);
        } catch (Exception ignored) { }
        try {
            ResolveInfo home = getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
            if (home != null) keep.add(home.activityInfo.packageName);
        } catch (Exception ignored) { }
        try {
            String sms = Telephony.Sms.getDefaultSmsPackage(this);
            if (sms != null) keep.add(sms);
        } catch (Exception ignored) { }
        try {
            String dialer = getSystemService(TelecomManager.class).getDefaultDialerPackage();
            if (dialer != null) keep.add(dialer);
        } catch (Exception ignored) { }
        return keep;
    }

    private List<Candidate> findUnusedApps() {
        PackageManager pm = getPackageManager();
        long now = System.currentTimeMillis();
        UsageStatsManager usm = getSystemService(UsageStatsManager.class);
        Map<String, UsageStats> usage = usm.queryAndAggregateUsageStats(now - 180 * DAY, now);
        StorageStatsManager ssm = getSystemService(StorageStatsManager.class);
        Set<String> keep = protectedApps();
        List<Candidate> list = new ArrayList<>();
        for (ApplicationInfo app : pm.getInstalledApplications(0)) {
            if ((app.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
            if (keep.contains(app.packageName)) continue;
            if (pm.getLaunchIntentForPackage(app.packageName) == null) continue;
            try {
                PackageInfo pi = pm.getPackageInfo(app.packageName, 0);
                if (now - pi.firstInstallTime < 30 * DAY) continue;
            } catch (PackageManager.NameNotFoundException e) {
                continue;
            }
            UsageStats u = usage.get(app.packageName);
            long last = u == null ? 0 : u.getLastTimeUsed();
            if (last > now - 30 * DAY) continue;
            Candidate c = new Candidate();
            c.pkg = app.packageName;
            c.label = String.valueOf(pm.getApplicationLabel(app));
            c.never = last <= 0;
            try {
                StorageStats s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT,
                        app.packageName, Process.myUserHandle());
                c.bytes = s.getAppBytes() + s.getDataBytes() + s.getCacheBytes();
            } catch (Exception ignored) { }
            list.add(c);
        }
        list.sort((a, b) -> Long.compare(b.bytes, a.bytes));
        return list;
    }

    private void stepUnusedApps() {
        if (!hasUsageAccess()) {
            logLine("–  Unused apps — skipped (usage access is off)", MUTED);
            next();
            return;
        }
        status.setText("Looking for apps you don't use…");
        bg.execute(() -> {
            List<Candidate> found;
            try {
                found = findUnusedApps();
            } catch (Exception e) {
                found = new ArrayList<>();
            }
            final List<Candidate> list = found;
            ui.post(() -> askToRemove(list));
        });
    }

    private void askToRemove(List<Candidate> list) {
        if (list.isEmpty()) {
            logLine("✓  Unused apps — none found", Color.WHITE);
            next();
            return;
        }
        String[] items = new String[list.size()];
        boolean[] checked = new boolean[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Candidate c = list.get(i);
            items[i] = c.label + "\n" + (c.bytes > 0 ? size(c.bytes) + " · " : "")
                    + (c.never ? "not opened in months" : "not opened in 30+ days");
            checked[i] = true;
        }
        new AlertDialog.Builder(this)
                .setTitle("Uninstall apps you don't use?")
                .setMultiChoiceItems(items, checked, (d, w, isChecked) -> checked[w] = isChecked)
                .setCancelable(false)
                .setPositiveButton("Uninstall checked", (d, w) -> {
                    List<Candidate> chosen = new ArrayList<>();
                    for (int i = 0; i < list.size(); i++) if (checked[i]) chosen.add(list.get(i));
                    removeApps(chosen);
                })
                .setNegativeButton("Keep all", (d, w) -> {
                    logLine("–  Unused apps — kept", MUTED);
                    next();
                })
                .show();
    }

    private void removeApps(List<Candidate> chosen) {
        if (chosen.isEmpty()) {
            next();
            return;
        }
        if (turbo) {
            work("Uninstalling " + chosen.size() + " unused apps", () -> {
                int n = 0;
                long bytes = 0;
                for (Candidate c : chosen) {
                    if (Shell.run("pm uninstall " + c.pkg).out.contains("Success")) {
                        n++;
                        bytes += c.bytes;
                    }
                }
                appsRemoved += n;
                freedBytes += bytes;
                return n + " removed, " + size(bytes) + " freed";
            });
        } else {
            // Android asks to confirm each one; queue them in front of the remaining steps.
            for (int i = chosen.size() - 1; i >= 0; i--) {
                Candidate c = chosen.get(i);
                steps.addFirst(() -> {
                    appsRemoved++;
                    freedBytes += c.bytes;
                    openAndWait(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + c.pkg)),
                            "Uninstall " + c.label, "Tap OK to uninstall " + c.label);
                });
            }
            next();
        }
    }

    private void stepSystemUpdate() {
        Intent upd = new Intent("android.settings.SYSTEM_UPDATE_SETTINGS");
        if (upd.resolveActivity(getPackageManager()) == null) {
            upd = new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS);
        }
        openAndWait(upd, "Software update check",
                "Install any update shown, then come back");
    }

    private void stepDone() {
        running = false;
        startBtn.setEnabled(true);
        startBtn.setText("START");
        StringBuilder s = new StringBuilder("Done! ");
        if (freedBytes > 0) s.append(size(freedBytes)).append(" freed. ");
        s.append("Restart your phone for the best result.");
        if (!turbo) s.append("\nSet up Turbo mode for a much bigger boost.");
        status.setText(s);
        logLine("✓  All done", GREEN);
    }

    // ---------------------------------------------------------------- Undo

    private void showUndo() {
        if (running) return;
        if (!turboReady()) {
            new AlertDialog.Builder(this)
                    .setTitle("Undo changes")
                    .setMessage("Undo needs Turbo mode to be on (open Shizuku and tap Start). "
                            + "Uninstalled apps you chose yourself can be installed again "
                            + "from the Play Store.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Undo changes?")
                .setMessage("This brings back the removed Samsung apps and turns animations "
                        + "back on.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Undo", (d, w) -> {
                    log.removeAllViews();
                    running = true;
                    steps.clear();
                    steps.add(() -> work("Restoring removed apps", () -> {
                        Set<String> removed = prefs.getStringSet("removed", new HashSet<>());
                        int n = 0;
                        for (String pkg : removed) {
                            if (Shell.run("cmd package install-existing " + pkg).ok()) n++;
                        }
                        prefs.edit().remove("removed").apply();
                        return n + " restored";
                    }));
                    steps.add(() -> work("Turning animations back on", () -> {
                        Shell.run("settings put global window_animation_scale 1");
                        Shell.run("settings put global transition_animation_scale 1");
                        Shell.run("settings put global animator_duration_scale 1");
                        return "";
                    }));
                    steps.add(() -> {
                        running = false;
                        status.setText("Changes undone.");
                    });
                    next();
                })
                .show();
    }
}
