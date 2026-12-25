package app.callback.lights.front;

import app.callback.lights.helper.HelperFiles;

/**
 * Asks for the weather first: while it is being chosen in the app, the front screen starts with it when the
 * phone is closed, instead of the clock. The helper reads this from a file with the time in it.
 */
public final class WeatherRequest {
  private final HelperFiles files;
  /** What the file says; null when that is not known yet. */
  private Boolean asked;

  public WeatherRequest(HelperFiles files) { this.files = files; }

  /** Call this often: it writes only when the wish changes. If that fails the clock comes first, as always. */
  public void update(boolean wanted) {
    if (asked != null && asked == wanted) return;
    asked = wanted;
    files.choose(HelperFiles.FRONT_WEATHER_REQUEST, wanted ? System.currentTimeMillis() + "\n" : "");
  }
}
