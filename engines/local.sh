#!/bin/bash
# SPDX-License-Identifier: Apache-2.0
# Build what only GoreeCloud Terminal needs: PRoot for Android, and the Debian that comes with the app.
#
#   engines/local.sh helper arm64-v8a      PRoot, needs ANDROID_NDK_HOME and gawk
#   engines/local.sh debian arm64-v8a      Debian, needs root, mmdebstrap and qemu-user-static
#
# The other processor is x86_64, for emulators. Results go to engines/out-local/<processor>/.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
. "$here/versions.txt"; . "$here/local.txt"
abi=${2:-}; out="$here/out-local/$abi"; work=${ENGINES_WORK:-$here/work}
case $abi in
  arm64-v8a) cpu=aarch64 machine=AArch64 debian=arm64 ;;
  x86_64) cpu=x86_64 machine=X86-64 debian=amd64 ;;
  *) sed -n '3,9p' "$0"; exit 1 ;;
esac
mkdir -p "$out/licenses" "$work/get"
get() { # address, file, sha256
  local to="$work/get/$2"
  [ -s "$to" ] || { curl --fail --silent --show-error --location --proto '=https' --retry 3 --max-time 300 --output "$to.part" "$1" && mv "$to.part" "$to"; }
  echo "$3  $to" | sha256sum --check --quiet - || { rm -f "$to"; echo "wrong checksum: $2" >&2; exit 1; }
}

helper() {
  : "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
  get "https://github.com/termux/proot/archive/$PROOT_COMMIT.tar.gz" proot.tar.gz "$PROOT_SHA256"
  get "https://www.samba.org/ftp/talloc/talloc-$TALLOC.tar.gz" talloc.tar.gz "$TALLOC_SHA256"
  local bin w="$work/local-$abi"; bin=$(echo "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin)
  rm -rf "$w"; mkdir -p "$w/proot" "$w/talloc/own"
  tar xf "$work/get/proot.tar.gz" -C "$w/proot" --strip-components=1; tar xf "$work/get/talloc.tar.gz" -C "$w/talloc" --strip-components=1
  local cc="$bin/$cpu-linux-android$API-clang" hard="-O2 -fPIE -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ftrivial-auto-var-init=zero"
  local link="-pie -Wl,-z,max-page-size=16384 -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack"

  echo "== talloc $TALLOC for $abi"
  # talloc is one file. Its own build asks the system about many things that this one file does not use, so it gets the few answers here.
  cat > "$w/talloc/own/replace.h" <<H
#pragma once
#include <errno.h>
#include <limits.h>
#include <stdarg.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>
#include <unistd.h>
#ifndef MIN
#define MIN(a, b) ((a) < (b) ? (a) : (b))
#endif
#ifndef MAX
#define MAX(a, b) ((a) > (b) ? (a) : (b))
#endif
static inline void *memset_explicit(void *p, int c, size_t n) { memset(p, c, n); __asm__ volatile("" : : "r"(p) : "memory"); return p; }
#define HAVE_VA_COPY 1
#define HAVE_CONSTRUCTOR_ATTRIBUTE 1
#define _PUBLIC_
#define TALLOC_BUILD_VERSION_MAJOR $(cut -d. -f1 <<< "$TALLOC")
#define TALLOC_BUILD_VERSION_MINOR $(cut -d. -f2 <<< "$TALLOC")
#define TALLOC_BUILD_VERSION_RELEASE $(cut -d. -f3 <<< "$TALLOC")
H
  "$cc" $hard -I"$w/talloc/own" -I"$w/talloc" -c "$w/talloc/talloc.c" -o "$w/talloc/talloc.o"
  "$bin/llvm-ar" rcs "$w/talloc/libtalloc.a" "$w/talloc/talloc.o"

  echo "== PRoot ${PROOT_COMMIT:0:12} for $abi"
  # Its loader stays a file of its own beside the app's libraries. Otherwise it would have to be written into the app's folder first, and Android starts nothing from there.
  make -C "$w/proot/src" -j"$(nproc)" V=1 CC="$cc" STRIP="$bin/llvm-strip" OBJCOPY="$bin/llvm-objcopy" OBJDUMP="$bin/llvm-objdump" \
    CPPFLAGS="-D_FILE_OFFSET_BITS=64 -D_GNU_SOURCE -I. -I$w/proot/src -I$w/talloc" CFLAGS="-Wall $hard -DPROOT_UNBUNDLE_LOADER=\\\"/nowhere\\\"" \
    LDFLAGS="-L$w/talloc -ltalloc $link" PROOT_UNBUNDLE_LOADER=/nowhere proot > "$w/make.log" 2>&1 || { grep -vE "warning|note:" "$w/make.log" | tail -40; exit 1; }
  "$bin/llvm-strip" -o "$out/proot" "$w/proot/src/proot"; cp "$w/proot/src/loader/loader" "$out/loader"
  cp "$w/proot/COPYING" "$out/licenses/proot.txt"; cp /usr/share/common-licenses/LGPL-3 "$out/licenses/talloc.txt"
  for f in proot loader; do "$bin/llvm-readelf" -h "$out/$f" | grep > /dev/null "$machine" || { echo "$f is for another processor" >&2; exit 1; }; done
  local needs; needs=$("$bin/llvm-readelf" -d "$out/proot" | sed -n 's/.*NEEDED.*\[\(.*\)\]/\1/p' | sort | tr '\n' ' ')
  for n in $needs; do case $n in libc.so|libdl.so) ;; *) echo "proot needs $n" >&2; exit 1 ;; esac; done
  (cd "$out" && sha256sum proot loader)
}

