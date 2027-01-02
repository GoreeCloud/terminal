// SPDX-License-Identifier: Apache-2.0
// The thin layer between Kotlin and two things that only speak C: libghostty-vt, which keeps the state of a terminal,
// and Android's own calls for a program in a terminal of its own (a pty). There is no logic here. Codi can't call C
// yet; when it can, this file goes away.
//
// One terminal is used by one thread at a time. Session.kt holds the lock.
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <pty.h>
#include <signal.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/resource.h>
#include <sys/wait.h>
#include <unistd.h>
#include <ghostty/vt.h>

#define EVENTS 64
#define COMMAND 4096
#define REPLY (64 * 1024)

struct event { int kind; int has_exit; int exit; int64_t row; size_t len; char command[COMMAND]; };
struct term {
    GhosttyTerminal t;
    GhosttyRenderState rs;
    GhosttyRenderStateRowIterator rows;
    GhosttyRenderStateRowCells cells;
    GhosttyKeyEncoder enc;
    GhosttyKeyEvent key;
    // Answers for the program, such as where the cursor is. A program that asks without reading can't fill memory.
    uint8_t reply[REPLY];
    size_t reply_len;
    struct event *events;
    unsigned head, count;
    // The part that a person has picked. Its two ends move along when the text does. They belong to the screen that was seen then.
    GhosttyTrackedGridRef from, to;
    GhosttyTerminalScreen on;
    GhosttySearch search;
};

static struct term *of(jlong h) { return (struct term *)(intptr_t)h; }
static void fail(JNIEnv *e, const char *why) {
    jclass c = (*e)->FindClass(e, "java/lang/IllegalStateException");
    if (c) (*e)->ThrowNew(e, c, why);
}

static void on_reply(GhosttyTerminal t, void *user, const uint8_t *data, size_t len) {
    (void)t;
    struct term *s = user;
    if (len > REPLY - s->reply_len) return;
    memcpy(s->reply + s->reply_len, data, len);
    s->reply_len += len;
}
static int64_t cursor_row(GhosttyTerminal t) {
    size_t back = 0; uint16_t y = 0;
    ghostty_terminal_get(t, GHOSTTY_TERMINAL_DATA_SCROLLBACK_ROWS, &back);
    ghostty_terminal_get(t, GHOSTTY_TERMINAL_DATA_CURSOR_Y, &y);
    return (int64_t)back + y;
}
static void on_prompt(GhosttyTerminal t, void *user, const GhosttyTerminalSemanticPrompt *p) {
    struct term *s = user;
    if (p->kind == GHOSTTY_SEMANTIC_PROMPT_PROMPT_START && p->prompt_kind != GHOSTTY_SEMANTIC_PROMPT_PROMPT_PRIMARY) return;
    if (s->count == EVENTS) { s->head = (s->head + 1) % EVENTS; s->count--; }
    struct event *v = &s->events[(s->head + s->count++) % EVENTS];
    v->kind = (int)p->kind;
    v->has_exit = p->has_exit_code;
    v->exit = p->exit_code;
    v->row = cursor_row(t);
    v->len = p->command.len < COMMAND ? p->command.len : COMMAND;
    if (v->len) memcpy(v->command, p->command.ptr, v->len);
}

static void free_term(struct term *s) {
    if (!s) return;
    ghostty_search_free(s->search);
    ghostty_tracked_grid_ref_free(s->from);
    ghostty_tracked_grid_ref_free(s->to);
    ghostty_key_event_free(s->key);
    ghostty_key_encoder_free(s->enc);
    ghostty_render_state_row_cells_free(s->cells);
    ghostty_render_state_row_iterator_free(s->rows);
    ghostty_render_state_free(s->rs);
    ghostty_terminal_free(s->t);
    free(s->events);
    free(s);
}

