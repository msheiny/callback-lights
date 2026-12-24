package app.callback.lights.ui.pages;

import app.callback.lights.rules.Rule;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleLabels;
import app.callback.lights.rules.RuleOwner;
import app.callback.lights.ui.AppList;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;

/** The list of events, apps and people, with the lights of each. */
public final class NotificationsPage extends Page {
  /** People are under their app, a step in. */
  private static final float PERSON_INDENT = 56;
  /** Up to where the words of a row can go; the dots of its lights are after that. */
  private static final float WORDS_END = 232;
  private static final float DOTS_X = 248;
  private static final float DOTS_STEP = 13;

  /** With the first row selected. */
  NotificationsPage(Navigator navigator) { this(navigator, ""); }

  /** With the row of this key selected, or the first if there is none. */
  public NotificationsPage(Navigator navigator, String key) {
    super(navigator);
    session.apps.load();
    selected = session.apps.rowOf(key);
  }

  /** With this row selected, or the last if there are fewer. */
  NotificationsPage(Navigator navigator, int row) {
    super(navigator);
    session.apps.load();
    selected = row;
    keepSelectionInList();
  }

  /** Apps may have come or gone. */
  @Override public void onResume() {
    session.apps.load();
    keepSelectionInList();
  }

  private void keepSelectionInList() { selected = Math.min(selected, rowCount() - 1); }

  @Override public String title() { return "Notifications"; }

  @Override public String rightKey() { return "Quiet hours"; }

  @Override public boolean needsNotificationAccess() { return true; }

  @Override public int rowCount() { return session.apps.rows().size(); }

  @Override public void ok() { openRow(selected); }

  @Override public void action() { navigator.open(new QuietHoursPage(navigator)); }

  @Override public void back() { navigator.open(new MenuPage(navigator, MenuPage.NOTIFICATIONS_ROW)); }

  private void openRow(int row) {
    switch (session.apps.rows().get(row).key) {
      case AppList.ADD_ROW:
        navigator.open(new AddPage(navigator));
        break;
      case AppList.HELPER_ROW:
        navigator.open(new HelperPage(navigator, this::pageAfterHelper));
        break;
      default:
        navigator.open(new RuleEditPage(navigator, row));
    }
  }

  /** The row that led to the helper is gone once that is installed. */
  private NotificationsPage pageAfterHelper() {
    boolean installed = session.helper.isHelperInstalled();
    return new NotificationsPage(navigator, installed ? "" : AppList.HELPER_ROW);
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    drawList(painter, rowCount(), (row, y) -> {
      RuleOwner owner = session.apps.rows().get(row);
      switch (owner.key) {
        case AppList.ADD_ROW:
          String detail = session.apps.unlisted().size() + " not in the list";
          drawRow(painter, row, y, owner.name, detail, () -> openRow(row));
          break;
        case AppList.HELPER_ROW:
          drawRow(painter, row, y, owner.name, "Install the helper", () -> openRow(row));
          break;
        default:
          drawOwner(painter, row, y, owner);
      }
    });
  }

  private void drawOwner(Painter painter, int row, float y, RuleOwner owner) {
    Rule rule = session.rules.load(owner.key);
    float x = RuleKeys.isPerson(owner.key) ? PERSON_INDENT : Painter.ROW_INDENT;
    String summary = RuleLabels.summary(rule, owner.key);
    painter.row(y, x, owner.name, summary, WORDS_END - x, row == selected);
    for (int lamp = 0; lamp < Rule.LAMP_COUNT; lamp++) {
      boolean chosen = rule.has(lamp);
      int color = chosen ? Palette.LAMPS[lamp] : Palette.UNLIT;
      int alpha = chosen && !rule.on ? Palette.FAINT : Palette.OPAQUE;
      painter.circle(DOTS_X + lamp * DOTS_STEP, y + Painter.ROW_HEIGHT / 2, 4, color, alpha);
    }
    onRowTap(painter, y, () -> openRow(row));
  }
}
