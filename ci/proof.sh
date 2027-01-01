#!/bin/bash
# SPDX-License-Identifier: Apache-2.0
# Run the engine proof on one Android device, against a disposable SSH server on this computer.
#
#   ci/proof.sh app.apk test.apk               on an emulator
#   ci/proof.sh app.apk test.apk --phone       on a real phone that is connected by USB
#
# The server runs in a container, so the test key opens nothing on this computer, and the phone reaches it over the USB cable. The test
# app is installed for the main user only, and it is removed afterwards with its key. Set ANDROID_SERIAL if there is more than one device.
# ONLY=SpeedTest#picture runs one test. PICTURES=folder saves a picture of the session screen.
# NEAR=address,address names SSH servers on real networks, one beside the phone and one behind a private network. Nothing logs in there.
# MINUTES_OFF=60 then holds a session for 60 minutes with the screen off, and lets Android believe that it is not charging.
set -euo pipefail
app=$1 test=$2 phone=no; [ "${3:-}" = --phone ] && phone=yes
id=com.goreecloud.terminal.proof all=com.goreecloud.terminal
work=$(mktemp -d); box=
[ "$(adb get-state)" = device ]
emulator=$(adb shell getprop ro.boot.qemu | tr -d '\r')
if [ "$phone" = yes ] && [ "$emulator" = 1 ]; then echo "this is an emulator, not a phone" >&2; exit 1; fi
if [ "$phone" = no ] && [ "$emulator" != 1 ]; then echo "this is a real phone: use --phone" >&2; exit 1; fi
had=$(adb shell pm list packages --user 0 "$id" | tr -d '\r')
[ -z "$had" ] || { echo "the test app is there already; another test may be running" >&2; exit 1; }
# Below 32768, where Linux takes the ports of outgoing connections from, and not one that something listens on.
for _ in $(seq 20); do port=$((20000 + RANDOM % 12000)); (exec 3<> "/dev/tcp/127.0.0.1/$port") 2> /dev/null || break; done
since=$(adb shell date "'+%m-%d %H:%M:%S.000'" | tr -d "\r") # the log of the phone is not emptied, because others may need it
finish() {
  [ -n "${MINUTES_OFF:-}" ] && adb shell dumpsys battery reset || true
  adb logcat -d -T "$since" -s GCPROOF:I GCHOLD:I -v raw 2>/dev/null | grep -v '^-----' > "$work/report" || true
  echo "=== report"; sort -u "$work/report" || true
  adb uninstall --user 0 "$id.test" > /dev/null 2>&1 || true; adb uninstall --user 0 "$id" > /dev/null 2>&1 || true
  adb reverse --remove "tcp:$port" 2>/dev/null || true
  [ -n "$box" ] && docker rm -f "$box" > /dev/null 2>&1 || true
  rm -rf "$work"
}
trap finish EXIT

# The server: a key of its own, no passwords, no forwarding, and only reachable from this computer.
ssh-keygen -q -t ed25519 -N '' -f "$work/host"; : > "$work/allowed"; chmod 600 "$work/allowed"
rules="PasswordAuthentication no
KbdInteractiveAuthentication no
PermitRootLogin no
AllowTcpForwarding no
AllowAgentForwarding no
X11Forwarding no
PermitUserEnvironment no
PrintMotd no
Subsystem sftp internal-sftp"
# Three people live there. tester lets the phone's test key in, and knows cloud with a key that has a password. newcomer has a password and does not know the phone. cloud takes keys only.
# A real server shuts an address out for a while if it looks about 15 times in a row without signing in. The tests look more often.
user=tester box="gc-terminal-proof-$port" host=127.0.0.1 pass=$(od -An -N9 -tx1 /dev/urandom | tr -d ' \n')
docker run -d --rm --name "$box" --memory 256m --pids-limit 200 --cap-drop ALL --cap-add SETUID --cap-add SETGID --cap-add SYS_CHROOT --cap-add CHOWN --cap-add DAC_OVERRIDE --cap-add FOWNER --cap-add AUDIT_WRITE --security-opt no-new-privileges \
  -p "127.0.0.1:$port:$port" "${SERVER_IMAGE:-alpine:3.23@sha256:469c9ea410b9215eaee7976ba6c0639039b444be8e5d638f7abbada189971eb2}" sh -c 'while [ ! -f /go ]; do sleep 0.2; done; exec sh /people' > /dev/null