JNIEXPORT jlong JNICALL Java_com_goreecloud_terminal_engine_Native_open(JNIEnv *e, jclass c, jint cols, jint rows, jlong scrollback_bytes, jint fg, jint bg) {
    (void)c;
    struct term *s = calloc(1, sizeof *s);
    if (!s || !(s->events = calloc(EVENTS, sizeof *s->events))) { free(s); fail(e, "no memory for a terminal"); return 0; }
    if (ghostty_terminal_new(NULL, &s->t, (uint16_t)cols, (uint16_t)rows) != GHOSTTY_SUCCESS ||
        ghostty_render_state_new(NULL, &s->rs) != GHOSTTY_SUCCESS || ghostty_render_state_row_iterator_new(NULL, &s->rows) != GHOSTTY_SUCCESS ||
        ghostty_render_state_row_cells_new(NULL, &s->cells) != GHOSTTY_SUCCESS || ghostty_key_encoder_new(NULL, &s->enc) != GHOSTTY_SUCCESS ||
        ghostty_key_event_new(NULL, &s->key) != GHOSTTY_SUCCESS) { free_term(s); fail(e, "the terminal could not be made"); return 0; }
    size_t bytes = (size_t)scrollback_bytes;
    uint64_t no_images = 0;
    GhosttyColorRgb f = { (uint8_t)(fg >> 16), (uint8_t)(fg >> 8), (uint8_t)fg }, b = { (uint8_t)(bg >> 16), (uint8_t)(bg >> 8), (uint8_t)bg };
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_USERDATA, s);
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_WRITE_PTY, (const void *)on_reply);
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_SEMANTIC_PROMPT, (const void *)on_prompt);
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_SCROLLBACK_MAX_BYTES, &bytes);
    // Pictures aren't drawn yet, so nobody can fill memory with them.
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_KITTY_IMAGE_STORAGE_LIMIT, &no_images);
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_COLOR_FOREGROUND, &f);
    ghostty_terminal_set(s->t, GHOSTTY_TERMINAL_OPT_COLOR_BACKGROUND, &b);
    // There is no clipboard callback, so a program on a server can neither read nor change the clipboard.
    return (jlong)(intptr_t)s;
}
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_close(JNIEnv *e, jclass c, jlong h) { (void)e; (void)c; free_term(of(h)); }

JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_feed(JNIEnv *e, jclass c, jlong h, jbyteArray data, jint len) {
    (void)c;
    if (len < 0 || len > (*e)->GetArrayLength(e, data)) { fail(e, "a length that does not fit"); return; }
    void *p = (*e)->GetPrimitiveArrayCritical(e, data, NULL);
    if (!p) return;
    // The callbacks only touch memory of this file, so nothing here calls back into Java.
    ghostty_terminal_vt_write(of(h)->t, p, (size_t)len);
    (*e)->ReleasePrimitiveArrayCritical(e, data, p, JNI_ABORT);
}
JNIEXPORT jbyteArray JNICALL Java_com_goreecloud_terminal_engine_Native_reply(JNIEnv *e, jclass c, jlong h) {
    (void)c;
    struct term *s = of(h);
    if (!s->reply_len) return NULL;
    jbyteArray a = (*e)->NewByteArray(e, (jsize)s->reply_len);
    if (a) (*e)->SetByteArrayRegion(e, a, 0, (jsize)s->reply_len, (const jbyte *)s->reply);
    s->reply_len = 0;
    return a;
}
// The next step of a command: out gets kind, exit code or Long.MIN_VALUE, and row. The answer is the command as UTF-8, or null if there is none left.
JNIEXPORT jbyteArray JNICALL Java_com_goreecloud_terminal_engine_Native_event(JNIEnv *e, jclass c, jlong h, jlongArray out) {
    (void)c;
    struct term *s = of(h);
    if (!s->count) return NULL;
    struct event *v = &s->events[s->head];
    jlong n[3] = { v->kind, v->has_exit ? v->exit : INT64_MIN, v->row };
    (*e)->SetLongArrayRegion(e, out, 0, 3, n);
    jbyteArray a = (*e)->NewByteArray(e, (jsize)v->len);
    if (a && v->len) (*e)->SetByteArrayRegion(e, a, 0, (jsize)v->len, (const jbyte *)v->command);
    s->head = (s->head + 1) % EVENTS;
    s->count--;
    return a;
}
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_resize(JNIEnv *e, jclass c, jlong h, jint cols, jint rows, jint w, jint ht) {
    (void)c;
    if (ghostty_terminal_resize(of(h)->t, (uint16_t)cols, (uint16_t)rows, (uint32_t)w, (uint32_t)ht) != GHOSTTY_SUCCESS) fail(e, "the terminal could not change its size");
}
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_scroll(JNIEnv *e, jclass c, jlong h, jint delta) {
    (void)e; (void)c;
    GhosttyTerminalScrollViewport v = { .tag = delta == 0 ? GHOSTTY_TERMINAL_SCROLL_VIEWPORT_BOTTOM : GHOSTTY_TERMINAL_SCROLL_VIEWPORT_DELTA };
    v.value.delta = delta;
    ghostty_terminal_scroll_viewport(of(h)->t, v);
}

