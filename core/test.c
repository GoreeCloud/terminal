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
static void text_is(codi_text r, const char *want) {
    if ((size_t)r.len != strlen(want) || memcmp(r.data, want, r.len)) printf("  got '%.*s'\n", (int)r.len, r.data);
    OK((size_t)r.len == strlen(want) && !memcmp(r.data, want, r.len), want);
    terminalcore_text_free(&r);
}
/* want: "" if it has to be refused, or "user@host:port left out". */
static void address(const char *line, const char *want) {
    terminalcore_address *a; codi_text err, h, u, l; int64_t p; char got[400];
    if (terminalcore_address_read(T(line), &a, &err) != CODI_OK) { terminalcore_text_free(&err); OK(!*want, line); return; }
    terminalcore_address_host(a, &h, NULL); terminalcore_address_user(a, &u, NULL); terminalcore_address_port(a, &p, NULL); terminalcore_address_left_out(a, &l, NULL);
    snprintf(got, sizeof got, "%.*s@%.*s:%lld %.*s", (int)u.len, u.data, (int)h.len, h.data, (long long)p, (int)l.len, l.data);
    if (strcmp(got, want)) printf("  got '%s'\n", got);
    OK(!strcmp(got, want), line);
    terminalcore_text_free(&h); terminalcore_text_free(&u); terminalcore_text_free(&l); terminalcore_address_free(a);
}
/* want NULL: both changed the same place. */
static void merge(const char *old, const char *mine, const char *theirs, const char *want) {
    terminalcore_merge *m; bool clash; codi_text r;
    if (terminalcore_merge_read(T(old), T(mine), T(theirs), &m, NULL) != CODI_OK) { OK(0, mine); return; }
    terminalcore_merge_clash(m, &clash, NULL); OK(clash == !want, mine);
    if (want) { terminalcore_merge_text(m, &r, NULL); text_is(r, want); }
    terminalcore_merge_free(m);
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

    address("ssh sam@home.example", "sam@home.example:22 "); address("ssh -p 2222 sam@home.example", "sam@home.example:2222 "); address("ssh -p2222 -l sam home.example uptime", "sam@home.example:2222 ");
    address("sam@home.example", "sam@home.example:22 "); address("home.example", "@home.example:22 "); address("  /usr/bin/ssh  home  ", "@home:22 "); address("sam@home.example:2200", "sam@home.example:2200 ");
    address("ssh://sam@home.example:2222/", "sam@home.example:2222 "); address("sam@fd00::7", "sam@fd00::7:22 "); address("[fd00::7]:2222", "@fd00::7:2222 "); address("a@b@home", "a@b@home:22 ");
    address("ssh -A -J jump sam@home", "sam@home:22 -A, -J"); address("ssh -i ~/.ssh/id home", "@home:22 -i"); address("ssh -- home", "@home:22 ");
    address("", ""); address("ssh", ""); address("ssh -p", ""); address("ssh -p 0 a", ""); address("ssh -p 70000 a", ""); address("a:b", ""); address("ssh -p 99999999999999999999 a", ""); address("[fd00::7", ""); address("a@", "");

    terminalcore_settings *s; codi_text r;
    OK(terminalcore_settings_read(T("# mine\nHost *\n  User all\nHost home h2\n\tHostName home.example\n  User=sam\n  Port = 2222\n  ProxyJump jump\n  IdentityFile ~/.ssh/id\nHost web*\n  User x\nhost cloud\r\n  Port nine\nMatch all\n  User y\n"), &s, NULL) == CODI_OK, "settings");
    terminalcore_settings_size(s, &n, NULL); OK(n == 3, "three computers");
    terminalcore_settings_name(s, 1, &r, NULL); text_is(r, "h2"); terminalcore_settings_host(s, 0, &r, NULL); text_is(r, "home.example"); terminalcore_settings_user(s, 0, &r, NULL); text_is(r, "sam");
    terminalcore_settings_port(s, 1, &n, NULL); OK(n == 2222, "port"); terminalcore_settings_left_out(s, 0, &r, NULL); text_is(r, "ProxyJump, IdentityFile");
    terminalcore_settings_host(s, 2, &r, NULL); text_is(r, "cloud"); terminalcore_settings_user(s, 2, &r, NULL); text_is(r, ""); terminalcore_settings_port(s, 2, &n, NULL); OK(n == 22, "a port that is no number");
    terminalcore_settings_free(s);

    /* The same as ssh-keygen -lv draws for this fingerprint. */
    OK(terminalcore_picture(T("582e448c7880bf2fd156082902f239570392439ea7ec99b878c6bdb0cbfdfb24"), &r, NULL) == CODI_OK, "picture"); text_is(r, "323413300000000004253221100000000012532110100000000011411130000000000022012010000000002222001000000000114400101000000001243200200000000022322222100000000");
    OK(terminalcore_picture(T("zz"), &r, &err) == CODI_ERROR, "not a fingerprint"); terminalcore_text_free(&err);

    merge("a\nb\nc\nd\ne", "a\nB\nc\nd\ne", "a\nb\nc\nD\ne", "a\nB\nc\nD\ne"); merge("a\nb\nc", "a\nb\nc", "a\nx\nc", "a\nx\nc"); merge("a\nb\nc", "a\nx\nc", "a\nb\nc", "a\nx\nc");
    merge("a\nb\nc", "a\nx\nc", "a\ny\nc", NULL); merge("a\nb\nc", "a\nx\nc", "a\nx\nc", "a\nx\nc"); merge("a\nb\nc\nd", "b\nc\nd", "a\nb\nc\nd\ne", "b\nc\nd\ne");
    merge("a\nb", "a\n1\nb", "a\n2\nb", NULL); merge("", "x", "", "x"); merge("a\nb\nc\nd\ne\n", "a\nc\nd\ne\n", "a\nb\nc\nd\nE\nf\n", "a\nc\nd\nE\nf\n"); merge("a\nb\nc", "a", "a\nb\nX", NULL);
    terminalcore_changed(T("a\nb\nc\nd"), T("a\nX\nc\nY"), &n, NULL); OK(n == 2, "two places"); terminalcore_changed(T("a"), T("a"), &n, NULL); OK(n == 0, "no change");
    printf("%d checks of the core, %d failed\n", done, bad);
    return bad != 0;
}
