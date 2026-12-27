// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.terminal.data.Saved
import com.goreecloud.terminal.files.Entry as There
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What a folder shows. [counts] says how many things are in the folders inside it, as far as that is known yet. */
class Folder(val path: String, val things: List<There>, val counts: Map<String, Int?> = emptyMap())

/**
 * The approved drawing "Files" (docs/design/files.png). [folder] is null while it is being fetched, and [trouble] says in words what went wrong.
 * Search and a new file have no window of their own: a line to write in opens at the top of the list.
 */
@Composable
fun FilesScreen(c: Saved, path: String, folder: Folder?, trouble: String?, back: () -> Unit, go: (String) -> Unit, open: (There) -> Unit, make: (String) -> String?, terminal: () -> Unit, retry: () -> Unit) {
    var find by remember(path) { mutableStateOf<String?>(null) }; var new by remember(path) { mutableStateOf<String?>(null) }; var wrong by remember(path) { mutableStateOf<String?>(null) }
    val here = remember(path) { FocusRequester() }
    Column(Modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp, 12.dp, 0.dp), Arrangement.SpaceBetween) {
            Round(Lines.BACK, "Back", press = back)
            if (folder != null) Round(if (find == null) Lines.FIND else Lines.CLOSE, if (find == null) "Search" else "Close the search") { find = if (find == null) "" else null; new = null }
        }
        Column(Modifier.padding(24.dp, 10.dp, 24.dp, 0.dp), Arrangement.spacedBy(8.dp)) { Title(path.trimEnd('/').substringAfterLast('/').ifEmpty { c.name }); Way(c, path, go) }
        if (find != null || new != null) {
            Field(if (new != null) "Name of the new file" else "Search in this folder", new ?: find ?: "", Modifier.padding(24.dp, 14.dp, 24.dp, 0.dp).focusRequester(here), wrong, keys = KeyboardOptions(KeyboardCapitalization.None, imeAction = if (new != null) ImeAction.Done else ImeAction.Search), done = { new?.let { wrong = make(it.trim()); if (wrong == null) new = null } }) { v -> wrong = null; if (new != null) new = v else find = v }
            LaunchedEffect(path, new == null) { here.requestFocus() }
        }
        val shown = folder?.things?.filter { find.isNullOrBlank() || it.name.contains(find!!.trim(), ignoreCase = true) }
        when {
            trouble != null -> Column(Modifier.weight(1f).padding(24.dp, 20.dp), Arrangement.spacedBy(12.dp)) { Words(trouble, color = Ink.gold); Push("Try again", high = 48.dp, press = retry) }
            shown == null -> Box(Modifier.weight(1f).padding(24.dp, 20.dp)) { Words("Looking…", color = Ink.quiet) }
            shown.isEmpty() -> Box(Modifier.weight(1f).padding(24.dp, 20.dp)) { Words(if (find.isNullOrBlank()) "This folder is empty." else "Nothing here is called that.", color = Ink.quiet) }
            else -> LazyColumn(Modifier.weight(1f).padding(horizontal = 24.dp).padding(top = 14.dp)) {
                items(shown, key = { it.name }) { e ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(e) }.heightIn(min = 64.dp).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Thing(e); Column(Modifier.weight(1f)) { Words(e.name, size = 15.sp, weight = FontWeight.SemiBold, high = 1.4f, mono = true); Words(tells(e, folder.counts), size = 14.sp, color = Ink.quiet, high = 1.4f) }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.line))
                }
            }
        }
        // Only once it is certain which folder this is. A new file would otherwise end up somewhere else.
        if (folder != null) Row(Modifier.padding(24.dp, 12.dp, 24.dp, 16.dp), Arrangement.spacedBy(8.dp)) {
            if (new == null) Main("New file", Modifier.weight(1f), 52.dp) { new = ""; find = null; wrong = null } else Main("Make it", Modifier.weight(1f), 52.dp) { wrong = make(new!!.trim()); if (wrong == null) new = null }
            if (new == null) Push("Terminal here", Modifier.weight(1f), high = 52.dp, press = terminal) else Push("Cancel", Modifier.weight(1f), high = 52.dp) { new = null; wrong = null }
        }
    }
}
/** The way from the top of the computer to this folder. Each part leads there. */
@Composable
private fun Way(c: Saved, path: String, go: (String) -> Unit) {
    val s = rememberScrollState(); LaunchedEffect(path, s.maxValue) { s.scrollTo(s.maxValue) }
    Row(Modifier.horizontalScroll(s), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { go("/") }.defaultMinSize(48.dp, 48.dp).semantics(mergeDescendants = true) { contentDescription = "The top of ${c.name}" }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(c.color.ink()), Alignment.Center) { Words(c.name.take(1).uppercase(), size = 12.sp, color = Ink.black, weight = FontWeight.Bold, high = 1.2f) }
            Words(c.name, size = 14.sp, color = Ink.quiet, high = 1.4f, mono = true)
        }
        val parts = path.split('/').filter(String::isNotEmpty)
        parts.forEachIndexed { i, p ->
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { go("/" + parts.take(i + 1).joinToString("/")) }.defaultMinSize(48.dp, 48.dp).padding(start = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Words("/", size = 14.sp, color = Ink.dim, high = 1.4f, mono = true); Words(p, size = 14.sp, color = if (i == parts.lastIndex) Ink.text else Ink.quiet, high = 1.4f, mono = true)
            }
        }
    }
}

