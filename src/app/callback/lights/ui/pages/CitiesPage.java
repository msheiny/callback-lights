package app.callback.lights.ui.pages;

import app.callback.lights.front.FrontSettings;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;

/** The cities the front screen has weather for: which one shows first, and a row to add one. */
final class CitiesPage extends Page {
  /** From the end of the rows to the first line under them. */
  private static final float NOTE_OFFSET = 34;

  private CitiesPage(Navigator navigator, int row) {
    super(navigator);
    selected = row;
  }

  /** Opens the cities there are, or without any the search for one. */
  static void open(Navigator navigator) {
    FrontSettings front = navigator.session.front;
    int chosen = Math.max(0, front.places.indexOf(front.city));
    navigator.open(front.places.isEmpty() ? new CitySearchPage(navigator) : new CitiesPage(navigator, chosen));
  }

  /** The page with the row to add a city selected. */
  static CitiesPage atAddRow(Navigator navigator) {
    return new CitiesPage(navigator, navigator.session.front.places.size());
  }

  private boolean isCity(int row) { return row < session.front.places.size(); }

  @Override public String title() { return "Weather"; }

  @Override public String rightKey() { return isCity(selected) ? "Remove" : ""; }

  @Override public boolean isChoosingWeather() { return true; }

  /** With as many cities as there can be, there is no row to add one. */
  @Override public int rowCount() {
    return Math.min(FrontSettings.MOST_PLACES, session.front.places.size() + 1);
  }

  @Override public void ok() { choose(selected); }

  /** Removes the selected city. */
  @Override public void action() {
    if (!isCity(selected)) return;
    session.front.remove(selected);
    save();
    if (session.front.places.isEmpty()) back();
    else selected = Math.min(selected, session.front.places.size() - 1);
  }

  @Override public void back() { navigator.open(new FrontPage(navigator, FrontPage.WEATHER_ROW)); }

  private void choose(int row) {
    if (!isCity(row)) {
      navigator.open(new CitySearchPage(navigator));
      return;
    }
    session.front.choose(session.front.places.get(row));
    save();
    back();
  }

  private void save() { navigator.afterSaving(session.front.save(navigator.context())); }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    int rows = rowCount();
    for (int i = 0; i < rows; i++) {
      int row = i;
      String name = isCity(row) ? FrontSettings.nameOf(session.front.places.get(row)) : "Add a city";
      String detail = isCity(row) ? detail(row) : "Up to three";
      drawRow(painter, row, TOP + row * Painter.ROW_HEIGHT, name, detail, () -> choose(row));
    }
    painter.note(TOP + rows * Painter.ROW_HEIGHT + NOTE_OFFSET,
      "OK: this city shows first. The",
      "others are the pages after it.");
  }

  /** The country, and whether the city shows first. */
  private String detail(int row) {
    String country = session.front.countries.get(row);
    boolean first = session.front.places.get(row).equals(session.front.place);
    if (!first) return country;
    return country.isEmpty() ? "Shows first" : "Shows first, " + country;
  }
}
