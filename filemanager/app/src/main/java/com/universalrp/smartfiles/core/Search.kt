package com.universalrp.smartfiles.core

import java.io.IOException
import java.util.Locale

/** Finds files by name below one folder. */
object Search {
    const val LIMIT = 2000

    /**
     * Every word of the query must be in the name, in any order and any letter case.
     * A query with * or ? is a pattern for the whole name instead: "*.pdf", "img_??.jpg".
     */
    fun matcher(query: String): (String) -> Boolean {
        val q = query.trim()
        if (q.isEmpty()) return { false }
        if (q.contains('*') || q.contains('?')) {
            val regex = buildString {
                for (c in q) when (c) {
                    '*' -> append(".*")
                    '?' -> append('.')
                    else -> append(Regex.escape(c.toString()))
                }
            }.toRegex(setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            return { regex.matches(it) }
        }
        val words = q.lowercase(Locale.ROOT).split(Regex("\\s+"))
        return { name -> val lower = name.lowercase(Locale.ROOT); words.all { lower.contains(it) } }
    }

    /**
     * Walks the folders below [root], nearest first, and reports each match as it is found.
     * Returns false when it stopped at [LIMIT] matches.
     */
    fun run(
        storage: Storage,
        root: String,
        query: String,
        includeHidden: Boolean,
        cancelled: () -> Boolean,
        onFound: (Item) -> Unit,
    ): Boolean {
        val matches = matcher(query)
        val queue = ArrayDeque<String>()
        queue.add(root)
        var found = 0
        while (queue.isNotEmpty()) {
            if (cancelled()) return true
            val dir = queue.removeFirst()
            val children = try { storage.list(dir) } catch (e: IOException) { continue }
            for (c in children.sortedWith { a, b -> Names.natural(a.name, b.name) }) {
                if (c.name == Trash.BIN_NAME) continue
                if (!includeHidden && c.hidden) continue
                if (matches(c.name)) {
                    onFound(c)
                    if (++found >= LIMIT) return false
                }
                if (c.isDir) queue.add(c.ref)
            }
        }
        return true
    }
}
