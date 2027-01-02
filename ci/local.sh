#!/bin/bash
# SPDX-License-Identifier: Apache-2.0
# Run the tests of GoreeCloud Terminal on one Android device. They unpack a real Debian and get a few small packages from Debian's servers.
#
#   ci/local.sh app.apk test.apk               on an emulator
#   ci/local.sh app.apk test.apk --phone       on a real phone that is connected by USB
#
# The test app is installed for the main user only, and it is removed afterwards with its Debian. ONLY=UnpackTest runs one class. PICTURES=folder saves the screens.
set -euo pipefail
app=$1 test=$2 phone=no; [ "${3:-}" = --phone ] && phone=yes
id=com.goreecloud.terminal.local.proof all=com.goreecloud.terminal.local work=$(mktemp -d)
[ "$(adb get-state)" = device ]; emulator=$(adb shell getprop ro.boot.qemu | tr -d '\r')
if [ "$phone" = yes ] && [ "$emulator" = 1 ]; then echo "this is an emulator, not a phone" >&2; exit 1; fi
if [ "$phone" = no ] && [ "$emulator" != 1 ]; then echo "this is a real phone: use --phone" >&2; exit 1; fi
[ -z "$(adb shell pm list packages --user 0 "$id" | tr -d '\r')" ] || { echo "the test app is there already; another test may be running" >&2; exit 1; }
box= port=
since=$(adb shell date "'+%m-%d %H:%M:%S.000'" | tr -d "\r")
finish() {
  echo "=== report"; adb logcat -d -T "$since" -s GCPROOF:I -v raw 2>/dev/null | grep -v '^-----' | sort -u || true
  [ -n "$port" ] && adb reverse --remove "tcp:$port" 2>/dev/null || true; [ -n "$box" ] && docker rm -f "$box" > /dev/null 2>&1 || true
  adb uninstall --user 0 "$id.test" > /dev/null 2>&1 || true; adb uninstall --user 0 "$id" > /dev/null 2>&1 || true; rm -rf "$work"
}
trap finish EXIT
# A throwaway server with one person, for ssh. Only this computer and the device on its cable reach it, and its key opens nothing else.
for _ in $(seq 20); do port=$((20000 + RANDOM % 12000)); (exec 3<> "/dev/tcp/127.0.0.1/$port") 2> /dev/null || break; done
box="gc-terminal-local-$port"; ssh-keygen -q -t ed25519 -N '' -C '' -f "$work/host"; ssh-keygen -q -t ed25519 -N '' -C '' -f "$work/mine"
docker run -d --rm --name "$box" --memory 128m --pids-limit 100 --cap-drop ALL --cap-add SETUID --cap-add SETGID --cap-add SYS_CHROOT --cap-add CHOWN --cap-add DAC_OVERRIDE --cap-add FOWNER --security-opt no-new-privileges -p "127.0.0.1:$port:22" \
  "${SERVER_IMAGE:-alpine:3.23@sha256:469c9ea410b9215eaee7976ba6c0639039b444be8e5d638f7abbada189971eb2}" sh -c 'while [ ! -f /go ]; do sleep 0.2; done; set -e; apk add -q openssh-server; adduser -D tester; sed -i "s/^tester:!/tester:*/" /etc/shadow; chown root /host /allowed; chmod 600 /host; chmod 644 /allowed; exec /usr/sbin/sshd -D -e -h /host -o PasswordAuthentication=no -o AuthorizedKeysFile=/allowed -o AllowUsers=tester -o PerSourcePenalties=no' > /dev/null
docker cp -q "$work/host" "$box:/host"; docker cp -q "$work/mine.pub" "$box:/allowed"; docker exec "$box" touch /go; adb reverse "tcp:$port" "tcp:$port" > /dev/null
for _ in $(seq 120); do ssh-keyscan -p "$port" -t ed25519 127.0.0.1 2>/dev/null | grep -q ssh-ed25519 && break; sleep 1; done
adb install --user 0 -r -t "$app" > /dev/null; adb install --user 0 -r -t "$test" > /dev/null; adb shell input keyevent KEYCODE_WAKEUP
what="$all.UnpackTest,$all.LocalScreensTest,$all.DebianTest,$all.LocalAppTest"; [ -n "${ONLY:-}" ] && what="$all.$ONLY"
adb shell am instrument --user 0 -w -r -e class "$what" -e port "$port" -e key "$(base64 -w0 < "$work/mine")" -e hostkey "$(cut -d' ' -f1,2 "$work/host.pub" | tr ' ' _)" "$id.test/androidx.test.runner.AndroidJUnitRunner" < /dev/null | tr -d '\r' > "$work/out" || true
if [ -n "${PICTURES:-}" ]; then mkdir -p "$PICTURES"; for f in $(adb shell run-as "$id" ls files/pictures 2>/dev/null | tr -d '\r' | grep -E '^[a-z-]+\.png$'); do adb exec-out run-as "$id" cat "files/pictures/$f" > "$PICTURES/$f"; done; fi
grep -E '^(OK|Tests run|FAILURES|INSTRUMENTATION_STATUS: stack)' "$work/out" | cut -c1-600 || true
if ! grep -qE '^OK \(' "$work/out"; then sed -n '/^INSTRUMENTATION_RESULT/,$p' "$work/out" | grep -vE '^\s+at (android|java|androidx|org\.junit|dalvik)' | cut -c1-1500 | head -120; adb logcat -d -T "$since" -b crash | tail -40; exit 1; fi
