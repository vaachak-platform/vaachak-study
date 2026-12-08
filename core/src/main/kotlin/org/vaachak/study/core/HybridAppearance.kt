package org.vaachak.study.core

/** Only application-controlled enum values enter this stylesheet, never book or user text. */
enum class ReaderPaper(val ink: String, val paper: String) {
    LIGHT("#171717", "#ffffff"), SEPIA("#302820", "#f4ead6"), DARK("#ececec", "#161616"),
}
enum class ReaderFamily(val css: String) { SERIF("serif"), SANS("sans-serif") }
enum class ReaderSpacing(val css: String) { NORMAL("1.45"), RELAXED("1.8") }
data class HybridAppearance(
    val paper: ReaderPaper = ReaderPaper.LIGHT,
    val family: ReaderFamily = ReaderFamily.SERIF,
    val spacing: ReaderSpacing = ReaderSpacing.NORMAL,
    val zoom: Int = 100,
) {
    init { require(zoom in MIN_ZOOM..MAX_ZOOM && zoom % ZOOM_STEP == 0) }

    companion object {
        const val MIN_ZOOM = 80
        const val MAX_ZOOM = 180
        const val ZOOM_STEP = 20
    }
    fun css(): ByteArray = ("html,body { color: ${paper.ink} !important; background: ${paper.paper} !important; " +
        "font-family: ${family.css} !important; line-height: ${spacing.css} !important; }\n" +
        "p,li,td,th,blockquote { line-height: ${spacing.css} !important; }\n" +
        "a { color: ${paper.ink} !important; text-decoration: underline; }\n" +
        "td,th { border-color: ${paper.ink} !important; }\n").toByteArray(Charsets.UTF_8)
}
