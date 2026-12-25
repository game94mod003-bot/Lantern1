package com.abulix.lixnet;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.VpnService;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.res.ResourcesCompat;

/** Main screen: VPN control, tunnel stats, and a compact settings menu. */
public class MainActivity extends Activity {
    private static final String PREFS = "lixnet_preferences";
    private static final String CHANNEL_ID = "lixnet_network_status";
    private static final String TELEGRAM_URL = "https://t.me/Abulixpanel";
    private static final int NOTIFICATION_ID = 4210;
    private static final int REQUEST_NOTIFICATIONS = 1801;
    private static final int REQUEST_VPN = 1900;

    private static final int INK = 0xFF07060C;
    private static final int TEXT = 0xFFF7F1E8;
    private static final int MUTED = 0xFFA3988C;
    private static final int GOLD = 0xFFE8B15A;
    private static final int MINT = 0xFF7DDEAE;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private android.content.SharedPreferences prefs;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean callbackRegistered = false;
    private TrafficMonitor traffic;
    private Typeface faceRegular;
    private Typeface faceMedium;
    private Typeface faceBold;

    private Button connectButton;
    private TextView vpnStatus;
    private TextView deviceText;
    private TextView statusText;
    private TextView networkText;
    private TextView downloadValue;
    private TextView uploadValue;
    private TextView downloadSpeed;
    private TextView uploadSpeed;
    private TextView monitorTitle;
    private TextView monitorSub;
    private PulseView pulseView;
    private LinearLayout root;

    private final Runnable vpnTask = new Runnable() {
        @Override public void run() { renderVpn(); handler.postDelayed(this, 1000); }
    };

