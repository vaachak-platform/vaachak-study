package org.vaachak.study.core

import java.io.File
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.zip.ZipFile

/** Synthetic test exercise; this file is not intended for the production APK. */
internal object BoundaryExercise {
    fun run(directory: File, asset: (String) -> InputStream): List<String> = BoundaryCases(directory, asset).run()
}

private class BoundaryCases(private val directory: File, private val asset: (String) -> InputStream) {
    private val passed = mutableListOf<String>()
    private val bytes: (String) -> ByteArray = { name -> asset(name).use { it.readBytes() } }
    private val scopeOf: (ByteArray) -> EpubBoundary.Scope = { data ->
        EpubBoundary.Scope("profile-a", "document-a", EpubBoundary.sha(data))
    }
    private val good = bytes("epub3.epub")
    private val scope = scopeOf(good)
    private val grant = EpubBoundary.Grant(scope.profile, scope)
    private val stale = scope.copy(sha256 = "0".repeat(64))

    fun run(): List<String> {
        check(directory.isDirectory && directory.list().orEmpty().isEmpty())
        baseBooks()
        compatibilityBooks()
        corpusShape()
        hostileBooks()
        authorization()
        cancellation()
        locators()
        return passed
    }

    private fun expectRejected(name: String, action: () -> Unit) {
        val failure = runCatching(action).exceptionOrNull()
        when (failure) {
            is EpubBoundary.Rejected -> check(failure.reason.isNotBlank())
            is java.io.IOException, is org.xml.sax.SAXException, is java.util.zip.DataFormatException -> Unit
            else -> error("Unexpected result for $name: ${failure?.javaClass?.simpleName}")
        }
        check(directory.list().orEmpty().isEmpty()) { "Temporary file retained: $name" }
        passed.add(name)
    }

    private fun baseBooks() {
        for (name in listOf("epub2", "epub3", "long")) {
            val data = bytes("$name.epub"); val s = scopeOf(data)
            EpubBoundary.prepare(EpubBoundary.Grant(s.profile,s),s,directory,{data.inputStream()}).use { prepared ->
                check(prepared.spine == listOf("OPS/one.xhtml", "OPS/two.xhtml"))
                ZipFile(prepared.file).use { z ->
                    check(z.entries().nextElement().name == "mimetype")
                    check(z.getInputStream(z.getEntry("OPS/two.xhtml")).use {
                        it.readBytes().decodeToString() }.contains("vaachakneedle"))
                }
                check(directory.list().orEmpty().size == 1)
            }
            check(directory.list().orEmpty().isEmpty()); passed.add("accept-$name")
        }
    }

    private fun compatibilityBooks() {
        for (name in listOf("compat-epub2", "compat-epub3", "xml-flat-root")) {
            val data = bytes("$name.epub"); val s = scopeOf(data)
            EpubBoundary.prepare(EpubBoundary.Grant(s.profile,s),s,directory,{data.inputStream()}).use { prepared ->
                val expected = if (name == "xml-flat-root") listOf("one.xhtml", "two.xhtml")
                    else listOf("OPS/text/one.xhtml", "OPS/text/two.xhtml")
                check(prepared.spine == expected)
                val router = passiveRouter(prepared, HybridAppearance())
                val url = router.chapterUrl(expected.first())
                val chapter = checkNotNull(router.resolve("GET", url, true)).stream().bufferedReader().use {
                    it.readText() }
                check("<!DOCTYPE" !in chapter && "<!--" !in chapter && "<![CDATA[" !in chapter)
                check(router.resolve("GET", url.substringBeforeLast('/') + "/__vaachak_display.css",
                    false)?.mime == "text/css")
                if (name != "xml-flat-root") {
                    check("&lt;script&gt;inert &amp; text&lt;/script&gt;" in chapter && "<script>" !in chapter)
                    check("Motion and measurement" in chapter && "<meta charset=\"utf-8\" />" in chapter)
                }
            }
            check(directory.list().orEmpty().isEmpty()); passed.add("accept-$name")
        }
    }

