package app.callback.lights.ui;

/**
 * Text typed as in an old text message: each number key has a few letters, and pressing the same key again
 * soon gives the next one.
 */
public final class KeypadTyping {
  /** After this long the same key starts a new letter. */
  public static final long NEXT_LETTER_MILLIS = 1000;
  /** The characters on each number key, from 0 to 9. */
  private static final String[] KEYS =
    {" 0", "1", "abc2", "def3", "ghi4", "jkl5", "mno6", "pqrs7", "tuv8", "wxyz9"};
  private static final int NONE = -1;

  private String text = "";
  /** The key whose letter can still change, or NONE. */
  private int lastKey = NONE;
  /** How often that key was pressed again. */
  private int repeats;
  private long lastPress;

  public String text() { return text; }

  public boolean isEmpty() { return text.isEmpty(); }

  /** A number key was pressed, at this time on any steady clock. */
  public void press(int digit, long time) {
    boolean again = digit == lastKey && time - lastPress < NEXT_LETTER_MILLIS && !text.isEmpty();
    repeats = again ? repeats + 1 : 0;
    lastKey = digit;
    lastPress = time;
    String letters = KEYS[digit];
    String before = again ? withoutLast() : text;
    text = before + letters.charAt(repeats % letters.length());
  }

  /** A letter from a full keyboard. */
  public void append(char letter) {
    lastKey = NONE;
    text += letter;
  }

  public void clear() {
    lastKey = NONE;
    text = "";
  }

  /** Removes the last letter. There has to be one. */
  public void erase() {
    lastKey = NONE;
    text = withoutLast();
  }

  /** Whether the same key would still change the last letter. */
  public boolean isLetterOpen(long time) { return lastKey != NONE && time - lastPress < NEXT_LETTER_MILLIS; }

  private String withoutLast() { return text.substring(0, text.length() - 1); }
}
