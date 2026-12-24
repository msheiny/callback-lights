package app.callback.lights.updates;

/** Something to download on the Updates page. */
public final class Download {
  public final String title;
  public final String link;
  /** What it says under the title. */
  public final String hint;

  Download(String title, String link, String hint) {
    this.title = title;
    this.link = link;
    this.hint = hint;
  }
}
