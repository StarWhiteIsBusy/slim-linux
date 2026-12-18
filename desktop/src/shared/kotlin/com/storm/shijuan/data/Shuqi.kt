package com.storm.shijuan.data

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

internal object Shuqi {
    const val ID = "shuqi"
    private const val BASE = "https://www.shuqi.com"

    val source = Source(
        id = ID,
        name = "书旗小说",
        group = "正版",
        base = BASE,
        note = "阿里文学官方书库；覆盖经典及现代网文，公开免费章节可直接在拾卷阅读。",
        status = "verified",
        enabledByDefault = true,
        probeKeyword = "斗罗大陆",
    )

    private data class ChapterMeta(
        val isFree: Boolean,
        val contentUrl: String,
    )

    private val chapterMetaCache = ConcurrentHashMap<String, ChapterMeta>()
    private val bookPathRegex = Regex("""/book/(\d+)\.html""")
    private val bidQueryRegex = Regex("""[?&]bid=(\d+)""")
    private val cidQueryRegex = Regex("""[?&]cid=(\d+)""")
    private val freePrefixRegex = Regex(""""freeContUrlPrefix"\s*:\s*"([^"]+)"""")

    private fun extractBookId(url: String): String? =
        bookPathRegex.find(url)?.groupValues?.getOrNull(1)
            ?: bidQueryRegex.find(url)?.groupValues?.getOrNull(1)

    private fun extractChapterId(url: String): String? =
        cidQueryRegex.find(url)?.groupValues?.getOrNull(1)

    private fun absCover(raw: String): String {
        val t = raw.trim()
        return when {
            t.isBlank() -> ""
            t.startsWith("//") -> "https:$t"
            t.startsWith("http://") -> "https://${t.removePrefix("http://")}"
            t.startsWith("http") -> t
            else -> Rules.absUrl(BASE, t)
        }
    }

    internal fun decodeContent(encoded: String): String {
        if (encoded.isBlank()) return ""
        val rot = buildString(encoded.length) {
            for (ch in encoded) {
                when (ch) {
                    in 'a'..'m', in 'A'..'M' -> append((ch.code + 13).toChar())
                    in 'n'..'z', in 'N'..'Z' -> append((ch.code - 13).toChar())
                    else -> append(ch)
                }
            }
        }
        val bytes = runCatching {
            java.util.Base64.getDecoder().decode(rot)
        }.getOrElse {
            android.util.Base64.decode(rot, android.util.Base64.DEFAULT)
        }
        return String(bytes, Charsets.UTF_8)
    }

    fun search(key: String, tag: Any? = null): SourceResult {
        val t0 = System.currentTimeMillis()
        val encoded = runCatching { URLEncoder.encode(key.trim(), "UTF-8") }.getOrDefault(key.trim())
        val searchUrl = "$BASE/search?keyword=$encoded"
        val resp = Net.get(searchUrl, charset = "utf-8", referer = "$BASE/", fast = true, tag = tag)
        val ms = System.currentTimeMillis() - t0
        if (!resp.ok) {
            return SourceResult(ID, source.name, false, emptyList(), resp.error.ifBlank { "请求失败" }, ms, SourceStatus.SITE_ERROR, resp.code)
        }
        val books = parseSearchHtml(resp.body)
        return if (books.isNotEmpty()) {
            SourceResult(ID, source.name, true, books, "", ms, SourceStatus.NORMAL, 200)
        } else {
            SourceResult(ID, source.name, false, emptyList(), "书旗未搜到这本书", ms, SourceStatus.RULE_INVALID, 200)
        }
    }

    internal fun parseSearchHtml(html: String): List<Book> {
        val doc = Rules.parse(html)
        val out = ArrayList<Book>()
        val seen = HashSet<String>()

        // 1) 精确匹配置顶卡片 (div.matchbook)
        val matchBox = doc.selectFirst("div.matchbook")
        if (matchBox != null) {
            val link = matchBox.selectFirst("a.bname") ?: matchBox.selectFirst("a.cover")
            val href = link?.attr("href").orEmpty().trim()
            val bid = extractBookId(href)
            val title = (matchBox.selectFirst("a.bname")?.text() ?: "").replace(Regex("\\s+"), " ").trim()
            if (bid != null && title.isNotBlank() && seen.add(bid)) {
                val author = matchBox.selectFirst(".bauthor")?.text().orEmpty()
                    .replaceFirst(Regex("^作\\s*者[:：]?\\s*"), "").trim()
                val cover = absCover(matchBox.selectFirst("a.cover img")?.attr("src").orEmpty())
                val intro = matchBox.selectFirst("p.bookDesc")?.text().orEmpty().replace(Regex("\\s+"), " ").trim()
                val tags = matchBox.select(".tag span.tag").joinToString(" · ") { it.text().trim() }
                val meta = matchBox.select("ul.lastchapter li").map { it.text().trim() }.filter { it.isNotBlank() }
                val kind = tags.ifBlank { meta.firstOrNull().orEmpty() }
                val wordCount = meta.firstOrNull { it.contains("字") }.orEmpty()
                val latest = meta.lastOrNull { it.contains("更新") || it.contains("完结") || it.contains("连载") }.orEmpty()
                out.add(
                    Book(
                        name = title,
                        author = author,
                        cover = cover,
                        intro = intro.take(400),
                        latest = latest,
                        url = "$BASE/book/$bid.html",
                        sourceId = ID,
                        sourceName = source.name,
                        kind = kind,
                        wordCount = wordCount,
                    )
                )
            }
        }

        // 2) 常规搜索结果列表 (ul.page-width > li)
        for (li in doc.select("ul.page-width > li")) {
            val titleEl = li.selectFirst("a.ellipsis") ?: continue
            val href = titleEl.attr("href").trim()
            val bid = extractBookId(href) ?: continue
            if (!seen.add(bid)) continue
            val title = titleEl.text().replace(Regex("\\s+"), " ").trim()
            if (title.isBlank()) continue
            val cover = absCover(li.selectFirst("a.book-cover img")?.attr("src").orEmpty())
            val author = li.selectFirst("p.book-autor a")?.text().orEmpty()
                .replaceFirst(Regex("^作\\s*者[:：]?\\s*"), "").trim()
            val kind = li.selectFirst("div.category")?.text().orEmpty().trim()
            val intro = li.selectFirst("p.book-newc")?.text().orEmpty().replace(Regex("\\s+"), " ").trim()
            out.add(
                Book(
                    name = title,
                    author = author,
                    cover = cover,
                    intro = intro.take(400),
                    url = "$BASE/book/$bid.html",
                    sourceId = ID,
                    sourceName = source.name,
                    kind = kind,
                )
            )
        }
        return out
    }

    fun detail(book: Book): Book {
        val bid = extractBookId(book.url) ?: return book
        val url = "$BASE/book/$bid.html"
        val resp = Net.get(url, charset = "utf-8", referer = "$BASE/", useCache = true)
        if (!resp.ok) return book
        val doc = Rules.parse(resp.body)
        val name = doc.selectFirst(".view-book-info .bname")?.text()?.trim().orEmpty().ifBlank { book.name }
        val author = doc.selectFirst(".view-book-info .bauthor a")?.text()?.trim()
            ?.replaceFirst(Regex("^作\\s*者[:：]?\\s*"), "").orEmpty().ifBlank { book.author }
        val cover = absCover(doc.selectFirst("img.cover")?.attr("src").orEmpty()).ifBlank { book.cover }
        val intro = (doc.selectFirst(".js-showDesc")?.attr("data-text").orEmpty()
            .ifBlank { doc.selectFirst(".js-descContent")?.text().orEmpty() })
            .replace(Regex("\\s+"), " ").trim().ifBlank { book.intro }
        val tags = doc.select(".view-book-info .tags li a").joinToString(" · ") { it.text().trim() }
        val meta = doc.select(".view-book-info .lastchapter li").map { it.text().trim() }.filter { it.isNotBlank() }
        return book.copy(
            name = name,
            author = author,
            cover = cover,
            intro = intro.take(400),
            url = url,
            kind = tags.ifBlank { meta.firstOrNull().orEmpty().ifBlank { book.kind } },
            wordCount = meta.firstOrNull { it.contains("字") }.orEmpty().ifBlank { book.wordCount },
            latest = meta.lastOrNull().orEmpty().ifBlank { book.latest },
        )
    }

    fun toc(book: Book): Result<Toc> = runCatching {
        val bid = requireNotNull(extractBookId(book.url)) { "书旗书籍链接无效" }
        val readerResp = Net.get("$BASE/reader?bid=$bid", charset = "utf-8", referer = "$BASE/book/$bid.html", useCache = false)
        if (readerResp.ok) {
            val parsed = parseReaderTocAndCache(bid, readerResp.body)
            if (parsed.isNotEmpty()) return@runCatching Toc(parsed)
        }
        val catResp = Net.get("$BASE/chapter?bid=$bid", charset = "utf-8", referer = "$BASE/book/$bid.html", useCache = true)
        check(catResp.ok) { catResp.error.ifBlank { "书旗目录请求失败" } }
        val fallback = parseChapterPageFallback(bid, catResp.body)
        check(fallback.isNotEmpty()) { "书旗未返回目录章节" }
        Toc(fallback)
    }

    private fun extractJsonArraySlice(source: String, key: String): JSONArray? {
        val kIdx = source.indexOf("\"$key\"")
        if (kIdx < 0) return null
        val arrStart = source.indexOf('[', kIdx)
        if (arrStart < 0) return null
        var depth = 0
        var inStr = false
        var escaped = false
        for (i in arrStart until source.length) {
            val ch = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inStr) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inStr = !inStr
                continue
            }
            if (inStr) continue
            if (ch == '[') depth++
            else if (ch == ']') {
                depth--
                if (depth == 0) {
                    return runCatching { JSONArray(source.substring(arrStart, i + 1)) }.getOrNull()
                }
            }
        }
        return null
    }

    private fun parseReaderTocAndCache(bid: String, rawHtml: String): List<Chapter> {
        val unescaped = Parser.unescapeEntities(rawHtml, false)
        val freePrefix = freePrefixRegex.find(unescaped)?.groupValues?.getOrNull(1).orEmpty()
        val volumes = extractJsonArraySlice(unescaped, "chapterList") ?: return emptyList()
        if (chapterMetaCache.size > 12_000) chapterMetaCache.clear()

        val chapters = ArrayList<Chapter>()
        for (vi in 0 until volumes.length()) {
            val volObj = volumes.optJSONObject(vi) ?: continue
            val volName = volObj.optString("volumeName").trim()
            val list = volObj.optJSONArray("volumeList") ?: continue
            for (ci in 0 until list.length()) {
                val c = list.optJSONObject(ci) ?: continue
                val cid = c.optString("chapterId").trim()
                if (cid.isBlank()) continue
                val cname = c.optString("chapterName").replace(Regex("\\s+"), " ").trim()
                    .ifBlank { "第${chapters.size + 1}章" }
                val payStatus = c.optString("payStatus").trim()
                val suffix = c.optString("contUrlSuffix").trim()
                val isFree = payStatus == "0" && freePrefix.isNotBlank() &&
                    suffix.isNotBlank() && !suffix.contains("reqEncryptType=1")
                val fullContentUrl = if (isFree) freePrefix + suffix else ""
                chapterMetaCache["$bid:$cid"] = ChapterMeta(isFree = isFree, contentUrl = fullContentUrl)
                chapters.add(
                    Chapter(
                        name = cname,
                        url = "$BASE/reader?bid=$bid&cid=$cid",
                        index = chapters.size,
                        volume = volName,
                    )
                )
            }
        }
        return chapters
    }

    private fun parseChapterPageFallback(bid: String, html: String): List<Chapter> {
        val doc = Rules.parse(html)
        val out = ArrayList<Chapter>()
        val seen = HashSet<String>()
        for (a in doc.select("a[href*='/reader?']")) {
            val href = a.attr("href").trim()
            val cid = extractChapterId(href) ?: continue
            if (!seen.add(cid)) continue
            val title = a.text().replace(Regex("\\s+"), " ").trim().ifBlank { "第${out.size + 1}章" }
            out.add(Chapter(name = title, url = "$BASE/reader?bid=$bid&cid=$cid", index = out.size))
        }
        return out
    }

    fun fetchChapter(chapter: Chapter, tag: Any? = null): Result<Content> = runCatching {
        val bid = extractBookId(chapter.url) ?: error("书旗章节链接无效")
        val cid = extractChapterId(chapter.url) ?: error("书旗章节编号缺失")
        var meta = chapterMetaCache["$bid:$cid"]
        if (meta == null) {
            val readerResp = Net.get("$BASE/reader?bid=$bid&cid=$cid", charset = "utf-8", referer = "$BASE/book/$bid.html", useCache = false, tag = tag)
            check(readerResp.ok) { readerResp.error.ifBlank { "书旗正文页请求失败" } }
            parseReaderTocAndCache(bid, readerResp.body)
            meta = chapterMetaCache["$bid:$cid"]
        }
        if (meta == null || !meta.isFree || meta.contentUrl.isBlank()) {
            error("该章为书旗付费章节，请前往书旗小说订阅阅读")
        }
        val resp = Net.get(meta.contentUrl, charset = "utf-8", referer = "$BASE/", useCache = false, tag = tag)
        check(resp.ok) { resp.error.ifBlank { "书旗章节接口请求失败" } }
        val json = runCatching { JSONObject(resp.body) }.getOrNull()
            ?: error("书旗章节响应解析失败")
        val encoded = json.optString("ChapterContent")
        check(encoded.isNotBlank() && encoded != "null") { "该章为书旗付费章节，请前往书旗小说订阅阅读" }
        val decodedHtml = decodeContent(encoded)
        val cleanText = Rules.htmlToParagraphs(decodedHtml, BASE)
        check(cleanText.isNotBlank()) { "书旗章节正文为空" }
        Content(title = chapter.name, text = cleanText, html = decodedHtml)
    }
}