printf '%s\nPort %s\nHostKey /host\nStrictModes no\nAllowUsers tester newcomer cloud\nPerSourcePenalties no\nAuthorizedKeysFile .ssh/authorized_keys\nMatch User tester\n  AuthorizedKeysFile /allowed .ssh/authorized_keys\nMatch User newcomer\n  PasswordAuthentication yes\n' "$rules" "$port" > "$work/sshd_config"
ssh-keygen -q -t ed25519 -N 'open sesame' -C '' -f "$work/id_cloud"
cat > "$work/people" <<EOF
set -e; apk add -q openssh tmux python3
for u in tester newcomer cloud; do adduser -D \$u; sed -i "s/^\$u:!/\$u:*/" /etc/shadow; mkdir -p /home/\$u/.ssh; done
echo "newcomer:$pass" | chpasswd 2>/dev/null
printf '# a line without an end' > /home/newcomer/.ssh/authorized_keys
cp /id_cloud.pub /home/cloud/.ssh/authorized_keys; cp /id_cloud /home/tester/.ssh/id_cloud
printf 'Host cloud-server\n  HostName $host\n  Port $port\n  User cloud\n  IdentityFile ~/.ssh/id_cloud\n  IdentitiesOnly yes\nHost github.com\n  User git\nHost far-away\n  HostName far.example\n  User sam\n  ProxyJump cloud-server\nHost *\n  ServerAliveInterval 30\n' > /home/tester/.ssh/config
echo "[$host]:$port \$(cut -d' ' -f1,2 /host.pub)" > /home/tester/.ssh/known_hosts
for u in tester newcomer cloud; do chown -R \$u:\$u /home/\$u/.ssh; chmod -R go= /home/\$u/.ssh; done
mkdir -p /etc/ssh; cp /host.pub /etc/ssh/ssh_host_ed25519_key.pub; chmod 644 /etc/ssh/ssh_host_ed25519_key.pub; cp /gc-terminal /usr/local/bin/gc-terminal; chmod 755 /usr/local/bin/gc-terminal
chown root /host /sshd_config; chmod 600 /host; exec /usr/sbin/sshd -D -e -f /sshd_config
EOF
give() { docker cp -q "$work/allowed" "$box:/allowed"; docker exec "$box" sh -c 'chown root /allowed; chmod 644 /allowed'; }
for f in host host.pub sshd_config id_cloud id_cloud.pub people; do docker cp -q "$work/$f" "$box:/$f"; done
docker cp -q "$(dirname "$0")/../server/gc-terminal" "$box:/gc-terminal" 2>/dev/null || docker cp -q "${SERVER_PROGRAM:?}" "$box:/gc-terminal"
give; docker exec "$box" touch /go; adb reverse "tcp:$port" "tcp:$port" > /dev/null
for _ in $(seq 120); do ssh-keyscan -p "$port" -t ed25519 127.0.0.1 2>/dev/null | grep -q ssh-ed25519 && break; sleep 1; done
hostkey=$(cut -d' ' -f2 "$work/host.pub")

adb install --user 0 -r -t "$app" > /dev/null; adb install --user 0 -r -t "$test" > /dev/null
adb shell input keyevent KEYCODE_WAKEUP
adb shell am instrument --user 0 -w -r -e class "$all.SshTest#key" "$id.test/androidx.test.runner.AndroidJUnitRunner" < /dev/null | tr -d '\r' > "$work/out"
sed -n 's/^INSTRUMENTATION_STATUS: publickey=//p' "$work/out" > "$work/allowed"
grep -q '^ecdsa-sha2-nistp256 ' "$work/allowed" || { cat "$work/out"; echo "the device made no key" >&2; exit 1; }
give

