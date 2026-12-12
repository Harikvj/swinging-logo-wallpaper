package app.swinglogo;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Settings: logo size, rope length and outline colour, plus a button to set the wallpaper. */
public class MainActivity extends Activity {
    static final String[][] COLS = {{"auto", "Match light/dark mode"}, {"#FFFFFF", "White"}, {"#000000", "Black"},
        {"#800080", "Purple"}, {"#F7941D", "Orange"}, {"#8A8A94", "Grey"}};
    SharedPreferences prefs;
    float dp;
    final List<View> swatches = new ArrayList<>();
    TextView bgState;
    static final int PICK = 7;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(SwingWallpaper.PREFS, MODE_PRIVATE);
        dp = getResources().getDisplayMetrics().density;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = px(24);
        col.setPadding(pad, pad, pad, pad);

        col.addView(text("Swinging Logo", 26, true));
        TextView hint = text("Changes show on the wallpaper straight away.", 15, false);
        hint.setPadding(0, px(4), 0, px(20));
        col.addView(hint);

        col.addView(text("Background", 17, true));
        bgState = text("", 15, false);
        bgState.setPadding(0, px(4), 0, px(8));
        col.addView(bgState);
        LinearLayout bgRow = new LinearLayout(this);
        bgRow.setPadding(0, 0, 0, px(24));
        Button pick = new Button(this);
        pick.setText("Choose photo");
        pick.setOnClickListener(x -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            try { startActivityForResult(Intent.createChooser(i, "Choose your wallpaper photo"), PICK); }
            catch (ActivityNotFoundException e) { bgState.setText("No photo picker found on this tablet."); }
        });
        bgRow.addView(pick);
        Button plain = new Button(this);
        plain.setText("Use plain");
        plain.setOnClickListener(x -> { prefs.edit().putLong("bg", 0).apply(); showBg(); });
        bgRow.addView(plain);
        col.addView(bgRow);
        showBg();

        col.addView(slider("Logo size", "size", 20, 70, 46));
        col.addView(slider("Rope length", "rope", 20, 70, 50));

        col.addView(text("Outline colour", 17, true));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, px(10), 0, px(24));
        for (String[] c : COLS) {
            View v = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(44), px(44));
            lp.rightMargin = px(12);
            v.setLayoutParams(lp);
            v.setTag(c[0]);
            v.setContentDescription(c[1] + " outline");
            v.setOnClickListener(x -> { prefs.edit().putString("outline", (String) x.getTag()).apply(); mark(); });
            swatches.add(v);
            row.addView(v);
        }
        col.addView(row);
        mark();

        Button set = new Button(this);
        set.setText("Set as wallpaper");
        set.setOnClickListener(x -> setWallpaper());
        col.addView(set);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
    }

    int px(float v) { return Math.round(v * dp); }

    void showBg() {
        bgState.setText(prefs.getLong("bg", 0) != 0 ? "Your photo, with the logo hanging on top."
            : "Plain light or dark. Choose your usual wallpaper photo to put the logo on it.");
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        bgState.setText("Loading photo...");
        android.net.Uri uri = data.getData();
        new Thread(() -> { // copy a screen-sized version into the app, so it keeps working
            String msg;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
                int sample = 1;
                while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= 2560) sample *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = sample;
                Bitmap b;
                try (InputStream in = getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
                if (b == null) throw new Exception("not an image");
                try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "background.jpg"))) {
                    b.compress(Bitmap.CompressFormat.JPEG, 92, out);
                }
                prefs.edit().putLong("bg", System.currentTimeMillis()).apply();
                msg = null;
            } catch (Exception e) {
                msg = "Couldn't use that photo. Try another one.";
            }
            String m = msg;
            runOnUiThread(() -> { if (m != null) bgState.setText(m); else showBg(); });
        }).start();
    }

    TextView text(String s, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    LinearLayout slider(String label, String key, int min, int max, int def) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, px(20));
        LinearLayout head = new LinearLayout(this);
        TextView name = text(label, 17, true);
        head.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView val = text("", 17, false);
        val.setGravity(Gravity.END);
        head.addView(val);
        box.addView(head);
        SeekBar bar = new SeekBar(this);
        bar.setMin(min);
        bar.setMax(max);
        int now = prefs.getInt(key, def);
        bar.setProgress(now);
        val.setText(now + "%");
        bar.setPadding(px(4), px(14), px(4), px(14));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                val.setText(v + "%");
                if (user) prefs.edit().putInt(key, v).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(bar);
        return box;
    }

    void mark() {
        String on = prefs.getString("outline", "auto");
        for (View v : swatches) {
            String c = (String) v.getTag();
            GradientDrawable g = c.equals("auto")
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.WHITE, Color.WHITE, Color.BLACK, Color.BLACK})
                : new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (!c.equals("auto")) g.setColor(Color.parseColor(c));
            boolean sel = c.equals(on);
            g.setStroke(px(sel ? 4 : 1), sel ? 0xFFF7941D : 0xFF9A9AA4);
            v.setBackground(g);
        }
    }

    void setWallpaper() {
        try {
            startActivity(new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(this, SwingWallpaper.class)));
        } catch (ActivityNotFoundException e) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); }
            catch (ActivityNotFoundException ignored) { }
        }
    }
}
