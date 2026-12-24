package app.callback.lights.player;

import static org.junit.Assert.*;

import android.os.HandlerThread;
import android.os.Looper;
import app.callback.lights.TestPhone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The player as the app makes it, with the driver of the phone's lights and a thread of its own. It only looks:
 * nothing may play here, as that writes to the driver.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class RealPlayerTest {
  @org.junit.Rule public final TestPhone phone = new TestPhone();

  private Player player;

  @Before public void asInANewProcess() {
    Player.replace(null);
    player = Player.get(phone.context());
  }

  @After public void stopItsThread() { ((HandlerThread) player.handler.getLooper().getThread()).quit(); }

  @Test public void drivesTheLightsOfThePhone() {
    assertEquals("/sys/class/leds/aw91xxx_led/dim", player.lamps.file.getPath());
  }

  @Test public void worksOnAThreadOfItsOwn() throws Exception {
    assertNotSame(Looper.getMainLooper(), player.handler.getLooper());
    CountDownLatch ran = new CountDownLatch(1);
    Thread[] worker = new Thread[1];
    player.handler.post(() -> {
      worker[0] = Thread.currentThread();
      ran.countDown();
    });
    assertTrue("the thread does not run", ran.await(20, TimeUnit.SECONDS));
    assertEquals("lights", worker[0].getName());
    assertNotSame(Thread.currentThread(), worker[0]);
  }

  @Test public void isTheSameForTheWholeApp() { assertSame(player, Player.get(phone.context())); }
}
