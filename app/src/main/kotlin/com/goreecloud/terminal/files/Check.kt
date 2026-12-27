// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.terminal.files

import android.util.JsonReader
import android.util.JsonToken
import org.snakeyaml.engine.v2.api.LoadSettings
import org.snakeyaml.engine.v2.api.lowlevel.Compose
import org.snakeyaml.engine.v2.api.lowlevel.Parse
import org.snakeyaml.engine.v2.events.CollectionEndEvent
import org.snakeyaml.engine.v2.events.CollectionStartEvent
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException
import org.snakeyaml.engine.v2.exceptions.YamlEngineException
import org.snakeyaml.engine.v2.nodes.CollectionNode
import org.snakeyaml.engine.v2.nodes.MappingNode
import org.snakeyaml.engine.v2.nodes.NodeTuple
import org.snakeyaml.engine.v2.nodes.Node
import org.snakeyaml.engine.v2.nodes.ScalarNode
import java.io.IOException
import java.io.StringReader
import java.util.IdentityHashMap
import kotlin.math.abs

/** What is wrong in a file, for a person. [line] counts from 1. [fixed] is the whole text without the mistake, if there is a safe way to mend it. */
class Mistake(val line: Int, val kind: Kind, val detail: String = "", val fixed: String? = null) {
    /** INDENT: [detail] is how many spaces the line is too far in, or minus how many are missing. It is empty if there are several ways to mend it. TWICE: the name that is there twice. */
    enum class Kind { INDENT, TAB, COLON, QUOTE, BRACKET, TWICE, OTHER }
}

/** Looks for mistakes that would stop a program from reading the file. Whether a setting makes sense is another question. */
object Check {
    fun kind(name: String): String? = name.lowercase().let { if (it.endsWith(".yaml") || it.endsWith(".yml")) "YAML" else if (it.endsWith(".json")) "JSON" else null }

    /** The first mistake, or null if none was found. Null also for files of other kinds. */
    fun look(name: String, text: String): Mistake? = when (kind(name)) { "YAML" -> yaml(text); "JSON" -> json(text); else -> null }

    private val rules = LoadSettings.builder().setParseComments(false).setMaxAliasesForCollections(100).setCodePointLimit(TextFile.LIMIT + 1).build()

    private fun yaml(text: String): Mistake? {
        val r = read(text); val e = r.failure ?: return twice(r.nodes)
        val lines = text.split("\n")
        val at = (e.at ?: lines.size).coerceIn(1, lines.size)
        // A tab in front of a line is never allowed, and it is hard to see.
        lines.indexOfFirst { l -> l.takeWhile { it == ' ' || it == '\t' }.let { '\t' in it } && l.isNotBlank() && !l.trimStart().startsWith("#") }.takeIf { it >= 0 && it + 1 <= at + 1 }?.let { i ->
            val step = step(lines)
            val f = lines.toMutableList(); for (n in f.indices) { val front = f[n].takeWhile { it == ' ' || it == '\t' }; if ('\t' in front) f[n] = front.replace("\t", " ".repeat(step)) + f[n].substring(front.length) }
            return Mistake(i + 1, Mistake.Kind.TAB, fixed = f.joinToString("\n").takeIf { failure(it) == null })
        }
        if ("quoted scalar" in e.said) return Mistake(e.began ?: at, Mistake.Kind.QUOTE)
        // name:value needs a space after the colon.
        if (text.length <= MENDABLE) for (i in listOf(at - 1, at - 2).filter { it in lines.indices }) {
            val m = Regex("^(\\s*(?:- +)?[A-Za-z0-9_.-]+):(?=[^\\s:/])").find(lines[i]) ?: continue
            val f = lines.toMutableList().also { it[i] = m.groupValues[1] + ": " + lines[i].substring(m.range.last + 1) }.joinToString("\n")
            if (failure(f) == null) return Mistake(i + 1, Mistake.Kind.COLON, fixed = f)
        }
        shifted(lines, at)?.let { return it }
        if ("flow" in e.said) return Mistake(e.began ?: at, Mistake.Kind.BRACKET)
        return Mistake(at, Mistake.Kind.OTHER, e.problem)
    }
    /** Tries to move one line near the mistake to where other lines start. Only a move after which the file can be read counts, and the smallest one wins. */
    private fun shifted(lines: List<String>, at: Int): Mistake? {
        if (lines.sumOf { it.length + 1 } > MENDABLE) return null
        fun front(l: String) = l.length - l.trimStart(' ').length
        val near = (at - 1 downTo maxOf(0, at - 8)).filter { lines[it].isNotBlank() && !lines[it].trimStart().startsWith("#") }.take(4)
        val places = lines.filter { it.isNotBlank() }.map(::front).toSortedSet(); val step = step(lines)
        val found = ArrayList<Triple<Int, Int, String>>()
        for (i in near) for (p in places + places.map { it + step }) {
            val from = front(lines[i]); if (p == from) continue
            val f = lines.toMutableList().also { it[i] = " ".repeat(p) + lines[i].trimStart(' ') }.joinToString("\n")
            val r = read(f); if (r.failure == null && twice(r.nodes) == null) found += Triple(i, from - p, f)
        }
        // If moving either of two lines would help, the one that is out of step with the file is the wrong one.
        // The same goes for a line that would no longer fit to what stands below it.
        fun place(x: Triple<Int, Int, String>) = front(lines[x.first]) - x.second
        fun below(x: Triple<Int, Int, String>) = lines.drop(x.first + 1).firstOrNull { it.isNotBlank() }?.let(::front) ?: 0
        val order = compareBy<Triple<Int, Int, String>>({ abs(it.second) }, { if (place(it) % step == 0) 0 else 1 }, { if (below(it) <= place(it) || below(it) == place(it) + step) 0 else 1 })
        val best = found.distinctBy { it.third }.sortedWith(order); val first = best.firstOrNull() ?: return null
        // Two ways that are equally good mean different things. Then only a person can know which one is meant.
        if (best.size > 1 && order.compare(first, best[1]) == 0) return Mistake(at, Mistake.Kind.INDENT)
        return Mistake(first.first + 1, Mistake.Kind.INDENT, first.second.toString(), first.third)
    }
    /** How many spaces one level has in this file. */
    private fun step(lines: List<String>): Int {
        val fronts = lines.filter { it.isNotBlank() && !it.startsWith("\t") }.map { it.length - it.trimStart(' ').length }.filter { it > 0 }
        return if (fronts.count { it % 4 == 0 } == fronts.size && fronts.isNotEmpty()) 4 else 2
    }
    private class Failure(val at: Int?, val began: Int?, val said: String, val problem: String)
    private class Read(val nodes: List<Node>, val failure: Failure?)
    private fun failure(text: String) = read(text).failure
    private fun read(text: String): Read = try { deep(text)?.let { Read(emptyList(), it) } ?: Read(Compose(rules).composeAllFromString(text).toList(), null) }
        catch (e: MarkedYamlEngineException) { Read(emptyList(), Failure(e.problemMark.map { it.line + 1 }.orElse(null), e.contextMark.map { it.line + 1 }.orElse(null), "${e.context} ${e.problem}", e.problem ?: "")) }
        catch (e: YamlEngineException) { Read(emptyList(), Failure(null, null, e.message ?: "", e.message ?: "")) }

