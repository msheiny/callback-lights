package app.callback.lights;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import org.junit.rules.ExternalResource;
import org.junit.rules.TemporaryFolder;
import org.robolectric.RuntimeEnvironment;

/**
 * The phone around the app: its LED file, its battery and what the helper reports, all in temporary files.
 * Use it as a JUnit rule. Before each test it also puts the app's static fields back to how they are in a
 * new process, because Robolectric keeps classes loaded from one test to the next.
 */
public class TestPhone extends ExternalResource {
  /** What the player starts with in a new process, kept before the first test puts its own in their place. */
  static final String REAL_LED = Player.FILE;
  static final Handler REAL_HANDLER = Player.h;

  private final TemporaryFolder folder = new TemporaryFolder();
  private File led, battery;

  @Override protected void before() throws IOException {
    folder.create();
    led = folder.newFile("dim");
    battery = folder.newFolder("battery");
    resetPlayer();
    resetEvents();
    Listener.recent.clear();
  }

  @Override protected void after() {
    Player.h.removeCallbacksAndMessages(null);
    if (Events.watch != null) Events.watch.stopWatching();
    folder.delete();
  }

  private void resetPlayer() {
    Player.FILE = led.getPath();
    Player.h = new Handler(Looper.getMainLooper());
    Arrays.fill(Player.now, -1);
    Player.lock = null;
    Player.app = null;
    Player.rule = Player.ambient = null;
    Player.key = null;
    Player.start = Player.end = 0;
  }

  private void resetEvents() {
    Events.batteryDir = battery;
    Events.watch = null;
    Events.plugged = Events.full = Events.ringing = false;
    Events.shown = Events.caller = "";
  }

  public Context context() { return RuntimeEnvironment.getApplication(); }

  /**
   * Stands in for the LED driver. Every write replaces the one before; delete it and make a folder there to let
   * writes fail.
   */
  public File led() {
    return led;
  }

  /** One value of the battery, such as capacity, status, current_now, voltage_now or temp. */
  public void battery(String name, String value) {
    write(new File(battery, name), value);
  }

  /** What the helper reports, in the folder events. Does not tell the app: call Events.arrived for that. */
  public void helper(String name, String value) {
    write(new File(new File(context().getFilesDir(), "events"), name), value);
  }

  /** A file the app itself writes, such as front, sound or blue-light. */
  public File file(String name) {
    return new File(context().getFilesDir(), name);
  }

  public static void write(File f, String text) {
    try {
      f.getParentFile().mkdirs();
      Files.write(f.toPath(), (text + "\n").getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }
}
