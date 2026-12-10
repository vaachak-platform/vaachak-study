package org.vaachak.study.core

internal class Node(val ns: String, val name: String, val attrs: MutableMap<String, String>) {
    val content = mutableListOf<Any>()
    val children get() = content.filterIsInstance<Node>()
    fun text() = content.filterIsInstance<String>().joinToString("")
    fun attr(key: String) = attrs[key] ?: throw Rejected("required-attribute")
    fun one(key: String): Node {
        var match: Node? = null
        for (entry in content) {
            if (entry is Node && entry.name == key) {
                if (match != null) throw Rejected("structure")
                match = entry
            }
        }
        return match ?: throw Rejected("structure")
    }
}
