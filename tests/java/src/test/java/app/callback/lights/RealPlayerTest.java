package app.callback.lights;

import static org.junit.Assert.*;

import android.os.Looper;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The player as it is in the app, with the driver of the phone's lights and a thread of its own. It only looks:
 * nothing may play here, as that writes to the driver.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 34})
public class RealPlayerTest {
  @Test public void drivesTheLightsOfThePhone() {
    assertEquals("/sys/class/leds/aw91xxx_led/dim", TestPhone.REAL_LED);
  }

  @Test public void worksOnAThreadOfItsOwn() throws Exception {
    assertNotSame(Looper.getMainLooper(), TestPhone.REAL_HANDLER.getLooper());
    CountDownLatch ran = new CountDownLatch(1);
    Thread[] worker = new Thread[1];
    TestPhone.REAL_HANDLER.post(() -> {
      worker[0] = Thread.currentThread();
      ran.countDown();
    });
    assertTrue("the thread does not run", ran.await(20, TimeUnit.SECONDS));
    assertEquals("lights", worker[0].getName());
    assertNotSame(Thread.currentThread(), worker[0]);
  }
}
