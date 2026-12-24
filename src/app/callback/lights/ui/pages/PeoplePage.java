package app.callback.lights.ui.pages;

import app.callback.lights.people.ContactMatch;
import app.callback.lights.people.RecentChats;
import app.callback.lights.player.Player;
import app.callback.lights.rules.Rule;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleOwner;
import app.callback.lights.ui.Candidate;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Painter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gives a person lights of their own in the app or event whose page was open. Lists who wrote lately, then the
 * contacts.
 */
public final class PeoplePage extends SearchPage {
  /** The app or event the person is for. */
  private final String app;
  /** Everyone who has no lights of their own here yet. */
  private final List<Candidate> everyone;
  /** Those whose name goes with what is typed. */
  private final List<Candidate> matching = new ArrayList<>();

  private PeoplePage(Navigator navigator) {
    super(navigator);
    app = session.apps.opened().key;
    everyone = findEveryone();
    matching.addAll(everyone);
  }

  /** Opens the page for the app or event whose page is open, or was last. */
  public static void open(Navigator navigator) {
    navigator.session.player.stop(Player.TEST);
    navigator.scrollToTop();
    navigator.open(new PeoplePage(navigator));
  }

  private List<Candidate> findEveryone() {
    Set<String> names = new HashSet<>();
    for (RuleOwner person : session.rules.people(app)) names.add(person.name);

    List<Candidate> found = new ArrayList<>();
    for (Map.Entry<String, String> chat : RecentChats.all().entrySet()) {
      String key = chat.getKey();
      String name = chat.getValue();
      boolean known = session.rules.hasPerson(key) || session.rules.hasPerson(RuleKeys.person(app, name));
      if (!RuleKeys.appOf(key).equals(app) || known) continue;
      found.add(0, new Candidate(key, name, "Wrote recently")); // the newest is last there, and first here
      names.add(name);
    }
    // Messengers show a contact under the name it has in the contacts, so the name is enough.
    for (String name : session.contacts.names()) {
      if (!names.contains(name)) found.add(new Candidate(RuleKeys.person(app, name), name, "Contact"));
    }
    return found;
  }

  /** The contacts can be read now, or still not. */
  @Override public void onPermissionResult() { open(navigator); }

  @Override public boolean needsNotificationAccess() { return true; }

  @Override public int rowCount() { return matching.size(); }

  @Override String hint() { return "Type a name to search"; }

  @Override void onTyped() {
    matching.clear();
    for (Candidate person : everyone) {
      if (typed().isEmpty() || ContactMatch.nameMatches(person.name, typed())) matching.add(person);
    }
  }

  @Override void leave() {
    RuleEditPage.open(navigator, session.apps.openedRow(), RuleEditPage.PEOPLE_ROW);
  }

  @Override public void ok() { add(selected); }

  /** A person starts with the lights of the app, ready to be changed. */
  void add(int row) {
    if (row >= matching.size()) return;
    Candidate person = matching.get(row);
    Rule rule = session.rules.load(app);
    rule.on = true;
    session.rules.save(person.key, rule);
    session.rules.savePerson(person.key, person.name);
    NotificationsPage.open(navigator, person.key);
    navigator.page().ok();
  }

  // ---- from letter to letter ----

  /** To the next or previous first letter. */
  @Override public void change(int step) {
    if (matching.isEmpty()) return;
    int count = matching.size();
    int row = selected;
    do {
      row = turned(row, step, count);
    } while (row != selected && group(row).equals(group(selected)));
    // Backwards this is the end of a letter, and the start is wanted.
    while (step < 0 && row > 0 && group(row - 1).equals(group(row))) row--;
    selected = row;
    navigator.redraw();
  }

  /** The first letter, apart for those who wrote and those from the contacts. */
  private String group(int row) {
    Candidate person = matching.get(row);
    int firstLetterEnd = person.name.offsetByCodePoints(0, 1);
    return person.reason + person.name.substring(0, firstLetterEnd).toUpperCase();
  }

  // ---- drawing ----

  List<Candidate> matching() { return matching; }

  @Override public void draw(Painter painter) {
    if (matching.isEmpty()) drawWhyEmpty(painter);
    drawList(painter, matching.size(), (row, y) -> {
      Candidate person = matching.get(row);
      drawRow(painter, row, y, person.name, person.reason, () -> add(row));
    });
  }

  private void drawWhyEmpty(Painter painter) {
    if (!typed().isEmpty()) {
      painter.note(80, "Nobody found.");
    } else if (session.contacts.isAllowed()) {
      painter.note(80, "No contacts with a number.");
    } else {
      painter.note(80,
        "To choose from your contacts,",
        "Lights has to see them.",
        "",
        "Go back, choose Add a person",
        "again and allow contacts.",
        "",
        "If it no longer asks, allow them",
        "for Lights in Android settings.");
    }
  }
}
