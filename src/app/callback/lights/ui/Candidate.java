package app.callback.lights.ui;

/** An app, event or person that can be added to the list. */
public final class Candidate {
  /** The key its rule will have. */
  public final String key;
  public final String name;
  /** Why it is not on the list yet, or how Lights knows about it. */
  public final String reason;

  public Candidate(String key, String name, String reason) {
    this.key = key;
    this.name = name;
    this.reason = reason;
  }
}
