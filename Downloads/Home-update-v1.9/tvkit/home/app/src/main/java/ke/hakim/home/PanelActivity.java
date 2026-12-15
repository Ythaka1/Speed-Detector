package ke.hakim.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Quick panel that slides in from the right when the remote's Settings button is pressed. */
public class PanelActivity extends Activity {
    private LinearLayout panel;
    private float dp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        getWindow().setBackgroundDrawable(new ColorDrawable(0x66000000));

        FrameLayout root = new FrameLayout(this);
        root.setOnClickListener(v -> close());

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(px(28), px(36), px(28), px(28));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF2121212); bg.setCornerRadii(new float[]{px(22), px(22), 0, 0, 0, 0, px(22), px(22)});
        panel.setBackground(bg);

        TextView time = text(new SimpleDateFormat("HH:mm", Locale.UK).format(new Date()), 40, Color.WHITE, Typeface.create("sans-serif-light", Typeface.NORMAL));
        TextView date = text(new SimpleDateFormat("EEEE, d MMMM", Locale.UK).format(new Date()), 15, 0x99FFFFFF, Typeface.DEFAULT);
        panel.addView(time); panel.addView(date);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        section(list, "Inputs");
        View first = item(list, "PS5  ·  HDMI 1", v -> { if (!Tv.hdmi(this, 1)) Tv.settings(this, Settings.ACTION_SETTINGS); finish(); });
        item(list, "HDMI 2", v -> { Tv.hdmi(this, 2); finish(); });
        item(list, "HDMI 3", v -> { Tv.hdmi(this, 3); finish(); });
        section(list, "Settings");
        item(list, "Picture", v -> open("android.settings.PICTURE_SETTINGS", "com.android.tv.settings.device.display.DISPLAY_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS));
        item(list, "Sound", v -> open(Settings.ACTION_SOUND_SETTINGS));
        item(list, "Wi-Fi & network", v -> open(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS));
        item(list, "Bluetooth & remotes", v -> open(Settings.ACTION_BLUETOOTH_SETTINGS));
        item(list, "Screensaver", v -> open(Settings.ACTION_DREAM_SETTINGS));
        item(list, "Apps", v -> open(Settings.ACTION_APPLICATION_SETTINGS));
        item(list, "All settings", v -> open(Settings.ACTION_SETTINGS));

        ScrollView sv = new ScrollView(this); sv.addView(list);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f); svp.topMargin = px(18);
        panel.addView(sv, svp);

        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(px(340), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        root.addView(panel, pp);
        panel.setClickable(true);
        setContentView(root);

        panel.setTranslationX(px(360));
        panel.animate().translationX(0).setDuration(220).start();
        first.requestFocus();
    }

    /** Settings pressed again while open: close (toggle). */
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); close(); }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_SETTINGS || code == KeyEvent.KEYCODE_DPAD_LEFT && !panel.hasFocus()) { close(); return true; }
        return super.onKeyDown(code, e);
    }

    @Override public void onBackPressed() { close(); }

    private void close() { panel.animate().translationX(px(360)).setDuration(160).withEndAction(this::finish).start(); }

    private void open(String... actions) { Tv.settings(this, actions); finish(); }

    private int px(float v) { return Math.round(v * dp); }

    private TextView text(String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setTypeface(tf); return t;
    }

    private void section(LinearLayout l, String s) {
        TextView t = text(s.toUpperCase(Locale.ROOT), 12, 0x80FFFFFF, Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setLetterSpacing(.18f); t.setPadding(px(14), px(18), 0, px(6)); l.addView(t);
    }

    private View item(LinearLayout l, String label, View.OnClickListener click) {
        TextView t = text(label, 18, 0xE6FFFFFF, Typeface.create("sans-serif", Typeface.NORMAL));
        t.setPadding(px(14), px(11), px(14), px(11));
        t.setFocusable(true); t.setClickable(true); t.setOnClickListener(click);
        GradientDrawable on = new GradientDrawable(); on.setColor(Color.WHITE); on.setCornerRadius(px(12));
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, on);
        sl.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        t.setBackground(sl);
        t.setOnFocusChangeListener((v, f) -> ((TextView) v).setTextColor(f ? 0xFF111111 : 0xE6FFFFFF));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(4); l.addView(t, lp);
        return t;
    }
}
