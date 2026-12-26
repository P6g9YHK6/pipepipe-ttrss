#!/usr/bin/env bash
# Takes the pictures of the README and the demo: the plugin in a real PipePipe, light and dark.
#
#     scripts/test-server.sh <folder> scripts/media/demo-feeds.sql
#     OUT=<folder> scripts/media/capture.sh <PipePipe apk> <plugin package>
#     scripts/media/screens.py <folder>
#
# Emulators only (Android 10 or later), see ../device/setup.sh. A screen that isn't as expected fails.
set -uo pipefail
export PROXY_AUTH=none
# shellcheck disable=SC2034 # used by setup.sh
settings='{"url": "https://rss.example.org", "user": "admin", "password": "test-pass", "category": "Films"}'
# shellcheck source=scripts/device/setup.sh
. "$(dirname "$0")/../device/setup.sh" "$@"

# a clean status bar: no notifications, always the same time
demo() { adb shell am broadcast -a com.android.systemui.demo "$@" > /dev/null; }
adb shell settings put global sysui_demo_allowed 1
demo -e command enter
demo -e command clock -e hhmm 1200
demo -e command notifications -e visible false
demo -e command battery -e level 100 -e plugged false
demo -e command network -e wifi show -e level 4 -e fully true -e mobile hide

shows() { # <screen> <text>...: takes the picture once the pictures in it had time to load
  local name=$1 text
  shift
  sleep 6
  screen "$name-$scheme"
  for text in "$@"; do
    check "$name, $scheme: shows $text" 1 "$(python3 "$here/find.py" "$out/$name-$scheme.xml" "$text" | wc -l)"
  done
}

go() { tap "$1" || exit 1; }

open_app() {
  adb shell am force-stop $app
  launch
}

unread="select count(*) from feed f join streams s on s.uid = f.stream_id"
first=1
for scheme in light dark; do
  adb shell cmd uimode night "$([ $scheme = dark ] && echo yes || echo no)" > /dev/null
  open_app
  if [ $first = 1 ]; then
    screen start
    if python3 "$here/find.py" "$out/start.xml" OK > /dev/null; then go OK; fi
    check "every channel arrives" 21 "$(wait_for 21 "select count(*) from subscriptions where url like '%#ttrss'")"
    check "with its picture and subscribers" 21 \
      "$(wait_for 21 "select count(*) from subscriptions where avatar_url like 'https://%' and subscriber_count > 0" 180)"
    sql "select '     ' || name || ': ' || subscriber_count from subscriptions order by name"
  fi
  go Subscriptions
  shows subscriptions "Blender Studio" CERN Films Space
  go All
  if [ $first = 1 ]; then
    go refreshIcon
    check "the unread videos are listed" 8 "$(wait_for 8 "$unread")"
  fi
  shows feed Spring Sintel
  adb shell input keyevent BACK
  sleep 2
  go "Blender Studio"
  shows channel Spring "Coffee Run"
  adb shell am start -n $app/org.schabi.newpipe.settings.SettingsActivity > /dev/null
  sleep 3
  scroll_to Plugins
  go Plugins
  go "Tiny Tiny RSS"
  go Settings
  shows settings "Test and sync now" "https://rss.example.org"
  go "Test and sync now"
  shows test OK
  check "test, $scheme: nothing failed" 0 "$(grep -c '✗' "$out/test-$scheme.xml")"
  first=0
done

# the first video watched to 85%: it leaves the list at the next refresh
adb shell am force-stop $app
sql "update streams set duration = 100 where title = 'Spring';
  insert or replace into stream_state select uid, 85000 from streams where title = 'Spring';
  insert into stream_history select uid, $(date +%s%3N), 1 from streams where title = 'Spring';"
for scheme in light dark; do
  adb shell cmd uimode night "$([ $scheme = dark ] && echo yes || echo no)" > /dev/null
  open_app
  go Subscriptions
  go All
  go refreshIcon
  check "a watched video leaves the list" 7 "$(wait_for 7 "$unread")"
  shows watched Sintel
done
check "PipePipe did not crash" 0 "$(adb logcat -d | grep -c 'FATAL EXCEPTION')"
exit $failed
