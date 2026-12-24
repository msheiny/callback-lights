package app.callback.lights.ui.pages;

import app.callback.lights.helper.HelperEvents;
import app.callback.lights.ui.AppList;
import app.callback.lights.ui.Candidate;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import java.util.List;

/** Everything that is not on the list of notifications, to add it. */
final class AddPage extends Page {
  AddPage(Navigator navigator) { super(navigator); }

  private List<Candidate> candidates() { return session.apps.unlisted(); }

  @Override public String title() { return "Add to list"; }

  @Override public boolean needsNotificationAccess() { return true; }

  @Override public int rowCount() { return candidates().size(); }

  @Override public void ok() { add(selected); }

  @Override public void back() { navigator.open(new NotificationsPage(navigator, AppList.ADD_ROW)); }

  private void add(int row) {
    if (row >= candidates().size()) return;
    String key = candidates().get(row).key;
    session.rules.setListed(key, true);
    HelperEvents.get(navigator.context()).ruleChanged(key);
    navigator.open(new NotificationsPage(navigator, key));
  }

  @Override public void draw(Painter painter) {
    if (candidates().isEmpty()) painter.note(80, "Everything is already in the list.");
    drawList(painter, candidates().size(), (row, y) -> {
      Candidate candidate = candidates().get(row);
      drawRow(painter, row, y, candidate.name, candidate.reason, () -> add(row));
    });
  }
}
