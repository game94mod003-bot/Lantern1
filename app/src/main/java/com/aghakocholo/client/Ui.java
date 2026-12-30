package com.aghakocholo.client;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;

final class Ui {
    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static GradientDrawable card(Context c, int radius, int... colors) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors.length > 1 ? colors : new int[]{colors[0], colors[0]});
        g.setCornerRadius(dp(c, radius)); g.setStroke(dp(c, 1), 0x30ffffff);
        return g;
    }
    static Bitmap flag(Context c, String cc) {
        try (InputStream in = c.getAssets().open("flags/" + cc.toLowerCase(java.util.Locale.ROOT) + ".png")) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) { return null; }
    }
    /** Country code from a flag emoji inside a config name, or null. */
    static String code(String name) {
        int[] p = name.codePoints().toArray();
        for (int i = 0; i + 1 < p.length; i++)
            if (p[i] >= 0x1F1E6 && p[i] <= 0x1F1FF && p[i + 1] >= 0x1F1E6 && p[i + 1] <= 0x1F1FF)
                return "" + (char) (p[i] - 0x1F1A5) + (char) (p[i + 1] - 0x1F1A5);
        return null;
    }

    /** Full-width waving cloth: mesh warp plus light/shadow per fold, cross-faded into the dark background. */
    static final class Flag extends View {
        private static final int W = 30, H = 18;
        private final float[] v = new float[(W + 1) * (H + 1) * 2];
        private final int[] shade = new int[(W + 1) * (H + 1)];
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), fade = new Paint();
        private Bitmap bmp;
        private String cc = "";
        private boolean running;
        private final Runnable frame = new Runnable() { public void run() { invalidate(); if (running) postDelayed(this, 33); } };
        Flag(Context c) { super(c); }
        void run(boolean on) { running = on; removeCallbacks(frame); if (on) post(frame); }
        void set(String code) {
            if (code.equals(cc)) return;
            Bitmap b = flag(getContext(), code);
            if (b == null) return;
            cc = code; bmp = b; setTranslationX(getWidth() * .3f); setScaleX(1.2f);
            animate().translationX(0).scaleX(1).setDuration(900).start();
            invalidate();
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            fade.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x550a0e23, 0x990a0e23, 0xff0a0e23}, new float[]{0, .45f, .82f}, Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas c) {
            if (bmp != null) {
                float w = getWidth() * 1.12f, h = getHeight() * .62f, left = -getWidth() * .06f, top = dp(getContext(), 20);
                double t = SystemClock.uptimeMillis() / 420.0;
                for (int y = 0, i = 0; y <= H; y++) for (int x = 0; x <= W; x++, i++) {
                    double phase = x * .42 + y * .14 - t;
                    float amp = h * .045f * (.25f + (float) x / W);
                    v[i * 2] = left + w * x / W + (float) Math.cos(phase) * amp * .35f;
                    v[i * 2 + 1] = top + h * y / H + (float) Math.sin(phase) * amp;
                    int g = 205 + (int) (50 * Math.cos(phase));
                    shade[i] = Color.rgb(g, g, g);
                }
                c.drawBitmapMesh(bmp, W, H, v, 0, shade, 0, paint);
            }
            c.drawRect(0, 0, getWidth(), getHeight(), fade);
        }
    }

    /** Glowing connect button: breathing halo, ripples when on, spinning arc while connecting. */
    static final class Power extends View {
        int state;
        private boolean running;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Runnable frame = new Runnable() { public void run() { invalidate(); if (running) postDelayed(this, 33); } };
        Power(Context c) { super(c); setClickable(true); }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); running = true; post(frame); }
        @Override protected void onDetachedFromWindow() { running = false; removeCallbacks(frame); super.onDetachedFromWindow(); }
        @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); running = v == VISIBLE; removeCallbacks(frame); if (running) post(frame); }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * .62f;
            double t = SystemClock.uptimeMillis() / 1000.0;
            int main = state == Vpn.ON ? 0xff19e6a0 : state == Vpn.BLOCK ? 0xffff4d68 : state == Vpn.BUSY ? 0xffffc247 : 0xff6c7cff;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(r * .025f);
            if (state == Vpn.ON) for (int i = 0; i < 3; i++) {
                float k = (float) ((t * .5 + i / 3.0) % 1);
                p.setColor(main); p.setAlpha((int) (140 * (1 - k)));
                c.drawCircle(x, y, r * (1 + .55f * k), p);
            }
            p.setStyle(Paint.Style.FILL);
            float halo = r * (1.35f + .06f * (float) Math.sin(t * 2.2));
            p.setShader(new RadialGradient(x, y, halo, new int[]{main & 0xffffff | 0x99000000, main & 0xffffff}, new float[]{.55f, 1}, Shader.TileMode.CLAMP));
            p.setAlpha(255); c.drawCircle(x, y, halo, p);
            p.setShader(new LinearGradient(x - r, y - r, x + r, y + r, 0xff252e66, 0xff0d1230, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, r * (isPressed() ? .95f : 1), p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(r * .07f); p.setColor(main);
            RectF ring = new RectF(x - r * .86f, y - r * .86f, x + r * .86f, y + r * .86f);
            c.drawArc(ring, state == Vpn.BUSY ? (float) (t * 320 % 360) : -90, state == Vpn.BUSY ? 100 : 360, false, p);
            p.setStrokeWidth(r * .1f); p.setColor(Color.WHITE);
            c.drawArc(new RectF(x - r * .34f, y - r * .34f, x + r * .34f, y + r * .34f), -55, 290, false, p);
            c.drawLine(x, y - r * .5f, x, y - r * .06f, p);
        }
    }

    /** Live speed history. */
    static final class Graph extends View {
        private final float[][] h = new float[2][40];
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Graph(Context c) { super(c); }
        void add(long down, long up) {
            for (float[] a : h) System.arraycopy(a, 1, a, 0, a.length - 1);
            h[0][39] = down; h[1][39] = up; invalidate();
        }
        @Override protected void onDraw(Canvas c) {
            float max = 10240;
            for (float[] a : h) for (float f : a) max = Math.max(max, f);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(getContext(), 2));
            for (int s = 0; s < 2; s++) {
                Path path = new Path();
                for (int i = 0; i < 40; i++) {
                    float x = getWidth() * i / 39f, y = getHeight() - 4 - (getHeight() - 8) * h[s][i] / max;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                p.setColor(s == 0 ? 0xff19e6a0 : 0xff6c7cff);
                c.drawPath(path, p);
            }
        }
    }
}
