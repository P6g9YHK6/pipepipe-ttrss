#!/usr/bin/env bash
# The plugin in a real PipePipe on an Android 9 emulator, against scripts/test-server.sh.
#
#     scripts/device/device-test.sh <PipePipe apk> <plugin package>
#
# Clears PipePipe's data and makes the emulator trust a throwaway certificate: emulators only.
# Log, screenshots and logcat go to $OUT (device-test-out).
set -uo pipefail

apk=$1
package=$2
here=$(cd "$(dirname "$0")" && pwd)
out=${OUT:-device-test-out}
work=$(mktemp -d)
app=InfinityLoop1309.NewPipeEnhanced
data=/data/data/$app
plugin=io.github.p6g9yhk6.ttrss
failed=0
proxy=

mkdir -p "$out"
exec > >(tee "$out/log.txt") 2>&1

[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "FAIL not an emulator"; exit 1; }

finish() {
  adb logcat -d > "$out/logcat.txt"
  grep -E "TtrssPlugin" "$out/logcat.txt" | cut -c1-240
  [ -z "$proxy" ] || kill "$proxy" 2> /dev/null
}
trap finish EXIT

check() { # <what> <expected> <actual>
  if [ "$2" = "$3" ]; then echo "ok   $1"; else echo "FAIL $1: expected '$2', got '$3'"; failed=1; fi
}

screen() { # <name>
  adb exec-out screencap -p > "$out/$1.png"
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb exec-out cat /sdcard/ui.xml > "$out/$1.xml"
}

tap() { # <text on screen>, waits up to 20 s for it
  local i at
  for i in $(seq 10); do
    screen last
    if at=$(python3 "$here/find.py" "$out/last.xml" "$1"); then
      # shellcheck disable=SC2086 # two numbers
      adb shell input tap $at
      echo "     tapped $1"
      sleep 2
      return
    fi
    sleep 1
  done
  screen "missing-$(echo "$1" | tr -c 'A-Za-z0-9\n' '-')"
  echo "FAIL '$1' is not on the screen after $i tries"
  failed=1
  return 1
}

scroll_to() { # <text>: scrolls down, then up, until it is on the screen
  local way
  for way in none down down down up up up up; do
    case $way in
      down) adb shell input swipe 500 1400 500 700 600 ;;
      up) adb shell input swipe 500 700 500 1400 600 ;;
    esac
    [ $way = none ] || sleep 1
    screen last
    python3 "$here/find.py" "$out/last.xml" "$1" > /dev/null && return
  done
}

choice() { # what is stored as the category for new channels
  adb exec-out cat "$data/shared_prefs/plugin_$plugin.xml" | python3 -c '
import sys, xml.etree.ElementTree as ET
print(next((e.text or "" for e in ET.parse(sys.stdin.buffer).getroot() if e.get("name") == "category"), ""))'
}

sql() { adb shell "sqlite3 $data/databases/newpipe.db \"$1\"" | tr -d '\r'; }

watch() { # <title> <percent>: what PipePipe stores when a video of 100 seconds is paused there
  adb shell "sqlite3 $data/databases/newpipe.db \"
    update streams set duration = 100 where title = '$1';
    insert or replace into stream_state select uid, $2 * 1000 from streams where title = '$1';
    delete from stream_history where stream_id = (select uid from streams where title = '$1');
    insert into stream_history select uid, $(date +%s%3N), 1 from streams where title = '$1';\""
}

unread() { python3 "$here/server.py" unread | paste -sd '|'; }

wait_unread() { # <expected>: what is unread on the server once it is right, or after 40 s
  local i value
  for i in $(seq 20); do
    value=$(unread)
    [ "$value" != "$1" ] || break
    sleep 2
  done
  echo "$value"
}

wait_videos() { # <expected>: "all, unread" of the new channel once it is right, or after 40 s
  local i value
  for i in $(seq 20); do
    value=$(python3 "$here/server.py" videos 'New channel')
    [ "$value" != "$1" ] || break
    sleep 2
  done
  echo "$value"
}

