package app.callback.lights;

import android.app.Activity;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.pages.MenuPage;

/** The one activity of Lights. Follows its life and passes the keys on; what there is to see is in ui. */
public class Main extends Activity {
  Navigator navigator;

  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    navigator = new Navigator(this);
    navigator.open(new MenuPage(navigator));
    setContentView(navigator.view());
    navigator.view().requestFocus();
  }

  @Override protected void onResume() {
    super.onResume();
    boolean access = canSeeNotifications();
    navigator.session.hasNotificationAccess = access;
    // The helper is known by what it reports in this folder, with or without access to notifications.
    navigator.session.helper.makeReportsFolder();
    // Without that access nobody may be reading the numbers of callers: they do not stay behind.
    if (!access) navigator.session.helper.deletePhoneNumbers();
    navigator.resume();
  }

  private boolean canSeeNotifications() {
    String listeners = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
    return listeners != null && listeners.contains(getPackageName() + "/");
  }

  @Override protected void onPause() {
    super.onPause();
    navigator.pause();
  }

  @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
    navigator.page().onPermissionResult();
  }

  @Override public boolean dispatchKeyEvent(KeyEvent event) {
    if (navigator.visiblePage().type(event)) return true;
    boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
    boolean pressed = down && event.getRepeatCount() == 0;
    switch (event.getKeyCode()) {
      case KeyEvent.KEYCODE_BACK:
        // On release, or the release would land in whatever is behind us.
        if (!down) navigator.back();
        return true;
      case KeyEvent.KEYCODE_MENU:
        if (pressed) navigator.action();
        return true;
      case KeyEvent.KEYCODE_DPAD_CENTER:
      case KeyEvent.KEYCODE_ENTER:
        if (pressed) navigator.visiblePage().ok();
        return true;
      case KeyEvent.KEYCODE_DPAD_UP:
        if (down) navigator.moveSelection(-1);
        return true;
      case KeyEvent.KEYCODE_DPAD_DOWN:
        if (down) navigator.moveSelection(1);
        return true;
      case KeyEvent.KEYCODE_DPAD_LEFT:
        if (down) navigator.visiblePage().change(-1);
        return true;
      case KeyEvent.KEYCODE_DPAD_RIGHT:
        if (down) navigator.visiblePage().change(1);
        return true;
      default:
        return super.dispatchKeyEvent(event);
    }
  }
}
