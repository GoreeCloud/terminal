#!/bin/bash
# SPDX-License-Identifier: Apache-2.0
# Build the engines for Android from their original source. Nothing prebuilt by others is used.
#
#   engines/build.sh fetch                 download and check everything, needs the network
#   engines/build.sh build arm64-v8a       build for phones, without the network
#   engines/build.sh build x86_64          build for emulators
#
# Needs ANDROID_NDK_HOME. Results go to engines/out/<processor>/.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
. "$here/versions.txt"
work=${ENGINES_WORK:-$here/work}
mkdir -p "$work/get"

get() { # address, file, sha256
  local to="$work/get/$2"
  [ -s "$to" ] || curl --fail --silent --show-error --location --proto '=https' --retry 3 --max-time 300 --output "$to.part" "$1" && { [ -s "$to" ] || mv "$to.part" "$to"; }
  echo "$3  $to" | sha256sum --check --quiet - || { rm -f "$to"; echo "wrong checksum: $2" >&2; exit 1; }
}
fetch() {
  get "https://release.files.ghostty.org/libghostty-vt/$GHOSTTY_VT/libghostty-vt-$GHOSTTY_VT.tar.gz" ghostty.tar.gz "$GHOSTTY_VT_SHA256"
  get "https://release.files.ghostty.org/libghostty-vt/$GHOSTTY_VT/libghostty-vt-$GHOSTTY_VT-deps.tar.gz" ghostty-deps.tar.gz "$GHOSTTY_VT_DEPS_SHA256"
  get "https://cdn.openbsd.org/pub/OpenBSD/OpenSSH/portable/openssh-$OPENSSH.tar.gz" openssh.tar.gz "$OPENSSH_SHA256"
  get "https://github.com/openssl/openssl/releases/download/openssl-$OPENSSL/openssl-$OPENSSL.tar.gz" openssl.tar.gz "$OPENSSL_SHA256"
  get "https://ziglang.org/download/$ZIG/zig-x86_64-linux-$ZIG.tar.xz" zig.tar.xz "$ZIG_SHA256"
}

