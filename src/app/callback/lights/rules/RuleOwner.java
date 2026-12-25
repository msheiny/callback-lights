package app.callback.lights.rules;

/** An app, event or person that can have a rule: its key and the name it is shown under. */
public final class RuleOwner {
  public final String key;
  public final String name;

  public RuleOwner(String key, String name) {
    this.key = key;
    this.name = name;
  }
}
