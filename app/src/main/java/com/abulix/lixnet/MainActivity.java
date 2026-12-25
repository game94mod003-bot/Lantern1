package com.abulix.lixnet;

import android.Manifest;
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
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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

/**
 * LixNet Network Dashboard.
 * This app monitors device-wide traffic counters; it does not create a VPN tunnel.
 */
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
    private boolean monitoring = false;
    private long baseRx = -1;
    private long baseTx = -1;
    private long lastRx = -1;
    private long lastTx = -1;
    private long totalRx = 0;
    private long totalTx = 0;
    private long monitorStartTotalRx = 0;
    private long monitorStartTotalTx = 0;
    private long rxSpeed = 0;
    private long txSpeed = 0;
    private long lastSampleTime = 0;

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
            if (!monitoring) return;
            sampleTraffic();
            updateStats();
            handler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        connectivityManager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        totalRx = prefs.getLong("monitored_rx", 0L);
        totalTx = prefs.getLong("monitored_tx", 0L);
        createNotificationChannel();
        buildUi();
        processLaunchPrompts();
        updateNetworkInfo();
        updateStats();
    }

    @Override protected void onStart() {
        super.onStart();
        registerNetworkCallback();
        if (monitoring) handler.post(sampleTask);
    }

    @Override protected void onStop() {
        handler.removeCallbacks(sampleTask);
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
        w.setStatusBarColor(0xFF070B18);
        w.setNavigationBarColor(0xFF070B18);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF070B18);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(28));
        scroll.addView(root);
        setContentView(scroll);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("LixNet", 25, 0xFFEAF8FF, true);
        top.addView(logo, new LinearLayout.LayoutParams(0, -2, 1));
        TextView tag = text("AN ABULIX PROJECT", 10, 0xFF75DDF4, true);
        top.addView(tag);
        root.addView(top, matchWrap());

        TextView greeting = text("وضعیت اینترنت گوشی", 20, 0xFFF4F8FF, true);
        LinearLayout.LayoutParams greetLp = matchWrap(); greetLp.topMargin = dp(26);
        root.addView(greeting, greetLp);
        TextView sub = text("مصرف و کیفیت اتصال دستگاهت را ساده ببین.", 13, 0xFF8DA2BC, false);
        root.addView(sub, matchWrap());

        LinearLayout hero = card(0xFF101D32, 0xFF142D49);
        LinearLayout.LayoutParams heroLp = matchWrap(); heroLp.topMargin = dp(22);
        root.addView(hero, heroLp);
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(18), dp(22), dp(18), dp(20));
        TextView heroTitle = text("پایش زنده شبکه", 16, 0xFFDCEFFF, true);
        hero.addView(heroTitle, wrapCenter());
        pulseView = new PulseView(this);
        LinearLayout.LayoutParams pulseLp = new LinearLayout.LayoutParams(dp(154), dp(154));
        pulseLp.topMargin = dp(12);
        hero.addView(pulseView, pulseLp);
        statusText = text("پایش متوقف است", 15, 0xFFFFD18A, true);
        LinearLayout.LayoutParams statusLp = wrapCenter(); statusLp.topMargin = dp(8);
        hero.addView(statusText, statusLp);
        Button monitorButton = new Button(this);
        monitorButton.setText("شروع پایش شبکه");
        monitorButton.setTextColor(0xFF061523);
        monitorButton.setTextSize(14);
        monitorButton.setAllCaps(false);
        monitorButton.setTypeface(null, 1);
        monitorButton.setBackground(rounded(0xFF6CE3F4, 0xFF42BDE5, 28));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(-1, dp(52));
        btnLp.topMargin = dp(18);
        hero.addView(monitorButton, btnLp);
        monitorButton.setOnClickListener(v -> toggleMonitoring(monitorButton));

        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsLp = matchWrap(); statsLp.topMargin = dp(16);
        root.addView(statsRow, statsLp);
        LinearLayout downloadCard = statCard("دانلود", "دریافت از اینترنت", 0xFF6CDBF4);
        LinearLayout uploadCard = statCard("آپلود", "ارسال به اینترنت", 0xFFB29AFF);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
        half.rightMargin = dp(7); statsRow.addView(downloadCard, half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, -2, 1);
        half2.leftMargin = dp(7); statsRow.addView(uploadCard, half2);

        LinearLayout info = card(0xFF0D192B, 0xFF12213A);
        LinearLayout.LayoutParams infoLp = matchWrap(); infoLp.topMargin = dp(16);
        root.addView(info, infoLp);
        info.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView infoTitle = text("وضعیت اتصال", 14, 0xFFEAF6FF, true);
        info.addView(infoTitle, matchWrap());
        networkText = text("در حال بررسی شبکه…", 13, 0xFF9FB5CB, false);
        LinearLayout.LayoutParams nt = matchWrap(); nt.topMargin = dp(9);
        info.addView(networkText, nt);

        TextView note = text("این آمار، مصرف کل اینترنت دستگاه را فقط در زمان فعال بودن پایش محاسبه می‌کند؛ آمار مختص یک برنامه یا تونل VPN نیست.", 11, 0xFF7389A4, false);
        note.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams noteLp = matchWrap(); noteLp.topMargin = dp(14);
        root.addView(note, noteLp);

        Button channel = new Button(this);
        channel.setText("کانال رسمی Abulix");
        channel.setAllCaps(false); channel.setTextColor(0xFFE8F7FF); channel.setTextSize(13);
        channel.setBackground(rounded(0xFF152A43, 0xFF1C4262, 24));
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(-1, dp(48));
        chLp.topMargin = dp(18); root.addView(channel, chLp);
        channel.setOnClickListener(v -> openTelegram());

        Button about = new Button(this);
        about.setText("درباره و حریم خصوصی");
        about.setAllCaps(false); about.setTextColor(0xFF8DA7C1); about.setTextSize(12);
        about.setBackground(rounded(0x00000000, 0xFF30445B, 24));
        LinearLayout.LayoutParams aboutLp = new LinearLayout.LayoutParams(-1, dp(44));
        aboutLp.topMargin = dp(8); root.addView(about, aboutLp);
        about.setOnClickListener(v -> showAbout());
    }

    private LinearLayout statCard(String title, String subtitle, int accent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(rounded(0xFF101D30, 0xFF1B304A, 20));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text(title, 14, accent, true);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView help = text("?", 14, 0xFFE8F5FF, true);
        help.setGravity(Gravity.CENTER);
        help.setBackground(rounded(0xFF233B55, 0xFF35536F, 30));
        LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        head.addView(help, helpLp);
        help.setOnClickListener(v -> showTrafficExplanation(title));
        c.addView(head, matchWrap());
        TextView small = text(subtitle, 10, 0xFF7F96AF, false);
        LinearLayout.LayoutParams sl = matchWrap(); sl.topMargin = dp(8); c.addView(small, sl);
        TextView value = text("۰ بایت", 18, 0xFFF1F8FF, true);
        LinearLayout.LayoutParams vl = matchWrap(); vl.topMargin = dp(10); c.addView(value, vl);
        TextView speed = text("۰ بایت بر ثانیه", 10, 0xFF9CB3CA, false);
        LinearLayout.LayoutParams spl = matchWrap(); spl.topMargin = dp(5); c.addView(speed, spl);
        if (title.equals("دانلود")) { downloadValue = value; downloadSpeed = speed; }
        else { uploadValue = value; uploadSpeed = speed; }
        return c;
    }

    private void toggleMonitoring(Button button) {
        if (monitoring) {
            stopMonitoring();
            button.setText("شروع پایش شبکه");
            button.setTextColor(0xFF061523);
            button.setBackground(rounded(0xFF6CE3F4, 0xFF42BDE5, 28));
            statusText.setText("پایش متوقف است");
            statusText.setTextColor(0xFFFFD18A);
            pulseView.setActive(false);
            Toast.makeText(this, "پایش شبکه متوقف شد", Toast.LENGTH_SHORT).show();
            return;
        }
        if (TrafficStats.getTotalRxBytes() == TrafficStats.UNSUPPORTED ||
                TrafficStats.getTotalTxBytes() == TrafficStats.UNSUPPORTED) {
            showDialog("آمار در دسترس نیست", "این دستگاه آمار ترافیک کل را در اختیار Android قرار نمی‌دهد.");
            return;
        }
        monitoring = true;
        baseRx = TrafficStats.getTotalRxBytes();
        baseTx = TrafficStats.getTotalTxBytes();
        monitorStartTotalRx = totalRx;
        monitorStartTotalTx = totalTx;
        lastRx = baseRx; lastTx = baseTx; lastSampleTime = System.currentTimeMillis();
        rxSpeed = 0; txSpeed = 0;
        button.setText("توقف پایش");
        button.setTextColor(0xFFFFFFFF);
        button.setBackground(rounded(0xFF263D5A, 0xFF3B5575, 28));
        statusText.setText("پایش فعال است");
        statusText.setTextColor(0xFF7BE8BD);
        pulseView.setActive(true);
        requestNotificationPermissionIfNeeded();
        sampleTraffic(); updateStats();
        handler.removeCallbacks(sampleTask); handler.postDelayed(sampleTask, 1000);
    }

    private void stopMonitoring() {
        if (!monitoring) return;
        sampleTraffic();
        monitoring = false;
        handler.removeCallbacks(sampleTask);
        prefs.edit().putLong("monitored_rx", totalRx).putLong("monitored_tx", totalTx).apply();
        rxSpeed = 0; txSpeed = 0; updateStats();
    }

    private void sampleTraffic() {
        long nowRx = TrafficStats.getTotalRxBytes();
        long nowTx = TrafficStats.getTotalTxBytes();
        long now = System.currentTimeMillis();
        if (nowRx < 0 || nowTx < 0 || baseRx < 0 || baseTx < 0) return;
        long elapsed = Math.max(1, now - lastSampleTime);
        rxSpeed = Math.max(0, (nowRx - lastRx) * 1000L / elapsed);
        txSpeed = Math.max(0, (nowTx - lastTx) * 1000L / elapsed);
        long sessionRx = Math.max(0, nowRx - baseRx);
        long sessionTx = Math.max(0, nowTx - baseTx);
        totalRx = monitorStartTotalRx + sessionRx;
        totalTx = monitorStartTotalTx + sessionTx;
        lastRx = nowRx; lastTx = nowTx; lastSampleTime = now;
        prefs.edit().putLong("monitored_rx", totalRx).putLong("monitored_tx", totalTx).apply();
    }

    private void updateStats() {
        if (downloadValue == null || uploadValue == null) return;
        downloadValue.setText(TrafficFormatter.bytes(totalRx));
        uploadValue.setText(TrafficFormatter.bytes(totalTx));
        downloadSpeed.setText("سرعت دریافت: " + TrafficFormatter.speed(monitoring ? rxSpeed : 0));
        uploadSpeed.setText("سرعت ارسال: " + TrafficFormatter.speed(monitoring ? txSpeed : 0));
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
                    if (monitoring) showNetworkNotification("اتصال شبکه برقرار شد", "اینترنت دوباره در دسترس قرار گرفت.");
                });
            }
            @Override public void onLost(Network network) {
                runOnUiThread(() -> {
                    updateNetworkInfo();
                    if (monitoring) showNetworkNotification("اتصال شبکه قطع شد", "اتصال اینترنت دستگاه از دسترس خارج شد.");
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
        showDialog("دربارهٔ LixNet", "LixNet یک ابزار ساده برای دیدن وضعیت اتصال و مصرف کلی اینترنت دستگاه است. این نسخه VPN نیست و ترافیک را از تونل عبور نمی‌دهد. آمار از شمارنده‌های عمومی Android خوانده می‌شود و فقط هنگام فعال بودن پایش در برنامه جمع می‌شود.\n\nبرند: Abulix");
    }

    private void showDialog(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("متوجه شدم", (d, w) -> d.dismiss()).show();
    }

    private LinearLayout card(int c1, int c2) {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(gradient(c1, c2, 24)); return l;
    }
    private GradientDrawable rounded(int c1, int c2, int radius) { return gradient(c1, c2, radius); }
    private GradientDrawable gradient(int c1, int c2, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        d.setCornerRadius(dp(radius)); d.setStroke(dp(1), 0x263C6685); return d;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL); if (bold) t.setTypeface(null, 1); t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_RTL);
        return t;
    }
    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private LinearLayout.LayoutParams wrapCenter() { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.gravity = Gravity.CENTER; return p; }
    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    private final class PulseView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean active = false;
        private float phase = 0f;
        private final Runnable animate = new Runnable() {
            @Override public void run() {
                if (!active) return;
                phase += 0.035f; if (phase > 1f) phase = 0f;
                invalidate(); postDelayed(this, 40);
            }
        };
        PulseView(Context context) { super(context); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        void setActive(boolean on) { active = on; removeCallbacks(animate); if (on) post(animate); invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth()/2f, cy = getHeight()/2f;
            float base = Math.min(getWidth(), getHeight()) * 0.39f;
            paint.setShader(new RadialGradient(cx, cy, base*1.55f, new int[]{0x6643C7EA,0x0038A9DB}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, base*1.55f, paint); paint.setShader(null);
            for (int i=0;i<3;i++) {
                float k = active ? ((phase + i/3f)%1f) : 0.15f + i*0.12f;
                float r = base * (0.82f + k*0.65f);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1.5f));
                int alpha = active ? (int)(80 * (1f - k)) : 42;
                paint.setColor((alpha << 24) | 0x003BDCF1);
                canvas.drawCircle(cx, cy, r, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(cx, cy, base, new int[]{0xFF48D9F0,0xFF197AB0,0xFF102B4C}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, base*0.78f, paint); paint.setShader(null);
            paint.setColor(0xFFEFFFFF); paint.setTextAlign(Paint.Align.CENTER); paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", 1));
            paint.setTextSize(dp(14));
            canvas.drawText(active ? "در حال پایش" : "LIXNET", cx, cy + dp(5), paint);
        }
    }
}
