package com.aghakocholo.client;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.io.InputStream;

final class Ui {
    static final int BG = 0xff090c1c, DIM = 0xff9aa3c7, GREEN = 0xff22e6a8, BLUE = 0xff6d7bff, RED = 0xffff5570, GOLD = 0xffffc857;
    private static Typeface normal, strong;
    private static final android.util.LruCache<String, Bitmap> thumbs = new android.util.LruCache<>(80);

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static Typeface font(Context c, boolean bold) {
        if (normal == null) try {
            normal = Typeface.createFromAsset(c.getAssets(), "fonts/Medium.ttf");
            strong = Typeface.createFromAsset(c.getAssets(), "fonts/Bold.ttf");
        } catch (RuntimeException e) { normal = Typeface.DEFAULT; strong = Typeface.DEFAULT_BOLD; }
        return bold ? strong : normal;
    }
    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setTypeface(font(c, bold));
        t.setGravity(Gravity.CENTER); t.setIncludeFontPadding(true);
        return t;
    }
    static Drawable shape(Context c, int radius, int... colors) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors.length > 1 ? colors : new int[]{colors[0], colors[0]});
        g.setCornerRadius(dp(c, radius)); g.setStroke(dp(c, 1), 0x22ffffff);
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff), g, null);
    }
    static LinearLayout box(Context c, boolean vertical) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    static LinearLayout card(Context c, boolean vertical) {
        LinearLayout l = box(c, vertical);
        l.setBackground(shape(c, 20, 0xe6171d3f, 0xe6111531));
        l.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        return l;
    }
    static void add(LinearLayout parent, View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(parent.getContext(), 5), 0, dp(parent.getContext(), 5));
        parent.addView(v, p);
    }
    /** Equal-width columns. */
    static void pair(LinearLayout parent, View a, View b) {
        LinearLayout row = box(parent.getContext(), false);
        int g = dp(parent.getContext(), 5);
        for (View v : new View[]{a, b}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            p.setMargins(v == a ? 0 : g, 0, v == a ? g : 0, 0);
            p.setMarginStart(v == a ? 0 : g); p.setMarginEnd(v == a ? g : 0);
            row.addView(v, p);
        }
        add(parent, row);
    }

    static Bitmap flag(Context c, String cc, int sample) {
        String key = cc.toLowerCase(java.util.Locale.ROOT) + "/" + sample;
        Bitmap b = thumbs.get(key);
        if (b != null) return b;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        try (InputStream in = c.getAssets().open("flags/" + cc.toLowerCase(java.util.Locale.ROOT) + ".png")) {
            b = BitmapFactory.decodeStream(in, null, o);
        } catch (Exception e) { return null; }
        if (b != null) thumbs.put(key, b);
        return b;
    }
    /** Country code from a flag emoji inside a config name, or null. */
    static String code(String name) {
        int[] p = name.codePoints().toArray();
        for (int i = 0; i + 1 < p.length; i++)
            if (p[i] >= 0x1F1E6 && p[i] <= 0x1F1FF && p[i + 1] >= 0x1F1E6 && p[i + 1] <= 0x1F1FF)
                return "" + (char) (p[i] - 0x1F1A5) + (char) (p[i + 1] - 0x1F1A5);
        return null;
    }

    /** Waving flag filling its view. Source is center-cropped, never stretched. */
    static final class Flag extends View {
        private static final int W = 36, H = 24;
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
            Bitmap b = flag(getContext(), code, 1);
            if (b == null) return;
            cc = code; bmp = b;
            setAlpha(0); animate().alpha(1).setDuration(800).start();
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            fade.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x66090c1c, 0x00090c1c, 0x22090c1c, BG},
                    new float[]{0, .2f, .65f, 1}, Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas c) {
            if (bmp != null) {
                float scale = Math.max(getWidth() * 1.08f / bmp.getWidth(), getHeight() * 1.08f / bmp.getHeight());
                float w = bmp.getWidth() * scale, h = bmp.getHeight() * scale, left = (getWidth() - w) / 2, top = (getHeight() - h) / 2;
                double t = SystemClock.uptimeMillis() / 450.0;
                float amp = getHeight() * .035f;
                for (int y = 0, i = 0; y <= H; y++) for (int x = 0; x <= W; x++, i++) {
                    double phase = x * .36 + y * .12 - t;
                    v[i * 2] = left + w * x / W;
                    v[i * 2 + 1] = top + h * y / H + (float) Math.sin(phase) * amp * (.35f + (float) x / W);
                    int g = 208 + (int) (47 * Math.cos(phase));
                    shade[i] = Color.rgb(g, g, g);
                }
                c.drawBitmapMesh(bmp, W, H, v, 0, shade, 0, paint);
            }
            c.drawRect(0, 0, getWidth(), getHeight(), fade);
        }
    }

    static final class Power extends View {
        int state;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Power(Context c) { super(c); setClickable(true); }
        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * .66f;
            double t = SystemClock.uptimeMillis() / 1000.0;
            int main = state == Vpn.ON ? GREEN : state == Vpn.BLOCK ? RED : state == Vpn.BUSY ? GOLD : BLUE;
            p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(getContext(), 2)); p.setColor(main);
            for (int i = 0; i < 3; i++) {
                float k = state == Vpn.ON ? (float) ((t * .45 + i / 3.0) % 1) : (i + 1) / 3.5f;
                p.setAlpha((int) (150 * (1 - k)));
                c.drawCircle(x, y, r * (1 + .48f * k), p);
            }
            p.setStyle(Paint.Style.FILL); p.setColor(BG); p.setAlpha(255);
            p.setShadowLayer(r * .35f, 0, 0, main);
            c.drawCircle(x, y, r, p);
            p.clearShadowLayer();
            float in = r * (isPressed() ? .80f : .84f);
            p.setShader(new LinearGradient(x - r, y - r, x + r, y + r, main, state == Vpn.ON ? 0xff087f8c : state == Vpn.BLOCK ? 0xff8d1238 : state == Vpn.BUSY ? 0xffd9661f : 0xff7b2ff7, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, in, p);
            p.setShader(null); p.setColor(Color.WHITE); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(r * .09f);
            if (state == Vpn.BUSY) c.drawArc(new RectF(x - r * .93f, y - r * .93f, x + r * .93f, y + r * .93f), (float) (t * 300 % 360), 90, false, p);
            c.drawArc(new RectF(x - r * .32f, y - r * .28f, x + r * .32f, y + r * .36f), -55, 290, false, p);
            c.drawLine(x, y - r * .42f, x, y - r * .02f, p);
            if (isShown() && getWindowVisibility() == VISIBLE && (state == Vpn.ON || state == Vpn.BUSY)) postInvalidateDelayed(33);
        }
        @Override public void setPressed(boolean b) { super.setPressed(b); invalidate(); }
    }

    /** Drifting aurora glows and rising stars behind everything. */
    static final class Aurora extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean running = true;
        Aurora(Context c) { super(c); }
        void run(boolean on) { running = on; if (on) invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            double t = SystemClock.uptimeMillis() / 1000.0;
            int[] colors = {0x555b3df5, 0x3822e1ff, 0x38ff3d9a};
            for (int i = 0; i < 3; i++) {
                float x = w * (.5f + .45f * (float) Math.sin(t * .23 + i * 2.1)), y = h * (.35f + .25f * i + .08f * (float) Math.cos(t * .31 + i)), r = w * .75f;
                p.setShader(new RadialGradient(x, y, r, colors[i], colors[i] & 0xffffff, Shader.TileMode.CLAMP));
                c.drawCircle(x, y, r, p);
            }
            p.setShader(null);
            for (int i = 0; i < 28; i++) {
                float y = h - (float) ((t * (8 + i % 7 * 3) * 2 + i * 197) % h);
                float x = (i * 131 % 100) / 100f * w + (float) Math.sin(t + i) * dp(getContext(), 8);
                p.setColor(Color.WHITE); p.setAlpha((int) (50 + 50 * Math.sin(t * 2 + i)));
                c.drawCircle(x, y, dp(getContext(), 1 + i % 3 * .5f), p);
            }
            if (running) postInvalidateDelayed(40);
        }
    }

    /** One-shot confetti shown when the tunnel comes up. */
    static final class Burst extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long start;
        Burst(Context c) { super(c); }
        void fire() { start = SystemClock.uptimeMillis(); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float k = (SystemClock.uptimeMillis() - start) / 1400f;
            if (start == 0 || k >= 1) return;
            int[] colors = {GREEN, BLUE, GOLD, RED, 0xff22e1ff};
            for (int i = 0; i < 90; i++) {
                double a = i * 2.399;
                float d = getWidth() * (.25f + (i % 9) / 14f) * (1 - (1 - k) * (1 - k) * (1 - k));
                float x = getWidth() / 2f + (float) Math.cos(a) * d, y = getHeight() * .45f + (float) Math.sin(a) * d + getHeight() * .25f * k * k;
                p.setColor(colors[i % 5]); p.setAlpha((int) (255 * (1 - k)));
                c.save(); c.rotate(i * 40 + k * 500, x, y);
                c.drawRoundRect(x - dp(getContext(), 3), y - dp(getContext(), 6), x + dp(getContext(), 3), y + dp(getContext(), 6), 6, 6, p);
                c.restore();
            }
            postInvalidateOnAnimation();
        }
    }

    /** Shrinks while touched and springs back. */
    static void springy(View v) {
        v.setOnTouchListener((x, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) x.animate().scaleX(.93f).scaleY(.93f).setDuration(90).start();
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1).scaleY(1).setDuration(350).setInterpolator(new android.view.animation.OvershootInterpolator(3)).start();
            return false;
        });
    }

    static final class Graph extends View {
        private final float[] h = new float[50];
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Graph(Context c) { super(c); }
        void add(long v) { System.arraycopy(h, 1, h, 0, h.length - 1); h[h.length - 1] = v; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float max = 20480;
            for (float f : h) max = Math.max(max, f);
            Path line = new Path();
            for (int i = 0; i < h.length; i++) {
                float x = getWidth() * i / (h.length - 1f), y = getHeight() - 4 - (getHeight() - 8) * h[i] / max;
                if (i == 0) line.moveTo(x, y); else line.lineTo(x, y);
            }
            Path area = new Path(line);
            area.lineTo(getWidth(), getHeight()); area.lineTo(0, getHeight()); area.close();
            p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, 0, 0, getHeight(), 0x5522e6a8, 0, Shader.TileMode.CLAMP));
            c.drawPath(area, p);
            p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(getContext(), 2)); p.setColor(GREEN);
            c.drawPath(line, p);
        }
    }
}