// Text for copying, picking and finding. A row counts from the first line that is still kept, as in number 8 of a frame.
static GhosttyPoint point(GhosttyPointTag tag, uint32_t x, uint32_t y) {
    GhosttyPoint p = { .tag = tag };
    p.value.coordinate.x = (uint16_t)x; p.value.coordinate.y = y;
    return p;
}
static GhosttyTerminalScreen screen_of(GhosttyTerminal t) {
    GhosttyTerminalScreen v = GHOSTTY_TERMINAL_SCREEN_PRIMARY;
    ghostty_terminal_get(t, GHOSTTY_TERMINAL_DATA_ACTIVE_SCREEN, &v);
    return v;
}
static uint32_t total_rows(GhosttyTerminal t) {
    size_t n = 0;
    ghostty_terminal_get(t, GHOSTTY_TERMINAL_DATA_TOTAL_ROWS, &n);
    return n > INT32_MAX ? INT32_MAX : (uint32_t)n;
}
// The two ends of what is picked, the earlier one first. False if nothing is picked, or not on this screen.
static bool ends(struct term *s, GhosttyPointCoordinate *a, GhosttyPointCoordinate *b, bool *swapped) {
    if (!s->from || !s->to || s->on != screen_of(s->t) ||
        ghostty_tracked_grid_ref_point(s->from, GHOSTTY_POINT_TAG_SCREEN, a) != GHOSTTY_SUCCESS ||
        ghostty_tracked_grid_ref_point(s->to, GHOSTTY_POINT_TAG_SCREEN, b) != GHOSTTY_SUCCESS) return false;
    *swapped = b->y < a->y || (b->y == a->y && b->x < a->x);
    if (*swapped) { GhosttyPointCoordinate c = *a; *a = *b; *b = c; }
    return true;
}
static void unpick(struct term *s) {
    ghostty_tracked_grid_ref_free(s->from); ghostty_tracked_grid_ref_free(s->to);
    s->from = s->to = NULL;
}
static bool pick_between(struct term *s, const GhosttySelection *v) {
    GhosttyPointCoordinate a, b;
    unpick(s);
    if (ghostty_terminal_point_from_grid_ref(s->t, &v->start, GHOSTTY_POINT_TAG_SCREEN, &a) != GHOSTTY_SUCCESS ||
        ghostty_terminal_point_from_grid_ref(s->t, &v->end, GHOSTTY_POINT_TAG_SCREEN, &b) != GHOSTTY_SUCCESS ||
        ghostty_terminal_grid_ref_track(s->t, point(GHOSTTY_POINT_TAG_SCREEN, a.x, a.y), &s->from) != GHOSTTY_SUCCESS ||
        ghostty_terminal_grid_ref_track(s->t, point(GHOSTTY_POINT_TAG_SCREEN, b.x, b.y), &s->to) != GHOSTTY_SUCCESS) { unpick(s); return false; }
    s->on = screen_of(s->t);
    return true;
}

JNIEXPORT jboolean JNICALL Java_com_goreecloud_terminal_engine_Native_other(JNIEnv *e, jclass c, jlong h) { (void)e; (void)c; return screen_of(of(h)->t) != GHOSTTY_TERMINAL_SCREEN_PRIMARY; }