start_proxy() {
  python3 "$here/https-proxy.py" "$work/server.pem" "$work/server.key" >> "$out/requests.txt" 2>&1 &
  proxy=$!
}

wait_for() { # <expected> <query>: the value once it is right, or the last one after 40 s
  local i value
  for i in $(seq 20); do
    value=$(sql "$2")
    [ "$value" != "$1" ] || break
    sleep 2
  done
  echo "$value"
}

launch() {
  adb shell monkey -p $app -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
  sleep 10
}

echo "== Certificate"
openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj "/CN=device test CA" -keyout "$work/ca.key" -out "$work/ca.pem" 2> /dev/null
openssl req -newkey rsa:2048 -nodes -subj "/CN=10.0.2.2" -keyout "$work/server.key" -out "$work/server.csr" 2> /dev/null
printf 'subjectAltName=IP:10.0.2.2\nextendedKeyUsage=serverAuth\n' > "$work/ext"
openssl x509 -req -in "$work/server.csr" -CA "$work/ca.pem" -CAkey "$work/ca.key" -CAcreateserial -days 30 \
  -extfile "$work/ext" -out "$work/server.pem" 2> /dev/null
start_proxy

adb root > /dev/null
sleep 3
adb wait-for-device
ca=$(openssl x509 -in "$work/ca.pem" -subject_hash_old -noout).0
adb push "$work/ca.pem" "/data/local/tmp/$ca" > /dev/null
adb shell "c=/system/etc/security/cacerts; cp -r \$c /data/local/tmp/certs && mount -t tmpfs tmpfs \$c &&
  cp /data/local/tmp/certs/* /data/local/tmp/$ca \$c/ && chmod 644 \$c/* && chcon u:object_r:system_file:s0 \$c \$c/*"

echo "== PipePipe with the plugin"
adb install -g "$apk" > /dev/null
adb shell pm clear $app > /dev/null
launch
adb shell am force-stop $app
sql "insert into subscriptions (uid, service_id, url, name, notification_mode) values (900, 1, 'https://soundcloud.com/x', 'Cloud', 0);
  insert into feed_group (uid, name, icon_id, sort_order) values (900, 'Mine', 0, 0);
  insert into feed_group_subscription_join values (900, 900);"
adb exec-out cat "$data/shared_prefs/${app}_preferences.xml" > "$work/current.xml"
python3 "$here/prepare.py" "$work/current.xml" "$here/../../src/main/resources/plugin.json" "$work"
adb shell mkdir -p /data/local/tmp/in
adb push "$work/preferences.xml" "$work/plugins.xml" "$work/settings.xml" /data/local/tmp/in/ > /dev/null
adb push "$package" /data/local/tmp/in/test.ppp > /dev/null
uid=$(adb shell stat -c %u $data | tr -d '\r')
adb shell "i=/data/local/tmp/in; p=$data/shared_prefs; cp \$i/preferences.xml \$p/${app}_preferences.xml
  cp \$i/plugins.xml \$p/plugins.xml; cp \$i/settings.xml \$p/plugin_$plugin.xml
  mkdir -p $data/files/plugins; cp \$i/test.ppp $data/files/plugins/test.ppp
  chown -R $uid:$uid \$p $data/files/plugins; chmod 660 \$p/*.xml; chmod 400 $data/files/plugins/test.ppp
  chown $uid:$uid $data/databases/*; restorecon -R $data"
adb logcat -c
launch
adb logcat -d | grep -E 'PluginManager: (Loaded|Failed)' | cut -c1-200
check "PipePipe loads the plugin" 1 "$(adb logcat -d | grep -c 'PluginManager: Loaded')"

echo "== First settings"
screen start
if python3 "$here/find.py" "$out/start.xml" OK > /dev/null; then tap OK; fi
# SoundCloud is a plugin of its own, and PipePipe says that it is missing
tap "DON'T SHOW AGAIN"
sleep 20
check "nothing is synced without a password" 0 "$(sql "select count(*) from subscriptions where url like '%#ttrss'")"
adb shell am start -n $app/org.schabi.newpipe.settings.SettingsActivity > /dev/null
sleep 3
scroll_to Plugins
tap Plugins
tap "Tiny Tiny RSS"
tap Settings
tap "App password"
adb shell input text test-pass
tap OK
check "typing the password starts the sync" 2 \
  "$(wait_for 2 "select count(*) from subscriptions where url like '%#ttrss'")"
for _ in 1 2 3; do adb shell input keyevent BACK; sleep 1; done

echo "== Subscriptions"
own="from subscriptions where url like '%#ttrss'"
groups="select group_concat(g.name || ':' || ifnull(s.name, '')) from (select * from feed_group order by sort_order) g
  left join feed_group_subscription_join j on j.group_id = g.uid left join subscriptions s on s.uid = j.subscription_id"
check "every YouTube channel becomes a subscription by itself" 2 "$(wait_for 2 "select count(*) $own")"
check "names are kept" "Canal numéro deux" "$(sql "select name $own and url like '%UCBJ%'")"
check "groups are the categories, the one made by hand is gone" "L'été:Canal numéro deux" "$(sql "$groups")"
check "a SoundCloud subscription stays" 1 "$(sql "select count(*) from subscriptions where uid = 900")"
check "what was there before is in a backup" 1 \
  "$(adb shell "cat /sdcard/Android/data/$app/files/ttrss-backups/*.json" | grep -c '"Mine"')"
tap Subscriptions
screen subscriptions
check "PipePipe shows them without a restart" "Canal numéro deux|Cloud|Test channel" \
  "$(grep -oE 'text="(Canal numéro deux|Cloud|Test channel)"' "$out/subscriptions.xml" | cut -d'"' -f2 | sort -u | paste -sd '|')"

tap "Test channel"
sleep 6
screen channel
check "a channel page lists unread and read videos" "A Short|Already seen|Me at the zoo" \
  "$(python3 "$here/texts.py" "$out/channel.xml" "A Short" "Already seen" "Me at the zoo")"
adb shell input swipe 500 1500 500 500 400
sleep 6
screen channel-more
adb shell input keyevent BACK
sleep 2
# these two come from YouTube, which may turn GitHub's machines away: shown, but no failure
echo "     pictures: $(sql "select count(*) from subscriptions where avatar_url like 'https://%'") of 2"
echo "     subscriber counts: $(sql "select count(*) from subscriptions where subscriber_count > 0") of 2"
echo "     videos after scrolling: $(grep -o 'resource-id="[^"]*itemVideoTitleView"' "$out/channel-more.xml" | wc -l)"

echo "== Plugin settings"
adb shell am start -n $app/org.schabi.newpipe.settings.SettingsActivity > /dev/null
sleep 3
scroll_to Plugins
tap Plugins
tap "Tiny Tiny RSS"
tap Settings
screen settings
check "no window opens by itself" 0 "$(grep -c 'text="✓' "$out/settings.xml")"
scroll_to "Test and sync now"
tap "Test and sync now"
sleep 4
screen test-ok
check "the connection test passes" "6 0" \
  "$(grep -o '✓ [A-Za-z -]*:' "$out/test-ok.xml" | sort -u | grep -vc 'Category') $(grep -c '✗' "$out/test-ok.xml")"
tap OK
scroll_to "Category for new channels"
tap "Category for new channels"
sleep 2
screen category
check "the existing categories are offered" "L'été|Only a blog|Uncategorized" \
  "$(python3 "$here/texts.py" "$out/category.xml" "Uncategorized" "L'été" "Only a blog")"
tap "Uncategorized"
check "the choice is stored" "" "$(choice)"
scroll_to "Category for new channels"
tap "Category for new channels"
tap "L'été"
check "and can be changed" "L'été" "$(choice)"
kill "$proxy"
wait "$proxy" 2> /dev/null
proxy=
scroll_to "Test and sync now"
tap "Test and sync now"
sleep 4
screen test-failed
check "a failure is explained" 1 "$(grep -c '✗ Connection: nothing answers' "$out/test-failed.xml")"
tap OK
start_proxy
sleep 1
for _ in 1 2 3; do adb shell input keyevent BACK; sleep 1; done

echo "== What's New"
tap All
tap refreshIcon
feed="from feed f join streams s on s.uid = f.stream_id"
check "all unread videos are listed" 4 "$(wait_for 4 "select count(*) $feed")"
check "they belong to YouTube" 0 "$(sql "select distinct s.service_id $feed")"
check "a read video is not listed" 0 "$(sql "select count(*) $feed where s.title = 'Already seen'")"
check "titles are kept" 1 "$(sql "select count(*) $feed where s.title = 'Été & <hiver>'")"
sleep 3
screen feed

echo "== Read marks"
watch 'Second video' 50
watch 'Me at the zoo' 85
check "a video watched to 85% is read, one at 50% is not" "A Short|Second video|Été & <hiver>" \
  "$(wait_unread "A Short|Second video|Été & <hiver>")"
python3 "$here/server.py" set-unread 'Me at the zoo'
refreshed=$(sql "select min(last_updated) from feed_last_updated")
tap refreshIcon
check "PipePipe refreshes again" 2 "$(wait_for 2 "select count(*) from feed_last_updated where last_updated > $refreshed")"
check "an article set back to unread stays unread" "A Short|Me at the zoo|Second video|Été & <hiver>" "$(unread)"
check "and is listed again" 4 "$(sql "select count(*) $feed")"
watch 'Me at the zoo' 90
check "until the video is watched again" "A Short|Second video|Été & <hiver>" \
  "$(wait_unread "A Short|Second video|Été & <hiver>")"
tap refreshIcon
check "a read video leaves the list" 3 "$(wait_for 3 "select count(*) $feed")"
screen feed-read

echo "== Server unreachable"
kill "$proxy"
wait "$proxy" 2> /dev/null
proxy=
tap refreshIcon
check "PipePipe notices that both channels failed" 2 \
  "$(wait_for 2 "select count(*) from feed_last_updated where last_updated is null and subscription_id <> 900")"
screen feed-offline
check "the list stays as it was" 3 "$(sql "select count(*) $feed")"
watch 'A Short' 100
sleep 6
start_proxy
sleep 1
adb shell am force-stop $app
launch
check "what was watched offline is read later" "Second video|Été & <hiver>" "$(wait_unread "Second video|Été & <hiver>")"

echo "== Changes in Tiny Tiny RSS"
python3 "$here/server.py" unsubscribe 'Canal numéro deux'
adb shell am force-stop $app
launch
check "a removed channel is removed" "Test channel" "$(wait_for "Test channel" "select group_concat(name) $own")"
check "and its group too" "" "$(sql "$groups")"

echo "== Changes in PipePipe"
python3 "$here/server.py" set-unread 'A Short'
sql "insert into subscriptions (service_id, url, name, notification_mode)
  values (0, 'https://www.youtube.com/channel/UCtestchannel00000000000', 'From YouTube', 0);"
adb shell am force-stop $app
launch
check "a YouTube subscription moves to Tiny Tiny RSS" "New channel|Test channel" \
  "$(wait_for "New channel|Test channel" "select group_concat(name, '|') from (select name $own order by name)")"
check "and is no longer one of YouTube" 0 "$(sql "select count(*) from subscriptions where service_id = 0")"
check "it is in the group of the chosen category" "L'été:New channel" "$(sql "$groups")"
check "its past videos are there and read" "2, 0" "$(wait_videos "2, 0")"
check "other videos stay unread" "A Short" "$(unread)"
sql "pragma foreign_keys = on; delete from subscriptions where name = 'New channel';"
check "unsubscribing deletes the feed" "" "$(wait_videos "")"
check "the other channel stays" "Test channel" "$(sql "select group_concat(name) $own")"
check "the database is sound" "ok" "$(sql "pragma integrity_check; pragma foreign_key_check")"
screen subscriptions-removed
check "PipePipe did not crash" 0 "$(adb logcat -d | grep -c 'FATAL EXCEPTION')"
sort "$out/requests.txt" | uniq -c
exit $failed
