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
    private Ui.Flag flag;
    private Ui.Power power;
    private Ui.Graph graph;
    private Button pick;
    private LinearLayout nav;
    private String cc = "", ipNow = "";
    private long lastRx, lastTx;
    private final Map<String, Long> pings = new java.util.concurrent.ConcurrentHashMap<>();
    private TextView status, ipBefore, ipAfter, traffic, tunnel;
    private int tab, last = -1;
    private long rx0, tx0;
    private String pending = "start";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("s", 0);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(0xff0a0e23);
        getWindow().setNavigationBarColor(0xff0a0e23);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff0a0e23);
        root.setFitsSystemWindows(true);
        root.addView(flag = new Ui.Flag(this));
        LinearLayout col = column();
        TextView title = text("⚡ آقا کوچولو کلاینت", 22);
        title.setTypeface(null, Typeface.BOLD);
        col.addView(title);
        col.addView(page = new FrameLayout(this), new LinearLayout.LayoutParams(-1, 0, 1));
        nav = new LinearLayout(this);
        nav.setBackground(Ui.card(this, 28, 0xee161d45));
        nav.setPadding(dp(5), dp(5), dp(5), dp(5));
        String[] names = {"🏠\nخانه", "🌍\nکانفیگ‌ها", "🧩\nپروکسی", "⛔\nمحدودکننده"};
        for (int i = 0; i < 4; i++) {
            int n = i;
            Button x = button(names[i], v -> show(n));
            x.setTextSize(11);
            nav.addView(x, new LinearLayout.LayoutParams(0, dp(58), 1));
        }
        col.addView(nav);
        root.addView(col);
        setContentView(root);
        String saved = p.getString("cc0", "IR");
        root.post(() -> flag.set(saved));
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        show(0);
    }

    private int dp(float v) { return Ui.dp(this, v); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(1); l.setPadding(dp(12), dp(6), dp(12), dp(6)); return l; }
    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(Color.WHITE); t.setGravity(Gravity.CENTER); t.setPadding(dp(6), dp(5), dp(6), dp(5));
        t.setShadowLayer(8, 0, 2, 0xcc000000);
        return t;
    }
    private Button button(String s, View.OnClickListener c) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(14); b.setTextColor(Color.WHITE); b.setOnClickListener(c);
        b.setStateListAnimator(null); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setBackground(Ui.card(this, 18, 0x664453b8, 0x66202860));
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        return b;
    }
    private void add(LinearLayout parent, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(5));
        parent.addView(v, lp);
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
        flag.animate().alpha(n == 0 ? 1f : .3f).start();
        for (int i = 0; i < nav.getChildCount(); i++)
            nav.getChildAt(i).setBackground(i == n ? Ui.card(this, 22, 0xff6c7cff, 0xff8a3ffc) : Ui.card(this, 22, 0));
        c.setAlpha(0); c.setTranslationY(dp(30));
        c.animate().alpha(1).translationY(0).setDuration(300);
        if (n == 0) home(c); else if (n == 1) configs(c); else if (n == 2) proxy(c); else limiter(c);
    }

    private void home(LinearLayout c) {
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(status = text("", 19));
        power = new Ui.Power(this);
        power.setContentDescription("اتصال");
        power.setOnClickListener(v -> {
            if (Vpn.state != Vpn.OFF) startService(new Intent(this, Vpn.class).setAction("stop"));
            else if (links().isEmpty()) { show(1); toast("اول اشتراک اضافه کنید"); }
            else start("start");
        });
        c.addView(power, new LinearLayout.LayoutParams(dp(260), dp(260)));
        LinearLayout ips = card();
        ips.addView(ipBefore = text("آی‌پی قبل از تونل: " + p.getString("ip0", "…"), 14));
        ips.addView(ipAfter = text("", 14));
        ipAfter.setOnClickListener(v -> ip(Vpn.state == Vpn.ON));
        add(c, ips);
        LinearLayout stats = card();
        stats.addView(traffic = text("", 15));
        stats.addView(graph = new Ui.Graph(this), new LinearLayout.LayoutParams(-1, dp(56)));
        add(c, stats);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.addView(tunnel = text("", 14));
        row.addView(button("؟", v -> new AlertDialog.Builder(this).setMessage(
                "تونل برای مواقع سخت فیلترینگ است که برای همه اپراتورها کار می‌کند، اما کانفیگ‌هایی که تونل نیستند برای بعضی از اپراتورها کند و برای بعضی به خوبی وصل می‌شوند.\n\nتشخیص تونل فقط از روی نام کانفیگ است.").show()), dp(44), dp(40));
        c.addView(row);
        add(c, pick = button("", v -> {
            Dialog d = new Dialog(this);
            LinearLayout list = column();
            list.setBackground(Ui.card(this, 24, 0xff11173a));
            add(list, button("⚡ خودکار (سریع‌ترین)", x -> { d.dismiss(); select(""); }));
            for (String l : links()) add(list, server(l, x -> { d.dismiss(); select(l); }));
            ScrollView s = new ScrollView(this);
            s.addView(list);
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            d.setContentView(s);
            d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            d.getWindow().setLayout(-1, -2);
            d.getWindow().setGravity(Gravity.BOTTOM);
            d.show();
        }));
        if (links().isEmpty()) add(c, button("➕ افزودن اشتراک", v -> show(1)));
        last = -1;
        refresh();
    }

    private LinearLayout card() {
        LinearLayout l = column();
        l.setBackground(Ui.card(this, 22, 0xcc1b2352, 0xcc111738));
        return l;
    }

    private Button server(String link, View.OnClickListener click) {
        String name = Conf.name(link), code = Ui.code(name);
        Long ms = pings.get(link);
        Button b = button((link.equals(p.getString("sel", "")) ? "✅ " : "") + name
                + "\n" + link.substring(0, link.indexOf(':')).toUpperCase(Locale.ROOT) + (ms == null ? "" : ms < 0 ? "  •  بدون پاسخ" : "  •  " + ms + " ms"), click);
        Bitmap bm = code == null ? null : Ui.flag(this, code);
        if (bm != null) {
            android.graphics.drawable.BitmapDrawable d = new android.graphics.drawable.BitmapDrawable(getResources(), bm);
            d.setBounds(0, 0, dp(38), dp(38) * bm.getHeight() / bm.getWidth());
            b.setCompoundDrawablesRelative(d, null, null, null);
        }
        return b;
    }

    private void ping() {
        List<String> all = links();
        toast("در حال تست " + all.size() + " کانفیگ…");
        new Thread(() -> {
            try { Vpn.initCore(this); } catch (Exception e) { ui.post(() -> toast("خطا: " + e.getMessage())); return; }
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(6);
            for (String l : all) pool.execute(() -> {
                long ms;
                try { ms = libv2ray.Libv2ray.measureOutboundDelay(Conf.full(l, false, null, null), "https://www.gstatic.com/generate_204"); }
                catch (Exception e) { ms = -1; }
                pings.put(l, ms);
                ui.post(() -> { if (tab == 1) show(1); });
            });
            pool.shutdown();
        }).start();
    }

    private void select(String link) {
        p.edit().putString("sel", link).apply();
        ipNow = "";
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
        pick.setText("🌍  " + name + "  ▴");
        if (st == Vpn.ON) {
            traffic.setText("⬇ " + size(rx - rx0) + "  (" + size(rx - lastRx) + "/s)     ⬆ " + size(tx - tx0) + "  (" + size(tx - lastTx) + "/s)");
            graph.add(rx - lastRx, tx - lastTx);
        } else traffic.setText("⬇ 0 KB     ⬆ 0 KB");
        lastRx = rx; lastTx = tx;
        if (st == last) { if (st == Vpn.BUSY || !Vpn.msg.isEmpty()) status.setText(Vpn.msg.isEmpty() ? "در حال اتصال…" : Vpn.msg); return; }
        last = st;
        status.setText(st == Vpn.ON ? "وصل شدید ✅" : st == Vpn.BUSY ? "در حال اتصال…" : st == Vpn.BLOCK ? "⛔ اینترنت مسدود است" : Vpn.msg.isEmpty() ? "قطع" : Vpn.msg);
        power.state = st;
        power.invalidate();
        String tn = name.toLowerCase(Locale.ROOT);
        tunnel.setText(st != Vpn.ON ? "وضعیت تونل: —" : tn.contains("tunnel") || tn.contains("تونل") || tn.contains("تانل") ? "این کانفیگ تونل است ✅" : "این کانفیگ تونل نیست");
        ipAfter.setText("آی‌پی بعد از تونل: " + (st == Vpn.ON && !ipNow.isEmpty() ? ipNow : "—"));
        if (st == Vpn.ON) { if (ipNow.isEmpty()) { rx0 = rx; tx0 = tx; ip(true); } else flag.set(cc); }
        else { ipNow = ""; if (st == Vpn.OFF) ip(false); }
    }

    private static String size(long b) { return b < 1048576 ? Math.max(0, b) / 1024 + " KB" : String.format(Locale.US, "%.1f MB", b / 1048576.0); }

    private void ip(boolean through) {
        String session = Vpn.user;
        if (through) ipAfter.setText("آی‌پی بعد از تونل: در حال دریافت…");
        new Thread(() -> {
            String[] found = null;
            for (int i = 0; i < 3 && found == null; i++) try {
                Thread.sleep(through ? 700 + i * 1500L : i * 1000L);
                found = through ? Net.ip(10808, Vpn.user, Vpn.pass) : Net.ip(0, "", "");
            } catch (Exception ignored) {}
            String[] r = found;
            ui.post(() -> {
                if (through != (Vpn.state == Vpn.ON) || through && !session.equals(Vpn.user)) return;
                if (r == null) {
                    if (through && tab == 0) ipAfter.setText("آی‌پی دریافت نشد؛ کانفیگ پاسخ نمی‌دهد (برای تلاش دوباره بزنید)");
                    return;
                }
                String shown = r[0] + " (" + new Locale("fa", r[1]).getDisplayCountry(new Locale("fa")) + ")";
                flag.set(r[1]);
                if (through) { ipNow = shown; cc = r[1]; }
                else p.edit().putString("ip0", shown).putString("cc0", r[1]).apply();
                if (tab == 0) (through ? ipAfter : ipBefore).setText("آی‌پی " + (through ? "بعد از" : "قبل از") + " تونل: " + shown);
            });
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
        Button plus = button("➕ افزودن اشتراک / کانفیگ", v -> {
            EditText e = new EditText(this);
            e.setHint("لینک اشتراک یا کانفیگ‌ها");
            new AlertDialog.Builder(this).setView(e).setPositiveButton("افزودن", (d, w) -> add(e.getText().toString().trim(), false)).show();
        });
        add(c, button("📶 تست پینگ همه", v -> ping()));
        if (!p.getString("sub", "").isEmpty()) c.addView(button("🔄 به‌روزرسانی اشتراک", v -> add(p.getString("sub", ""), true)));
        c.addView(button("⚡ خودکار (سریع‌ترین)", v -> select("")));
        for (String l : links()) add(c, server(l, v -> select(l)));
        add(c, plus);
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
