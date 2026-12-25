package app.callback.lights.front;

/** A city found by {@link CitySearch}. */
public final class FoundCity {
  /** As it is written in {@link FrontSettings}. */
  public final String place;
  public final String name;
  /** The region and country, as far as they are known. */
  public final String country;

  FoundCity(String place, String name, String country) {
    this.place = place;
    this.name = name;
    this.country = country;
  }
}
