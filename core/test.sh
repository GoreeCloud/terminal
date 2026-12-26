#!/bin/sh
# SPDX-License-Identifier: Apache-2.0
# Build the core for this computer and test it. Usage: core/test.sh path/to/codi
set -eu
here=$(cd "$(dirname "$0")" && pwd)
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
"$1" build "$here/terminalcore.codi" --library -o "$out"
cc -Wall -Wextra -g -fsanitize=address,undefined "$here/test.c" -I"$out" "$out/libterminalcore.a" -lm -pthread -o "$out/test"
"$out/test"
# The core may not ask for any permission.
if grep -nE '\) (-> [^ ]+ )?uses ' "$here/terminalcore.codi"; then echo "the core must not use permissions"; exit 1; fi