build() {
  local abi=$1 cpu ossl
  case $abi in
    arm64-v8a) cpu=aarch64; ossl=android-arm64 ;;
    x86_64) cpu=x86_64; ossl=android-x86_64 ;;
    *) echo "unknown processor: $abi" >&2; exit 1 ;;
  esac
  : "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
  local bin; bin=$(echo "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin)
  local w="$work/$abi" out="$here/out/$abi"
  rm -rf "$w" "$out"; mkdir -p "$w" "$out/include" "$out/licenses"
  for n in ghostty ghostty-deps openssh openssl; do mkdir "$w/$n"; tar xf "$work/get/$n.tar.gz" -C "$w/$n" --strip-components=1; done
  [ -x "$work/zig/zig" ] || { mkdir -p "$work/zig"; tar xf "$work/get/zig.tar.xz" -C "$work/zig" --strip-components=1; }
  # Programs that read text from strangers get every guard that the compiler has.
  local hard="-O2 -fPIC -fstack-protector-strong -D_FORTIFY_SOURCE=3 -ftrivial-auto-var-init=zero -fno-delete-null-pointer-checks"
  local link="-Wl,-z,max-page-size=16384 -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack"

  echo "== libghostty-vt $GHOSTTY_VT for $abi"
  # ReleaseSafe keeps the checks for overflows and bad positions, because the screen's text comes from other computers.
  (cd "$w/ghostty" && ZIG_GLOBAL_CACHE_DIR="$w/zig-cache" "$work/zig/zig" build --prefix "$w/vt" --system "$w/ghostty-deps" \
    -Dtarget="$cpu-linux-android.$API" -Dcpu=baseline -Doptimize=ReleaseSafe -Dstrip=true)
  cp "$w"/vt/lib/libghostty-vt.a "$out/"
  cp -r "$w"/vt/include/ghostty "$out/include/"
  cp "$w/ghostty/LICENSE" "$out/licenses/libghostty-vt.txt"

  echo "== libcrypto $OPENSSL for $abi"
  # Only the part with the ciphers. OpenSSH does its own protocol, so there is no TLS in it.
  (cd "$w/openssl" && export PATH="$bin:$PATH" ANDROID_NDK_ROOT="$ANDROID_NDK_HOME" CFLAGS="$hard" && \
    ./Configure "$ossl" "-D__ANDROID_API__=$API" --prefix="$w/ssl" --libdir=lib no-shared no-tests no-apps no-docs no-dso no-engine no-module no-legacy no-comp no-ui-console \
      no-tls no-dtls no-quic no-srp no-psk no-cms no-ts no-ct no-ocsp > configure.log 2>&1 || { tail -40 configure.log; exit 1; }
    make -j"$(nproc)" build_generated > make.log 2>&1 && make -j"$(nproc)" libcrypto.a >> make.log 2>&1 || { tail -60 make.log; exit 1; })
  mkdir -p "$w/ssl/lib"; cp "$w/openssl/libcrypto.a" "$w/ssl/lib/"; cp -r "$w/openssl/include" "$w/ssl/"
  cp "$w/openssl/LICENSE.txt" "$out/licenses/openssl.txt"

  echo "== OpenSSH $OPENSSH for $abi"
  # OpenSSH only believes in __sentinel__ on OpenBSD, and otherwise blanks the word out, which breaks the header of Android.
  (cd "$w/openssh" && export CPPFLAGS="-DHAVE_ATTRIBUTE__SENTINEL__=1" CC="$bin/$cpu-linux-android$API-clang" AR="$bin/llvm-ar" RANLIB="$bin/llvm-ranlib" STRIP="$bin/llvm-strip" CFLAGS="$hard -fPIE -Wno-deprecated-declarations" LDFLAGS="-pie $link" && \
    cp "$here/openssh/getrrsetbyname.c" openbsd-compat/ && ac_cv_func_bzero=yes ac_cv_have_decl_bzero=yes \
    ./configure --host="$cpu-linux-android" --prefix=/nowhere --sysconfdir=/nowhere/etc --with-ssl-dir="$w/ssl" --without-zlib --with-sandbox=no --without-pam --without-shadow \
      --disable-security-key --disable-strip --disable-lastlog --disable-utmp --disable-utmpx --disable-wtmp --disable-wtmpx --disable-libutil --disable-pututline --disable-pututxline \
      > configure.log 2>&1 || { tail -40 configure.log; echo "--- config.log"; grep -B2 -A12 "error:" config.log | tail -60; exit 1; }
    sed -i "s#^CFLAGS=#CFLAGS=-include $here/openssh/android.h #" Makefile openbsd-compat/Makefile
    make -k -j"$(nproc)" ssh > make.log 2>&1 || { grep -vE "^/usr.*clang |warning: .*deprecated" make.log | grep -B14 -A8 -E "error:|undefined" | cut -c1-220 | head -120; exit 1; }
    "$STRIP" -o "$out/ssh" ssh)
  cp "$w/openssh/LICENCE" "$out/licenses/openssh.txt"
  check "$abi" "$bin" "$out"
}

# What was built has to be what was asked for.
check() {
  local abi=$1 bin=$2 out=$3 machine
  case $abi in arm64-v8a) machine=AArch64 ;; *) machine=X86-64 ;; esac
  "$bin/llvm-readelf" -h "$out/ssh" | grep -q "$machine" || { echo "ssh is for another processor" >&2; exit 1; }
  "$bin/llvm-readelf" -h "$out/ssh" | grep -q "DYN" || { echo "ssh is not position independent" >&2; exit 1; }
  if "$bin/llvm-readelf" -lW "$out/ssh" | awk '$1=="LOAD"{print $NF}' | grep -qv "0x4000"; then echo "ssh does not fit memory pages of 16 KB" >&2; exit 1; fi
  "$bin/llvm-readelf" -d "$out/ssh" | grep -q "BIND_NOW\|FLAGS.*NOW" || { echo "ssh has no full RELRO" >&2; exit 1; }
  local needs; needs=$("$bin/llvm-readelf" -d "$out/ssh" | sed -n 's/.*NEEDED.*\[\(.*\)\]/\1/p' | sort | tr '\n' ' ')
  for n in $needs; do case $n in libc.so|libdl.so|libm.so|liblog.so) ;; *) echo "ssh needs $n, which not every Android has" >&2; exit 1 ;; esac; done
  "$bin/llvm-strings" -n 8 "$out/ssh" | grep -m1 "OpenSSH_"
  (cd "$out" && sha256sum ssh libghostty-vt.a | tee SHA256SUMS)
}

case ${1:-} in
  fetch) fetch ;;
  build) build "${2:?which processor?}" ;;
  *) sed -n '3,10p' "$0"; exit 1 ;;
esac