// A part as plain text: 0 everything that is kept, 1 what is seen, 2 what is picked, 3 the rows a to b. The view, the clipboard and what is picked
// stay as they are. size gets how many bytes it has. The answer is null if these are more than the limit, and never only a piece.
JNIEXPORT jbyteArray JNICALL Java_com_goreecloud_terminal_engine_Native_text(JNIEnv *e, jclass c, jlong h, jint what, jint a, jint b, jint limit, jlongArray size) {
    (void)c;
    struct term *s = of(h);
    uint16_t cols = 0, rows = 0;
    uint32_t total = total_rows(s->t);
    GhosttyPoint first, last;
    GhosttySelection part = {0};
    GhosttyFormatter f = NULL;
    size_t needed = 0, written = 0;
    uint8_t *buf = NULL;
    jbyteArray result = NULL;
    bool unwrap = true;
    ghostty_terminal_get(s->t, GHOSTTY_TERMINAL_DATA_COLS, &cols);
    ghostty_terminal_get(s->t, GHOSTTY_TERMINAL_DATA_ROWS, &rows);
    if (limit < 1 || !cols || !rows || !total) { fail(e, "a limit or a size that does not fit"); return NULL; }
    if (what == 0) {
        if (screen_of(s->t) != GHOSTTY_TERMINAL_SCREEN_PRIMARY) { fail(e, "a program fills the screen, so the text before it is not there"); return NULL; }
        first = point(GHOSTTY_POINT_TAG_SCREEN, 0, 0); last = point(GHOSTTY_POINT_TAG_SCREEN, cols - 1u, total - 1);
    } else if (what == 1) {
        first = point(GHOSTTY_POINT_TAG_VIEWPORT, 0, 0); last = point(GHOSTTY_POINT_TAG_VIEWPORT, cols - 1u, rows - 1u);
    } else if (what == 2) {
        GhosttyPointCoordinate x, y; bool swapped;
        if (!ends(s, &x, &y, &swapped)) return NULL;
        first = point(GHOSTTY_POINT_TAG_SCREEN, x.x, x.y); last = point(GHOSTTY_POINT_TAG_SCREEN, y.x, y.y);
    } else {
        if (a < 0 || b < a || (uint32_t)a >= total) return NULL;
        first = point(GHOSTTY_POINT_TAG_SCREEN, 0, (uint32_t)a); last = point(GHOSTTY_POINT_TAG_SCREEN, cols - 1u, (uint32_t)b < total ? (uint32_t)b : total - 1);
    }
    if (ghostty_terminal_grid_ref(s->t, first, &part.start) != GHOSTTY_SUCCESS || ghostty_terminal_grid_ref(s->t, last, &part.end) != GHOSTTY_SUCCESS ||
        ghostty_formatter_terminal_new(NULL, &f, s->t) != GHOSTTY_SUCCESS || ghostty_formatter_set(f, GHOSTTY_FORMATTER_OPT_SELECTION, &part) != GHOSTTY_SUCCESS ||
        ghostty_formatter_set(f, GHOSTTY_FORMATTER_OPT_UNWRAP, &unwrap) != GHOSTTY_SUCCESS) goto error;
    GhosttyResult query = ghostty_formatter_format_buf(f, NULL, 0, &needed);
    if (query != GHOSTTY_OUT_OF_SPACE && query != GHOSTTY_SUCCESS) goto error;
    jlong n = (jlong)needed;
    (*e)->SetLongArrayRegion(e, size, 0, 1, &n);
    if (needed > (size_t)limit) goto done;
    if (needed) {
        buf = malloc(needed);
        if (!buf || ghostty_formatter_format_buf(f, buf, needed, &written) != GHOSTTY_SUCCESS || written != needed) goto error;
    }
    result = (*e)->NewByteArray(e, (jsize)needed);
    if (result && needed) (*e)->SetByteArrayRegion(e, result, 0, (jsize)needed, (const jbyte *)buf);
    goto done;
error:
    fail(e, "the text of the terminal could not be read");
done:
    free(buf);
    ghostty_formatter_free(f);
    return result;
}

// Picks the word at a place that is seen. False if there is none.
JNIEXPORT jboolean JNICALL Java_com_goreecloud_terminal_engine_Native_pick(JNIEnv *e, jclass c, jlong h, jint x, jint y) {
    (void)e; (void)c;
    struct term *s = of(h);
    GhosttyTerminalSelectWordOptions o = GHOSTTY_INIT_SIZED(GhosttyTerminalSelectWordOptions);
    GhosttySelection v = {0};
    return x >= 0 && y >= 0 && ghostty_terminal_grid_ref(s->t, point(GHOSTTY_POINT_TAG_VIEWPORT, (uint32_t)x, (uint32_t)y), &o.ref) == GHOSTTY_SUCCESS &&
        ghostty_terminal_select_word(s->t, &o, &v) == GHOSTTY_SUCCESS && pick_between(s, &v);
}
JNIEXPORT jboolean JNICALL Java_com_goreecloud_terminal_engine_Native_pickAll(JNIEnv *e, jclass c, jlong h) {
    (void)e; (void)c;
    GhosttySelection v = {0};
    return ghostty_terminal_select_all(of(h)->t, &v) == GHOSTTY_SUCCESS && pick_between(of(h), &v);
}
// Moves one end of what is picked to a place that is seen.
JNIEXPORT jboolean JNICALL Java_com_goreecloud_terminal_engine_Native_pickMove(JNIEnv *e, jclass c, jlong h, jboolean end, jint x, jint y) {
    (void)e; (void)c;
    struct term *s = of(h);
    GhosttyTrackedGridRef r = end ? s->to : s->from;
    return r && x >= 0 && y >= 0 && s->on == screen_of(s->t) && ghostty_tracked_grid_ref_set(r, s->t, point(GHOSTTY_POINT_TAG_VIEWPORT, (uint32_t)x, (uint32_t)y)) == GHOSTTY_SUCCESS;
}
// out gets column and row of the earlier end, column and row of the later one, and 1 if the person moved them past each other.
JNIEXPORT jboolean JNICALL Java_com_goreecloud_terminal_engine_Native_picked(JNIEnv *e, jclass c, jlong h, jintArray out) {
    (void)c;
    GhosttyPointCoordinate a, b; bool swapped;
    if (!ends(of(h), &a, &b, &swapped)) return JNI_FALSE;
    jint n[5] = { a.x, (jint)a.y, b.x, (jint)b.y, swapped };
    (*e)->SetIntArrayRegion(e, out, 0, 5, n);
    return JNI_TRUE;
}
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_unpick(JNIEnv *e, jclass c, jlong h) { (void)e; (void)c; unpick(of(h)); }

