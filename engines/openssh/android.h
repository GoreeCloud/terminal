/* SPDX-License-Identifier: Apache-2.0
 * Included before every file of OpenSSH. In Android's header bzero is a macro, but OpenSSH needs its address to clear
 * secrets in a way that the compiler cannot leave out. */
#ifndef TERMINAL_OPENSSH_ANDROID_H
#define TERMINAL_OPENSSH_ANDROID_H
#include <string.h>
#include <strings.h>
#undef bzero
static inline __attribute__((unused)) void terminal_bzero(void *p, size_t n) { memset(p, 0, n); }
#define bzero terminal_bzero
#endif