if [ -n "${ONLY:-}" ]; then what="$all.$ONLY"; else what="$all.CheckTest,$all.StoreTest,$all.FilesTest,$all.ScreensTest,$all.LineTest,$all.NearTest,$all.AppTest,$all.SetupTest,$all.EngineTest,$all.SshTest#login,$all.SshTest#runsOneCommand,$all.SshTest#anUnknownComputer,$all.SshTest#aChangedComputer,$all.SshTest#aKeyThatIsNotAllowed,$all.SshTest#aPersonWhoSaysNo,$all.SshTest#namesThatAreOrders,$all.SshTest#theAgentOnlySigns,$all.SpeedTest"; fi
( [ -n "${PICTURES:-}" ] || exit 0; mkdir -p "$PICTURES"
  for _ in $(seq 900); do
    if adb shell dumpsys activity activities 2>/dev/null | grep -q "topResumedActivity.*ProofActivity" && [ "$(adb shell getprop debug.gcproof 2>/dev/null | tr -d '\r')" != x ]; then adb exec-out screencap -p > "$PICTURES/now.png" && mv "$PICTURES/now.png" "$PICTURES/session.png"; fi; sleep 1; done ) & shots=$!
adb shell am instrument --user 0 -w -r -e class "$what" -e host "$host" -e port "$port" -e user "$user" -e hostkey "$hostkey" -e phone "$phone" -e pictures "$([ -n "${PICTURES:-}" ] && echo yes || echo no)" -e hold "${HOLD:-3000}" -e password "$pass" ${NEAR:+-e near "$NEAR"} \
  "$id.test/androidx.test.runner.AndroidJUnitRunner" < /dev/null | tr -d '\r' > "$work/out" || true
kill $shots 2>/dev/null || true
# The screens that the tests drew lie in the test app's own folder.
if [ -n "${PICTURES:-}" ]; then for f in $(adb shell run-as "$id" ls files/pictures 2>/dev/null | tr -d '\r' | grep -E '^[a-z-]+\.png$'); do adb exec-out run-as "$id" cat "files/pictures/$f" > "$PICTURES/$f"; done; fi
grep -E '^(OK|Tests run|FAILURES|INSTRUMENTATION_STATUS: stack)' "$work/out" | cut -c1-600 || true
grep -q '^OK (' "$work/out" || { grep -vE '^INSTRUMENTATION_STATUS(_CODE)?: ?(1|0|class|current|id|numtests|test|stream)' "$work/out" | tail -60; docker logs --tail 30 "$box" 2>&1 | cut -c1-200; echo "=== why the test app ended"
  adb shell dumpsys activity exit-info "$id" | tr -d '\r' | grep -E "timestamp|reason=|description|pss=|rss=" | head -12 || true
  adb logcat -b crash -d -T "$since" -v brief | cut -c1-220 | head -60 || true
  adb logcat -d -T "$since" -v brief | grep -E "lowmemorykiller|am_kill|Killing|OutOfMemory|art  .*(GC|Clamp)|libc|SIG|tombstone" | cut -c1-220 | tail -40 || true
  exit 1; }

if [ -n "${MINUTES_OFF:-}" ]; then
  adb shell dumpsys battery unplug; adb shell input keyevent KEYCODE_SLEEP
  adb shell am start-foreground-service --user 0 -n "$id/$all.HoldService" --es host "$host" --es port "$port" --es user "$user" --es minutes "$MINUTES_OFF" > /dev/null
  for _ in $(seq $((MINUTES_OFF * 2 + 6))); do sleep 30; adb logcat -d -T "$since" -s GCHOLD:I -v raw | grep "^result=" > /dev/null && break; done
  adb logcat -d -T "$since" -s GCHOLD:I -v raw | grep "^result=survived" > /dev/null || { echo "the session did not survive" >&2; exit 1; }
fi
