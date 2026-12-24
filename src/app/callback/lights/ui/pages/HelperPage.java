package app.callback.lights.ui.pages;

import app.callback.lights.rules.RuleKeys;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.updates.Updates;
import java.util.function.Supplier;

/** How to install or update the helper, or what it does once it is there. */
final class HelperPage extends Page {
  private static final long HELPER_CHECK_MILLIS = 1000;

  private final Supplier<Page> previous;

  /** previous makes the page to go back to. */
  HelperPage(Navigator navigator, Supplier<Page> previous) {
    super(navigator);
    this.previous = previous;
  }

  @Override public String title() { return "Helper"; }

  @Override public String rightKey() {
    if (!session.helper.isHelperInstalled()) return "Download";
    return isOutdated() ? "Update" : "";
  }

  private boolean isOutdated() { return session.updates.isHelperBehindApp(); }

  private boolean isUpToDate() { return session.helper.isHelperInstalled() && !isOutdated(); }

  /**
   * There are no rows here; the number is that of the notification that was open last. Before Notifications was
   * opened there is none, and this throws: a known bug, up and down crash the app on this page then.
   */
  @Override public int rowCount() { return RuleEditPage.rowCount(session.apps.opened().key); }

  @Override public void back() { navigator.open(previous.get()); }

  @Override public void ok() {
    if (isUpToDate()) navigator.open(new NotificationsPage(navigator, RuleKeys.CALL));
    else download();
  }

  @Override public void action() {
    if (!isUpToDate()) download();
  }

  private void download() {
    session.hasDownloadedHelper = true;
    navigator.openLink(Updates.HELPER_LINK);
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    boolean installed = session.helper.isHelperInstalled();
    boolean outdated = installed && isOutdated();
    // Notices when the helper is installed or updated.
    if (!installed || outdated) navigator.redrawAfter(HELPER_CHECK_MILLIS);
    if (installed) {
      drawInstalled(painter, outdated);
      onTapAnywhere(painter, this::ok);
      return;
    }
    if (session.hasDownloadedHelper) drawDownloaded(painter);
    else drawMissing(painter);
    onTapAnywhere(painter, this::download);
  }

  private void drawInstalled(Painter painter, boolean outdated) {
    String version = session.helper.helperVersion();
    boolean blueLight = session.tweaks.isBlueLightOn();
    painter.note(80,
      "The helper" + (version.contains(".") ? " " + version : "") + " is installed.",
      "",
      "Calls, Missed call, SMS, Charging,",
      "Battery full and Battery low are",
      "at the top of Notifications.",
      "",
      "The phone's own blue light is " + (blueLight ? "on." : "off."),
      blueLight ? "" : "Want it back? Tweaks, Blue light.",
      "",
      outdated ? "It is older than Lights. Press Update," : "New versions: see Updates in the",
      outdated ? "then tap the file to install it." : "menu. One file updates both.");
  }

  private static void drawDownloaded(Painter painter) {
    painter.note(70,
      "The white page stays empty. That is",
      "normal: close it, the file is on the",
      "phone in a moment.",
      "",
      "1. Open Files, then Downloads.",
      "2. Tap lights-helper.rpm and install",
      "    it. If there are more, any will do.",
      "3. Come back here.",
      "",
      "If the phone refuses, allow",
      "Untrusted software in Settings.",
      "Download gets the file once more.");
  }

  private static void drawMissing(Painter painter) {
    painter.note(70,
      "The helper adds calls, SMS and",
      "charging, runs as root, and turns off",
      "the blue light (back on in Tweaks).",
      "",
      "1. Press Download. A white browser",
      "    page opens and stays empty: that is",
      "    normal, the file is downloading.",
      "2. Open Files, then Downloads, and",
      "    tap lights-helper.rpm.",
      "3. Install it and come back here.",
      "",
      "Needs internet and Untrusted",
      "software allowed in Settings. Front",
      "screen, Battery, Tweaks need it too.");
  }
}
