# Shared by the device test and the pictures: helpers, then PipePipe installed with the plugin on the emulator.
# Sourced with <PipePipe apk> <plugin package> as arguments.
#
# Clears PipePipe's data and makes the emulator trust a throwaway certificate: emulators only.
# Log, screenshots and logcat go to $OUT (device-test-out).
# The script that sources it may set:
#   seed      SQL for PipePipe's database before the plugin first runs
#   settings  the plugin's settings as JSON, else prepare.py has them
# shellcheck shell=bash disable=SC2034 # used by the scripts that source this
apk=$1
package=$2
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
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
  # fails now and then while something moves, and must not leave the screen before in place
  adb shell 'rm -f /sdcard/ui.xml
    for i in 1 2 3; do uiautomator dump /sdcard/ui.xml; [ ! -s /sdcard/ui.xml ] || break; sleep 1; done' > /dev/null 2>&1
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

sql() { adb shell "sqlite3 $data/databases/newpipe.db \"$1\"" | tr -d '\r'; }

start_proxy() {
  python3 "$here/https-proxy.py" "$work/server.pem" "$work/server.key" >> "$out/requests.txt" 2>&1 &
  proxy=$!
}

wait_for() { # <expected> <query> [<seconds>]: the value once it is right, or the last one after 40 s
  local i value
  for i in $(seq $((${3:-40} / 2))); do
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
printf 'subjectAltName=IP:10.0.2.2,DNS:rss.example.org\nextendedKeyUsage=serverAuth\n' > "$work/ext"
openssl x509 -req -in "$work/server.csr" -CA "$work/ca.pem" -CAkey "$work/ca.key" -CAcreateserial -days 30 \
  -extfile "$work/ext" -out "$work/server.pem" 2> /dev/null
start_proxy

adb root > /dev/null
sleep 3
adb wait-for-device
# on a slow machine the emulator's home screen stops responding, and the message covers everything
adb shell settings put global hide_error_dialogs 1
ca=$(openssl x509 -in "$work/ca.pem" -subject_hash_old -noout).0
adb push "$work/ca.pem" "/data/local/tmp/$ca" > /dev/null
adb shell "c=/system/etc/security/cacerts; cp -r \$c /data/local/tmp/certs && mount -t tmpfs tmpfs \$c &&
  cp /data/local/tmp/certs/* /data/local/tmp/$ca \$c/ && chmod 644 \$c/* && chcon u:object_r:system_file:s0 \$c \$c/*
  # from Android 14 on they are read from a module, which every app sees through its zygote
  m=/apex/com.android.conscrypt/cacerts
  if [ -d \$m ]; then
    for p in 1 \$(pidof zygote64 zygote); do nsenter --mount=/proc/\$p/ns/mnt -- mount --bind \$c \$m; done
  fi"

# rss.example.org is the test server too, on the usual port
adb shell "h=/system/etc/hosts; cp \$h /data/local/tmp/hosts && echo '10.0.2.2 rss.example.org' >> /data/local/tmp/hosts &&
  chmod 644 /data/local/tmp/hosts && chcon u:object_r:system_file:s0 /data/local/tmp/hosts && mount --bind /data/local/tmp/hosts \$h
  iptables -t nat -A OUTPUT -d 10.0.2.2 -p tcp --dport 443 -j DNAT --to-destination 10.0.2.2:8443"

echo "== PipePipe with the plugin"
adb install -g "$apk" > /dev/null
adb shell pm clear $app > /dev/null
launch
adb shell am force-stop $app
[ -z "${seed:-}" ] || sql "$seed"
adb exec-out cat "$data/shared_prefs/${app}_preferences.xml" > "$work/current.xml"
python3 "$here/prepare.py" "$work/current.xml" "$here/../../src/main/resources/plugin.json" "$work" "${settings:-}"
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
