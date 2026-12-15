package ke.hakim.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;

import java.util.ArrayList;
import java.util.List;

/** Shared TV helpers used by the Home screen and the quick panel. */
final class Tv {
    private Tv() {}

    /** Switch to HDMI n: the saved id (tvctl.sh home hdmi) for HDMI 1, else the input labelled with n, else the n-th HDMI input. */
    static boolean hdmi(Context c, int n) {
        try {
            SharedPreferences prefs = c.getSharedPreferences("home", Context.MODE_PRIVATE);
            String id = n == 1 ? prefs.getString("hdmi", null) : null;
            if (id == null) {
                TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
                List<TvInputInfo> hd = new ArrayList<>();
                for (TvInputInfo t : tim.getTvInputList()) if (t.getType() == TvInputInfo.TYPE_HDMI && t.getParentId() == null) hd.add(t);
                for (TvInputInfo t : hd) { String l = String.valueOf(t.loadLabel(c)); if (l.replaceAll("\\D", "").equals(String.valueOf(n))) { id = t.getId(); break; } }
                if (id == null && hd.size() >= n) { hd.sort((a, b) -> a.getId().compareTo(b.getId())); id = hd.get(n - 1).getId(); }
            }
            if (id == null) return false;
            c.startActivity(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) { return false; }
    }

    /** Open the first settings screen in the list that this TV actually has. */
    static void settings(Context c, String... actions) {
        for (String a : actions) {
            Intent i = new Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(c.getPackageManager()) != null) { try { c.startActivity(i); return; } catch (Exception ignored) { } }
        }
        try { c.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
    }
}
