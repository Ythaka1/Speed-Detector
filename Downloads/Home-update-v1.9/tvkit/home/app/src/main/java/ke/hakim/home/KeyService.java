package ke.hakim.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Listens for one button only: the remote's Settings button. Google's side panel lived in the Google TV home app,
 * which is switched off, so this opens our own panel instead, from anywhere. Every other key passes straight through.
 * Turned on by "tvctl.sh home on" (or "home panel on"); off with "home off" / "home panel off".
 */
public class KeyService extends AccessibilityService {
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (e.getKeyCode() != KeyEvent.KEYCODE_SETTINGS) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) {
            startActivity(new Intent(this, PanelActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        }
        return true;
    }
}