    private final Runnable sampleTask = new Runnable() {
        @Override public void run() {
            if (!traffic.running()) return;
            sample();
            updateStats();
            handler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        traffic = new TrafficMonitor(prefs.getLong("monitored_rx", 0L), prefs.getLong("monitored_tx", 0L));
        loadFonts();
        createNotificationChannel();
        buildUi();
        processLaunchPrompts();
        updateNetworkInfo();
        updateStats();
        refreshMonitorRow();
    }

    @Override protected void onStart() {
        super.onStart();
        registerNetworkCallback();
        handler.post(vpnTask);
        if (traffic.running()) handler.post(sampleTask);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(sampleTask);
        handler.removeCallbacks(vpnTask);
        unregisterNetworkCallback();
        super.onStop();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        unregisterNetworkCallback();
        super.onDestroy();
    }

    private void loadFonts() {
        faceRegular = ResourcesCompat.getFont(this, R.font.vazirmatn_regular);
        faceMedium = ResourcesCompat.getFont(this, R.font.vazirmatn_medium);
        faceBold = ResourcesCompat.getFont(this, R.font.vazirmatn_bold);
        if (faceRegular == null) faceRegular = Typeface.SANS_SERIF;
        if (faceMedium == null) faceMedium = faceRegular;
        if (faceBold == null) faceBold = faceRegular;
    }

    private void buildUi() {
        Window w = getWindow();
        w.setStatusBarColor(INK);
        w.setNavigationBarColor(0xFF120E12);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF07060C, 0xFF100E16, 0xFF1A100E});
        scroll.setBackground(bg);
        scroll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(20), dp(16), dp(20), dp(28));
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView logo = text("LixNet", 28, TEXT, true);
        logo.setLetterSpacing(-0.02f);
        brand.addView(logo);
        View hair = new View(this);
        GradientDrawable hairBg = new GradientDrawable(
                GradientDrawable.Orientation.RIGHT_LEFT,
                new int[]{0x00E8B15A, 0xFFE8B15A});
        hairBg.setCornerRadius(dp(2));
        hair.setBackground(hairBg);
        LinearLayout.LayoutParams hairLp = new LinearLayout.LayoutParams(dp(42), dp(3));
        hairLp.topMargin = dp(6);
        brand.addView(hair, hairLp);
        TextView tag = text("ابولیکس", 12, GOLD, false);
        tag.setTypeface(faceMedium);
        LinearLayout.LayoutParams tagLp = matchWrap();
        tagLp.topMargin = dp(6);
        brand.addView(tag, tagLp);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mark = text("LX", 13, 0xFF1A1208, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(disc(GOLD));
        top.addView(mark, new LinearLayout.LayoutParams(dp(46), dp(46)));
        root.addView(top, matchWrap());

        LinearLayout hero = card();
        LinearLayout.LayoutParams heroLp = matchWrap();
        heroLp.topMargin = dp(22);
        root.addView(hero, heroLp);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(16), dp(18), dp(16), dp(16));

        statusText = text("قطع", 12, GOLD, false);
        statusText.setTypeface(faceMedium);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(dp(16), dp(6), dp(16), dp(6));
        statusText.setBackground(pill(0x22E8B15A));
        hero.addView(statusText, wrapCenter());

        pulseView = new PulseView(this);
        pulseView.setOnClickListener(v -> toggleVpn());
        LinearLayout.LayoutParams pulseLp = new LinearLayout.LayoutParams(dp(196), dp(196));
        pulseLp.topMargin = dp(6);
        pulseLp.gravity = Gravity.CENTER_HORIZONTAL;
        hero.addView(pulseView, pulseLp);

        vpnStatus = text("برای اتصال ضربه بزن", 17, TEXT, false);
        vpnStatus.setTypeface(faceMedium);
        vpnStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vsLp = matchWrap();
        vsLp.topMargin = dp(2);
        hero.addView(vpnStatus, vsLp);

        connectButton = new Button(this);
        stylePrimary(connectButton, true);
        connectButton.setText("اتصال");
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(-1, dp(52));
        cLp.topMargin = dp(16);
        hero.addView(connectButton, cLp);
        connectButton.setOnClickListener(v -> toggleVpn());

        deviceText = text("پایش گوشی خاموش است", 12, MUTED, false);
        deviceText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dLp = matchWrap();
        dLp.topMargin = dp(12);
        hero.addView(deviceText, dLp);

        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsLp = matchWrap();
        statsLp.topMargin = dp(14);
        root.addView(statsRow, statsLp);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
        half.setMarginEnd(dp(6));
        statsRow.addView(statCard(true), half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, -2, 1);
        half2.setMarginStart(dp(6));
        statsRow.addView(statCard(false), half2);

        LinearLayout menu = card();
        LinearLayout.LayoutParams menuLp = matchWrap();
        menuLp.topMargin = dp(14);
        root.addView(menu, menuLp);
        menu.setPadding(0, dp(6), 0, dp(6));

        TextView menuTitle = text("منو", 13, GOLD, false);
        menuTitle.setTypeface(faceMedium);
        LinearLayout.LayoutParams mt = matchWrap();
        mt.setMargins(dp(16), dp(10), dp(16), dp(4));
        menu.addView(menuTitle, mt);

        networkText = text("در حال بررسی شبکه…", 13, TEXT, false);
        menu.addView(infoRow(networkText));
        menu.addView(hairline());
        menu.addView(actionRow(R.drawable.ic_row_chart, "پایش مصرف گوشی", "خاموش است. جدا از ترافیک تونل", v -> toggleMonitoring()));
        menu.addView(hairline());
        menu.addView(actionRow(R.drawable.ic_row_reset, "صفر کردن آمار پایش", "فقط شمارندهٔ کل گوشی پاک می‌شود", v -> confirmReset()));
        menu.addView(hairline());
        menu.addView(actionRow(R.drawable.ic_row_send, "کانال ابولیکس", "نسخه‌ها و خبرها", v -> openTelegram()));
        menu.addView(hairline());
        menu.addView(actionRow(R.drawable.ic_row_info, "درباره و حریم خصوصی", "موتور متن‌باز Lantern", v -> showAbout()));

        TextView note = text("دانلود و آپلود فقط ترافیک همین تونل است، نه کل گوشی.", 12, MUTED, false);
        note.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams noteLp = matchWrap();
        noteLp.topMargin = dp(14);
        root.addView(note, noteLp);
    }

    private LinearLayout statCard(boolean download) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(rounded(0xF0121018, 0xFF1A1420, 20));
        View bar = new View(this);
        GradientDrawable barBg = new GradientDrawable(
                GradientDrawable.Orientation.RIGHT_LEFT,
                new int[]{download ? 0xFF7DDEAE : 0xFFE8B15A, 0x00FFFFFF});
        barBg.setCornerRadius(dp(2));
        bar.setBackground(barBg);
        c.addView(bar, new LinearLayout.LayoutParams(dp(28), dp(3)));
        TextView title = text(download ? "دانلود" : "آپلود", 13, download ? MINT : GOLD, false);
        title.setTypeface(faceMedium);
        LinearLayout.LayoutParams tl = matchWrap();
        tl.topMargin = dp(10);
        c.addView(title, tl);
        TextView value = text("۰ بایت", 18, TEXT, true);
        LinearLayout.LayoutParams vl = matchWrap();
        vl.topMargin = dp(8);
        c.addView(value, vl);
        TextView speed = text("۰ بایت بر ثانیه", 11, MUTED, false);
        LinearLayout.LayoutParams spl = matchWrap();
        spl.topMargin = dp(3);
        c.addView(speed, spl);
        TextView help = text(download ? "دادهٔ دریافتی از تونل" : "دادهٔ ارسالی از تونل", 11, 0xFF7E776C, false);
        LinearLayout.LayoutParams hl = matchWrap();
        hl.topMargin = dp(8);
        c.addView(help, hl);
        help.setOnClickListener(v -> showTrafficExplanation(download ? "دانلود" : "آپلود"));
        if (download) { downloadValue = value; downloadSpeed = speed; }
        else { uploadValue = value; uploadSpeed = speed; }
        return c;
    }

    private LinearLayout infoRow(TextView value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.addView(text("شبکهٔ دستگاه", 11, MUTED, false), matchWrap());
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(3);
        row.addView(value, lp);
        return row;
    }

    private LinearLayout actionRow(int icon, String title, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(11), dp(14), dp(11));
        row.setOnClickListener(click);
        row.setClickable(true);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        if (tv.resourceId != 0) row.setForeground(getDrawable(tv.resourceId));

        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(GOLD);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(36), dp(36));
        ip.setMarginEnd(dp(10));
        GradientDrawable bubble = disc(0x22E8B15A);
        iv.setBackground(bubble);
        iv.setPadding(dp(7), dp(7), dp(7), dp(7));
        row.addView(iv, ip);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 15, TEXT, false);
        t.setTypeface(faceMedium);
        col.addView(t, matchWrap());
        TextView s = text(sub, 12, MUTED, false);
        LinearLayout.LayoutParams sl = matchWrap();
        sl.topMargin = dp(2);
        col.addView(s, sl);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

        TextView chev = text("‹", 22, 0xFF6E675E, false);
        chev.setGravity(Gravity.CENTER);
        row.addView(chev, new LinearLayout.LayoutParams(dp(18), -2));

        if (icon == R.drawable.ic_row_chart) {
            monitorTitle = t;
            monitorSub = s;
        }
        return row;
    }

    private View hairline() {
        View v = new View(this);
        v.setBackgroundColor(0x14F7F1E8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        lp.setMarginStart(dp(58));
        v.setLayoutParams(lp);
        return v;
    }

    private void refreshMonitorRow() {
        if (monitorTitle == null) return;
        boolean on = traffic.running();
        monitorTitle.setText(on ? "توقف پایش گوشی" : "پایش مصرف گوشی");
        monitorTitle.setTextColor(on ? MINT : TEXT);
        monitorSub.setText(on ? "در حال شمارش مصرف کل دستگاه" : "خاموش است. جدا از ترافیک تونل");
    }

    private void toggleMonitoring() {
        if (traffic.running()) {
            sample();
            traffic.stop();
            handler.removeCallbacks(sampleTask);
        } else {
            long r = TrafficStats.getTotalRxBytes(), t = TrafficStats.getTotalTxBytes();
            if (r == TrafficStats.UNSUPPORTED || t == TrafficStats.UNSUPPORTED) {
                showDialog("آمار در دسترس نیست", "این دستگاه آمار ترافیک کل را ارائه نمی‌دهد.");
                return;
            }
            traffic.start(r, t, SystemClock.elapsedRealtime());
            requestNotificationPermissionIfNeeded();
            handler.postDelayed(sampleTask, 1000);
        }
        refreshMonitorRow();
        updateStats();
    }

    private void confirmReset() {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setMessage("آمار ذخیره‌شدهٔ پایش پاک شود؟")
                .setPositiveButton("بله", (d, which) -> { traffic.reset(); save(); updateStats(); })
                .setNegativeButton("خیر", null);
        showBuilt(b);
    }

    private void sample() {
        traffic.sample(TrafficStats.getTotalRxBytes(), TrafficStats.getTotalTxBytes(), SystemClock.elapsedRealtime());
        save();
    }

    private void save() {
        prefs.edit().putLong("monitored_rx", traffic.rx()).putLong("monitored_tx", traffic.tx()).apply();
    }

    private void updateStats() {
        if (deviceText == null) return;
        if (!traffic.running() && traffic.rx() == 0L && traffic.tx() == 0L) {
            deviceText.setText("پایش گوشی خاموش است");
            return;
        }
        String prefix = traffic.running() ? "کل گوشی  " : "کل گوشی، متوقف  ";
        deviceText.setText(prefix + "↓ " + TrafficFormatter.bytes(traffic.rx()) + "    ↑ " + TrafficFormatter.bytes(traffic.tx()));
    }

    private void toggleVpn() {
        if (VpnState.state != VpnState.OFF) {
            startService(new Intent(this, LixVpnService.class).setAction(LixVpnService.STOP));
            return;
        }
        requestNotificationPermissionIfNeeded();
        Intent consent = VpnService.prepare(this);
        if (consent != null) startActivityForResult(consent, REQUEST_VPN);
        else startVpn();
    }

    private void startVpn() {
        startForegroundService(new Intent(this, LixVpnService.class).setAction(LixVpnService.START));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQUEST_VPN) return;
        if (result == RESULT_OK) startVpn();
        else showDialog("اجازهٔ VPN داده نشد", "بدون این اجازه اتصال ممکن نیست.");
    }

    private void renderVpn() {
        int st = VpnState.state;
        boolean connected = st == VpnState.CONNECTED;
        boolean busy = st == VpnState.CONNECTING || st == VpnState.STOPPING;
        String tag = VpnState.server == null ? "" : VpnState.server.trim();
        String headline;
        if (connected) {
            headline = tag.isEmpty() || "auto".equalsIgnoreCase(tag)
                    ? "تونل لنترن برقرار است"
                    : "متصل  ·  " + tag;
        } else if (st == VpnState.CONNECTING) {
            headline = "در حال ساخت تونل لنترن…";
        } else if (st == VpnState.STOPPING) {
            headline = "در حال بستن تونل…";
        } else if (VpnState.error == null || VpnState.error.isEmpty()) {
            headline = "برای اتصال ضربه بزن";
        } else {
            headline = VpnState.error;
        }
        vpnStatus.setText(headline);
        vpnStatus.setTextColor(connected ? MINT : TEXT);
        vpnStatus.setTextSize(connected || VpnState.error == null || VpnState.error.isEmpty() ? 17 : 14);
        statusText.setText(connected ? "متصل" : busy ? "صبر کنید" : "قطع");
        statusText.setTextColor(connected ? MINT : GOLD);
        statusText.setBackground(pill(connected ? 0x227DDEAE : 0x22E8B15A));
        connectButton.setText(st == VpnState.OFF ? "اتصال" : "قطع اتصال");
        stylePrimary(connectButton, st == VpnState.OFF);
        downloadValue.setText(TrafficFormatter.bytes(VpnState.rx));
        uploadValue.setText(TrafficFormatter.bytes(VpnState.tx));
        downloadSpeed.setText(TrafficFormatter.speed(VpnState.rxSpeed));
        uploadSpeed.setText(TrafficFormatter.speed(VpnState.txSpeed));
        pulseView.setMode(st);
    }

    private void updateNetworkInfo() {
        if (connectivityManager == null || networkText == null) return;
        Network active = connectivityManager.getActiveNetwork();
        if (active == null) {
            networkText.setText("اینترنت در دسترس نیست");
            return;
        }
        NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(active);
        if (caps == null) { networkText.setText("وضعیت شبکه مشخص نیست"); return; }
        String type = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "وای‌فای" :
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "داده همراه" :
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "اترنت" : "شبکه دیگر";
        boolean validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        networkText.setText(type + (validated ? "  ·  اینترنت تأییدشده" : "  ·  بدون تأیید اینترنت"));
    }

    private void registerNetworkCallback() {
        if (callbackRegistered || connectivityManager == null) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                runOnUiThread(() -> {
                    updateNetworkInfo();
                    if (traffic.running()) showNetworkNotification("اتصال شبکه برقرار شد", "اینترنت دوباره در دسترس قرار گرفت.");
                });
            }
            @Override public void onLost(Network network) {
                runOnUiThread(() -> {
                    updateNetworkInfo();
                    if (traffic.running()) showNetworkNotification("اتصال شبکه قطع شد", "اتصال اینترنت دستگاه از دسترس خارج شد.");
                });
            }
            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                runOnUiThread(MainActivity.this::updateNetworkInfo);
            }
        };
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback);
            callbackRegistered = true;
        } catch (RuntimeException ignored) {
            networkCallback = null;
        }
    }

    private void unregisterNetworkCallback() {
        if (!callbackRegistered || connectivityManager == null || networkCallback == null) return;
        try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (RuntimeException ignored) { }
        callbackRegistered = false; networkCallback = null;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS && (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED)) {
            Toast.makeText(this, "اعلان‌ها خاموش هستند؛ وضعیت داخل برنامه دیده می‌شود.", Toast.LENGTH_LONG).show();
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription(getString(R.string.channel_description));
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private void showNetworkNotification(String title, String body) {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        builder.setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(pi).setAutoCancel(true);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIFICATION_ID, builder.build());
    }

    private void processLaunchPrompts() {
        int launches = prefs.getInt("launch_count", 0) + 1;
        prefs.edit().putInt("launch_count", launches).apply();
        boolean introShown = prefs.getBoolean("channel_intro_shown", false);
        if (!introShown) {
            prefs.edit().putBoolean("channel_intro_shown", true).apply();
            root.postDelayed(this::showFirstLaunchIntro, 500);
        } else if (launches > 1 && (launches - 1) % 5 == 0) {
            root.postDelayed(this::showChannelReminder, 700);
        }
    }

    private void showFirstLaunchIntro() {
        showBuilt(new AlertDialog.Builder(this)
                .setTitle("به LixNet خوش آمدی")
                .setMessage("برای خبرهای برنامه و نسخه‌های تازه می‌توانی کانال Abulix را ببینی. عضویت اختیاری است.")
                .setPositiveButton("رفتن به کانال", (d, w) -> openTelegram())
                .setNegativeButton("ادامه", (d, w) -> d.dismiss())
                .setCancelable(false));
    }

    private void showChannelReminder() {
        showBuilt(new AlertDialog.Builder(this)
                .setTitle("نسخه‌های تازهٔ LixNet")
                .setMessage("برای اطلاع از نسخه‌های جدید به کانال تلگرامی Abulix سر بزن.")
                .setPositiveButton("باز کردن کانال", (d, w) -> openTelegram())
                .setNegativeButton("بعداً", (d, w) -> d.dismiss()));
    }

    private void openTelegram() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL))); }
        catch (Exception e) { Toast.makeText(this, "باز کردن لینک ممکن نشد.", Toast.LENGTH_SHORT).show(); }
    }

    private void showTrafficExplanation(String which) {
        String msg = which.equals("دانلود")
                ? "دانلود یعنی اطلاعاتی که از تونل دریافت می‌شود؛ مثل باز کردن سایت یا گرفتن فایل."
                : "آپلود یعنی اطلاعاتی که از تونل فرستاده می‌شود؛ مثل پیام یا بارگذاری فایل.";
        showDialog(which + " یعنی چه؟", msg);
    }

    private void showAbout() {
        showDialog("دربارهٔ LixNet",
                "LixNet یک VPN مستقل بر پایهٔ موتور متن‌باز Lantern (مجوز GPL-3.0) است و وابسته به تیم Lantern نیست. ترافیک از سرورهای Lantern می‌گذرد.\n\nفونت رابط: Vazirmatn\nبرند: Abulix");
    }

    private void showDialog(String title, String message) {
        showBuilt(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("متوجه شدم", (d, w) -> d.dismiss()));
    }

    private void showBuilt(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        dialog.setOnShowListener(d -> paintTree(dialog.getWindow() == null ? null : dialog.getWindow().getDecorView()));
        paintTree(dialog.getWindow() == null ? null : dialog.getWindow().getDecorView());
    }

    private void paintTree(View v) {
        if (v == null) return;
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTypeface(t.getTypeface() != null && t.getTypeface().isBold() ? faceBold : faceRegular);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) paintTree(g.getChildAt(i));
        }
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(rounded(0xF014121C, 0xFF17141F, 24));
        return l;
    }

    private void stylePrimary(Button b, boolean connect) {
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(faceMedium);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setElevation(0);
        if (connect) {
            b.setTextColor(0xFF1A1208);
            b.setBackground(rounded(0xFFF6D7A4, 0xFFC4843A, 18));
        } else {
            b.setTextColor(TEXT);
            b.setBackground(rounded(0xFF2A221C, 0xFF3A2A22, 18));
        }
    }

    private GradientDrawable pill(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(999));
        return d;
    }

    private GradientDrawable disc(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    private GradientDrawable rounded(int c1, int c2, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        d.setCornerRadius(dp(radius));
        d.setStroke(Math.max(1, dp(1)), 0x22E8B15A);
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTypeface(bold ? faceBold : faceRegular);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        return t;
    }

    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }

    private LinearLayout.LayoutParams wrapCenter() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.gravity = Gravity.CENTER;
        return p;
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private final class PulseView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        private int mode = VpnState.OFF;
        private float phase = 0f;
        private final Runnable animate = new Runnable() {
            @Override public void run() {
                if (mode == VpnState.OFF) return;
                phase += mode == VpnState.CONNECTING || mode == VpnState.STOPPING ? 0.018f : 0.008f;
                if (phase > 1f) phase -= 1f;
                invalidate();
                postDelayed(this, 32);
            }
        };

        PulseView(Context context) {
            super(context);
            setClickable(true);
        }

        void setMode(int next) {
            if (mode == next) { invalidate(); return; }
            mode = next;
            removeCallbacks(animate);
            if (mode != VpnState.OFF && ValueAnimator.areAnimatorsEnabled()) post(animate);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float base = Math.min(getWidth(), getHeight()) * 0.33f;
            boolean on = mode == VpnState.CONNECTED;
            boolean busy = mode == VpnState.CONNECTING || mode == VpnState.STOPPING;
            int accent = on ? MINT : GOLD;

            paint.setShader(new RadialGradient(cx, cy, base * 2.15f,
                    new int[]{on ? 0x557DDEAE : (busy ? 0x66E8B15A : 0x28E8B15A), 0x0007060C},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, base * 2.05f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.3f));
            for (int i = 0; i < 3; i++) {
                float k = (busy || on) ? (phase + i * 0.33f) % 1f : 0.18f + i * 0.16f;
                int alpha = (busy || on) ? (int) (120 * (1f - k)) : 32;
                paint.setColor((alpha << 24) | (accent & 0x00FFFFFF));
                canvas.drawCircle(cx, cy, base * (1.02f + k * 0.9f), paint);
            }

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(cx, cy - base * 0.28f, base,
                    new int[]{0xFF322A22, 0xFF100E14}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, base * 0.9f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(dp(3f));
            paint.setColor(accent);
            float ring = base * 0.9f;
            arc.set(cx - ring, cy - ring, cx + ring, cy + ring);
            if (busy) {
                canvas.drawArc(arc, phase * 360f, 92f, false, paint);
            } else {
                paint.setAlpha(on ? 230 : 80);
                canvas.drawCircle(cx, cy, ring, paint);
                paint.setAlpha(255);
            }

            paint.setStrokeWidth(dp(2.7f));
            paint.setColor(accent);
            float r = base * 0.32f;
            arc.set(cx - r, cy - r + dp(3), cx + r, cy + r + dp(3));
            canvas.drawArc(arc, 135, 270, false, paint);
            canvas.drawLine(cx, cy - r - dp(2), cx, cy - dp(1), paint);
        }
    }
}