// What to look for, as UTF-8. Null ends it and gives its memory back.
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_find(JNIEnv *e, jclass c, jlong h, jbyteArray words) {
    (void)c;
    struct term *s = of(h);
    if (!words) { ghostty_search_free(s->search); s->search = NULL; return; }
    if (!s->search && ghostty_search_new(NULL, &s->search, s->t) != GHOSTTY_SUCCESS) { s->search = NULL; fail(e, "no memory for a search"); return; }
    jsize len = (*e)->GetArrayLength(e, words);
    jbyte *p = (*e)->GetByteArrayElements(e, words, NULL);
    if (!p) return;
    GhosttyString v = { (const uint8_t *)p, (size_t)len };
    GhosttyResult r = ghostty_search_set(s->search, GHOSTTY_SEARCH_OPT_NEEDLE, &v);
    (*e)->ReleaseByteArrayElements(e, words, p, JNI_ABORT);
    if (r != GHOSTTY_SUCCESS) fail(e, "the search could not begin");
}
// Goes to an older place where it was found, or with newer to a later one, and moves the view there. out gets which one it is, counted
// from the first, how many there are, its row, and how many rows there are. False if it was found nowhere.
JNIEXPORT jboolean JNICALL Java_com_goreecloud_terminal_engine_Native_step(JNIEnv *e, jclass c, jlong h, jboolean newer, jlongArray out) {
    (void)c;
    struct term *s = of(h);
    size_t at = 0, count = 0; GhosttySelection v = {0}; GhosttyPointCoordinate p = {0};
    if (!s->search || ghostty_search_run(s->search) != GHOSTTY_SUCCESS) return JNI_FALSE;
    if ((newer ? ghostty_search_select_prev(s->search) : ghostty_search_select_next(s->search)) != GHOSTTY_SUCCESS ||
        ghostty_search_get(s->search, GHOSTTY_SEARCH_DATA_TOTAL_MATCHES, &count) != GHOSTTY_SUCCESS || !count ||
        ghostty_search_get(s->search, GHOSTTY_SEARCH_DATA_SELECTED_INDEX, &at) != GHOSTTY_SUCCESS || at >= count ||
        ghostty_search_get(s->search, GHOSTTY_SEARCH_DATA_SELECTED_MATCH, &v) != GHOSTTY_SUCCESS ||
        ghostty_terminal_point_from_grid_ref(s->t, &v.start, GHOSTTY_POINT_TAG_SCREEN, &p) != GHOSTTY_SUCCESS) return JNI_FALSE;
    jlong n[4] = { (jlong)(count - at), (jlong)count, p.y, total_rows(s->t) };
    (*e)->SetLongArrayRegion(e, out, 0, 4, n);
    return JNI_TRUE;
}
// The places that are seen, five numbers each: column and row of the first letter, column and row of the last, and 1 for the one that was gone to.
JNIEXPORT jint JNICALL Java_com_goreecloud_terminal_engine_Native_found(JNIEnv *e, jclass c, jlong h, jintArray out) {
    (void)c;
    struct term *s = of(h);
    if (!s->search || ghostty_search_feed(s->search) != GHOSTTY_SUCCESS) return 0;
    GhosttySelectionBuffer all = {0};
    GhosttyResult r = ghostty_search_get(s->search, GHOSTTY_SEARCH_DATA_VIEWPORT_MATCHES, &all);
    if (r != GHOSTTY_OUT_OF_SPACE || !all.len || !(all.ptr = calloc(all.len, sizeof *all.ptr))) return 0;
    all.cap = all.len;
    GhosttySelection here = {0}; GhosttyPointCoordinate ha = {0}; bool has = false;
    GhosttyTerminalScrollbar bar = {0}; uint16_t rows = 0;
    ghostty_terminal_get(s->t, GHOSTTY_TERMINAL_DATA_SCROLLBAR, &bar);
    ghostty_terminal_get(s->t, GHOSTTY_TERMINAL_DATA_ROWS, &rows);
    has = ghostty_search_get(s->search, GHOSTTY_SEARCH_DATA_SELECTED_MATCH, &here) == GHOSTTY_SUCCESS &&
        ghostty_terminal_point_from_grid_ref(s->t, &here.start, GHOSTTY_POINT_TAG_SCREEN, &ha) == GHOSTTY_SUCCESS;
    jint n = 0, most = (*e)->GetArrayLength(e, out) / 5;
    if (ghostty_search_get(s->search, GHOSTTY_SEARCH_DATA_VIEWPORT_MATCHES, &all) == GHOSTTY_SUCCESS)
        for (size_t i = 0; i < all.len && n < most; i++) {
            GhosttyPointCoordinate a, b;
            if (ghostty_terminal_point_from_grid_ref(s->t, &all.ptr[i].start, GHOSTTY_POINT_TAG_SCREEN, &a) != GHOSTTY_SUCCESS ||
                ghostty_terminal_point_from_grid_ref(s->t, &all.ptr[i].end, GHOSTTY_POINT_TAG_SCREEN, &b) != GHOSTTY_SUCCESS ||
                b.y < bar.offset || a.y >= bar.offset + rows) continue;
            jint v[5] = { a.x, (jint)a.y, b.x, (jint)b.y, has && ha.x == a.x && ha.y == a.y };
            (*e)->SetIntArrayRegion(e, out, n++ * 5, 5, v);
        }
    free(all.ptr);
    return n;
}

