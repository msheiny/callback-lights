package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** Both tests leave state behind and start from none, so either order shows that it is reset in between. */
@RunWith(RobolectricTestRunner.class)
public class TestPhoneTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();

  @Test public void first() throws Exception { startsCleanAndPlays(); }

  @Test public void second() throws Exception { startsCleanAndPlays(); }

  private void startsCleanAndPlays() throws Exception {
    assertNull(Player.key);
    assertNull(Events.watch);
    assertTrue(Listener.recent.isEmpty());
    assertEquals(0, phone.led().length());

    phone.battery("status", "Charging");
    Events.start(phone.context());
    assertTrue(Events.plugged);
    Listener.recent.put("a/b", "B");
    Rule red = new Rule();
    red.lamps = 1;
    red.mode = 0;
    red.level = 2;
    Player.play(phone.context(), red, "test");
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("test", Player.key);
    assertEquals(0xff, Player.now[0]);
    assertEquals("0x00 0xff\n", new String(Files.readAllBytes(phone.led().toPath())));
  }
}
