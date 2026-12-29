package com.example

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class XnowmeProvider2 : MainAPI() {
    override var mainUrl = "https://pornxnow.me"
    override var name = "Xnow"
    override var lang = "si"
    override val supportedTypes = setOf(TvType.Movie)
    override val hasMainPage = true

    override val mainPage = mainPageOf("$mainUrl/page/" to "Latest")

    // Reusable listing parser (Step 1 & 2)
    private fun Element.toResult(): SearchResponse? {
        val link = fixUrlNull(selectFirst("a.thumb")?.attr("href")) ?: return null
        val title = selectFirst("span.title")?.text() ?: return null
        return newMovieSearchResponse(title, link, TvType.Movie) {
            posterUrl = fixUrlNull(selectFirst("img.video-img")?.attr("data-src"))
        }
    }

    // Step 2: home page
    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = app.get(request.data + page).document
            .select("div.video-block").mapNotNull { it.toResult() }
        return newHomePageResponse(request.name, items)
    }

    // Step 1: search (param "s")
    override suspend fun search(query: String): List<SearchResponse> =
        app.get("$mainUrl/", params = mapOf("s" to query)).document
            .select("div.video-block").mapNotNull { it.toResult() }

    // Step 3: result page
    override suspend fun load(url: String): LoadResponse {
        val doc = app.get(url).document
        val title = doc.selectFirst("div.video-title h1")?.text()
            ?: doc.selectFirst("h1")?.text()
            ?: throw ErrorLoadingException("No title found")

        val poster = doc.selectFirst("meta[itemprop=thumbnailUrl]")?.attr("content")
        val plot = doc.selectFirst("meta[itemprop=description]")?.attr("content")
        val embed = doc.selectFirst("iframe")?.attr("src")

        return newMovieLoadResponse(title, url, TvType.Movie, embed ?: url) {
            posterUrl = fixUrlNull(poster)
            this.plot = plot
        }
    }

    // Step 4: load video links
    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        // data is the iframe embed URL (e.g. https://pxnw.xyz/e/u4fw84403s0d?...)
        // pxnw.xyz is a custom host — try built-in extractor first, then fallback
        val extracted = loadExtractor(data, referer = mainUrl, subtitleCallback, callback)
        if (extracted) return true

        // Fallback: fetch iframe page and try to find m3u8/mp4 directly
        val doc = app.get(data).document
        val video = doc.selectFirst("video source, video")?.attr("src")
            ?: Regex("""(https?://[^\s"']+\.(?:m3u8|mp4)[^\s"']*)""")
                .find(doc.html())?.value
        if (video != null) {
            callback(newExtractorLink(name, name, fixUrl(video), ExtractorLinkType.VIDEO) {
                this.referer = data
            })
            return true
        }
        return false
    }
}