// One frame, for the screen to draw. The buffer holds 32-bit numbers:
//   0 changed (0 no, 1 some lines, 2 all)   1 columns   2 lines   3 cursor column or -1   4 cursor line   5 cursor shape   6 text color   7 background
//   8 the number of the first line on the screen, counted from the start of the session   9 numbers used after the lines
// then for each line: 1 if it changed, and three numbers for each cell: character, text color, background with flags in the top byte.
// A character that is made of several has its top bit set and points into the part after the lines: how many, then each of them.
#define HEAD 10
#define FLAG_BOLD 1
#define FLAG_ITALIC 2
#define FLAG_UNDERLINE 4
#define FLAG_STRIKE 8
#define FLAG_WIDE 16
#define FLAG_SKIP 32
#define FLAG_BG 64
static uint32_t rgb(GhosttyColorRgb c) { return (uint32_t)c.r << 16 | (uint32_t)c.g << 8 | c.b; }

JNIEXPORT jint JNICALL Java_com_goreecloud_terminal_engine_Native_frame(JNIEnv *e, jclass c, jlong h, jobject buffer, jboolean all) {
    (void)c;
    struct term *s = of(h);
    uint32_t *o = (*e)->GetDirectBufferAddress(e, buffer);
    jlong cap = (*e)->GetDirectBufferCapacity(e, buffer) / 4;
    if (!o || ghostty_render_state_update(s->rs, s->t) != GHOSTTY_SUCCESS) return -1;
    uint16_t cols = 0, rows = 0;
    GhosttyRenderStateDirty dirty = GHOSTTY_RENDER_STATE_DIRTY_FALSE;
    ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_COLS, &cols);
    ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_ROWS, &rows);
    ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_DIRTY, &dirty);
    if (all) dirty = GHOSTTY_RENDER_STATE_DIRTY_FULL; // for someone who has not seen the lines that did not change
    size_t line = 1 + 3 * (size_t)cols, extra = HEAD + line * rows, start = extra;
    if ((jlong)extra > cap) return -2;
    GhosttyRenderStateCursor cur; ghostty_sized_init(&cur, sizeof cur);
    ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_CURSOR, &cur);
    GhosttyColorRgb fg = {0}, bg = {0};
    ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_COLOR_FOREGROUND, &fg);
    ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_COLOR_BACKGROUND, &bg);
    GhosttyTerminalScrollbar bar = {0};
    ghostty_terminal_get(s->t, GHOSTTY_TERMINAL_DATA_SCROLLBAR, &bar);
    o[0] = (uint32_t)dirty; o[1] = cols; o[2] = rows;
    o[3] = cur.viewport_has_value && cur.visible ? cur.viewport_x : UINT32_MAX; o[4] = cur.viewport_y; o[5] = (uint32_t)cur.visual_style;
    o[6] = rgb(fg); o[7] = rgb(bg); o[8] = (uint32_t)bar.offset; o[9] = 0;
    if (dirty == GHOSTTY_RENDER_STATE_DIRTY_FALSE) return 0;
    if (ghostty_render_state_get(s->rs, GHOSTTY_RENDER_STATE_DATA_ROW_ITERATOR, &s->rows) != GHOSTTY_SUCCESS) return -1;
    for (uint16_t y = 0; y < rows && ghostty_render_state_row_iterator_next(s->rows); y++) {
        uint32_t *p = o + HEAD + line * y;
        bool changed = dirty == GHOSTTY_RENDER_STATE_DIRTY_FULL;
        if (!changed) ghostty_render_state_row_get(s->rows, GHOSTTY_RENDER_STATE_ROW_DATA_DIRTY, &changed);
        *p++ = changed;
        if (!changed) continue;
        ghostty_render_state_row_get(s->rows, GHOSTTY_RENDER_STATE_ROW_DATA_CELLS, &s->cells);
        for (uint16_t x = 0; x < cols; x++, p += 3) {
            p[0] = 0; p[1] = o[6]; p[2] = 0;
            if (!ghostty_render_state_row_cells_next(s->cells)) continue;
            GhosttyCell raw = 0; uint32_t cp = 0, len = 0; GhosttyCellWide wide = GHOSTTY_CELL_WIDE_NARROW; bool styled = false;
            ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_RAW, &raw);
            ghostty_cell_get(raw, GHOSTTY_CELL_DATA_CODEPOINT, &cp);
            ghostty_cell_get(raw, GHOSTTY_CELL_DATA_WIDE, &wide);
            uint32_t flags = wide == GHOSTTY_CELL_WIDE_WIDE ? FLAG_WIDE : wide == GHOSTTY_CELL_WIDE_NARROW ? 0 : FLAG_SKIP;
            GhosttyColorRgb cf = fg, cb = bg; bool has_bg = false, inverse = false, hidden = false;
            ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_HAS_STYLING, &styled);
            if (ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_BG_COLOR, &cb) == GHOSTTY_SUCCESS) has_bg = true; else cb = bg;
            if (styled) {
                GhosttyStyle st;
                if (ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_FG_COLOR, &cf) != GHOSTTY_SUCCESS) cf = fg;
                if (ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_STYLE, &st) == GHOSTTY_SUCCESS) {
                    if (st.flags & GHOSTTY_STYLE_FLAG_BOLD) flags |= FLAG_BOLD;
                    if (st.flags & GHOSTTY_STYLE_FLAG_ITALIC) flags |= FLAG_ITALIC;
                    if (st.flags & GHOSTTY_STYLE_FLAG_STRIKETHROUGH) flags |= FLAG_STRIKE;
                    if (st.flags & GHOSTTY_STYLE_UNDERLINE_MASK) flags |= FLAG_UNDERLINE;
                    inverse = st.flags & GHOSTTY_STYLE_FLAG_INVERSE; hidden = st.flags & GHOSTTY_STYLE_FLAG_INVISIBLE;
                    if (st.flags & GHOSTTY_STYLE_FLAG_FAINT) { cf.r = (uint8_t)((cf.r + cb.r) / 2); cf.g = (uint8_t)((cf.g + cb.g) / 2); cf.b = (uint8_t)((cf.b + cb.b) / 2); }
                }
            }
            if (inverse) { GhosttyColorRgb k = cf; cf = cb; cb = k; has_bg = true; }
            if (hidden) cp = 0;
            if (cp) {
                ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_GRAPHEMES_LEN, &len);
                if (len > 1 && len <= 32 && (jlong)(extra + 1 + len) <= cap) {
                    GhosttyCodepointBuffer b = { .ptr = o + extra + 1, .cap = len, .len = 0 };
                    if (ghostty_render_state_row_cells_get(s->cells, GHOSTTY_RENDER_STATE_ROW_CELLS_DATA_GRAPHEMES_BUF, &b) == GHOSTTY_SUCCESS) {
                        o[extra] = len; cp = 0x80000000u | (uint32_t)(extra - start); extra += 1 + len;
                    }
                }
            }
            p[0] = cp; p[1] = rgb(cf); p[2] = rgb(cb) | (flags | (has_bg ? FLAG_BG : 0)) << 24;
        }
    }
    o[9] = (uint32_t)(extra - start);
    ghostty_render_state_clean(s->rs);
    return (jint)dirty;
}

