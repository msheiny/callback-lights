package app.callback.lights.ui;

import android.view.KeyEvent;

/**
 * One page of Lights: what it shows and what the keys do on it. A page is made anew each time it is opened, so
 * its fields hold only what belongs to this visit; what lasts longer is in the {@link Session}.
 * Everything here runs on the main thread.
 */
public abstract class Page {
  /** Where the content starts, below the title. */
  protected static final float TOP = 46;
  /** The height of the line with the two soft keys, at the bottom. */
  static final float SOFT_KEYS_HEIGHT = 44;

  protected final Navigator navigator;
  protected final Session session;
  /** The row the up and down keys have chosen. */
  protected int selected;

  protected Page(Navigator navigator) {
    this.navigator = navigator;
    session = navigator.session;
  }

  // ---- what it shows ----

  public abstract String title();

  /**
   * Draws everything between the title and the soft keys. The player, the helper and the check for updates go on
   * meanwhile: what they change is read once, before the first use, also to decide whether to draw again.
   */
  public abstract void draw(Painter painter);

  /** What the back key does, in a word. */
  public String leftKey() { return "Back"; }

  /** What the menu key does, in a word or two; empty for nothing. */
  public String rightKey() { return ""; }

  /** Whether something is going on that the user waits for, other than the helper. */
  public boolean isWorking() { return false; }

  /** Whether the helper has yet to do what was chosen here. */
  public boolean isWaitingForHelper() { return false; }

  /** Whether the weather of the front screen is being chosen here. */
  public boolean isChoosingWeather() { return false; }

  // ---- what the keys do ----

  public int rowCount() { return 1; }

  /** The middle key, on the selected row. */
  public void ok() { }

  /** The right (1) or left (-1) key, on the selected row. */
  public void change(int step) { }

  /** The next (1) or previous (-1) of count values, and around at the ends. */
  protected static int turned(int value, int step, int count) { return (value + step + count) % count; }

  /** The menu key. */
  public void action() { }

  public abstract void back();

  /** A key before anything else sees it. Returns whether that was all. */
  public boolean type(KeyEvent event) { return false; }

  // ---- what happens around it ----

  /** Pages about notifications are of no use until Lights may see those. */
  public boolean needsNotificationAccess() { return false; }

  /** Lights is in front again. */
  public void onResume() { }

  /** The user has answered a request for a permission. */
  public void onPermissionResult() { }

  // ---- pieces for drawing ----

  /** Draws one row at the height y. */
  protected interface RowPainter {
    void draw(int row, float y);
  }

  /** Draws as many rows as fit, so that the selected one is among them. */
  protected final void drawList(Painter painter, int count, RowPainter rows) {
    int fitting = (int) ((painter.height() - TOP - SOFT_KEYS_HEIGHT) / Painter.ROW_HEIGHT);
    int first = navigator.scroll(selected, count, fitting);
    int end = Math.min(count, first + fitting);
    for (int row = first; row < end; row++) rows.draw(row, TOP + (row - first) * Painter.ROW_HEIGHT);
  }

  /** Draws a row that does something when it is tapped. */
  protected final void drawRow(Painter painter, int row, float y, String name, String detail, Runnable action) {
    painter.row(y, name, detail, row == selected);
    onRowTap(painter, y, action);
  }

  protected final void onRowTap(Painter painter, float y, Runnable action) {
    painter.onTap(0, y, Painter.WIDTH, y + Painter.ROW_HEIGHT, action);
  }

  /** Draws a setting. A tap on either half of its value changes it. */
  protected final void drawOption(Painter painter, int row, float y, float height, String label, String value) {
    painter.option(y, height, label, value, row == selected);
    painter.onTap(148, y, 200, y + height, () -> selectAndChange(row, -1));
    painter.onTap(200, y, Painter.WIDTH, y + height, () -> selectAndChange(row, 1));
  }

  private void selectAndChange(int row, int step) {
    selected = row;
    change(step);
  }

  /** For a page that does one thing wherever it is tapped. */
  protected final void onTapAnywhere(Painter painter, Runnable action) {
    painter.onTap(0, TOP, Painter.WIDTH, painter.height() - SOFT_KEYS_HEIGHT, action);
  }
}