    /** The parser goes one call deeper for each level. A file made to do harm could end the app that way, so the levels are counted first. */
    private fun deep(text: String): Failure? {
        var level = 0
        for (e in Parse(rules).parseString(text)) when (e) {
            is CollectionStartEvent -> if (++level > LEVELS) return Failure(e.startMark.map { it.line + 1 }.orElse(null), null, "", "too many levels")
            is CollectionEndEvent -> level--
        }
        return null
    }
    private const val LEVELS = 100
    /** Looking for a way to mend a file reads it many times. In a larger one, the mistake is only named. */
    private const val MENDABLE = 200_000

    /** The same name twice in one group. Many programs then quietly use only one of them. */
    private fun twice(all: List<Node>): Mistake? {
        val seen = IdentityHashMap<Node, Unit>()
        fun look(n: Node): Mistake? {
            if (seen.put(n, Unit) != null) return null
            if (n is MappingNode) {
                val names = HashSet<String>()
                for (t: NodeTuple in n.value) {
                    val k = t.keyNode
                    if (k is ScalarNode && k.value != "<<" && !names.add(k.value)) return Mistake(k.startMark.map { it.line + 1 }.orElse(1), Mistake.Kind.TWICE, k.value)
                    look(t.valueNode)?.let { return it }
                }
            } else if (n is CollectionNode<*>) for (c in n.value) if (c is Node) look(c)?.let { return it }
            return null
        }
        return all.firstNotNullOfOrNull(::look)
    }
    private fun json(text: String): Mistake? {
        if (text.isBlank()) return null
        val r = JsonReader(StringReader(text.removePrefix("\uFEFF")))
        val names = ArrayDeque<HashSet<String>?>()
        fun line() = Regex("line (\\d+)").find(r.toString())?.groupValues?.get(1)?.toInt() ?: text.count { it == '\n' } + 1
        try {
            while (true) when (r.peek()) {
                JsonToken.BEGIN_OBJECT -> { r.beginObject(); names.addLast(HashSet()) }
                JsonToken.END_OBJECT -> { r.endObject(); names.removeLast() }
                JsonToken.BEGIN_ARRAY -> { r.beginArray(); names.addLast(null) }
                JsonToken.END_ARRAY -> { r.endArray(); names.removeLast() }
                JsonToken.NAME -> { val n = r.nextName(); if (names.last()?.add(n) == false) return Mistake(line(), Mistake.Kind.TWICE, n) }
                JsonToken.NULL -> r.nextNull()
                JsonToken.BOOLEAN -> r.nextBoolean()
                JsonToken.STRING, JsonToken.NUMBER -> r.nextString()
                else -> return null
            }
        } catch (e: IOException) { return Mistake(Regex("line (\\d+)").find(e.message ?: "")?.groupValues?.get(1)?.toInt() ?: line(), Mistake.Kind.OTHER, (e.message ?: "").substringBefore(" at line")) }
        catch (e: IllegalStateException) { return Mistake(line(), Mistake.Kind.OTHER) }
    }
}
