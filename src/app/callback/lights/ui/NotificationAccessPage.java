package app.callback.lights.ui;

/** Shows instead of a page about notifications for as long as Lights may not see those. */
final class NotificationAccessPage extends Page {
  NotificationAccessPage(Navigator navigator) { super(navigator); }

  @Override public String title() { return "Notifications"; }

  @Override public void draw(Painter painter) {
    painter.note(80,
      "To light up when a message comes,",
      "Lights has to see notifications.",
      "",
      "Press OK and turn on Lights",
      "in the list.");
    onTapAnywhere(painter, this::ok);
  }

  @Override public void ok() { navigator.openNotificationAccessSettings(); }

  /** Goes back from the page that would be here. */
  @Override public void back() { navigator.page().back(); }
}