// A key that is not plain text, as the program in the terminal wants to hear it.
JNIEXPORT jbyteArray JNICALL Java_com_goreecloud_terminal_engine_Native_key(JNIEnv *e, jclass c, jlong h, jint key, jint mods, jint letter) {
    (void)c;
    struct term *s = of(h);
    char text[2] = { (char)letter, 0 }, out[128]; size_t n = 0;
    ghostty_key_encoder_set_from_terminal(s->enc, s->t);
    ghostty_key_event_set_action(s->key, GHOSTTY_KEY_ACTION_PRESS);
    ghostty_key_event_set_key(s->key, (GhosttyKey)key);
    ghostty_key_event_set_mods(s->key, (GhosttyMods)mods);
    ghostty_key_event_set_utf8(s->key, (GhosttyString){ (const uint8_t *)text, letter ? 1 : 0 });
    ghostty_key_event_set_unshifted_codepoint(s->key, (uint32_t)letter);
    if (ghostty_key_encoder_encode(s->enc, s->key, (uint8_t *)out, sizeof out, &n) != GHOSTTY_SUCCESS || !n) return NULL;
    jbyteArray a = (*e)->NewByteArray(e, (jsize)n);
    if (a) (*e)->SetByteArrayRegion(e, a, 0, (jsize)n, (const jbyte *)out);
    return a;
}

