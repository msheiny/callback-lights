package app.callback.lights.ui.pages;

import app.callback.lights.helper.Battery;
import app.callback.lights.helper.BatteryStats;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;

/** The battery now, and with the helper how long it lasts and what uses it. */
final class BatteryPage extends Page {
  private static final long REFRESH_MILLIS = 2000;
  /** Batteries like 15 to 35 °C; from about here on, heat wears them out faster. */
  private static final int HOT = 45;
  /** Below this there is no temperature to show. */
  private static final int COLDEST = -50;

  private static final float DETAIL_SIZE = 18;
  private static final float DETAIL_WIDTH = 160;
  private static final float NOTE_TOP = 130;
  private static final float TABLE_TOP = 164;
  private static final float TABLE_LINE_HEIGHT = 26;

  BatteryPage(Navigator navigator) { super(navigator); }

  @Override public String title() { return "Battery"; }

  @Override public void ok() {
    if (!session.helper.isHelperInstalled()) openHelper();
  }

  @Override public void back() { navigator.open(new MenuPage(navigator, MenuPage.BATTERY_ROW)); }

  private void openHelper() {
    navigator.open(new HelperPage(navigator, () -> navigator.open(new BatteryPage(navigator))));
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    navigator.redrawAfter(REFRESH_MILLIS);
    String status = Battery.status();
    painter.textLeft(Battery.capacity() + " %", Painter.LEFT, 86, 34, Palette.WHITE, 140);
    painter.textRight(rate(status), Painter.RIGHT, 70, DETAIL_SIZE, Palette.GREY, DETAIL_WIDTH);
    drawTemperature(painter);
    if (!session.helper.isHelperInstalled()) {
      painter.note(NOTE_TOP,
        "To see how long the battery lasts",
        "and what uses it, install the",
        "helper. Press OK.");
      onTapAnywhere(painter, this::openHelper);
      return;
    }
    session.battery.requestStats();
    drawStats(painter, status.equals(Battery.CHARGING) || status.equals(Battery.FULL));
  }

  private static String rate(String status) {
    if (status.equals(Battery.FULL)) return "Full";
    if (status.equals(Battery.CHARGING)) return "Charging " + Battery.chargingSpeed();
    return "Using " + Battery.milliamps() + " mA now";
  }

  private static void drawTemperature(Painter painter) {
    int temperature = Battery.temperature();
    if (temperature <= COLDEST) return;
    boolean hot = temperature >= HOT;
    String text = "Battery " + temperature + " °C" + (hot ? ", hot" : "");
    painter.textRight(text, Painter.RIGHT, 94, DETAIL_SIZE, hot ? Palette.WARNING : Palette.GREY, DETAIL_WIDTH);
  }

  private void drawStats(Painter painter, boolean pluggedIn) {
    BatteryStats stats = session.battery.stats();
    if (pluggedIn) {
      painter.note(NOTE_TOP,
        "When you unplug the charger, this",
        "page will show how long the battery",
        "lasts and what uses it.");
    } else if (!stats.isEnough()) {
      painter.note(NOTE_TOP,
        "How long the battery lasts and what",
        "uses it will show here in 10 minutes.");
    } else {
      drawTable(painter, stats);
    }
  }

  private static void drawTable(Painter painter, BatteryStats stats) {
    painter.textLeft("Since unplugged", Painter.LEFT, 136, 15, Palette.TEAL, 290);
    drawLine(painter, 0, "Time", stats.timeUnplugged());
    drawLine(painter, 1, "Battery used", stats.percentUsed() + " %");
    drawLine(painter, 2, "Full battery lasts", stats.fullBatteryLasts());
    drawLine(painter, 3, "Sleeping", stats.percentAsleep() + " % of the time");
    drawLine(painter, 4, "Wake-ups", stats.wakeUpsPerHour() + " an hour");
    drawLine(painter, 5, "Mostly from", stats.mainWakeReason());
  }

  private static void drawLine(Painter painter, int line, String label, String value) {
    painter.tableLine(TABLE_TOP + line * TABLE_LINE_HEIGHT, label, value);
  }
}
