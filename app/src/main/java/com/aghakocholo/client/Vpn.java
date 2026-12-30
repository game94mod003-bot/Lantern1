package com.aghakocholo.client;

import android.app.*;
import android.content.*;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import libv2ray.*;

public class Vpn extends VpnService implements CoreCallbackHandler {
    static final int OFF = 0, BUSY = 1, ON = 2, BLOCK = 3;
    static volatile int state = OFF;
    static volatile boolean cancel;
    static volatile long since, rx0, tx0;
    static volatile String msg = "", link = "", user = "", pass = "";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ParcelFileDescriptor tun;
    private CoreController core;

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String act = i == null || i.getAction() == null ? "" : i.getAction();
        if (act.equals("stop")) { cancel = true; worker.execute(() -> { close(); state = OFF; msg = ""; stopSelf(); }); return START_NOT_STICKY; }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("v", "VPN", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "v").setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle("آقا کوچولو کلاینت").setContentIntent(open).build());
        boolean block = act.equals("block") || (!act.equals("start") && prefs().getBoolean("block", false));
        state = BUSY;
        worker.execute(() -> {
            cancel = false;
            try {
                close();
                if (block) block(); else connect();
            } catch (Throwable e) {
                close(); state = OFF; msg = cancel ? "" : "خطا: " + e.getMessage(); stopSelf();
            }
        });
        return START_STICKY;
    }

    private SharedPreferences prefs() { return getSharedPreferences("s", 0); }

    private Builder base() {
        return new Builder().setSession("آقا کوچولو").setMtu(1500).addAddress("10.10.0.2", 30)
                .addAddress("fd00::2", 126).addRoute("0.0.0.0", 0).addRoute("::", 0);
    }

    /** Nobody reads this tunnel, so every packet routed into it is dropped. */
    private void block() throws Exception {
        tun = base().establish();
        if (tun == null) throw new Exception("مجوز VPN داده نشده");
        state = BLOCK; msg = "";
    }

    static synchronized void initCore(Context c) throws IOException {
        for (String f : new String[]{"geoip.dat", "geosite.dat"}) {
            File out = new File(c.getFilesDir(), f);
            long stamp = new File(c.getApplicationInfo().sourceDir).lastModified();
            if (out.exists() && out.lastModified() >= stamp) continue;
            try (InputStream in = c.getAssets().open(f)) { Files.copy(in, out.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        }
        go.Seq.setContext(c.getApplicationContext());
        Libv2ray.initCoreEnv(c.getFilesDir().getAbsolutePath(), "");
    }

    private void connect() throws Exception {
        initCore(this);
        SharedPreferences p = prefs();
        String chosen = p.getString("sel", "");
        if (chosen.isEmpty()) chosen = fastest(p.getString("links", ""));
        link = chosen;
        user = UUID.randomUUID().toString(); pass = UUID.randomUUID().toString();
        Builder b = base().addDnsServer("1.1.1.1");
        Set<String> apps = p.getStringSet("apps", Collections.emptySet());
        int added = 0;
        if (p.getBoolean("split", false)) for (String a : apps)
            try { if (!a.equals(getPackageName())) { b.addAllowedApplication(a); added++; } } catch (Exception ignored) {}
        if (p.getBoolean("split", false) && added == 0) throw new Exception("هیچ برنامه‌ای برای تونل انتخاب نشده");
        if (added == 0) b.addDisallowedApplication(getPackageName()); // core sockets must bypass the VPN
        tun = b.establish();
        if (tun == null) throw new Exception("مجوز VPN داده نشده");
        core = Libv2ray.newCoreController(this);
        core.startLoop(Conf.full(chosen, p.getBoolean("ads", true), user, pass), tun.getFd());
        if (!core.getIsRunning()) throw new Exception("هسته اجرا نشد");
        since = android.os.SystemClock.elapsedRealtime();
        rx0 = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid());
        tx0 = android.net.TrafficStats.getUidTxBytes(android.os.Process.myUid());
        state = ON; msg = "";
    }

    private String fastest(String links) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Callable<Object[]>> jobs = new ArrayList<>();
        for (String l : links.split("\n")) if (!l.isEmpty()) jobs.add(() ->
                new Object[]{Libv2ray.measureOutboundDelay(Conf.full(l, false, null, null), "https://www.gstatic.com/generate_204"), l});
        msg = "در حال تست " + jobs.size() + " کانفیگ…";
        String best = null; long ms = Long.MAX_VALUE;
        CompletionService<Object[]> done = new ExecutorCompletionService<>(pool);
        for (Callable<Object[]> j : jobs) done.submit(j);
        long end = System.currentTimeMillis() + 40000;
        for (int left = jobs.size(); left > 0 && System.currentTimeMillis() < end && !cancel; ) try {
            Future<Object[]> f = done.poll(200, TimeUnit.MILLISECONDS);
            if (f == null) continue;
            left--;
            Object[] r = f.get();
            long d = (Long) r[0];
            if (d > 0 && d < ms) { ms = d; best = (String) r[1]; }
        } catch (Exception ignored) {}
        pool.shutdownNow();
        if (cancel) throw new Exception("لغو شد");
        if (best == null) throw new Exception("هیچ کانفیگی جواب نداد");
        return best;
    }

    private void close() {
        try { if (core != null) core.stopLoop(); } catch (Exception ignored) {}
        core = null;
        try { if (tun != null) tun.close(); } catch (IOException ignored) {}
        tun = null;
    }

    @Override public void onRevoke() { worker.execute(() -> { close(); state = OFF; stopSelf(); }); }
    @Override public void onDestroy() { close(); state = OFF; worker.shutdown(); super.onDestroy(); }
    @Override public long startup() { return 0; }
    @Override public long shutdown() { return 0; }
    @Override public long onEmitStatus(long code, String s) { return 0; }
}
