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
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** Main screen: VPN control plus the device network monitor. */
public class MainActivity extends Activity {
    private static final String PREFS = "lixnet_preferences";
    private static final String CHANNEL_ID = "lixnet_network_status";
    private static final String TELEGRAM_URL = "https://t.me/Abulixpanel";
    private static final int NOTIFICATION_ID = 4210;
    private static final int REQUEST_NOTIFICATIONS = 1801;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private android.content.SharedPreferences prefs;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean callbackRegistered = false;
    private TrafficMonitor traffic;
    private static final int REQUEST_VPN = 1900;
    private Button connectButton;
    private TextView vpnStatus;
    private TextView deviceText;
    private final Runnable vpnTask = new Runnable() {
        @Override public void run() { renderVpn(); handler.postDelayed(this, 1000); }
    };

    private TextView statusText;
    private TextView networkText;
    private TextView downloadValue;
    private TextView uploadValue;
    private TextView downloadSpeed;
    private TextView uploadSpeed;
    private PulseView pulseView;
    private LinearLayout root;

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
        createNotificationChannel();
        buildUi();
        processLaunchPrompts();
        updateNetworkInfo();
        updateStats();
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

    private void buildUi() {
        Window w = getWindow();
        w.setStatusBarColor(0xFF09080D);
        w.setNavigationBarColor(0xFF09080D);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF09080D);
        scroll.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(22), dp(18), dp(22), dp(32));
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView logo = text("LixNet", 22, 0xFFF6F1E7, true);
        logo.setLetterSpacing(0.03f);
        brand.addView(logo);
        TextView tag = text("پروژهٔ ابولیکس", 11, 0xFFE7B15A, false);
        LinearLayout.LayoutParams tagLp = matchWrap();
        tagLp.topMargin = dp(2);
        brand.addView(tag, tagLp);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mark = text("LX", 12, 0xFF1A1408, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(disc(0xFFE7B15A));
        top.addView(mark, new LinearLayout.LayoutParams(dp(42), dp(42)));
        root.addView(top, matchWrap());

        TextView greeting = text("اینترنت، آرام و باز", 26, 0xFFF6F1E7, true);
        LinearLayout.LayoutParams greetLp = matchWrap();
        greetLp.topMargin = dp(26);
        root.addView(greeting, greetLp);
        TextView sub = text("یک ضربه برای تونل Lantern. آمار کارت‌ها فقط همین نشست است.", 13, 0xFFA39C90, false);
        sub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams subLp = matchWrap();
        subLp.topMargin = dp(8);
        root.addView(sub, subLp);

        LinearLayout hero = card();
        LinearLayout.LayoutParams heroLp = matchWrap();
        heroLp.topMargin = dp(22);
        root.addView(hero, heroLp);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(18), dp(20), dp(18), dp(18));

        statusText = text("قطع", 12, 0xFFE7B15A, true);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(dp(14), dp(6), dp(14), dp(6));
        statusText.setBackground(pill(0x22E7B15A));
        hero.addView(statusText, wrapCenter());

        pulseView = new PulseView(this);
        pulseView.setOnClickListener(v -> toggleVpn());
        LinearLayout.LayoutParams pulseLp = new LinearLayout.LayoutParams(dp(168), dp(168));
        pulseLp.topMargin = dp(14);
        pulseLp.gravity = Gravity.CENTER_HORIZONTAL;
        hero.addView(pulseView, pulseLp);

        vpnStatus = text("تونل بسته است", 16, 0xFFF6F1E7, true);
        vpnStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vsLp = matchWrap();
        vsLp.topMargin = dp(4);
        hero.addView(vpnStatus, vsLp);

        connectButton = new Button(this);
        stylePrimary(connectButton, true);
        connectButton.setText("اتصال");
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(-1, dp(54));
        cLp.topMargin = dp(16);
        hero.addView(connectButton, cLp);
        connectButton.setOnClickListener(v -> toggleVpn());

        deviceText = text("پایش کل گوشی خاموش است", 12, 0xFF8F887C, false);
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
        statsRow.addView(statCard("دانلود", "دریافت از تونل"), half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, -2, 1);
        half2.setMarginStart(dp(6));
        statsRow.addView(statCard("آپلود", "ارسال از تونل"), half2);

        LinearLayout info = card();
        LinearLayout.LayoutParams infoLp = matchWrap();
        infoLp.topMargin = dp(14);
        root.addView(info, infoLp);
        info.setPadding(dp(16), dp(14), dp(16), dp(16));
        info.addView(text("شبکهٔ دستگاه", 11, 0xFF8F887C, true), matchWrap());
        networkText = text("در حال بررسی شبکه…", 16, 0xFFF6F1E7, false);
        LinearLayout.LayoutParams nt = matchWrap();
        nt.topMargin = dp(6);
        info.addView(networkText, nt);

        Button monitorButton = quietButton("شروع پایش کل گوشی");
        LinearLayout.LayoutParams monLp = new LinearLayout.LayoutParams(-1, dp(48));
        monLp.topMargin = dp(14);
        root.addView(monitorButton, monLp);
        monitorButton.setOnClickListener(v -> toggleMonitoring(monitorButton));

        TextView note = text("دانلود و آپلود فقط ترافیک تونل در این نشست‌اند. خط زیر حلقه، مصرف کل گوشی است.", 12, 0xFF8F887C, false);
        note.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams noteLp = matchWrap();
        noteLp.topMargin = dp(14);
        root.addView(note, noteLp);

        Button reset = quietButton("صفر کردن آمار پایش");
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(-1, dp(46));
        resetLp.topMargin = dp(10);
        root.addView(reset, resetLp);
        reset.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("آمار ذخیره‌شدهٔ پایش پاک شود؟")
                .setPositiveButton("بله", (d, which) -> { traffic.reset(); save(); updateStats(); })
                .setNegativeButton("خیر", null).show());

        Button channel = quietButton("کانال ابولیکس");
        channel.setTextColor(0xFFE7B15A);
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(-1, dp(48));
        chLp.topMargin = dp(8);
        root.addView(channel, chLp);
        channel.setOnClickListener(v -> openTelegram());

        Button about = quietButton("درباره و حریم خصوصی");
        LinearLayout.LayoutParams aboutLp = new LinearLayout.LayoutParams(-1, dp(44));
        aboutLp.topMargin = dp(4);
        root.addView(about, aboutLp);
        about.setOnClickListener(v -> showAbout());
    }

    private LinearLayout statCard(String title, String subtitle) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(16));
        c.setBackground(rounded(0xFF14131C, 0xFF1A1824, 18));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text(title, 13, 0xFFE7B15A, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView help = text("؟", 12, 0xFFF6F1E7, true);
        help.setGravity(Gravity.CENTER);
        help.setBackground(disc(0xFF2A261C));
        head.addView(help, new LinearLayout.LayoutParams(dp(26), dp(26)));
        help.setOnClickListener(v -> showTrafficExplanation(title));
        c.addView(head, matchWrap());
        TextView small = text(subtitle, 11, 0xFF8F887C, false);
        LinearLayout.LayoutParams sl = matchWrap();
        sl.topMargin = dp(8);
        c.addView(small, sl);
        TextView value = text("۰ بایت", 20, 0xFFF6F1E7, true);
        LinearLayout.LayoutParams vl = matchWrap();
        vl.topMargin = dp(12);
        c.addView(value, vl);
        TextView speed = text("۰ بایت بر ثانیه", 11, 0xFFA39C90, false);
        LinearLayout.LayoutParams spl = matchWrap();
        spl.topMargin = dp(4);
        c.addView(speed, spl);
        if (title.equals("دانلود")) { downloadValue = value; downloadSpeed = speed; }
        else { uploadValue = value; uploadSpeed = speed; }
        return c;
    }

    private void toggleMonitoring(Button button) {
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
        boolean on = traffic.running();
        button.setText(on ? "توقف پایش کل گوشی" : "شروع پایش کل گوشی");
        button.setTextColor(on ? 0xFF1A1408 : 0xFFF6F1E7);
        button.setBackground(on ? rounded(0xFFE7B15A, 0xFFC9923A, 16) : rounded(0xFF14131C, 0xFF1C1A24, 16));
        updateStats();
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
            deviceText.setText("پایش کل گوشی خاموش است");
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
        vpnStatus.setText(connected ? "تونل برقرار است"
                : st == VpnState.CONNECTING ? "در حال ساخت تونل…"
                : st == VpnState.STOPPING ? "در حال بستن تونل…"
                : VpnState.error.isEmpty() ? "تونل بسته است" : VpnState.error);
        vpnStatus.setTextColor(connected ? 0xFFB7CDB4 : 0xFFF6F1E7);
        statusText.setText(connected ? "متصل" : st == VpnState.CONNECTING ? "اتصال" : st == VpnState.STOPPING ? "قطع" : "قطع");
        statusText.setTextColor(connected ? 0xFFB7CDB4 : 0xFFE7B15A);
        statusText.setBackground(pill(connected ? 0x223F6B45 : 0x22E7B15A));
        connectButton.setText(st == VpnState.OFF ? "اتصال" : "قطع اتصال");
        stylePrimary(connectButton, st == VpnState.OFF);
        downloadValue.setText(TrafficFormatter.bytes(VpnState.rx));
        uploadValue.setText(TrafficFormatter.bytes(VpnState.tx));
        downloadSpeed.setText(TrafficFormatter.speed(VpnState.rxSpeed));
        uploadSpeed.setText(TrafficFormatter.speed(VpnState.txSpeed));
        pulseView.setMode(st);
    }

    private void updateNetworkInfo() {
        if (connectivityManager == null) return;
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
        networkText.setText(type + (validated ? " • اینترنت تأییدشده" : " • اتصال برقرار است؛ دسترسی اینترنت تأیید نشده"));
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
            Toast.makeText(this, "اعلان‌ها خاموش هستند؛ وضعیت شبکه داخل برنامه نمایش داده می‌شود.", Toast.LENGTH_LONG).show();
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
        new AlertDialog.Builder(this)
                .setTitle("به LixNet خوش آمدی!")
                .setMessage("برای خبرهای برنامه و اطلاع از نسخه‌های تازه، می‌توانی کانال رسمی Abulix را ببینی. عضویت اختیاری است.")
                .setPositiveButton("رفتن به کانال", (d, w) -> openTelegram())
                .setNegativeButton("ادامه به برنامه", (d, w) -> d.dismiss())
                .setCancelable(false).show();
    }

    private void showChannelReminder() {
        new AlertDialog.Builder(this)
                .setTitle("نسخه‌های تازهٔ LixNet")
                .setMessage("برای اطلاع از نسخه‌های جدید و خبرها، به کانال تلگرامی Abulix سر بزن. ✅")
                .setPositiveButton("باز کردن کانال", (d, w) -> openTelegram())
                .setNegativeButton("بعداً", (d, w) -> d.dismiss()).show();
    }

    private void openTelegram() {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TELEGRAM_URL))); }
        catch (Exception e) { Toast.makeText(this, "باز کردن لینک ممکن نشد.", Toast.LENGTH_SHORT).show(); }
    }

    private void showTrafficExplanation(String which) {
        String msg = which.equals("دانلود")
                ? "دانلود یعنی اطلاعاتی که گوشی از اینترنت دریافت می‌کند؛ مثل باز کردن سایت، دیدن ویدیو یا گرفتن عکس و فایل."
                : "آپلود یعنی اطلاعاتی که گوشی به اینترنت می‌فرستد؛ مثل فرستادن عکس، پیام یا بارگذاری یک فایل.";
        showDialog(which + " یعنی چه؟", msg);
    }

    private void showAbout() {
        showDialog("دربارهٔ LixNet", "LixNet یک VPN مستقل بر پایهٔ موتور متن‌باز Lantern (مجوز GPL-3.0) است و وابسته به تیم Lantern نیست. ترافیک از سرورهای Lantern می‌گذرد و مشمول شرایط آن‌هاست.\n\nبرند: Abulix");
    }

    private void showDialog(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("متوجه شدم", (d, w) -> d.dismiss()).show();
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(rounded(0xFF14131C, 0xFF17151F, 22));
        return l;
    }

    private void stylePrimary(Button b, boolean connect) {
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setElevation(0);
        if (connect) {
            b.setTextColor(0xFF1A1408);
            b.setBackground(rounded(0xFFF3D7A1, 0xFFC9923A, 27));
        } else {
            b.setTextColor(0xFFF6F1E7);
            b.setBackground(rounded(0xFF241F18, 0xFF3A3124, 27));
        }
    }

    private Button quietButton(String label) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(14);
        b.setTextColor(0xFFF6F1E7);
        b.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        b.setBackground(rounded(0xFF14131C, 0xFF1C1A24, 16));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setStateListAnimator(null);
        b.setElevation(0);
        return b;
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
        d.setStroke(Math.max(1, dp(1)), 0x18F6F1E7);
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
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
                phase += 0.02f;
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
            mode = next;
            removeCallbacks(animate);
            if (mode != VpnState.OFF && ValueAnimator.areAnimatorsEnabled()) post(animate);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float base = Math.min(getWidth(), getHeight()) * 0.36f;
            boolean live = mode != VpnState.OFF;
            int gold = live && mode == VpnState.CONNECTED ? 0xFFB7CDB4 : 0xFFE7B15A;

            paint.setShader(new RadialGradient(cx, cy, base * 1.7f,
                    new int[]{live ? 0x33E7B15A : 0x18E7B15A, 0x0009080D}, null, Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, base * 1.7f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.2f));
            for (int i = 0; i < 2; i++) {
                float k = live ? (phase + i * 0.5f) % 1f : 0.25f + i * 0.2f;
                paint.setColor(((live ? (int) (90 * (1f - k)) : 36) << 24) | (gold & 0x00FFFFFF));
                canvas.drawCircle(cx, cy, base * (0.95f + k * 0.55f), paint);
            }

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(cx, cy - base * 0.2f, base,
                    new int[]{0xFF2A241C, 0xFF12100F}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, base * 0.86f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(dp(2.4f));
            paint.setColor(gold);
            float r = base * 0.34f;
            arc.set(cx - r, cy - r + dp(2), cx + r, cy + r + dp(2));
            canvas.drawArc(arc, 135, 270, false, paint);
            canvas.drawLine(cx, cy - r - dp(1), cx, cy - dp(2), paint);
        }
    }
}
