package org.vaachak.study.core

private const val CSS_POLICY = "css-policy"


internal fun cssDeclarations(text: String): String {
    val allowed = setOf("color", "background", "background-color", "font-weight", "font-style", "font-size", "width",
        "max-width", "height", "line-height", "margin", "padding", "border", "border-collapse", "text-align",
        "text-decoration", "margin-top", "margin-bottom", "margin-left", "margin-right", "padding-top",
        "padding-bottom", "padding-left", "padding-right", "font-family", "text-indent", "vertical-align",
        "list-style-type", "letter-spacing", "word-spacing", "min-width", "max-height", "display",
        "page-break-before", "page-break-after", "page-break-inside", "visibility", "all", "clear", "float",
        "font-variant", "border-spacing", "border-width", "border-bottom")
    val words = setOf("black", "white", "gray", "grey", "blue", "transparent", "bold", "normal", "italic", "auto",
        "collapse", "separate", "solid", "dashed", "dotted", "none", "left", "right", "center", "justify",
        "underline", "overline", "line-through", "serif", "sans-serif", "monospace", "middle", "top", "bottom",
        "baseline", "disc", "circle", "square", "decimal", "lower-alpha", "upper-alpha", "lower-roman",
        "upper-roman", "block", "inline", "inline-block", "table", "always", "avoid", "visible", "hidden", "initial",
        "inherit", "both", "small-caps", "super", "thin", "medium", "small", "large", "larger", "smaller", "x-small",
        "x-large", "xx-large")
    val number = Regex("(?:0|-?[0-9]{1,3}(?:\\.[0-9]{1,2})?(?:px|em|rem|ex|%))")
    val out = StringBuilder()
    for (d in text.split(';').map { it.trim() }.filter { it.isNotEmpty() }) {
        val p = d.split(':'); need(p.size == 2 && p[0].trim() in allowed, "css-property")
        val key = p[0].trim(); val value = p[1].trim()
        val family = key == "font-family" &&
            Regex("[A-Za-z][A-Za-z0-9 -]{0,39}(?:, *[A-Za-z][A-Za-z0-9 -]{0,39}){0,5}").matches(value)
        need(value.isNotEmpty() && value.length <= MAX_CSS_VALUE_LENGTH && (family ||
            value.split(Regex("\\s+")).all { it in words || number.matches(it) || (key == "line-height" &&
            Regex("[1-3](?:\\.[0-9]{1,2})?").matches(it)) || Regex("#[0-9a-fA-F]{3}([0-9a-fA-F]{3})?").matches(it)
            }), "css-value")
        out.append(key).append(": ").append(value).append("; ")
    }
    return out.toString()
}

internal fun css(bytes: ByteArray): ByteArray {
    need(bytes.size <= MAX_CSS_BYTES, "css-limit")
    val text = PassiveCssComments.remove(utf8(bytes)).removePrefix("@charset \"utf-8\";").trim()
    return if (text.isBlank()) " ".toByteArray() else CssRules(text).parse()
}

private class CssRules(private val text: String) {
    private val selector = Regex("[a-zA-Z0-9 .,#_>+\\[\\]:-]{1,240}")
    private var offset = 0
    private var rules = 0
    private var media = false
    private val out = StringBuilder()

    fun parse(): ByteArray {
        while (offset < text.length) {
            while (offset < text.length && text[offset].isWhitespace()) offset++
            if (offset < text.length) readRule()
        }
        need(!media, CSS_POLICY)
        return out.toString().toByteArray()
    }

    private fun readRule() {
        if (media && text[offset] == '}') {
            out.append("}\n")
            media = false
            offset++
        } else {
            val start = text.indexOf('{', offset)
            need(start >= 0 && ++rules <= MAX_CSS_RULES, CSS_POLICY)
            val head = text.substring(offset, start).trim()
            if (head in setOf("@media screen", "@media handheld") && !media) {
                out.append(head).append(" {\n")
                media = true
                offset = start + 1
            } else declaration(head, start)
        }
    }

    private fun declaration(head: String, start: Int) {
        need(selector.matches(head) && "vaachak-inline-" !in head &&
            head.replace("[href]", "").replace(":first-letter", "").none { it in "[]:" }, CSS_POLICY)
        val end = text.indexOf('}', start + 1)
        need(end >= 0, CSS_POLICY)
        out.append(head).append(" { ").append(cssDeclarations(text.substring(start + 1, end))).append("}\n")
        offset = end + 1
    }
}
