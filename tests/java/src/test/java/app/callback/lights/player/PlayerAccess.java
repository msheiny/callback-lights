package app.callback.lights.player;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.File;

/** The inside of the player, for tests in other packages. */
public final class PlayerAccess {
  /** A new player, on the main thread and with this file for the lights. */
  public static void reset(Context context, File led) {
    Player.replace(new Player(context, new Handler(Looper.getMainLooper()), new Lamps(led)));
  }

  /** Nothing runs any more. */
  public static void cancel(Context context) {
    Player.get(context).handler.removeCallbacksAndMessages(null);
  }

  /** The key of what plays, or null. */
  public static String key(Context context) {
    return Player.get(context).key;
  }

  /** As "key lamps", or empty. */
  public static String playing(Context context) {
    return key(context) == null ? "" : key(context) + " " + Player.get(context).rule.lamps;
  }

  /** What a light was last set to. */
  public static int brightness(Context context, int lamp) {
    return Player.get(context).lamps.brightness[lamp];
  }
}
