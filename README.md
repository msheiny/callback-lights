# Lights for the Callback 8020

Website, with a front screen to try and the changelog: https://hozemigel.github.io/callback-lights/

Choose what the five lights on your Commodore Callback 8020 do: which colours, how they move and for how long, separately for every app and, if you like, for single people. And, if you like, give the front screen a new look in retro dots.

<img src="docs/list.png" width="240" alt="The list: WhatsApp with its colour, and Alex and Mia under it with their own"> <img src="docs/edit.png" width="240" alt="Settings for WhatsApp: five colours, on or off, mode, time, speed, brightness and Add a person">

<img src="docs/menu.png" width="240" alt="The menu: Front screen, Notifications, Tweaks, Battery, Helper and Updates, with the version next to Updates"> <img src="docs/battery.png" width="240" alt="Battery: 30 %, charging 1.7 W, battery 34 °C"> <img src="docs/tweaks.png" width="240" alt="Tweaks: Keypad light, Sound out, IPv6 on Wi-Fi and Blue light, with a short explanation">

## You do not need root

**Install the APK, allow notification access, done.** No root, no developer mode.

Only an optional extra, the *helper*, runs with root rights. It is one more file to open and install, and it adds six more events and the [front screen](#front-screen):

| | APK only | APK + helper |
|---|:---:|:---:|
| WhatsApp, Gmail and other Android apps | ✅ | ✅ |
| Colours, modes, duration, quiet hours | ✅ | ✅ |
| Own lights for a person | ✅ apps | ✅ apps, calls, SMS |
| Calls and missed calls | – | ✅ |
| SMS | – | ✅ |
| Charging, battery full, battery low | – | ✅ |
| Turns off the phone's own blue light for chat messages (can be turned back on) | – | ✅ |
| Front screen: clock, music, weather, messages and calls in retro dots | – | ✅ |
| Battery: how long it lasts, what uses it, temperature | level and draw only | ✅ |
| Tweaks: brightness of the keypad light, sound out (speaker or Bluetooth), IPv6 off on Wi-Fi, phone's blue light | – | ✅ |
| **Runs with root rights** | **No** | **Yes** |

Without the helper those six rows simply don't appear in Notifications, and the phone's own lights for them keep working as before.

**A blue light comes on together with your colours?** The phone has a blue light of its own for chat messages, such as WhatsApp. The app can't turn it off without root, so it can mix with your colours or cover them. The helper turns it off. If you like it, you can turn it back on in Tweaks, Blue light. Blue is still there to pick for any app in Lights.

## What it does

- Any mix of red, orange, yellow, green and blue, separately for every app
- Own lights for a person: WhatsApp blinks green for Mia and red for Alex. With the helper, calls and SMS too
- Steady, blink, fade or chase, with speed and brightness
- 5 to 60 seconds, or until you have read the message
- Quiet hours
- Front screen, with the helper: clock, music, weather, messages and calls in retro dots on the outer screen (see [Front screen](#front-screen))
- Battery: level, draw, charging power and temperature; with the helper also how long it lasts and what wakes the phone
- Tweaks, with the helper: make the keypad light weaker (see [Keypad light](#keypad-light)), send sound to the speaker or Bluetooth when it gets stuck (see [Sound out](#sound-out)), turn IPv6 off on Wi-Fi (see [Battery](#battery)), or bring back the phone's own blue light
- Updates: off unless you turn it on; then it tells you when a new version is out
- Works entirely from the keypad

Unofficial. Not made or endorsed by Commodore or Jolla.

## How it works

There are two files. Most people need only the first.

| | **Lights** | **Lights helper** |
|---|---|---|
| File | `lights.apk` | `lights-helper.rpm` |
| Icon | five coloured bars | a grey gear |
| What it is for | you choose the colours here | lets Lights see calls, SMS, charging and the battery, turns off the phone's own lights for them, and shows the front screen if you turn it on |
| Do you open it? | yes, whenever you want to change something | no, nothing happens when you open it |
| What it asks for | notification access, the first time. Contacts, only when you add a person | nothing in the app itself. You only confirm the installation |
| When it works | all the time, in the background | all the time, in the background |

**All the time, not just once.** Both start working as soon as they are set up, and keep working when they are closed and when the screen is off. You don't have to open either of them again. They are made to start with the phone too.

**What happens when a message comes:** Android tells Lights which app it is from and who wrote. Lights finds your colours for that person, or else for the app, and plays them.

**What happens when someone calls or sends an SMS:** Android can't see that on this phone. The helper sees it and tells Lights, and Lights plays your colours.

## Part 1: the app (everyone)

1. Download `lights.apk` from [Releases](../../releases/latest) and put it on the phone, for example in Downloads over USB.
2. Open it on the phone and install it. If the phone refuses, look for **Untrusted software** in Settings and allow it.
3. Open **Lights**. It starts with **Front screen**, **Notifications**, **Tweaks**, **Battery**, **Helper** and **Updates**, and shows its version next to Updates. Open **Notifications** and press OK. Choose **Lights** in the list, turn access on and choose **Allow**.
4. Pick an app, pick its colours, and try them with **Test**.

**For one person:** open the app in the list (or Calls, Missed call or SMS, with the helper), choose **Add a person**, allow contacts and pick who it is. Type the name on the keypad to search, as in an old text message (6 is M, 6 twice is N), or use left and right to jump from letter to letter. They start with the lights of that row, and then you change the colours. Everyone else keeps the usual ones. Groups, and people who are not in your contacts, are offered once they have written to you.

Quiet hours are on from 23:00 to 07:00 until you change them, so the lights stay off at night. A new message does not light the front screen then either. Calls and alarms still do.

Keys: up and down move, left and right change a value, OK switches a colour on or off. The left key under the screen is Back, the right one is Test.

## Part 2: the helper (optional)

It adds calls, missed calls, SMS, charging and battery, and turns off the phone's own blue light for chat messages.

### Read this first

- **It runs with full rights (root).** Android apps can't see calls or SMS on this phone, so the helper works on the Sailfish side. Nothing is unlocked or flashed. It is a short script, with one small program for the front screen, and you can read both in [`helper/`](helper).
- **Warranty.** The phone warns that untrusted software may void your warranty, and that damage from it is not covered.
- **Lockdown.** Commodore warns that changing or removing the phone's built-in protections, such as social media or browser blocking, locks the phone down: only Phone, Messages and Settings work until a factory reset, which erases your data. The helper does not touch those protections, and it has not caused a lockdown on the phone it was made on. Nobody can promise how a future update will behave, so back up first.

If any of that worries you, stop at part 1. The app works without it, apart from what the table above says.

### Install it

The easiest way is from the app. It needs internet.

1. Open **Lights** and choose **Helper**, then press **Download**.
2. A white browser page opens. That is normal: the file is downloading, and the page stays empty.
3. Open **Files** on the phone, then **Downloads**, tap `lights-helper.rpm` and install it. If there are several copies, any of them will do. It needs the same **Untrusted software** setting.
4. Close the browser and go back to **Lights**. It says **The helper is installed**. Press OK: Calls, Missed call, SMS, Charging, Battery full and Battery low are now at the top of Notifications. Plug in the charger: the red light should start to fade in and out.

Without internet: download `lights-helper.rpm` from [Releases](../../releases/latest), put it in Downloads on the phone, like the APK, and open it there. Open **Lights** once before, so that its folder exists.

Developer mode should not be needed, but it was on when this was tested. If the file won't open, and you have developer mode, this does the same in the phone's **Terminal** app:

```
cd Downloads
devel-su rpm -U lights-helper.rpm
```

### After you install it

- **You don't start it.** It is already working when the installation ends.
- **Nothing happens when you open Lights helper.** That is normal, it has no screen. If the phone shows a question about permissions, it makes no difference what you answer: the helper does not work through that icon.
- **It works all the time**, not only the first time, until you remove it.
- **Keep it installed.** If you remove it, calls, SMS, charging, battery and the front screen disappear from Lights, and the phone's own lights and outer screen come back.
- **Colours are chosen in Lights**, not in the helper.

### Update it

Open **Updates** in Lights and turn it on. Lights then tells you when a new version is out. Press OK on it to download, then tap the file to install it. With the helper that is `lights-helper.rpm`: it carries the app too, so this one file updates both. Your settings stay.

If you updated only the app, **Helper** shows **Update** until the helper is as new as the app.

### Remove it

Remove **Lights helper** from the phone's app grid, like any other app. The phone's own lights come back. Do this **before** you remove Lights itself, or those events will have no lights at all.

### What it changes

- adds `/usr/libexec/callback-lights`, a short shell script, and a service that starts it with the phone
- only if you turn on **Front screen**: shows its own page on the outer screen instead of the phone's, and runs two small services for it (volume keys and charger cable). Turning it off, or removing the helper, brings the phone's own back
- adds the **Lights helper** icon, which is there only so that you can remove the helper
- switches off seven of the phone's own light patterns (incoming call, missed call, SMS, chat message, charging, battery full, battery low), so the two don't fight over the lights
- only if you choose it on the Tweaks page: turns IPv6 off for your Wi-Fi networks. Removing the helper turns it back on for the networks in range
- only if you choose it on the Tweaks page: turns the phone's own blue light for chats back on, or asks the phone to prefer the speaker or Bluetooth for sound. Removing the helper lets the phone decide again
- only if you choose it on the Tweaks page: turns the phone's own **Keypad backlight** setting on or off, and runs a small program that makes that light weaker while it is on. The brightness is kept in `/var/lib/callback-lights` too, so that it is right already where you type the first password after a restart. Removing the helper stops the program, and the light is at full again

## Front screen

**Front screen** in Lights gives the outer screen of the closed phone a new look: clock, date, battery and signal, music, weather, messages, missed calls, calls, alarms and charging, all in retro dots. It is off until you turn it on, and turning it off brings back the phone's own screen. It needs the helper.

<img src="docs/front.png" width="548" alt="Eight pages of the front screen: clock with mobile signal and Wi-Fi, a WhatsApp message with a count, CLEAR?, a missed call, music, weather in Zagreb, a snoozed alarm and a WhatsApp call">

With the phone closed, the volume keys do this (**Help** on the Front screen page of Lights shows it too, with pictures):

| | Volume up | Volume down |
|---|---|---|
| Clock, weather and other pages | next page | previous page |
| Message or missed call | next page | asks **CLEAR?** Volume down again clears it, volume up or waiting keeps it |
| Music | next song, held: next page | previous song, held: previous page |
| Alarm | snooze | snooze |

In Lights you choose:

- **Signal, Wi-Fi**: the signs above the clock, shown or hidden. Hidden leaves the date, the time and the battery, and the front screen then does not look at the network at all
- **Apps**: all of them, or **My apps**, only those whose lights are on in Notifications. That keeps out news you don't need. Calls always show
- **Names**: shown, or hidden, so that only the app and the number of messages can be read from the closed phone. The text of a message never shows
- **New message**: lights the closed phone for about ten seconds, or stays dark until you press a volume key. In quiet hours, and while the phone is set to **Do not disturb**, it always stays dark
- **Weather**: up to three cities, or off. Left and right on that row pick the city that shows first, OK adds and removes cities. Close the phone while you are on that row and the front screen starts with that city; after that it starts with the clock again. The page after the clock is the next alarm, if one is set, and then come the cities

What Android itself keeps silent, such as a muted chat, does not show there, and neither does what stays for as long as an app runs, such as a VPN. The lights leave those out too.

Clearing a message there is the same as swiping it away on the open phone. The clock follows the phone's setting for 12 or 24 hours. Weather is in °C, or in °F if the first city on your list is in a country that uses it; if you have set a unit for the phone's own weather, that one is used.

Above the clock are the mobile signal with the kind of network (LTE, 3G) and Wi-Fi. Without a SIM card it says NO SIM, and in flight mode there is a plane. The closed phone does not measure the mobile signal: until the network changes, the bars stay as they were when you closed it, as on the phone's own page. Wi-Fi is always fresh.

The phone's own page also has a sign for the privacy switch; this one does not. The colour you pick for the outer screen in the phone's settings is only for the phone's own page.

The page runs inside the phone's home screen. If the home screen ever kept restarting with it, or the page did not come up, after a system update for example, the helper would put the phone's own page back by itself, and start the home screen and Android again if they had stopped.

Weather data by [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).

## Sound out

Sometimes sound stays on the phone speaker after headphones or a car radio connect over Bluetooth, or stays on a Bluetooth device that is gone. **Tweaks**, **Sound out** fixes that by hand:

- **Auto**: the phone decides, as always
- **Speaker**: sound goes to the phone speaker
- **Bluetooth**: sound goes to the connected Bluetooth device

The page shows where sound goes right now, and says so when Bluetooth is chosen but the phone has no Bluetooth device ready for sound. Set it back to **Auto** once sound is where it should be, or Speaker stays on even when you connect headphones. It needs the helper, which asks the phone's own sound manager (ohmd) to prefer that output. Tested with Bluetooth headphones; not yet with a car radio or during calls.

## Keypad light

The phone can only switch the light behind the keys on or off, and in a dark room that can be too bright. **Tweaks**, **Keypad light** sets how bright it is: **Off**, **2 %**, **5 %**, **10 %**, **25 %**, **50 %** or **Full**. When you pick one, the keys light up for a few seconds so that you can see it. It needs the helper.

When they light up is still up to the phone: **Settings**, **Keypad**. **Off** here turns **Keypad backlight** off there, and any other choice turns it on. Off also keeps the keys dark when you close the phone on the charger: the phone lights them for a minute then, even with its own setting off.

There is no real dimmer in the phone. The helper switches the light off and on again 400 times a second, too fast to see, so 10 % means that it is lit for a tenth of the time. That takes 4 to 12 % of one of the phone's eight processor cores, and only while the keys are lit; the rest of the time the program sleeps. If a later version of Sailfish OS no longer allows this, Lights says so and the light is on or off, as before.

## Battery

Some home routers check on every phone over IPv6 every few seconds. Each check wakes the phone up, so it never really sleeps. On the phone this was made on, the router woke it about 12 times a minute, and the battery lasted about 3.5 days in standby instead of about 5. See the [battery test](docs/battery.md).

**Tweaks** in Lights has a setting for this: **IPv6 on Wi-Fi**. Set it to **Off** and the helper turns IPv6 off for every Wi-Fi network you use, now and when you join a new one. Wi-Fi keeps working over IPv4, which every home network has. Mobile data is not changed, because some operators work only over IPv6. Set it back to **On** to undo it.

It needs the helper. If your router does not do this, Off changes nothing, so you can just leave it On.

More tweaks will come there.

**Battery** shows the battery level, how much the phone draws right now (or how fast it charges, in watts) and the battery temperature, in red from 45 °C. With the helper it also shows, since you unplugged the charger: how much was used, how long a full battery lasts at that rate, how much of the time the phone slept, how often it woke up and what woke it most. The helper keeps these numbers only in memory, and only while the phone is on.

## Privacy

Lights goes online only for two things, both off at first:

- **Updates**: at most once a day, when you open Lights, it asks GitHub which release is the newest. Nothing about you or your phone is sent; GitHub sees only your IP address, as with any web page. Downloads go through the phone's browser.
- **Weather** on the front screen: when you look for your city, open-meteo.com gets the letters you type. After that it is asked for the forecast of your cities, by their position to about a kilometre, once an hour at most, and only when you look at the front screen or choose the weather in Lights. When you add a city it is asked at once. It sees your IP address too. Without a city nothing is asked.

The front screen shows who wrote or called, and never the text of a message. With **Names** set to hidden it shows only the app. To count new messages it keeps a number for each person under a code made from the name, not the name itself.

Android warns that notification access lets an app read and answer messages. Lights uses only which app a notification came from, its title and chat ID (to tell who wrote), whether it is silent or ongoing, and when it goes away. It does not read the message itself. Recent names are kept in memory only; the name and chat ID are saved only for the people you add, and removing the person deletes them.

Contacts are optional. They are used to show you the list and to find out whose number is calling, or which messenger name belongs to the person you picked. If you don't allow them, everything else works.

The system announces an SMS together with its text, so the text does pass through the helper. It is dropped right away: the app is told only that an SMS came, and from which number. The number of a call is passed on too. Lights looks it up in your contacts and does not save it.

## Good to know

- Tested on one phone, with Sailfish OS 5.3.0.27. A system update may break it. The front screen needs a recent Sailfish OS: if Lights says *Update Sailfish OS first*, do that under Settings, System, Sailfish OS updates, then turn it on again.
- Calls, missed calls and SMS have been tested with simulated events, not yet with a SIM card.
- One thing plays at a time and the newest wins. If a message interrupts a light that was on "until read", that light does not come back. Charging does.
- "Until read" moves for ten minutes, then stays lit, to spare the battery. For SMS it ends when the phone is unlocked.
- Battery: in a 17 hour test Lights used about 9 seconds of CPU time in all. See the [battery test](docs/battery.md). The front screen is newer and has [its own test](docs/battery.md#the-front-screen): it draws only while the outer screen is lit, about ten seconds at a time, and 100 looks use about 1.5 % of the battery, much like the phone's own front screen.

## Build

You need a JDK and the Android SDK with build-tools 36.0.0 and platform android-36.

```
./build.sh
```

The result is `out/lights.apk`, signed with a throwaway test key unless you set `KEYSTORE` and `KEYSTORE_PASS`. Android won't install it over a release signed with another key. `build.sh` does all of it alone: Gradle is for the [tests](#tests) only.

`helper/build.sh` makes `out/lights-helper.rpm`, with `out/lights.apk` inside, so build the app first. It needs Docker or Podman (rootless works), and compiles the one small program in it (`helper/keys/`) there too. The front screen is in `helper/front/`; `node dev/front-preview.js` makes the small pictures of it for the app.

`PHONE=<ip> dev/install.sh` installs the app and the helper over SSH. It needs root login by key.

The lights are driven by writing `0x<light> 0x<brightness>` to `/sys/class/leds/aw91xxx_led/dim`, with light 0 red to 4 blue.

The website is `docs/`. After a change to the changelog, the front screen's drawing code or the font: `node dev/site.js`.

## Code

The app is in `src/`, in Java. `Main` is its one screen and `Listener` gets the notifications. The rest is in packages under `app.callback.lights`:

| Package | What is in it |
|---|---|
| `rules` | the lights of each app and person, and quiet hours |
| `player` | decides what the five lights show, and drives them |
| `people` | contacts, and the chats that wrote lately |
| `helper` | the files the app and the helper talk through, battery and tweaks |
| `front` | the front screen's settings, cities and weather |
| `updates` | looks for a new version |
| `ui` | drawing, keys and going from page to page |
| `ui.pages` | one class for each page |

The helper is in `helper/`: `callback-lights` is the shell script, `front/` the front screen in QML, and `keys/` the small program in C. Its `main.c` starts one of three parts: `volume_keys.c` for the volume keys, `bell.c` to tell the script that the app has saved something, and `keypad_light.c` for the keypad light.

## Tests

For the app you need JDK 21, Gradle 9.9.3 and the Android SDK with build-tools 36.0.0 and platform android-36, with `ANDROID_HOME` set to its folder:

```
gradle -p tests/java check
```

This also checks that the app uses only what Android 8 (API 26) has.

For the helper, the front screen and the website you need Node 24, gcc and dash, on Linux:

```
node --test 'tests/*/*.test.js'
```

The helper's script is tested under dash and bash. A shell that is not installed is skipped.

GitHub Actions runs both on every pull request and on every push to `main`. It also checks the shell scripts with ShellCheck, and builds `lights.apk` and `lights-helper.rpm`, which can be downloaded from the run for 14 days.

## Changelog

See [CHANGELOG.md](CHANGELOG.md).

## Support

Lights is free. If you like it, you can [buy me a coffee](https://buymeacoffee.com/hozemigel).

## Licence

MIT. The font, Source Sans 3, is under the SIL Open Font License: see `licenses/`.
