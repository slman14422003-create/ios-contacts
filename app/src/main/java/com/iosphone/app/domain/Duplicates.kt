package com.iosphone.app.domain

import com.iosphone.app.data.Contact
import com.iosphone.app.util.PhoneFormat

/** Finds contacts that share a name, a phone number or an email address. */
object Duplicates {
    private val spaces = Regex("\\s+")

    fun find(all: List<Contact>): List<List<Contact>> {
        val parent = IntArray(all.size) { it }
        fun root(x: Int): Int {
            var r = x
            while (parent[r] != r) {
                parent[r] = parent[parent[r]]
                r = parent[r]
            }
            return r
        }
        fun union(a: Int, b: Int) {
            val ra = root(a)
            val rb = root(b)
            if (ra != rb) parent[ra] = rb
        }
        val seen = HashMap<String, Int>()
        fun link(key: String, index: Int) {
            val previous = seen.putIfAbsent(key, index)
            if (previous != null) union(index, previous)
        }
        all.forEachIndexed { i, c ->
            val name = c.name.trim().lowercase().replace(spaces, " ")
            if (name.isNotEmpty()) link("n:$name", i)
            for (p in c.phones) {
                val k = PhoneFormat.key(p.number)
                if (k.length >= 5) link("p:$k", i)
            }
            for (e in c.emails) {
                val k = e.address.trim().lowercase()
                if (k.isNotEmpty()) link("e:$k", i)
            }
        }
        val groups = LinkedHashMap<Int, MutableList<Contact>>()
        all.forEachIndexed { i, c -> groups.getOrPut(root(i)) { mutableListOf() }.add(c) }
        return groups.values.filter { it.size > 1 }
    }
}
