package app.callback.lights;

import android.content.Context;
import app.callback.lights.helper.HelperAccess;
import app.callback.lights.people.RecentChatsAccess;
import app.callback.lights.player.PlayerAccess;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.rules.ExternalResource;
import org.junit.rules.TemporaryFolder;
import org.robolectric.RuntimeEnvironment;

/**
 * The phone around the app: its LED file, its battery and what the helper reports, all in temporary files.
 * Use it as a JUnit rule. Before each test it also puts the app's static fields back to how they are in a
 * new process, because Robolectric keeps classes loaded from one test to the next.
 */
public class TestPhone extends ExternalResource {
  private final TemporaryFolder folder = new TemporaryFolder();
  private File led, battery;

  @Override protected void before() throws IOException {
    folder.create();
    led = folder.newFile("dim");
    battery = folder.newFolder("battery");
    resetPlayer();
    resetEvents();
    RecentChatsAccess.chats.clear();
  }

  @Override protected void after() {
    PlayerAccess.cancel(context());
    HelperAccess.stop(context());
    folder.delete();
  }

  private void resetPlayer() { PlayerAccess.reset(context(), led); }

  private void resetEvents() { HelperAccess.reset(battery); }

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

  /** What the helper reports, in the folder events. Does not tell the app: call EventWatcher.onEvent for that. */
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
