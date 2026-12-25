package app.callback.lights.ui;

import android.content.Context;
import app.callback.lights.front.FrontSettings;
import app.callback.lights.front.FrontStatus;
import app.callback.lights.front.WeatherRequest;
import app.callback.lights.helper.BatteryMonitor;
import app.callback.lights.helper.HelperFiles;
import app.callback.lights.helper.Tweaks;
import app.callback.lights.people.ContactBook;
import app.callback.lights.player.Player;
import app.callback.lights.rules.QuietHours;
import app.callback.lights.rules.RuleStore;
import app.callback.lights.updates.Updates;

/** What the pages share for as long as Lights is open. Only for the main thread. */
public final class Session {
  public final RuleStore rules;
  public final QuietHours quietHours;
  public final ContactBook contacts;
  public final Player player;
  public final HelperFiles helper;
  public final Tweaks tweaks;
  public final BatteryMonitor battery;
  public final Updates updates;
  public final FrontStatus frontStatus;
  public final WeatherRequest weatherRequest;
  public final AppList apps;

  /** The front screen as it is being chosen. Loaded again each time its page is opened. */
  public FrontSettings front = new FrontSettings();
  /** Whether Lights may see notifications. */
  public boolean hasNotificationAccess;
  /** Whether the helper was downloaded: from then on its page says where the file is. */
  public boolean hasDownloadedHelper;

  /** onUpdatesChecked runs when a check for updates is done, on a thread of its own. */
  Session(Context context, Runnable onUpdatesChecked) {
    rules = new RuleStore(context);
    quietHours = new QuietHours(context);
    contacts = new ContactBook(context);
    player = Player.get(context);
    helper = new HelperFiles(context);
    tweaks = new Tweaks(helper);
    battery = new BatteryMonitor(helper);
    updates = new Updates(context, helper, onUpdatesChecked);
    frontStatus = new FrontStatus(context);
    weatherRequest = new WeatherRequest(helper);
    apps = new AppList(context, helper, rules);
  }
}