debian() {
  [ "$(id -u)" = 0 ] || { echo "this part needs root" >&2; exit 1; }
  local mirror="https://snapshot.debian.org/archive/debian/$DEBIAN_DAY" safe="https://snapshot.debian.org/archive/debian-security/$DEBIAN_DAY" keys=/usr/share/keyrings/debian-archive-keyring.gpg t; t=$(mktemp -d); chmod 755 "$t"
  echo "== Debian $DEBIAN_SUITE of $DEBIAN_DAY for $debian"
  # Every list and package is checked against Debian's own keys. Papers stay out to save room, but every license stays in.
  SOURCE_DATE_EPOCH=$(date -ud "$(sed -E 's/(....)(..)(..)T(..)(..)(..)Z/\1-\2-\3 \4:\5:\6/' <<< "$DEBIAN_DAY")" +%s) \
  mmdebstrap --mode=root --variant=minbase --architectures="$debian" --components=main --include="$DEBIAN_TOOLS" \
    --aptopt='Acquire::Check-Valid-Until "false"' --aptopt='Acquire::Retries "8"' --aptopt='APT::Install-Recommends "false"' \
    --dpkgopt='path-exclude=/usr/share/man/*' --dpkgopt='path-exclude=/usr/share/info/*' --dpkgopt='path-exclude=/usr/share/doc/*' --dpkgopt='path-include=/usr/share/doc/*/copyright' --dpkgopt='path-exclude=/usr/share/locale/*' \
    --customize-hook="$here/debian/finish \"\$1\"" --skip=output/dev \
    "$DEBIAN_SUITE" "$t/debian.tar" "deb [signed-by=$keys] $mirror $DEBIAN_SUITE main" "deb [signed-by=$keys] $mirror $DEBIAN_SUITE-updates main" "deb [signed-by=$keys] $safe $DEBIAN_SUITE-security main"
  echo "the largest files:"; tar tvf "$t/debian.tar" | sort -k5 -rn | head -25 | awk '{print $5, $6}' || true
  xz -9e -T0 --stdout "$t/debian.tar" > "$out/debian.tar.xz"
  (cd "$out" && sha256sum debian.tar.xz && ls -l debian.tar.xz && echo "unpacked: $(stat -c %s "$t/debian.tar")"); rm -rf "$t"
}
case ${1:-} in helper) helper ;; debian) debian ;; *) sed -n '3,9p' "$0"; exit 1 ;; esac
