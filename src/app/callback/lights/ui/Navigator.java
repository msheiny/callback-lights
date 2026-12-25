package app.callback.lights.ui;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;
import app.callback.lights.player.Player;

/**
 * Knows which page is open, hands it the keys, and does for the pages what takes an activity or a view.
 * Pages open each other through it. Only for the main thread, except where it says otherwise.
 */
public final class Navigator {
  /** The player answers from its own thread: by then a page can show what came of a key. */
  private static final long PLAYER_ANSWER_MILLIS = 80;

  public final Session session;
  private final Activity activity;
  private final PageView view;
  private final Page accessPage;

  private Page page;
  private boolean inFront;
  /** The first row that shows in a list. Lists share it, so going back to one scrolls no more than needed. */
  private int firstRow;

  public Navigator(Activity activity) {
    this.activity = activity;
    view = new PageView(activity, this);
    session = new Session(activity, view::postInvalidate);
    accessPage = new NotificationAccessPage(this);
  }

  public PageView view() { return view; }

  public Context context() { return activity; }

  // ---- pages ----

  public void open(Page page) {
    this.page = page;
    redraw();
  }

  /** The page that is open, even if it cannot show yet. */
  public Page page() { return page; }

  /** The page the user sees: the open one, or the one that asks for access to notifications. */
  public Page visiblePage() {
    return page.needsNotificationAccess() && !session.hasNotificationAccess ? accessPage : page;
  }

  /** Lights was opened, or is in front again. */
  public void resume() {
    inFront = true;
    page.onResume();
    session.updates.checkDaily();
    redraw();
  }

  /** Something else is in front, or the phone was closed. */
  public void pause() {
    session.player.stop(Player.TEST);
    inFront = false;
    updateWeatherRequest();
  }

  /** Lets the front screen start with the weather while that is being chosen. */
  void updateWeatherRequest() {
    boolean showsWeather = session.front.on && !session.front.place.isEmpty();
    session.weatherRequest.update(inFront && showsWeather && page.isChoosingWeather());
  }

  // ---- keys ----

  public void back() {
    session.player.stop(Player.TEST);
    visiblePage().back();
  }

  public void action() {
    visiblePage().action();
    redraw();
    redrawAfter(PLAYER_ANSWER_MILLIS);
  }

  /** To the next (1) or previous (-1) row, and around at the ends. */
  public void moveSelection(int step) {
    Page visible = visiblePage();
    visible.selected = Page.turned(visible.selected, step, Math.max(1, visible.rowCount()));
    redraw();
  }

  /** The first row to draw in a list where only some rows fit, so that the selected one is in view. */
  int scroll(int selected, int count, int fitting) {
    int highest = Math.min(firstRow, selected);
    int lowEnough = Math.max(selected - fitting + 1, highest);
    firstRow = Math.max(0, Math.min(lowEnough, count - fitting));
    return firstRow;
  }

  public void scrollToTop() { firstRow = 0; }

  // ---- drawing and time ----

  public void redraw() { view.invalidate(); }

  /** Draws again after this many milliseconds, for what changes by itself. */
  public void redrawAfter(long millis) { view.postInvalidateDelayed(millis); }

  /** Runs this on the main thread. Can be called from any thread. */
  public void runOnMainThread(Runnable action) { view.post(action); }

  public void runAfter(long millis, Runnable action) { view.postDelayed(action, millis); }

  // ---- the phone around Lights ----

  /** Shows the page as it is after saving something, and says so if that did not work. */
  public void afterSaving(boolean saved) {
    if (!saved) toast("Could not save");
    redraw();
  }

  /** The phone hands a link to the Sailfish browser, which saves the file in Downloads. */
  public void openLink(String link) {
    try {
      activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
    } catch (ActivityNotFoundException e) {
      toast("No browser found");
    }
  }

  void openNotificationAccessSettings() {
    activity.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
  }

  /** The answer comes to {@link Page#onPermissionResult} of the page that is open then. */
  public void requestPermission(String permission) { activity.requestPermissions(new String[]{permission}, 1); }

  public void exit() { activity.finish(); }

  private void toast(String text) { Toast.makeText(activity, text, Toast.LENGTH_LONG).show(); }
}
