package app.callback.lights.ui.pages;

import app.callback.lights.ui.Candidate;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.UiAccess;
import java.util.List;

/** The inside of the pages, for tests in other packages. */
public final class PagesAccess {
  /** A key to the right (1) or left (-1) on this row of Tweaks, whether there is a helper or not. */
  public static void tweak(Navigator navigator, int row, int step) {
    TweaksPage page = new TweaksPage(navigator);
    UiAccess.select(page, row);
    page.turn(step);
  }

  public static List<Candidate> matching(PeoplePage page) { return page.matching(); }
  public static void add(PeoplePage page, int row) { page.add(row); }

  /** Types this instead of what is there. */
  public static void type(PeoplePage page, String text) {
    while (!page.typed().isEmpty()) page.back();
    for (char letter : text.toCharArray()) page.append(letter);
  }
}
