package com.aghakocholo.client;

import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;

public class Main extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences p;
    private FrameLayout page;
    private Flag flag;
    private Button power, pick;
    private TextView status, ipBefore, ipAfter, traffic, tunnel;
    private int tab, last = -1;
    private long rx0, tx0;
    private String pending = "start";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("s", 0);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff0b1020);
        root.setFitsSystemWindows(true);
        root.addView(flag = new Flag(this));
        LinearLayout col = column();
        col.addView(text("آقا کوچولو کلاینت", 22));
        col.addView(page = new FrameLayout(this), new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout nav = new LinearLayout(this);
        String[] names = {"خانه", "کانفیگ‌ها", "پروکسی", "محدودکننده"};
        for (int i = 0; i < 4; i++) {
            int n = i;
            nav.addView(button(names[i], v -> show(n)), new LinearLayout.LayoutParams(0, -2, 1));
        }
        col.addView(nav);
        root.addView(col);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        show(0);
    }

    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setPadding(24, 12, 24, 12); return l; }
    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER); t.setPadding(8, 8, 8, 8);
        return t;
    }
    private Button button(String s, View.OnClickListener c) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(12); b.setOnClickListener(c);
        return b;
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private List<String> links() {
        List<String> l = new ArrayList<>();
        for (String s : p.getString("links", "").split("\n")) if (!s.isEmpty()) l.add(s);
        return l;
    }

    private void show(int n) {
        tab = n;
        page.removeAllViews();
        LinearLayout c = column();
        ScrollView s = new ScrollView(this);
        s.addView(c);
        page.addView(s);
        flag.setAlpha(n == 0 ? 1f : .25f);
        if (n == 0) home(c); else if (n == 1) configs(c); else if (n == 2) proxy(c); else limiter(c);
    }

    private void home(LinearLayout c) {
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(status = text("", 16));
        power = button("", v -> {
            if (Vpn.state != Vpn.OFF) startService(new Intent(this, Vpn.class).setAction("stop"));
            else if (links().isEmpty()) { show(1); toast("اول اشتراک اضافه کنید"); }
            else start("start");
        });
        power.setTextSize(22);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(440, 440);
        lp.setMargins(0, 40, 0, 40);
        c.addView(power, lp);
        c.addView(ipBefore = text("آی‌پی قبل از تونل: " + p.getString("ip0", "…"), 15));
        c.addView(ipAfter = text("آی‌پی بعد از تونل: —", 15));
        c.addView(traffic = text("", 15));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.addView(tunnel = text("", 14));
        row.addView(button("؟", v -> new AlertDialog.Builder(this).setMessage(
                "تونل برای مواقع سخت فیلترینگ است که برای همه اپراتورها کار می‌کند، اما کانفیگ‌هایی که تونل نیستند برای بعضی از اپراتورها کند و برای بعضی به خوبی وصل می‌شوند.\n\nتشخیص تونل فقط از روی نام کانفیگ است.").show()), 120, -2);
        c.addView(row);
        c.addView(pick = button("", v -> {
            List<String> l = links();
            String[] names = new String[l.size() + 1];
            names[0] = "⚡ خودکار (سریع‌ترین)";
            for (int i = 0; i < l.size(); i++) names[i + 1] = Conf.name(l.get(i));
            new AlertDialog.Builder(this).setItems(names, (d, i) -> select(i == 0 ? "" : l.get(i - 1))).show();
        }));
        last = -1;
        refresh();
    }

    private void select(String link) {
        p.edit().putString("sel", link).apply();
        if (Vpn.state == Vpn.ON) start("start");
        show(0);
    }

    private void start(String action) {
        pending = action;
        Intent i = VpnService.prepare(this);
        if (i != null) startActivityForResult(i, 1); else onActivityResult(1, RESULT_OK, null);
    }
    @Override protected void onActivityResult(int req, int res, Intent d) {
        if (req == 1 && res == RESULT_OK) startForegroundService(new Intent(this, Vpn.class).setAction(pending));
    }

    private final Runnable tick = new Runnable() {
        public void run() { if (tab == 0) refresh(); ui.postDelayed(this, 1000); }
    };
    @Override protected void onResume() { super.onResume(); ui.post(tick); flag.run(true); }
    @Override protected void onPause() { ui.removeCallbacks(tick); flag.run(false); super.onPause(); }

    private void refresh() {
        int st = Vpn.state;
        long rx = TrafficStats.getUidRxBytes(android.os.Process.myUid()), tx = TrafficStats.getUidTxBytes(android.os.Process.myUid());
        String name = st == Vpn.ON ? Conf.name(Vpn.link) : p.getString("sel", "").isEmpty() ? "خودکار (سریع‌ترین)" : Conf.name(p.getString("sel", ""));
        pick.setText("کانفیگ: " + (st == Vpn.ON ? flag.emoji + " " : "") + name + " ▾");
        traffic.setText(st == Vpn.ON ? "⬇ " + size(rx - rx0) + "    ⬆ " + size(tx - tx0) : "");
        if (st == last) { if (st == Vpn.BUSY || !Vpn.msg.isEmpty()) status.setText(Vpn.msg.isEmpty() ? "در حال اتصال…" : Vpn.msg); return; }
        last = st;
        status.setText(st == Vpn.ON ? "وصل شدید ✅" : st == Vpn.BUSY ? "در حال اتصال…" : st == Vpn.BLOCK ? "⛔ اینترنت مسدود است" : Vpn.msg.isEmpty() ? "قطع" : Vpn.msg);
        power.setText(st == Vpn.ON ? "قطع" : st == Vpn.BUSY ? "لغو" : st == Vpn.BLOCK ? "رفع مسدودی" : "⏻ اتصال");
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, st == Vpn.ON ? new int[]{0xff00e09a, 0xff007a63}
                : st == Vpn.BLOCK ? new int[]{0xffff5a6e, 0xff8a1030} : new int[]{0xff6c7bff, 0xff3a1f8f});
        g.setShape(GradientDrawable.OVAL); g.setStroke(14, 0x55ffffff);
        power.setBackground(g);
        power.clearAnimation();
        if (st == Vpn.BUSY) {
            android.view.animation.ScaleAnimation a = new android.view.animation.ScaleAnimation(1, 1.08f, 1, 1.08f, 1, .5f, 1, .5f);
            a.setDuration(600); a.setRepeatMode(2); a.setRepeatCount(-1); power.startAnimation(a);
        }
        String tn = name.toLowerCase(Locale.ROOT);
        tunnel.setText(st != Vpn.ON ? "وضعیت تونل: —" : tn.contains("tunnel") || tn.contains("تونل") || tn.contains("تانل") ? "این کانفیگ تونل است ✅" : "این کانفیگ تونل نیست");
        ipAfter.setText("آی‌پی بعد از تونل: —");
        if (st == Vpn.ON) { rx0 = rx; tx0 = tx; ip(true); } else if (st == Vpn.OFF) ip(false);
    }

    private static String size(long b) { return b < 1048576 ? Math.max(0, b) / 1024 + " KB" : String.format(Locale.US, "%.1f MB", b / 1048576.0); }

    private void ip(boolean through) {
        new Thread(() -> {
            try {
                java.net.Proxy proxy = java.net.Proxy.NO_PROXY;
                if (through) {
                    Authenticator.setDefault(new Authenticator() {
                        protected PasswordAuthentication getPasswordAuthentication() { return new PasswordAuthentication(Vpn.user, Vpn.pass.toCharArray()); }
                    });
                    proxy = new java.net.Proxy(java.net.Proxy.Type.SOCKS, new InetSocketAddress("127.0.0.1", 10808));
                }
                org.json.JSONObject j = new org.json.JSONObject(get("https://api.country.is/", proxy));
                String ip = j.getString("ip"), cc = j.getString("country");
                String e = new String(Character.toChars(0x1F1A5 + cc.charAt(0))) + new String(Character.toChars(0x1F1A5 + cc.charAt(1)));
                ui.post(() -> {
                    if (through != (Vpn.state == Vpn.ON)) return;
                    flag.set(e);
                    if (!through) p.edit().putString("ip0", ip + " " + e).apply();
                    if (tab == 0) (through ? ipAfter : ipBefore).setText("آی‌پی " + (through ? "بعد از" : "قبل از") + " تونل: " + ip + " " + e);
                });
            } catch (Exception ex) {
                ui.post(() -> { if (tab == 0 && through) ipAfter.setText("آی‌پی بعد از تونل: دریافت نشد"); });
            }
        }).start();
    }

    private static String get(String url, java.net.Proxy proxy) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection(proxy);
        h.setConnectTimeout(10000); h.setReadTimeout(10000);
        h.setRequestProperty("User-Agent", "v2rayNG/1.10");
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0 && o.size() < 4_000_000; ) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } finally { h.disconnect(); }
    }

    private void configs(LinearLayout c) {
        c.addView(button("➕ افزودن اشتراک / کانفیگ", v -> {
            EditText e = new EditText(this);
            e.setHint("لینک اشتراک یا کانفیگ‌ها");
            new AlertDialog.Builder(this).setView(e).setPositiveButton("افزودن", (d, w) -> add(e.getText().toString().trim(), false)).show();
        }));
        if (!p.getString("sub", "").isEmpty()) c.addView(button("🔄 به‌روزرسانی اشتراک", v -> add(p.getString("sub", ""), true)));
        c.addView(button("⚡ خودکار (سریع‌ترین)", v -> select("")));
        for (String l : links()) c.addView(button((l.equals(p.getString("sel", "")) ? "✅ " : "") + Conf.name(l), v -> select(l)));
    }

    private void add(String in, boolean update) {
        new Thread(() -> {
            try {
                boolean sub = in.startsWith("https://") || in.startsWith("http://") && !in.contains("@");
                String body = sub ? get(in, java.net.Proxy.NO_PROXY) : in;
                if (!body.contains("://")) body = Conf.b64(body);
                LinkedHashSet<String> all = new LinkedHashSet<>(), fresh = new LinkedHashSet<>();
                for (String l : body.split("[\\r\\n]+")) {
                    try { Conf.outbound(l.trim()); fresh.add(l.trim()); } catch (Exception ignored) {}
                }
                if (fresh.isEmpty()) throw new Exception("کانفیگ پشتیبانی‌شده‌ای پیدا نشد");
                if (!update) all.addAll(links());
                all.addAll(fresh);
                ui.post(() -> {
                    SharedPreferences.Editor e = p.edit().putString("links", String.join("\n", all));
                    if (sub) e.putString("sub", in);
                    if (!all.contains(p.getString("sel", ""))) e.putString("sel", "");
                    e.apply();
                    toast(fresh.size() + " کانفیگ اضافه شد");
                    show(1);
                });
            } catch (Exception ex) { ui.post(() -> toast("خطا: " + ex.getMessage())); }
        }).start();
    }

    private Switch toggle(String label, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label); s.setTextColor(Color.WHITE); s.setPadding(8, 24, 8, 24);
        s.setChecked(p.getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> {
            p.edit().putBoolean(key, on).apply();
            if (Vpn.state == Vpn.ON) start("start");
        });
        return s;
    }

    private void proxy(LinearLayout c) {
        c.addView(toggle("🛡 مسدودکننده تبلیغات", "ads", true));
        c.addView(toggle("فقط برنامه‌های انتخابی تونل شوند", "split", false));
        c.addView(text("بعد از انتخاب برنامه‌ها، یک بار قطع و وصل کنید.", 12));
        Set<String> sel = new HashSet<>(p.getStringSet("apps", new HashSet<>()));
        Set<String> seen = new HashSet<>();
        for (ResolveInfo r : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            CheckBox x = new CheckBox(this);
            x.setText(r.loadLabel(getPackageManager())); x.setTextColor(Color.WHITE); x.setChecked(sel.contains(pkg));
            x.setOnCheckedChangeListener((v, on) -> {
                if (on) sel.add(pkg); else sel.remove(pkg);
                p.edit().putStringSet("apps", new HashSet<>(sel)).apply();
            });
            c.addView(x);
        }
    }

    private void limiter(LinearLayout c) {
        c.addView(text("محدودکننده اینترنت", 20));
        c.addView(text("ترافیک همه برنامه‌ها دور ریخته می‌شود و به فیلترشکن نیازی ندارد. بعضی ترافیک‌های سیستمی (تماس VoLTE، هات‌اسپات و سرویس‌های اپراتور) را اندروید از VPN عبور نمی‌دهد. برای ماندگاری، در تنظیمات VPN گزینه‌های Always-on و Block without VPN را روشن کنید.", 14));
        c.addView(button("⛔ قطع کامل اینترنت", v -> { p.edit().putBoolean("block", true).apply(); start("block"); show(0); }));
        c.addView(button("✅ رفع مسدودی", v -> { p.edit().putBoolean("block", false).apply(); startService(new Intent(this, Vpn.class).setAction("stop")); show(0); }));
        long rx = TrafficStats.getTotalRxBytes(), tx = TrafficStats.getTotalTxBytes();
        c.addView(text("مصرف گوشی از آخرین روشن شدن\n⬇ " + size(rx) + "   ⬆ " + size(tx), 14));
    }

    /** Waving flag drawn as a bitmap mesh. */
    static class Flag extends View {
        String emoji = "";
        private Bitmap bmp;
        private boolean running;
        private final float[] v = new float[21 * 11 * 2];
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Runnable frame = new Runnable() {
            public void run() { invalidate(); if (running) postDelayed(this, 40); }
        };
        Flag(Context c) { super(c); }
        void run(boolean on) { running = on; removeCallbacks(frame); if (on) post(frame); }
        void set(String e) {
            if (e.equals(emoji)) return;
            emoji = e;
            Paint t = new Paint(1); t.setTextSize(300);
            Rect r = new Rect(); t.getTextBounds(e, 0, e.length(), r);
            bmp = Bitmap.createBitmap(Math.max(1, r.width()), Math.max(1, r.height()), Bitmap.Config.ARGB_8888);
            new Canvas(bmp).drawText(e, -r.left, -r.top, t);
            animate().cancel(); setScaleX(.6f); setScaleY(.6f); animate().scaleX(1).scaleY(1).setDuration(600);
        }
        @Override protected void onDraw(Canvas c) {
            if (bmp == null) return;
            float w = getWidth(), h = w * bmp.getHeight() / bmp.getWidth(), top = getHeight() * .12f;
            double time = SystemClock.uptimeMillis() / 350.0;
            for (int y = 0, i = 0; y <= 10; y++) for (int x = 0; x <= 20; x++) {
                v[i++] = w * x / 20;
                v[i++] = top + h * y / 10 + (float) Math.sin(x * .55 - time) * h * .08f * (.3f + x / 20f);
            }
            paint.setAlpha(100);
            c.drawBitmapMesh(bmp, 20, 10, v, 0, null, 0, paint);
        }
    }
}
