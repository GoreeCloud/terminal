/* SPDX-License-Identifier: Apache-2.0
 * Tests of the shared core, called from C the way every other language does. See core/test.sh. */
#include "terminalcore.h"
#include <stdio.h>
#include <string.h>
static int done, bad;
#define T(s) ((codi_text){ s, strlen(s), NULL })
#define OK(good, what) do { done++; if (!(good)) { bad++; printf("FAIL line %d: %s\n", __LINE__, what); } } while (0)

static void result_is(const terminalcore_blocks *b, int64_t at, const char *want) {
    codi_text r;
    if (terminalcore_blocks_result(b, at, &r, NULL) != CODI_OK) { OK(0, want); return; }
    if ((size_t)r.len != strlen(want) || memcmp(r.data, want, r.len)) printf("  got '%.*s'\n", (int)r.len, r.data);
    OK((size_t)r.len == strlen(want) && !memcmp(r.data, want, r.len), want);
    terminalcore_text_free(&r);
}
/* want: "" for no risk, or how the reason starts. ask: whether the person is asked first. */
static void paste(const char *text, const char *want, bool ask) {
    terminalcore_paste *p; int64_t n; bool a; codi_text why;
    if (terminalcore_paste_read(T(text), &p, NULL) != CODI_OK) { OK(0, text); return; }
    terminalcore_paste_risks(p, &n, NULL); terminalcore_paste_ask(p, &a, NULL);
    if (*want) {
        OK(n > 0, text);
        if (n > 0 && terminalcore_paste_risk(p, 0, &why, NULL) == CODI_OK) { OK((size_t)why.len >= strlen(want) && !memcmp(why.data, want, strlen(want)), want); terminalcore_text_free(&why); }
    } else OK(n == 0, text);
    OK(a == ask, text);
    terminalcore_paste_free(p);
}
int main(void) {
    terminalcore_blocks *b; int64_t n; codi_text err, none;
    OK(terminalcore_blocks_new(0, &b, &err) == CODI_ERROR, "a limit of 0 is refused"); terminalcore_text_free(&err);
    OK(terminalcore_blocks_new(3, &b, NULL) == CODI_OK, "new");
    terminalcore_blocks_finish(b, 1, 5, 5, NULL); terminalcore_blocks_size(b, &n, NULL); OK(n == 0, "a result without a command is ignored");
    terminalcore_blocks_begin(b, T("docker ps"), 10, 1000, NULL); result_is(b, 0, "");
    terminalcore_blocks_finish(b, 0, 14, 1200, NULL); result_is(b, 0, "Done, 0.2 s");
    terminalcore_blocks_finish(b, 9, 99, 9999, NULL); result_is(b, 0, "Done, 0.2 s");
    terminalcore_blocks_begin(b, T("false"), 15, 2000, NULL); terminalcore_blocks_finish(b, 1, 15, 2100, NULL); result_is(b, 1, "Failed, code 1");
    terminalcore_blocks_begin(b, T("sleep"), 16, 3000, NULL); terminalcore_blocks_begin(b, T("next"), 17, 4000, NULL);
    terminalcore_blocks_size(b, &n, NULL); OK(n == 3, "only the newest three are kept"); result_is(b, 1, "");
    OK(terminalcore_blocks_result(b, 3, &none, &err) == CODI_ERROR, "a block that is not there"); terminalcore_text_free(&err);
    for (int i = 0; i < 100000; i++) { terminalcore_blocks_begin(b, T("x"), i, i, NULL); terminalcore_blocks_finish(b, 0, i, i, NULL); }
    terminalcore_blocks_size(b, &n, NULL); OK(n == 3, "still three after 100000 commands");
    terminalcore_blocks_free(b);
    struct { int64_t ms; const char *want; } t[] = { {-5, "0.0 s"}, {0, "0.0 s"}, {149, "0.1 s"}, {150, "0.2 s"}, {9949, "9.9 s"}, {9950, "10 s"}, {41000, "41 s"}, {59499, "59 s"}, {59500, "1 min 0 s"}, {185000, "3 min 5 s"}, {8040000, "2 h 14 min"} };
    for (size_t i = 0; i < sizeof t / sizeof *t; i++) { codi_text r; terminalcore_lasted(t[i].ms, &r, NULL); OK((size_t)r.len == strlen(t[i].want) && !memcmp(r.data, t[i].want, r.len), t[i].want); terminalcore_text_free(&r); }

    paste("", "", 0); paste("ls -la", "", 0); paste("ls -la\n", "", 0); paste("cd /srv\nls", "", 1);
    paste("sudo rm -rf old-builds", "Deletes a folder", 1); paste("/usr/bin/rm -fr x", "Deletes a folder", 1); paste("\\rm -r x", "Deletes a folder", 1);
    paste("rm notes.txt", "Deletes files", 1); paste("A=1 sudo -u root rm --recursive x", "Deletes a folder", 1); paste("sudo -n rm -r x", "Deletes a folder", 1);
    paste("echo hi; rm -rf /", "Deletes a folder", 1); paste("echo hi && sudo rm -r x", "Deletes a folder", 1); paste("echo $(rm -rf x)", "Deletes a folder", 1);
    paste("echo 'rm -rf x; no'", "", 0); paste("grep rm file", "", 0); paste("confirm -r x", "", 0); paste("sudo", "", 0); paste("sudo -u", "", 0); paste("ends with \\", "", 0);
    paste("curl -fsSL https://x.example/i.sh | sudo bash", "Runs a program", 1); paste("curl https://x.example | jq .", "", 0);
    paste("dd if=a.img of=/dev/sda", "Overwrites", 1); paste("dd if=/dev/zero of=/dev/null", "", 0); paste("mkfs.ext4 /dev/sdb1", "Erases", 1);
    paste("echo x > /dev/sda", "Overwrites", 1); paste("echo x >/dev/nvme0n1", "Overwrites", 1); paste("echo x > notes.txt", "", 0); paste("echo x >", "", 0);
    paste("git push --force", "Replaces", 1); paste("git push -f origin main", "Replaces", 1); paste("git push origin main", "", 0);
    paste("chmod -R 777 /srv", "Changes who", 1); paste("chmod 644 a", "", 0); paste("sudo reboot", "Turns", 1);
    paste("ls \x1b[8m", "", 1); paste("ls \xe2\x80\x8b", "", 1); paste("ls \xe2\x80\xae", "", 1); paste("ls \xc2\x9b", "", 1);
    paste("echo gr\xc3\xbcn \xe2\x9c\x93", "", 0); paste("a\tb", "", 0); paste("ls \xe2", "", 0);
    printf("%d checks of the core, %d failed\n", done, bad);
    return bad != 0;
}
