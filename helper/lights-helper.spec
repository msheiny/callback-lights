# Built by helper/build.sh. Installing it needs no Terminal: open the file on the phone, like an APK.
Name:       callback-lights-helper
Version:    %{ver}
Release:    1
Summary:    Calls, SMS and charging for the Lights app
License:    MIT
URL:        https://github.com/hozemigel/callback-lights
# One small program in it is compiled (keys/, for the front screen and the keypad light).
%define debug_package %{nil}
%define __os_install_post %{nil}

%description
Tells the Lights app about calls, SMS, charging and the battery, and switches off
the phone's own light patterns for them. Shows the front screen of the Lights app,
if that is turned on there. Removing it brings back what the phone had.
It carries the Lights app of the same version too, so one file updates both.

%define patterns() for p in CallRinging CommunicationCall CommunicationSMS CommunicationIM BatteryCharging BatteryFull BatteryLow; do dbus-send --system --print-reply --dest=com.nokia.mce /com/nokia/mce/request com.nokia.mce.request.set_config string:/system/osso/dsm/leds/Pattern$p variant:boolean:%1 > /dev/null || :; done

%install
install -d %{buildroot}/usr/libexec
F=/usr/share/callback-lights/front-$(cat %{src}/front/* | md5sum | cut -c1-8)
install -d %{buildroot}$F
install -m644 %{src}/front/* %{buildroot}$F/
sed "s/@VERSION@/%{ver}/; s,@FRONT@,$F," %{src}/callback-lights > %{buildroot}/usr/libexec/callback-lights
chmod 755 %{buildroot}/usr/libexec/callback-lights
install -Dm644 %{src}/callback-lights.service %{buildroot}/usr/lib/systemd/system/callback-lights.service
install -Dm755 %{keys} %{buildroot}/usr/libexec/callback-lights-keys
for u in keys cable dim; do install -Dm644 %{src}/callback-lights-$u.service %{buildroot}/usr/lib/systemd/system/callback-lights-$u.service; done
install -Dm644 %{src}/lights-helper.desktop %{buildroot}/usr/share/applications/lights-helper.desktop
install -Dm644 %{apk} %{buildroot}/usr/share/callback-lights/lights.apk
for s in 86 108 128 172; do install -Dm644 %{src}/icons/$s.png %{buildroot}/usr/share/icons/hicolor/${s}x$s/apps/lights-helper-gear.png; done

%pre
[ -e /sys/class/leds/aw91xxx_led/dim ] || { echo "This is only for the Callback 8020."; exit 1; }

%post
# The helper of 1.6 and 1.7 was installed by hand, in other places.
rm -f /usr/local/bin/callback-lights /etc/systemd/system/callback-lights.service /etc/systemd/system/multi-user.target.wants/callback-lights.service
systemctl daemon-reload || :
# 1.9 had a path unit here. Under /home it could hold up the start of the phone: gone.
systemctl disable --now callback-lights-wifi.path 2> /dev/null || :
rm -f /etc/systemd/system/multi-user.target.wants/callback-lights-wifi.path
systemctl daemon-reload || :
systemctl enable callback-lights || :
systemctl restart callback-lights || :
systemctl try-restart callback-lights-keys callback-lights-cable callback-lights-dim || :
%patterns false
# The app that came along goes into Android, unless the same or a newer one is there already.
# Without a running Android it is skipped: Lights then offers the app on its own.
A=/home/.appsupport/instance/defaultuser/data/local/tmp
if [ -x /usr/sbin/appsupport-attach ] && [ -d $A ]; then
  have=$(/usr/sbin/appsupport-attach /system/bin/sh -c "dumpsys package app.callback.lights" < /dev/null 2> /dev/null | sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' | head -n 1)
  if [ "${have:-0}" -lt %{code} ]; then
    rm -f $A/lights-update.apk
    cp /usr/share/callback-lights/lights.apk $A/lights-update.apk && chmod 644 $A/lights-update.apk &&
      /usr/sbin/appsupport-attach /system/bin/sh -c "pm install -r /data/local/tmp/lights-update.apk" < /dev/null > /dev/null 2>&1 || :
    rm -f $A/lights-update.apk
  fi
fi

%preun
if [ "$1" = 0 ]; then
  systemctl disable --now callback-lights || :
  systemctl stop callback-lights-dim || :
  /bin/sh /usr/libexec/callback-lights wifi on || :
  /bin/sh /usr/libexec/callback-lights sound-auto || :
  rm -f /home/.appsupport/instance/defaultuser/data/data/app.callback.lights/files/events/helper
  %patterns true
fi

%postun
# No page of ours any more, removed or an older helper put back: the phone shows its own again.
if [ "$(echo /usr/share/callback-lights/front-*)" = "/usr/share/callback-lights/front-*" ]; then
  systemctl stop callback-lights-keys callback-lights-cable 2> /dev/null || :
  rm -f /home/.appsupport/instance/defaultuser/data/data/app.callback.lights/files/events/front
  runuser -u defaultuser -- env HOME=/home/defaultuser DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/100000/dbus/user_bus_socket /bin/sh -c '
    K=/desktop/lipstick-jolla-home/aux_display_view
    B=$(dconf read /apps/lights-cover/before)
    case "$(dconf read $K)" in *callback-lights/front-*) if [ -n "$B" ]; then dconf write $K "$B"; else dconf reset $K; fi ;; esac
    dconf reset -f /apps/lights-cover/' || :
fi
# Nor a weaker keypad light, if the helper put back is from before it.
[ -e /usr/lib/systemd/system/callback-lights-dim.service ] || { systemctl stop callback-lights-dim 2> /dev/null; rm -rf /var/lib/callback-lights; } || :
systemctl daemon-reload || :

%files
/usr/libexec/callback-lights
/usr/libexec/callback-lights-keys
%dir /usr/share/callback-lights
/usr/share/callback-lights/lights.apk
/usr/share/callback-lights/front-*
/usr/lib/systemd/system/callback-lights.service
/usr/lib/systemd/system/callback-lights-keys.service
/usr/lib/systemd/system/callback-lights-cable.service
/usr/lib/systemd/system/callback-lights-dim.service
/usr/share/applications/lights-helper.desktop
/usr/share/icons/hicolor/*/apps/lights-helper-gear.png
