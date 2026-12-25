package com.abulix.lixnet;

/** Turns cumulative byte counters into totals and speeds. Pure Java, unit tested. */
public final class TrafficMonitor {
    private long rx, tx, rxSpeed, txSpeed, lastRx, lastTx, lastMs;
    private boolean running;

    public TrafficMonitor(long savedRx, long savedTx) { rx = savedRx; tx = savedTx; }

    public void start(long nowRx, long nowTx, long nowMs) {
        lastRx = nowRx; lastTx = nowTx; lastMs = nowMs; running = true;
    }
    public void sample(long nowRx, long nowTx, long nowMs) {
        if (!running || nowRx < 0 || nowTx < 0) return;
        long dt = Math.max(1, nowMs - lastMs);
        long dRx = Math.max(0, nowRx - lastRx), dTx = Math.max(0, nowTx - lastTx);
        rx += dRx; tx += dTx;
        rxSpeed = dRx * 1000 / dt; txSpeed = dTx * 1000 / dt;
        lastRx = nowRx; lastTx = nowTx; lastMs = nowMs;
    }
    public void stop() { running = false; rxSpeed = 0; txSpeed = 0; }
    public void reset() { rx = 0; tx = 0; }
    public boolean running() { return running; }
    public long rx() { return rx; }
    public long tx() { return tx; }
    public long rxSpeed() { return rxSpeed; }
    public long txSpeed() { return txSpeed; }
}