    private fun corpusShape() {
        val corpusShape = bytes("corpus-shape.epub"); val corpusScope = scopeOf(corpusShape)
        EpubBoundary.prepare(EpubBoundary.Grant(corpusScope.profile, corpusScope), corpusScope, directory, {
            corpusShape.inputStream() }).use { prepared ->
            check(prepared.spine == listOf("OPS/text/one.xhtml", "OPS/text/two.xhtml"))
            val router = passiveRouter(prepared, HybridAppearance())
            val url = router.chapterUrl(prepared.spine.first())
            val chapter = checkNotNull(router.resolve("GET", url, true)).stream().bufferedReader().use { it.readText() }
            check("xlink:href=\"../images/green.jpg\"" in chapter && "<svg" in chapter)
            check("<a>External reference</a>" in chapter && "https://example.invalid/reference" !in chapter)
            check(" style=" !in chapter && "rel=\"icon\"" !in chapter)
            val style = checkNotNull(router.resolve("GET", url.substringBeforeLast('/') + "/vaachak-inline-0.css",
                false)).stream().bufferedReader().use { it.readText() }
            check("margin-top: 2em;" in style && "text-indent: -1em;" in style)
            check(router.resolve("GET", "https://example.invalid/reference", false) == null)
            ZipFile(prepared.file).use { z ->
                val opf = z.getInputStream(z.getEntry("book.opf")).bufferedReader().use { it.readText() }
                check("vaachak-inline-0.css" in opf && "refines=\"#author\"" in opf)
                val ncx = z.getInputStream(z.getEntry("OPS/nav/toc.ncx")).bufferedReader().use { it.readText() }
                check("<pageTarget" in ncx && "#page-one" in ncx)
            }
        }
        check(directory.list().orEmpty().isEmpty()); passed.add("accept-corpus-shape")
    }

    private fun hostileBooks() {
        val names = asset("boundary/cases.txt").bufferedReader().use { it.readLines() }
        check(names.isNotEmpty() && names.toSet().size == names.size)
        for (name in names) {
            val data = bytes("boundary/$name.epub"); val s = scopeOf(data)
            expectRejected(name) { EpubBoundary.prepare(EpubBoundary.Grant(s.profile,s),s,directory,{data
                .inputStream()}).use {} }
        }
    }

    private fun authorization() {
        var accessed = false
        expectRejected("cross-profile") { EpubBoundary.prepare(grant
            .copy(activeProfile="profile-b"),scope,directory,{accessed=true;good.inputStream()}).use {} }
        expectRejected("cross-document") { EpubBoundary.prepare(grant,scope
            .copy(document="other"),directory,{accessed=true;good.inputStream()}).use {} }
        check(!accessed)
        expectRejected("changed-edition") { EpubBoundary.prepare(EpubBoundary.Grant(stale
            .profile,stale),stale,directory,{good.inputStream()}).use {} }
        expectRejected("archive-byte-limit") {
            EpubBoundary.prepare(grant,scope,directory,{
                object : InputStream() {
                    private var left = 16*1024*1024+1
                    override fun read(): Int = if (left-- > 0) 65 else -1
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (left <= 0) return -1
                        val n=minOf(left,len); b.fill(65.toByte(),off,off+n); left-=n; return n
                    }
                }
            }).use {}
        }
    }

    private fun cancellation() {
        var cancelled = false
        try { EpubBoundary.prepare(grant,scope,directory,{good
            .inputStream()},{throw CancellationException("synthetic cancellation")}).use {} }
        catch (_: CancellationException) { cancelled=true }
        check(cancelled && directory.list().orEmpty().isEmpty()); passed.add("cancellation-cleanup")
        var checks=0
        var lateCancellation=false
        try {
            EpubBoundary.prepare(grant,scope,directory,{good.inputStream()},{
                checks++
                if (directory.list().orEmpty().any { it.startsWith("prepared-")
                    }) throw CancellationException("output cancellation")
            }).use {}
        } catch (_: CancellationException) { lateCancellation=true }
        check(lateCancellation && checks>1 && directory.list().orEmpty().isEmpty());
            passed.add("late-cancellation-cleanup")
    }

    private fun locators() {
        val spine = listOf("OPS/one.xhtml", "OPS/two.xhtml"); val payload =
            """{"href":"OPS/two.xhtml","type":"application/xhtml+xml"}"""
        val record = EpubBoundary.encodeLocator(scope,spine,spine.last(),payload)
        check(EpubBoundary.decodeLocator(record,grant,scope,spine) == (spine.last() to payload));
            passed.add("locator-roundtrip")
        expectRejected("locator-cross-profile") { EpubBoundary.decodeLocator(record,grant
            .copy(activeProfile="profile-b"),scope,spine) }
        expectRejected("locator-stale-edition") { EpubBoundary.decodeLocator(record,EpubBoundary.Grant(stale
            .profile,stale),stale,spine) }
        expectRejected("locator-pdf") { EpubBoundary.decodeLocator("pdf:v1:1",grant,scope,spine) }
        expectRejected("locator-unknown-spine") { EpubBoundary.decodeLocator(record,grant,scope,listOf(spine.first())) }
    }
}