static char **strings(JNIEnv *e, jobjectArray a) {
    jsize n = (*e)->GetArrayLength(e, a);
    char **v = calloc((size_t)n + 1, sizeof *v);
    for (jsize i = 0; v && i < n; i++) {
        jbyteArray b = (*e)->GetObjectArrayElement(e, a, i);
        jsize len = (*e)->GetArrayLength(e, b);
        if ((v[i] = calloc((size_t)len + 1, 1))) (*e)->GetByteArrayRegion(e, b, 0, len, (jbyte *)v[i]);
        (*e)->DeleteLocalRef(e, b);
    }
    return v;
}
static void drop(char **v) { for (char **p = v; p && *p; p++) free(*p); free(v); }

// Starts a program in a terminal of its own. out gets the open file and the process.
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_spawn(JNIEnv *e, jclass c, jobjectArray argv, jobjectArray env, jint cols, jint rows, jintArray out) {
    (void)c;
    char **a = strings(e, argv), **v = strings(e, env);
    if (!a || !a[0] || !v) { drop(a); drop(v); fail(e, "no program to start"); return; }
    struct winsize size = { .ws_row = (unsigned short)rows, .ws_col = (unsigned short)cols };
    struct rlimit files; int most = getrlimit(RLIMIT_NOFILE, &files) == 0 && files.rlim_cur < 65536 ? (int)files.rlim_cur : 65536;
    sigset_t none; sigemptyset(&none);
    int fd; pid_t pid = forkpty(&fd, NULL, NULL, &size);
    if (pid == 0) {
        // Only calls that are safe after a fork in a program with many threads.
        for (int s = 1; s < NSIG; s++) signal(s, SIG_DFL);
        sigprocmask(SIG_SETMASK, &none, NULL);
        for (int i = 3; i < most; i++) close(i);
        execve(a[0], a, v);
        _exit(127);
    }
    int why = errno;
    drop(a); drop(v);
    if (pid < 0) { fail(e, strerror(why)); return; }
    fcntl(fd, F_SETFD, FD_CLOEXEC);
    jint n[2] = { fd, pid };
    (*e)->SetIntArrayRegion(e, out, 0, 2, n);
}
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_size(JNIEnv *e, jclass c, jint fd, jint cols, jint rows, jint w, jint h) {
    (void)e; (void)c;
    struct winsize size = { .ws_row = (unsigned short)rows, .ws_col = (unsigned short)cols, .ws_xpixel = (unsigned short)w, .ws_ypixel = (unsigned short)h };
    ioctl(fd, TIOCSWINSZ, &size);
}
// Waits until the program ends. Its exit code, or minus the signal that ended it.
JNIEXPORT jint JNICALL Java_com_goreecloud_terminal_engine_Native_await(JNIEnv *e, jclass c, jint pid) {
    (void)e; (void)c;
    int st; pid_t r;
    do r = waitpid(pid, &st, 0); while (r < 0 && errno == EINTR);
    if (r < 0) return -1000;
    return WIFEXITED(st) ? WEXITSTATUS(st) : -WTERMSIG(st);
}
JNIEXPORT void JNICALL Java_com_goreecloud_terminal_engine_Native_hangup(JNIEnv *e, jclass c, jint pid, jboolean force) {
    (void)e; (void)c;
    if (pid > 1) kill(-pid, force ? SIGKILL : SIGHUP);
}
