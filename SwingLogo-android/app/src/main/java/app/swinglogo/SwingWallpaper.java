package app.swinglogo;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import java.io.File;
import android.graphics.*;
import android.service.wallpaper.WallpaperService;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.VelocityTracker;

public class SwingWallpaper extends WallpaperService {
    static final String PREFS = "swing";
    @Override public Engine onCreateEngine() { return new Swing(); }

    class Swing extends Engine implements Choreographer.FrameCallback, SharedPreferences.OnSharedPreferenceChangeListener {
        SharedPreferences prefs;
        int ink;
        final Pendulum p = new Pendulum();
        final Paint wall = new Paint(Paint.DITHER_FLAG), glow = new Paint(Paint.DITHER_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG), pic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
            atop = new Paint(Paint.FILTER_BITMAP_FLAG);
        final Path path = new Path();
        Bitmap logo, side, photo;
        String photoKey = "";
        int W, H, still;
        float S, artH, ox, oy;
        long last;
        boolean dark, visible, queued;
        VelocityTracker vel;

        @Override public void onCreate(SurfaceHolder h) {
            super.onCreate(h);
            setTouchEventsEnabled(true);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
            prefs.registerOnSharedPreferenceChangeListener(this);
        }
        @Override public void onSharedPreferenceChanged(SharedPreferences sp, String key) { // settings changed: apply them at once
            if (W > 0) { layout(); wake(); }
        }
        void layout() { // logo size and rope length come from the settings screen
            S = Math.min(W, H) * prefs.getInt("size", 46) / 100f;
            float ah = S * LH / LW;
            float rope = Math.min(H * prefs.getInt("rope", 50) / 100f, (H - ah - S * .15f) / 1.25f);
            p.resize(Math.max(S * .3f, rope), Math.max(W * .1f, W / 2f - S * .55f));
            dress();
        }
        boolean night() {
            return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        }
        @Override public void onSurfaceChanged(SurfaceHolder h, int f, int w, int ht) {
            super.onSurfaceChanged(h, f, w, ht);
            W = w; H = ht; p.held = false;
            layout();
            wake();
        }
        void dress() { // load the look for light or dark mode
            dark = night();
            artH = S * LH / LW;
            loadPhoto();
            String o = prefs.getString("outline", "auto");
            ink = (photo != null ? photoIsDark : dark) ? Color.WHITE : Color.BLACK;
            if (!o.equals("auto")) try { ink = Color.parseColor(o); } catch (IllegalArgumentException ignored) { }
            boolean darkInk = .3f * Color.red(ink) + .59f * Color.green(ink) + .11f * Color.blue(ink) < 64;
            Bitmap base = drawLogo(Math.max(1, Math.round(S)), Math.max(1, Math.round(artH)), ink);
            atop.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            logo = base.copy(Bitmap.Config.ARGB_8888, true); // glossy front face
            Canvas k = new Canvas(logo);
            Paint gl = new Paint();
            gl.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            gl.setShader(new LinearGradient(0, 0, S * .4f, artH, new int[]{0x52FFFFFF, 0x00FFFFFF, 0x33000000},
                new float[]{0, .45f, 1}, Shader.TileMode.CLAMP));
            k.drawRect(0, 0, logo.getWidth(), logo.getHeight(), gl);
            side = base.copy(Bitmap.Config.ARGB_8888, true); // darker copy stacked behind for thickness
            Paint sp = new Paint();
            sp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            sp.setColor(darkInk ? 0x80464652 : 0x73000000);
            new Canvas(side).drawRect(0, 0, side.getWidth(), side.getHeight(), sp);
            wall.setColor(dark ? 0xFF17131B : 0xFFF1EFF4);
            int[] c = dark ? new int[]{0xFF332D38, 0xFF1B1720, 0xFF0C0A0F} : new int[]{0xFFFFFFFF, 0xFFF4F2F6, 0xFFD8D4DE};
            glow.setShader(new RadialGradient(W / 2f, H * .42f, (float) Math.hypot(W, H) * .62f, c,
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        }
        boolean photoIsDark;
        // your own wallpaper photo, cropped to fill the screen; the logo hangs on top of it
        void loadPhoto() {
            long stamp = prefs.getLong("bg", 0);
            File f = new File(getFilesDir(), "background.jpg");
            String key = stamp + "x" + W + "x" + H;
            if (stamp == 0 || !f.exists()) { photo = null; photoKey = ""; return; }
            if (key.equals(photoKey) && photo != null) return;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            if (o.outWidth <= 0) { photo = null; return; }
            int sample = 1;
            while (o.outWidth / (sample * 2) >= W && o.outHeight / (sample * 2) >= H) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap src = BitmapFactory.decodeFile(f.getPath(), o);
            if (src == null) { photo = null; return; }
            float k = Math.max((float) W / src.getWidth(), (float) H / src.getHeight());
            float cw = W / k, ch = H / k, cx = (src.getWidth() - cw) / 2, cy = (src.getHeight() - ch) / 2;
            photo = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            new Canvas(photo).drawBitmap(src, new Rect(Math.round(cx), Math.round(cy), Math.round(cx + cw), Math.round(cy + ch)),
                new Rect(0, 0, W, H), new Paint(Paint.FILTER_BITMAP_FLAG));
            src.recycle();
            Bitmap tiny = Bitmap.createScaledBitmap(photo, 12, 12, true); // is the photo mostly dark? then a white outline reads best
            long sum = 0;
            for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) {
                int c = tiny.getPixel(x, y);
                sum += (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10;
            }
            photoIsDark = sum / 144 < 128;
            photoKey = key;
        }
        static final float LW = 1973, LH = 1123;
        // the logo, drawn from its shapes: outline in the ink colour, purple and orange drops
        Bitmap drawLogo(int w, int h, int ink) {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas k = new Canvas(b);
            k.scale(w / LW, h / LH);
            float cl = 561.5f, cr = 1411.5f, cy = 561.5f, r = 561.5f;
            Path outer = new Path(), t = new Path();
            outer.addCircle(cl, cy, r, Path.Direction.CW);
            t.addCircle(cr, cy, r, Path.Direction.CW); outer.op(t, Path.Op.UNION);
            t.reset(); t.addRect(cl, 0, cr, cy, Path.Direction.CW); outer.op(t, Path.Op.UNION);
            outer.op(drop(cl, cy, 349.5f, true), Path.Op.DIFFERENCE);
            outer.op(drop(cr, cy, 349.5f, false), Path.Op.DIFFERENCE);
            t.reset(); t.addRect(cl, 483.5f, LW + 10, 639.5f, Path.Direction.CW); outer.op(t, Path.Op.DIFFERENCE);
            Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
            f.setColor(ink); k.drawPath(outer, f);
            f.setColor(0xFF800080); k.drawPath(drop(cl, cy, 241.5f, true), f);
            f.setColor(0xFFF7941D); k.drawPath(drop(1416.5f, cy, 241.5f, false), f);
            return b;
        }
        Path drop(float cx, float cy, float r, boolean right) { // a circle with one square corner on top
            Path p = new Path(), q = new Path();
            p.addCircle(cx, cy, r, Path.Direction.CW);
            if (right) q.addRect(cx, cy - r, cx + r, cy, Path.Direction.CW);
            else q.addRect(cx - r, cy - r, cx, cy, Path.Direction.CW);
            p.op(q, Path.Op.UNION);
            return p;
        }
        @Override public void onVisibilityChanged(boolean v) { visible = v; if (v) wake(); else stop(); }
        @Override public void onSurfaceDestroyed(SurfaceHolder h) { visible = false; stop(); super.onSurfaceDestroyed(h); }
        @Override public void onDestroy() { stop(); prefs.unregisterOnSharedPreferenceChangeListener(this); if (vel != null) { vel.recycle(); vel = null; } super.onDestroy(); }
        void stop() { queued = false; p.held = false; Choreographer.getInstance().removeFrameCallback(this); }
        void wake() { still = 0; if (!queued && visible) { queued = true; last = 0; Choreographer.getInstance().postFrameCallback(this); } }

        @Override public void doFrame(long t) {
            queued = false;
            if (!visible || W == 0) return;
            if (dark != night()) dress();
            if (last != 0) p.advance((t - last) / 1e9f);
            last = t;
            SurfaceHolder h = getSurfaceHolder();
            Canvas c = null;
            try { c = h.lockHardwareCanvas(); if (c != null) render(c); }
            catch (IllegalStateException ignored) { }
            finally { if (c != null) h.unlockCanvasAndPost(c); }
            still = p.resting() ? still + 1 : 0;
            if (still < 40) { queued = true; Choreographer.getInstance().postFrameCallback(this); } // sleep when still: saves battery
        }
        void band(Canvas c, float dx, float dy, int color) {
            float d = Math.max(1, (float) Math.hypot(p.x, p.y)), nx = p.y / d, ny = -p.x / d;
            float sag = d < p.L ? (float) Math.sqrt(p.L * p.L - d * d) * .75f : 0, cx = W / 2f + dx;
            path.reset();
            path.moveTo(cx, -10);
            path.quadTo(cx + p.x / 2 + nx * p.ripple, p.y / 2 + ny * p.ripple + sag + dy, cx + p.x, p.y + dy);
            line.setStrokeWidth(Math.max(4, S * .02f * (float) Math.sqrt(p.L / Math.max(d, p.L * .9f))));
            line.setColor(color);
            c.drawPath(path, line);
        }
        void render(Canvas c) {
            if (photo != null) c.drawBitmap(photo, 0, 0, null);
            else { c.drawRect(0, 0, W, H, wall); c.drawRect(0, 0, W, H, glow); }
            float r = S * .034f, deg = (float) Math.toDegrees(p.angle);
            band(c, 0, 0, 0xFFF7941D);
            line.setStrokeWidth(line.getStrokeWidth() * .3f);
            line.setColor(0x99FFE1CD);
            c.drawPath(path, line);
            float D = S * .05f, cs = (float) Math.cos(p.yaw), ex = (float) Math.sin(p.yaw) * D * 1.6f + D * .35f, ey = D * .3f;
            int n = Math.max(4, (int) Math.ceil(Math.hypot(ex, ey) / 1.5));
            c.save();
            c.translate(W / 2f + p.x, p.y); c.rotate(deg);
            for (int i = n; i >= 1; i--) { // stacked edge layers give the logo depth
                c.save(); c.translate(ex * i / n, ey * i / n); c.scale(cs, 1);
                c.drawBitmap(side, -S / 2, r * .6f, pic); c.restore();
            }
            c.scale(cs, 1);
            c.drawBitmap(logo, -S / 2, r * .6f, pic);
            c.restore();
            line.setStrokeWidth(r * .5f);
            line.setColor(ink);
            c.drawCircle(W / 2f + p.x, p.y, r, line);
        }
        boolean hit(float X, float Y) {
            double dx = X - W / 2f - p.x, dy = Y - p.y, cs = Math.cos(p.angle), sn = Math.sin(p.angle);
            double a = dx * cs + dy * sn, b = -dx * sn + dy * cs, pad = S * .12;
            return Math.abs(a) < S / 2 + pad && b > -pad && b < artH + pad;
        }
        @Override public void onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (!hit(e.getX(), e.getY())) return;
                    p.held = true; p.vx = p.vy = 0;
                    ox = e.getX() - p.x; oy = e.getY() - p.y; p.tx = p.x; p.ty = p.y;
                    if (vel == null) vel = VelocityTracker.obtain(); else vel.clear();
                    vel.addMovement(e); wake(); break;
                case MotionEvent.ACTION_MOVE:
                    if (!p.held) return;
                    vel.addMovement(e);
                    p.tx = e.getX() - ox; p.ty = e.getY() - oy; wake(); break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!p.held) return;
                    vel.addMovement(e); vel.computeCurrentVelocity(1000);
                    p.release(vel.getXVelocity(), vel.getYVelocity()); wake(); break;
            }
        }
    }
}
