package app.callback.lights.ui.pages;

import app.callback.lights.front.FrontSettings;
import app.callback.lights.helper.Battery;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;

/** The first page: where to go, and how each thing stands. */
public final class MenuPage extends Page {
  static final int FRONT_ROW = 0;
  static final int NOTIFICATIONS_ROW = 1;
  static final int TWEAKS_ROW = 2;
  static final int BATTERY_ROW = 3;
  static final int HELPER_ROW = 4;
  static final int UPDATES_ROW = 5;

  private static final long BATTERY_REFRESH_MILLIS = 2000;
  private static final long HELPER_CHECK_MILLIS = 1000;

  /** The menu as Lights opens. */
  public MenuPage(Navigator navigator) { this(navigator, FRONT_ROW); }

  /** The menu with this row selected, for the page that was opened from it. */
  MenuPage(Navigator navigator, int row) {
    super(navigator);
    selected = row;
  }

  @Override public String title() { return "Lights"; }

  @Override public String leftKey() { return "Exit"; }

  @Override public int rowCount() { return UPDATES_ROW + 1; }

  @Override public void ok() { open(selected); }

  @Override public void back() { navigator.exit(); }

  private void open(int row) {
    switch (row) {
      case FRONT_ROW:
        navigator.open(new FrontPage(navigator, 0));
        break;
      case NOTIFICATIONS_ROW:
        navigator.open(new NotificationsPage(navigator));
        break;
      case TWEAKS_ROW:
        navigator.open(new TweaksPage(navigator));
        break;
      case BATTERY_ROW:
        navigator.open(new BatteryPage(navigator));
        break;
      case HELPER_ROW:
        navigator.open(new HelperPage(navigator, () -> new MenuPage(navigator, HELPER_ROW)));
        break;
      default:
        navigator.open(new UpdatesPage(navigator));
    }
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    boolean hasHelper = session.helper.isHelperInstalled();
    drawEntry(painter, FRONT_ROW, "Front screen", frontSummary());
    drawEntry(painter, NOTIFICATIONS_ROW, "Notifications",
      session.hasNotificationAccess ? "Colours for each app" : "Needs notification access");
    drawEntry(painter, TWEAKS_ROW, "Tweaks",
      hasHelper ? "Keypad backlight and more" : "Keypad backlight. Needs the helper");
    drawEntry(painter, BATTERY_ROW, "Battery", batterySummary());
    drawEntry(painter, HELPER_ROW, "Helper", helperSummary(hasHelper));
    drawUpdates(painter);
    // Live battery numbers. Without a helper sooner, to notice when it is installed.
    navigator.redrawAfter(hasHelper ? BATTERY_REFRESH_MILLIS : HELPER_CHECK_MILLIS);
  }

  private static float rowTop(int row) { return TOP + row * Painter.ROW_HEIGHT; }

  private void drawEntry(Painter painter, int row, String name, String detail) {
    drawRow(painter, row, rowTop(row), name, detail, () -> open(row));
  }

  /** The row of the updates has the version of the app at its end. */
  private void drawUpdates(Painter painter) {
    boolean isSelected = selected == UPDATES_ROW;
    float y = rowTop(UPDATES_ROW);
    painter.row(y, Painter.ROW_INDENT, "Updates", session.updates.summary(), 200, isSelected);
    onRowTap(painter, y, () -> open(UPDATES_ROW));
    painter.textRight("Version " + session.updates.appVersion(), Painter.RIGHT, y + Painter.ROW_DETAIL_BASELINE,
      Painter.ROW_DETAIL_SIZE, isSelected ? Palette.PALE_TEAL : Palette.GREY, 90);
  }

  private String frontSummary() {
    if (!session.helper.isHelperInstalled()) return "Clock, music, messages. Needs the helper";
    if (!session.frontStatus.isSupported()) return "Clock, music, messages. Update the helper";
    FrontSettings front = FrontSettings.load(navigator.context());
    if (!front.on) return "Off";
    if (session.frontStatus.needsNewerSystem(front)) return "Update Sailfish OS first";
    return session.frontStatus.isGivenUp(front) ? "Off" : "On";
  }

  private static String batterySummary() {
    boolean charging = Battery.status().equals(Battery.CHARGING);
    String rate = charging ? "charging " + Battery.chargingSpeed() : "using " + Battery.milliamps() + " mA";
    return Battery.capacity() + " %, " + rate;
  }

  private String helperSummary(boolean installed) {
    if (!installed) return "Calls, SMS, charging. Not installed";
    return session.updates.isHelperBehindApp() ? "Older than Lights. Update it" : "Installed";
  }
}