private enum class Kind(val paper: Color, val sign: String) {
    SETTINGS(Ink.blue, "M14 18h4M18 23h7M18 28h5"), SECRET(Ink.red, "M20.200 23a3.200 3.200 0 1 1-6.400 0 3.200 3.200 0 1 1 6.400 0M20.200 23H27M24.500 23v3"),
    PROGRAM(Ink.green, "m14.500 19 4 3.500-4 3.500M21 27h5"), TEXT(Color(0xFFC9CED9), "M14 18h12M14 23h12M14 28h7")
}
private fun kind(e: There): Kind {
    val n = e.name.lowercase(); val end = n.substringAfterLast('.', "")
    return when {
        n == ".env" || n.startsWith(".env.") || end == "env" || end in setOf("key", "pem", "p12", "jks") || "secret" in n || "password" in n || n.startsWith("id_") && end != "pub" -> Kind.SECRET
        end in setOf("yaml", "yml", "json", "toml", "ini", "conf", "cfg", "xml", "service", "timer", "properties") || n in setOf("dockerfile", "caddyfile", "makefile", "config") -> Kind.SETTINGS
        end in setOf("sh", "bash", "zsh", "fish", "py", "js", "pl", "rb") || e.mode and 73 != 0 -> Kind.PROGRAM
        else -> Kind.TEXT
    }
}
@Composable
private fun Thing(e: There) = Canvas(Modifier.size(40.dp)) {
    scale(size.width / 40, Offset.Zero) {
        if (e.folder) drawPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString("M4 12a5 5 0 0 1 5-5h6.500a4 4 0 0 1 3 1.300L20.800 11H31a5 5 0 0 1 5 5v12a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5z").toPath(), Ink.amber)
        else { val k = kind(e); drawPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString("M8 8a4 4 0 0 1 4-4h11l9 9v19a4 4 0 0 1-4 4H12a4 4 0 0 1-4-4z").toPath(), k.paper); stroke(k.sign, Ink.black, 2.6f) }
    }
}
/** What stands below the name. The most useful thing first: what to be careful with, then how old it is. */
internal fun tells(e: There, counts: Map<String, Int?>): String {
    if (e.folder) return "Folder" + when { e.mode and 63 == 0 -> ", only for its owner"; counts[e.name] == 1 -> ", 1 thing"; counts[e.name] != null -> ", ${counts[e.name]} things"; else -> "" }
    if (e.link) return "Leads somewhere else"
    return when (kind(e)) { Kind.SECRET -> "${size(e.size)}, may hold passwords"; Kind.PROGRAM -> "${size(e.size)}, a program"; else -> "${size(e.size)}, changed ${ago(e.changed)}" }
}
internal fun size(n: Long): String = when { n == 1L -> "1 byte"; n < 1000 -> "$n bytes"; n < 1_000_000 -> "${(n + 500) / 1000} KB"; n < 1_000_000_000 -> "${(n + 500_000) / 1_000_000} MB"; else -> "%.1f GB".format(java.util.Locale.US, n / 1e9) }
internal fun ago(then: Long, now: Long = System.currentTimeMillis() / 1000, zone: ZoneId = ZoneId.systemDefault()): String {
    val s = now - then; val day = Instant.ofEpochSecond(then).atZone(zone).toLocalDate(); val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
    return when {
        s in 0..59 -> "just now"; s in 60..119 -> "a minute ago"; s in 120..3599 -> "${s / 60} minutes ago"
        day == today && s > 0 -> "at " + Instant.ofEpochSecond(then).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm")); day == today.minusDays(1) -> "yesterday"
        day.year == today.year -> "on " + day.format(DateTimeFormatter.ofPattern("MMMM d", java.util.Locale.US)); else -> "on " + (day as LocalDate).format(DateTimeFormatter.ofPattern("MMMM d, yyyy", java.util.Locale.US))
    }
}
