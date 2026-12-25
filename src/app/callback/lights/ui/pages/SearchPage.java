package app.callback.lights.ui.pages;

import android.os.SystemClock;
import android.view.KeyEvent;
import app.callback.lights.ui.KeypadTyping;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;

/** A page where typing narrows down a list. What is typed takes the place of the title. */
abstract class SearchPage extends Page {
  private final KeypadTyping typing = new KeypadTyping();

  SearchPage(Navigator navigator) { super(navigator); }

  /** The title while nothing is typed. */
  abstract String hint();

  /** What is typed has changed: the list follows. */
  abstract void onTyped();

  final String typed() { return typing.text(); }

  /** With a cursor when the next letter can come. */
  @Override public final String title() {
    if (typing.isEmpty()) return hint();
    String cursor = typing.isLetterOpen(SystemClock.uptimeMillis()) ? "" : "|";
    return "Search: " + typed().substring(0, 1).toUpperCase() + typed().substring(1) + cursor;
  }

  @Override public final String leftKey() { return typing.isEmpty() ? "Back" : "Delete"; }

  /** Deletes the last letter, and only goes back when there is none. */
  @Override public final void back() {
    if (typing.isEmpty()) leave();
    else erase();
  }

  /** The back key with nothing typed. */
  abstract void leave();

  /** Takes number keys, and also letters and delete as a full keyboard has them. */
  @Override public final boolean type(KeyEvent event) {
    int code = event.getKeyCode();
    boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
    boolean pressed = down && event.getRepeatCount() == 0;
    if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
      if (pressed) press(code - KeyEvent.KEYCODE_0, event.getEventTime());
      return true;
    }
    int letter = Character.toLowerCase(event.getUnicodeChar());
    if (Character.isLetterOrDigit(letter)) {
      if (pressed) append((char) letter);
      return true;
    }
    if (code == KeyEvent.KEYCODE_DEL) {
      if (down && !typing.isEmpty()) erase();
      return true;
    }
    return false;
  }

  private void press(int digit, long time) {
    typing.press(digit, time);
    typedChanged();
    // The cursor shows when the next letter can come.
    navigator.redrawAfter(KeypadTyping.NEXT_LETTER_MILLIS);
  }

  final void append(char letter) {
    typing.append(letter);
    typedChanged();
  }

  private void erase() {
    typing.erase();
    typedChanged();
  }

  private void typedChanged() {
    selected = 0;
    navigator.scrollToTop();
    onTyped();
    navigator.redraw();
  }
}
