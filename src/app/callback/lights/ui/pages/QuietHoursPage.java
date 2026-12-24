package app.callback.lights.ui.pages;

import app.callback.lights.front.FrontSettings;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;

/** When nothing lights up. */
final class QuietHoursPage extends Page {
  private static final int ON_ROW = 0;
  private static final int FROM_ROW = 1;
  private static final int TO_ROW = 2;

  private static final int HOURS = 24;

  QuietHoursPage(Navigator navigator) { super(navigator); }

  @Override public String title() { return "Quiet hours"; }

  @Override public boolean needsNotificationAccess() { return true; }

  @Override public int rowCount() { return TO_ROW + 1; }

  @Override public void ok() { change(1); }

  @Override public void back() { navigator.open(new NotificationsPage(navigator)); }

  @Override public void change(int step) {
    switch (selected) {
      case ON_ROW:
        session.quietHours.setOn(!session.quietHours.isOn());
        break;
      case FROM_ROW:
        session.quietHours.setFromHour(turned(session.quietHours.fromHour(), step, HOURS));
        break;
      default:
        session.quietHours.setToHour(turned(session.quietHours.toHour(), step, HOURS));
    }
    navigator.redraw();
  }

  @Override public void draw(Painter painter) {
    drawSetting(painter, ON_ROW, "Quiet hours", session.quietHours.isOn() ? "On" : "Off");
    drawSetting(painter, FROM_ROW, "From", clock(session.quietHours.fromHour()));
    drawSetting(painter, TO_ROW, "To", clock(session.quietHours.toHour()));
    if (FrontSettings.load(navigator.context()).on) {
      painter.note(248,
        "Lights stay off during quiet hours,",
        "and a new message does not light",
        "the front screen. Calls still do.");
    } else {
      painter.note(248,
        "Lights stay off during quiet hours.",
        "Messages still arrive as usual.");
    }
  }

  private void drawSetting(Painter painter, int row, String label, String value) {
    drawOption(painter, row, TOP + row * Painter.ROW_HEIGHT, Painter.ROW_HEIGHT, label, value);
  }

  private static String clock(int hour) { return String.format("%02d:00", hour); }
}
