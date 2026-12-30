package com.aghakocholo.client;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, Long> pings = new ConcurrentHashMap<>();
    private SharedPreferences p;
    private FrameLayout page;
    private LinearLayout nav;
    private Ui.Flag flag;
    private Ui.Power power;
    private Ui.Graph graph;
    private Ui.Aurora aurora;
    private Ui.Burst burst;
    private int lastState = -1;
    private TextView status, timer, ipBefore, ipAfter, down, up, tunnel, cfgName;
    private ImageView cfgFlag;
    private int tab;
    private String key = "", ipNow = "", cc = "", pending = "start";
    private long lastRx;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        p = getSharedPreferences("s", 0);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(Ui.BG);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(aurora = new Ui.Aurora(this));
        root.addView(flag = new Ui.Flag(this), new FrameLayout.LayoutParams(-1, getResources().getDisplayMetrics().heightPixels / 2));
        FrameLayout safe = new FrameLayout(this);
        safe.setFitsSystemWindows(true);
        LinearLayout col = Ui.box(this, true);
        col.setPadding(dp(16), 0, dp(16), dp(8));
        TextView title = t("آقا کوچولو کلاینت", 20, -1, true);
        title.setShadowLayer(12, 0, 2, 0xff000000);
        col.addView(title, new LinearLayout.LayoutParams(-1, dp(52)));
        col.addView(page = new FrameLayout(this), new LinearLayout.LayoutParams(-1, 0, 1));
        nav = Ui.card(this, false);
        nav.setPadding(dp(4), dp(4), dp(4), dp(4));
        int[] icons = {R.drawable.nav_home, R.drawable.nav_globe, R.drawable.nav_apps, R.drawable.nav_shield};
        String[] names = {"خانه", "کانفیگ‌ها", "پروکسی", "محدودکننده"};
        for (int i = 0; i < 4; i++) {
            int n = i;
            LinearLayout item = Ui.box(this, true);
            item.setGravity(Gravity.CENTER);
            ImageView im = new ImageView(this);
            im.setImageResource(icons[i]);
            item.addView(im, new LinearLayout.LayoutParams(dp(24), dp(24)));
            item.addView(t(names[i], 11, -1, false));
            item.setOnClickListener(v -> {
                show(n);
                im.setTranslationY(-dp(10)); im.setRotation(-20);
                im.animate().translationY(0).rotation(0).setDuration(500).setInterpolator(new android.view.animation.BounceInterpolator()).start();
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(60), 1));
        }
        col.addView(nav);
        safe.addView(col);
        root.addView(safe);
        root.addView(burst = new Ui.Burst(this));
        setContentView(root);
        flag.set(p.getString("cc0", "IR"));
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        show(0);
    }

    private int dp(float v) { return Ui.dp(this, v); }
    private TextView t(String s, float sp, int color, boolean bold) { return Ui.text(this, s, sp, color, bold); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private TextView button(String s, View.OnClickListener c, int... colors) {
        TextView b = t(s, 14, -1, true);
        b.setBackground(Ui.shape(this, 16, colors.length == 0 ? new int[]{0xff222a58} : colors));
        b.setPadding(dp(14), dp(12), dp(14), dp(12));
        b.setOnClickListener(c);
        Ui.springy(b);
        return b;
    }
    private List<String> links() {
        List<String> l = new ArrayList<>();
        for (String s : p.getString("links", "").split("\n")) if (!s.isEmpty()) l.add(s);
        return l;
    }

    private void show(int n) {
        boolean changed = n != tab;
        tab = n;
        page.removeAllViews();
        LinearLayout c = Ui.box(this, true);
        ScrollView s = new ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.addView(c);
        page.addView(s);
        flag.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            LinearLayout item = (LinearLayout) nav.getChildAt(i);
            item.setBackground(i == n ? Ui.shape(this, 16, Ui.BLUE, 0xff7b2ff7) : null);
            int col = i == n ? -1 : Ui.DIM;
            ((ImageView) item.getChildAt(0)).setImageTintList(ColorStateList.valueOf(col));
            ((TextView) item.getChildAt(1)).setTextColor(col);
        }
        if (n == 0) home(c); else if (n == 1) configs(c); else if (n == 2) proxy(c); else limiter(c);
        if (changed || !entered) stagger(c);
        entered = true;
    }

    private boolean entered;

    private void stagger(LinearLayout c) {
        for (int i = 0; i < Math.min(c.getChildCount(), 12); i++) {
            View v = c.getChildAt(i);
            v.setAlpha(0); v.setTranslationY(dp(40)); v.setScaleX(.9f);
            v.animate().alpha(1).translationY(0).scaleX(1).setStartDelay(i * 60L).setDuration(450)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
        }
    }

    private TextView stat(LinearLayout parent, String label) {
        parent.addView(t(label, 11, Ui.DIM, false));
        TextView v = t("—", 15, -1, true);
        v.setTextDirection(View.TEXT_DIRECTION_LTR);
        parent.addView(v);
        return v;
    }

    private void home(LinearLayout c) {
        // the button sits on the lower edge of the half-screen flag
        c.addView(new View(this), new LinearLayout.LayoutParams(1, Math.max(0, getResources().getDisplayMetrics().heightPixels / 2 - dp(186))));
        power = new Ui.Power(this);
        power.setContentDescription("اتصال");
        power.setOnClickListener(v -> {
            if (Vpn.state != Vpn.OFF) startService(new Intent(this, Vpn.class).setAction("stop"));
            else if (links().isEmpty()) { show(1); toast("اول اشتراک اضافه کنید"); }
            else start("start");
        });
        Ui.springy(power);
        c.addView(power, new LinearLayout.LayoutParams(-1, dp(184)));
        c.addView(status = t("", 18, -1, true));
        c.addView(timer = t("", 13, Ui.DIM, false));

        LinearLayout b = Ui.card(this, true), a = Ui.card(this, true);
        ipBefore = stat(b, "آی‌پی قبل از تونل");
        ipAfter = stat(a, "آی‌پی بعد از تونل");
        ipAfter.setTextColor(Ui.GREEN);
        a.setOnClickListener(v -> { if (Vpn.state == Vpn.ON) ip(true); });
        ipBefore.setText(p.getString("ip0", "…"));
        Ui.pair(c, b, a);

        LinearLayout cfg = Ui.card(this, false);
        cfg.addView(cfgFlag = new ImageView(this), new LinearLayout.LayoutParams(dp(40), dp(28)));
        cfgName = t("", 14, -1, true);
        cfgName.setSingleLine(); cfgName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cfg.addView(cfgName, new LinearLayout.LayoutParams(0, -2, 1));
        cfg.addView(t("تغییر", 12, Ui.BLUE, true));
        cfg.setOnClickListener(v -> picker());
        Ui.springy(cfg);
        Ui.add(c, cfg);

        LinearLayout d = Ui.card(this, true), u = Ui.card(this, true);
        down = stat(d, "دانلود");
        up = stat(u, "آپلود");
        Ui.pair(c, d, u);
        c.addView(graph = new Ui.Graph(this), new LinearLayout.LayoutParams(-1, dp(52)));

        LinearLayout tn = Ui.card(this, false);
        tn.addView(tunnel = t("", 13, -1, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView q = button("؟", v -> info("تونل چیست؟", "تونل برای مواقع سخت فیلترینگ است که برای همه اپراتورها کار می‌کند، اما کانفیگ‌هایی که تونل نیستند برای بعضی از اپراتورها کند و برای بعضی به خوبی وصل می‌شوند.\n\nتشخیص تونل فقط از روی نام کانفیگ است."));
        q.setPadding(dp(14), dp(4), dp(14), dp(4));
        tn.addView(q);
        Ui.add(c, tn);
        key = "";
        refresh();
    }

    private Dialog sheet(LinearLayout content, String title) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View handle = new View(this);
        handle.setBackground(Ui.shape(this, 3, 0xff4a5285));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(dp(44), dp(5));
        hp.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(handle, 0, hp);
        TextView head = t(title, 19, -1, true);
        head.setPadding(0, dp(12), 0, dp(8));
        content.addView(head, 1);
        ScrollView s = new ScrollView(this);
        s.addView(content);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xff1b2150, 0xff0c1026});
        float r = dp(32);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(dp(1), 0x556d7bff);
        s.setBackground(bg);
        content.setPadding(dp(20), dp(12), dp(20), dp(24));
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        d.setContentView(s);
        Window w = d.getWindow();
        w.setBackgroundDrawableResource(android.R.color.transparent);
        w.getDecorView().setPadding(0, 0, 0, 0);
        w.setLayout(-1, -2);
        w.setGravity(Gravity.BOTTOM);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        w.setDimAmount(.7f);
        d.show();
        s.setTranslationY(dp(500));
        s.animate().translationY(0).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator(2)).start();
        return d;
    }

    private void info(String title, String message) {
        LinearLayout c = Ui.box(this, true);
        c.addView(t(message, 14, 0xffd5daf5, false));
        Dialog d = sheet(c, title);
        Ui.add(c, button("متوجه شدم", v -> d.dismiss(), Ui.BLUE, 0xff7b2ff7));
    }

    private void picker() {
        if (links().isEmpty()) { show(1); return; }
        LinearLayout list = Ui.box(this, true);
        Dialog d = sheet(list, "انتخاب کانفیگ");
        Ui.add(list, button("خودکار (سریع‌ترین)", v -> { d.dismiss(); select(""); }, Ui.BLUE, 0xff7b2ff7));
        for (String l : links()) Ui.add(list, server(l, v -> { d.dismiss(); select(l); }));
    }

    private View server(String link, View.OnClickListener click) {
        String name = Conf.name(link), code = Ui.code(name);
        boolean sel = link.equals(p.getString("sel", ""));
        LinearLayout row = Ui.card(this, false);
        if (sel) row.setBackground(Ui.shape(this, 20, 0xff24357a, 0xff33206b));
        ImageView im = new ImageView(this);
        if (code != null && Ui.flag(this, code, 8) != null) im.setImageBitmap(Ui.flag(this, code, 8));
        else { im.setImageResource(R.drawable.nav_globe); im.setImageTintList(ColorStateList.valueOf(Ui.DIM)); }
        row.addView(im, new LinearLayout.LayoutParams(dp(40), dp(28)));
        LinearLayout mid = Ui.box(this, true);
        mid.setPadding(dp(10), 0, dp(10), 0);
        TextView n = t(name, 14, -1, true);
        n.setSingleLine(); n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(n);
        mid.addView(t(link.substring(0, link.indexOf(':')).toUpperCase(Locale.ROOT), 11, Ui.DIM, false));
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
        Long ms = pings.get(link);
        if (ms != null) row.addView(t(ms <= 0 ? "قطع" : ms + " ms", 12, ms <= 0 ? Ui.RED : ms < 800 ? Ui.GREEN : Ui.GOLD, true));
        row.setOnClickListener(click);
        Ui.springy(row);
        return row;
    }

    private void select(String link) {
        p.edit().putString("sel", link).apply();
        if (Vpn.state == Vpn.ON) start("start");
        show(tab);
    }

    private void start(String action) {
        pending = action;
        Intent i = VpnService.prepare(this);
        if (i != null) startActivityForResult(i, 1); else onActivityResult(1, RESULT_OK, null);
    }
    @Override protected void onActivityResult(int req, int res, Intent d) {
        if (req == 1 && res == RESULT_OK) startForegroundService(new Intent(this, Vpn.class).setAction(pending));
    }

    private final Runnable tick = new Runnable() { public void run() { if (tab == 0) refresh(); ui.postDelayed(this, 1000); } };
    @Override protected void onResume() { super.onResume(); ui.post(tick); flag.run(true); aurora.run(true); if (power != null) power.invalidate(); }
    @Override protected void onPause() { ui.removeCallbacks(tick); flag.run(false); aurora.run(false); super.onPause(); }

    private static String size(long b) {
        return b < 1048576 ? Math.max(0, b) / 1024 + " KB" : b < 1073741824 ? String.format(Locale.US, "%.1f MB", b / 1048576.0)
                : String.format(Locale.US, "%.2f GB", b / 1073741824.0);
    }

    private void refresh() {
        int st = Vpn.state;
        boolean on = st == Vpn.ON;
        String sel = on ? Vpn.link : p.getString("sel", ""), name = sel.isEmpty() ? "خودکار (سریع‌ترین)" : Conf.name(sel);
        long rx = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid());
        if (on) {
            down.setText(size(rx - Vpn.rx0));
            up.setText(size(android.net.TrafficStats.getUidTxBytes(android.os.Process.myUid()) - Vpn.tx0));
            graph.add(lastRx == 0 ? 0 : rx - lastRx);
            long s = (SystemClock.elapsedRealtime() - Vpn.since) / 1000;
            timer.setText(String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60));
        }
        lastRx = rx;
        if (st == Vpn.BUSY && !Vpn.msg.isEmpty()) status.setText(Vpn.msg);
        String now = st + Vpn.user + Vpn.msg.startsWith("خطا");
        if (now.equals(key)) return;
        key = now;
        status.setText(on ? "متصل و امن" : st == Vpn.BUSY ? "در حال اتصال…" : st == Vpn.BLOCK ? "اینترنت مسدود است" : Vpn.msg.isEmpty() ? "برای اتصال لمس کنید" : Vpn.msg);
        status.setTextColor(on ? Ui.GREEN : st == Vpn.BLOCK ? Ui.RED : -1);
        power.state = st;
        status.setAlpha(0); status.setScaleX(.7f); status.setScaleY(.7f);
        status.animate().alpha(1).scaleX(1).scaleY(1).setDuration(400).start();
        if (st == Vpn.ON && lastState == Vpn.BUSY) burst.fire();
        lastState = st;
        power.invalidate();
        cfgName.setText(name);
        String code = sel.isEmpty() ? null : Ui.code(name);
        android.graphics.Bitmap bm = code == null ? null : Ui.flag(this, code, 8);
        if (bm != null) cfgFlag.setImageBitmap(bm); else cfgFlag.setImageResource(R.drawable.nav_globe);
        String low = name.toLowerCase(Locale.ROOT);
        tunnel.setText(!on ? "وضعیت تونل: —" : low.contains("tunnel") || low.contains("تونل") || low.contains("تانل") ? "این کانفیگ تونل است" : "این کانفیگ تونل نیست");
        ipNow = "";
        ipAfter.setText("—");
        if (on) ip(true);
        else {
            timer.setText(""); down.setText("0 KB"); up.setText("0 KB");
            if (st == Vpn.OFF) ip(false);
        }
    }

    private void ip(boolean through) {
        String session = Vpn.user;
        if (through) ipAfter.setText("…");
        new Thread(() -> {
            String[] found = null;
            for (int i = 0; i < 3 && found == null; i++) try {
                Thread.sleep(700 + i * 1500L);
                found = through ? Net.ip(10808, Vpn.user, Vpn.pass) : Net.ip(0, "", "");
            } catch (Exception ignored) {}
            String[] r = found;
            ui.post(() -> {
                if (through != (Vpn.state == Vpn.ON) || through && !session.equals(Vpn.user)) return;
                if (r == null) { if (through) ipAfter.setText("دریافت نشد ↻"); return; }
                String shown = r[0] + "\n" + new Locale("fa", r[1]).getDisplayCountry(new Locale("fa"));
                flag.set(r[1]);
                if (!through) p.edit().putString("ip0", shown).putString("cc0", r[1]).apply();
                (through ? ipAfter : ipBefore).setText(shown);
            });
        }).start();
    }

    private void configs(LinearLayout c) {
        Ui.add(c, button("＋ افزودن اشتراک یا کانفیگ", v -> addSheet(), Ui.BLUE, 0xff7b2ff7));
        TextView a = button("تست پینگ", v -> ping());
        TextView b = button("به‌روزرسانی", v -> {
            if (p.getString("sub", "").isEmpty()) toast("اشتراکی ثبت نشده"); else importText(p.getString("sub", ""), true);
        });
        Ui.pair(c, a, b);
        if (links().isEmpty()) { Ui.add(c, t("هنوز کانفیگی ندارید", 14, Ui.DIM, false)); return; }
        Ui.add(c, button("خودکار (سریع‌ترین)" + (p.getString("sel", "").isEmpty() ? "  ✓" : ""), v -> select("")));
        for (String l : links()) {
            View row = server(l, v -> select(l));
            row.setOnLongClickListener(v -> {
                LinearLayout ask = Ui.box(this, true);
                ask.addView(t(Conf.name(l), 14, Ui.DIM, false));
                Dialog dlg = sheet(ask, "این کانفیگ حذف شود؟");
                Ui.pair(ask, button("نه", x -> dlg.dismiss()), button("حذف", x -> {
                    dlg.dismiss();
                    List<String> all = links();
                    all.remove(l);
                    SharedPreferences.Editor e = p.edit().putString("links", String.join("\n", all));
                    if (l.equals(p.getString("sel", ""))) e.putString("sel", "");
                    e.apply();
                    show(1);
                }, Ui.RED, 0xff8d1238));
                return true;
            });
            Ui.add(c, row);
        }
        c.addView(t("برای حذف، کانفیگ را نگه دارید", 11, Ui.DIM, false));
    }

    private void addSheet() {
        LinearLayout c = Ui.box(this, true);
        TextView help = t("لینک اشتراک (https) یا کانفیگ‌ها را اینجا بچسبانید", 12, Ui.DIM, false);
        EditText e = new EditText(this);
        e.setHint("vless://   vmess://   https://");
        e.setTextColor(-1); e.setHintTextColor(0xff6a73a6); e.setTextSize(14);
        e.setTypeface(Ui.font(this, false));
        e.setMinLines(4); e.setMaxLines(6); e.setGravity(Gravity.TOP | Gravity.LEFT);
        e.setTextDirection(View.TEXT_DIRECTION_LTR);
        e.setBackground(Ui.shape(this, 18, 0xff090d22));
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.addView(help);
        Ui.add(c, e);
        Dialog d = sheet(c, "افزودن اشتراک");
        Ui.add(c, button("📋  چسباندن از کلیپ‌بورد", v -> {
            ClipData clip = getSystemService(ClipboardManager.class).getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) e.setText(clip.getItemAt(0).coerceToText(this));
            else toast("کلیپ‌بورد خالی است");
        }));
        Ui.add(c, button("افزودن", v -> {
            String in = e.getText().toString().trim();
            if (in.isEmpty()) { toast("چیزی وارد نشده"); return; }
            d.dismiss();
            importText(in, false);
        }, Ui.BLUE, 0xff7b2ff7));
    }

    private final Runnable redraw = () -> { if (tab == 1) show(1); };

    private void ping() {
        List<String> all = links();
        toast("در حال تست " + all.size() + " کانفیگ…");
        new Thread(() -> {
            try { Vpn.initCore(this); } catch (Exception e) { ui.post(() -> toast("خطا: " + e.getMessage())); return; }
            ExecutorService pool = Executors.newFixedThreadPool(6);
            for (String l : all) pool.execute(() -> {
                long ms;
                try { ms = libv2ray.Libv2ray.measureOutboundDelay(Conf.full(l, false, null, null), "https://www.gstatic.com/generate_204"); }
                catch (Exception e) { ms = -1; }
                pings.put(l, ms);
                ui.removeCallbacks(redraw);
                ui.postDelayed(redraw, 300);
            });
            pool.shutdown();
        }).start();
    }

    private static String get(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(10000); h.setReadTimeout(10000);
        h.setRequestProperty("User-Agent", "v2rayNG/1.10");
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0 && o.size() < 4_000_000; ) o.write(buf, 0, n);
            return o.toString("UTF-8");
        } finally { h.disconnect(); }
    }

    private void importText(String in, boolean update) {
        new Thread(() -> {
            try {
                boolean sub = in.startsWith("https://") || in.startsWith("http://") && !in.contains("@");
                String body = sub ? get(in) : in;
                if (!body.contains("://")) body = Conf.b64(body);
                LinkedHashSet<String> all = new LinkedHashSet<>(), fresh = new LinkedHashSet<>();
                for (String l : body.split("[\\r\\n]+")) try { Conf.outbound(l.trim()); fresh.add(l.trim()); } catch (Exception ignored) {}
                if (fresh.isEmpty()) throw new Exception("کانفیگ پشتیبانی‌شده‌ای پیدا نشد");
                ui.post(() -> {
                    if (!update) all.addAll(links());
                    all.addAll(fresh);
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

    private void toggle(LinearLayout c, String label, String hint, String k, boolean def) {
        LinearLayout row = Ui.card(this, false), texts = Ui.box(this, true);
        TextView a = t(label, 15, -1, true), b = t(hint, 11, Ui.DIM, false);
        a.setGravity(Gravity.START); b.setGravity(Gravity.START);
        Ui.add(texts, a); texts.addView(b);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        Switch s = new Switch(this);
        s.setChecked(p.getBoolean(k, def));
        s.setOnCheckedChangeListener((v, on) -> {
            p.edit().putBoolean(k, on).apply();
            if (Vpn.state == Vpn.ON) start("start");
        });
        row.addView(s);
        Ui.add(c, row);
    }

    private void proxy(LinearLayout c) {
        toggle(c, "مسدودکننده تبلیغات", "مسدودسازی دامنه‌های تبلیغاتی", "ads", true);
        toggle(c, "تونل برنامه‌های انتخابی", "بقیه برنامه‌ها مستقیم وصل می‌شوند", "split", false);
        c.addView(t("بعد از تغییر انتخاب‌ها، قطع و دوباره وصل کنید", 11, Ui.DIM, false));
        Set<String> sel = new HashSet<>(p.getStringSet("apps", new HashSet<>())), seen = new HashSet<>();
        PackageManager pm = getPackageManager();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            LinearLayout row = Ui.card(this, false);
            ImageView im = new ImageView(this);
            im.setImageDrawable(r.loadIcon(pm));
            row.addView(im, new LinearLayout.LayoutParams(dp(36), dp(36)));
            CheckBox x = new CheckBox(this);
            x.setText(r.loadLabel(pm)); x.setTextColor(-1); x.setTypeface(Ui.font(this, false)); x.setChecked(sel.contains(pkg));
            x.setOnCheckedChangeListener((v, on) -> {
                if (on) sel.add(pkg); else sel.remove(pkg);
                p.edit().putStringSet("apps", new HashSet<>(sel)).apply();
            });
            row.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
            Ui.add(c, row);
        }
    }

    private void limiter(LinearLayout c) {
        LinearLayout info = Ui.card(this, true);
        info.addView(t("محدودکننده اینترنت", 20, -1, true));
        info.addView(t("ترافیک برنامه‌ها دور ریخته می‌شود و به فیلترشکن نیازی ندارد.\nبعضی ترافیک‌های سیستمی (تماس VoLTE، هات‌اسپات و سرویس‌های اپراتور) از VPN عبور نمی‌کنند. برای ماندگاری، Always-on و Block without VPN را روشن کنید.", 13, Ui.DIM, false));
        Ui.add(c, info);
        Ui.add(c, button("قطع کامل اینترنت", v -> { p.edit().putBoolean("block", true).apply(); start("block"); show(0); }, Ui.RED, 0xff8d1238));
        Ui.add(c, button("رفع مسدودی", v -> { p.edit().putBoolean("block", false).apply(); startService(new Intent(this, Vpn.class).setAction("stop")); show(0); }, 0xff0f9f75, 0xff087f8c));
        LinearLayout d = Ui.card(this, true), u = Ui.card(this, true);
        stat(d, "دانلود گوشی").setText(size(android.net.TrafficStats.getTotalRxBytes()));
        stat(u, "آپلود گوشی").setText(size(android.net.TrafficStats.getTotalTxBytes()));
        Ui.pair(c, d, u);
        c.addView(t("از آخرین روشن شدن گوشی", 11, Ui.DIM, false));
    }
}
