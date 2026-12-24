package app.callback.lights.ui.pages;

import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;
import app.callback.lights.updates.Download;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Whether to look for updates, and what there is to download. */
final class UpdatesPage extends Page {
  private static final int ON_ROW = 0;
  private static final int FIRST_DOWNLOAD_ROW = 1;

  /** From the end of the rows to the first line under them. */
  private static final float NOTE_OFFSET = 34;

  private static final List<String> EXPLANATION = Arrays.asList(
    "Off: Lights does not look for them.",
    "",
    "On: once a day, when you open Lights,",
    "it asks GitHub for the newest version.",
    "Nothing about you is sent.");

  UpdatesPage(Navigator navigator) { super(navigator); }

  private boolean isOn() { return session.updates.isOn(); }

  /** Nothing while a check is going on. */
  private List<Download> downloads() {
    return session.updates.isBusy() ? Collections.emptyList() : session.updates.downloads();
  }

  @Override public String title() { return "Updates"; }

  @Override public String rightKey() { return isOn() ? "Check now" : ""; }

  @Override public boolean isWorking() { return isOn() && session.updates.isBusy(); }

  @Override public int rowCount() { return FIRST_DOWNLOAD_ROW + downloads().size(); }

  @Override public void ok() {
    if (selected == ON_ROW) switchOnOrOff();
    else download(selected - FIRST_DOWNLOAD_ROW);
  }

  @Override public void change(int step) {
    if (selected == ON_ROW) switchOnOrOff();
  }

  @Override public void action() { session.updates.checkNow(); }

  @Override public void back() { navigator.open(new MenuPage(navigator, MenuPage.UPDATES_ROW)); }

  private void switchOnOrOff() {
    session.updates.setOn(!isOn());
    navigator.redraw();
  }

  private void download(int index) {
    List<Download> downloads = session.updates.downloads();
    if (index < downloads.size()) navigator.openLink(downloads.get(index).link);
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    boolean checking = isWorking();
    drawOption(painter, ON_ROW, TOP, Painter.ROW_HEIGHT, "Updates", isOn() ? "On" : "Off");
    List<Download> downloads = checking ? Collections.emptyList() : session.updates.downloads();
    float y = TOP + Painter.ROW_HEIGHT;
    for (int i = 0; i < downloads.size(); i++) {
      int index = i;
      Download download = downloads.get(i);
      drawRow(painter, FIRST_DOWNLOAD_ROW + i, y, download.title, download.hint, () -> download(index));
      y += Painter.ROW_HEIGHT;
    }

    List<String> lines = new ArrayList<>();
    if (isOn()) lines.addAll(status(checking, downloads));
    if (downloads.isEmpty()) lines.addAll(EXPLANATION);
    float noteY = y + NOTE_OFFSET;
    if (checking) {
      painter.textLeft("Checking...", Painter.LEFT, noteY, Painter.NOTE_SIZE, Palette.GREY, 250);
    }
    painter.note(noteY, lines.toArray(new String[0]));
  }

  /** How things stand, with an empty line after it. While checking that line is where "Checking..." is. */
  private List<String> status(boolean checking, List<Download> downloads) {
    if (checking) return Collections.singletonList("");
    if (!downloads.isEmpty()) return Arrays.asList("Then tap the file to install it.", "");
    if (session.updates.isLatestKnown()) return Arrays.asList("Up to date.", "");
    if (session.updates.hasFailed()) return Arrays.asList("Could not check. Is there internet?", "");
    return Collections.singletonList("");
  }
}
