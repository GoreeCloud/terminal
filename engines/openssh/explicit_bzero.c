/* SPDX-License-Identifier: Apache-2.0
 * Takes the place of openbsd-compat/explicit_bzero.c, which needs the address of bzero. On Android bzero is only a macro.
 * It clears secrets. The empty line of assembly tells the compiler that the memory is still looked at, so it can't
 * leave the clearing out. The BSDs and glibc do the same. */
#include "includes.h"
#include <string.h>

void
explicit_bzero(void *p, size_t n)
{
	if (n == 0)
		return;
	memset(p, 0, n);
	__asm__ __volatile__("" : : "r"(p) : "memory");
}
