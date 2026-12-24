package app.callback.lights.ui.pages;

import app.callback.lights.front.CitySearch;
import app.callback.lights.front.FoundCity;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;
import java.util.ArrayList;
import java.util.List;

/** Finds a city for the weather by its first letters. */
final class CitySearchPage extends SearchPage {
  /** One letter can take a few presses, so the search starts when nothing was typed for this long. */
  private static final long PAUSE_MILLIS = 800;
  private static final int MIN_LETTERS = 2;

  private List<FoundCity> found = new ArrayList<>();
  private boolean searching;
  private boolean failed;
  /** Goes up when something is typed or the page is left: older searches are of no use then. */
  private int currentSearch;

  private CitySearchPage(Navigator navigator) { super(navigator); }

  static void open(Navigator navigator) {
    navigator.scrollToTop();
    navigator.open(new CitySearchPage(navigator));
  }

  @Override String hint() { return "Type your city"; }

  @Override public boolean isWorking() { return searching; }

  @Override public boolean isChoosingWeather() { return true; }

  @Override public int rowCount() { return found.size(); }

  @Override public void ok() { choose(selected); }

  @Override void leave() {
    currentSearch++;
    if (session.front.places.isEmpty()) FrontPage.open(navigator, FrontPage.WEATHER_ROW);
    else navigator.open(CitiesPage.atAddRow(navigator));
  }

  private void choose(int row) {
    if (row >= found.size()) return;
    session.front.add(found.get(row).place, found.get(row).country);
    navigator.afterSaving(session.front.save(navigator.context()));
    FrontPage.open(navigator, FrontPage.WEATHER_ROW);
  }

  // ---- searching ----

  private String query() { return typed().trim(); }

  private boolean isLongEnough() { return query().length() >= MIN_LETTERS; }

  @Override void onTyped() {
    int search = ++currentSearch;
    found = new ArrayList<>();
    failed = false;
    searching = isLongEnough();
    if (searching) navigator.runAfter(PAUSE_MILLIS, () -> start(search));
  }

  private void start(int search) {
    if (search != currentSearch) return;
    String query = query();
    new Thread(() -> {
      List<FoundCity> cities = CitySearch.search(query);
      navigator.runOnMainThread(() -> finish(search, cities));
    }).start();
  }

  /** cities is null without internet. */
  private void finish(int search, List<FoundCity> cities) {
    if (search != currentSearch) return;
    searching = false;
    failed = cities == null;
    if (cities != null) found = cities;
    navigator.redraw();
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    drawState(painter);
    drawList(painter, found.size(), (row, y) -> {
      FoundCity city = found.get(row);
      drawRow(painter, row, y, city.name, city.country, () -> choose(row));
    });
  }

  private void drawState(Painter painter) {
    if (!isLongEnough()) {
      painter.note(80,
        "Type its first letters, as in an old",
        "text message: 6 is M, 6 twice is N.",
        "",
        "open-meteo.com does the search. It",
        "gets the letters you type, and for",
        "the forecast where the city is.",
        "Nothing else about you.");
    } else if (searching) {
      painter.textLeft("Searching...", Painter.LEFT, 80, Painter.NOTE_SIZE, Palette.GREY, 250);
    } else if (failed) {
      painter.note(80, "Could not search. Is there internet?");
    } else if (found.isEmpty()) {
      painter.note(80, "Nothing found.");
    }
  }
}
