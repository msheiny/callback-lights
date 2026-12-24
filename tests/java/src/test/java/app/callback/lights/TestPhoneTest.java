package app.callback.lights;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.os.Looper;
import app.callback.lights.helper.HelperAccess;
import app.callback.lights.helper.HelperEvents;
import app.callback.lights.people.RecentChatsAccess;
import app.callback.lights.player.Player;
import app.callback.lights.player.PlayerAccess;
import app.callback.lights.rules.Rule;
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
    assertNull(PlayerAccess.key(phone.context()));
    assertNull(HelperAccess.watcher(phone.context()));
    assertTrue(RecentChatsAccess.chats.isEmpty());
    assertEquals(0, phone.led().length());

    phone.battery("status", "Charging");
    HelperEvents.get(phone.context()).start();
    assertTrue(HelperAccess.isPluggedIn(phone.context()));
    RecentChatsAccess.chats.put("a/b", "B");
    Rule red = new Rule();
    red.lamps = 1;
    red.mode = 0;
    red.level = 2;
    Player.get(phone.context()).play(red, "test");
    shadowOf(Looper.getMainLooper()).idle();
    assertEquals("test", PlayerAccess.key(phone.context()));
    assertEquals(0xff, PlayerAccess.brightness(phone.context(), 0));
    assertEquals("0x00 0xff\n", new String(Files.readAllBytes(phone.led().toPath())));
  }
}
