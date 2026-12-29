package com.example

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class XnowmeProvider : MainAPI() {
    override var mainUrl = "https://pornxnow.me"
    override var name = "PornXnow"
    override var lang = "si"
    override val supportedTypes = setOf(TvType.Movie)
    override val hasMainPage = true
    override val mainPage = mainPageOf("$mainUrl/page/" to "Latest")

    private fun Element.toResult(): SearchResponse? {
        val link = fixUrlNull(selectFirst("a.thumb")?.attr("href")) ?: return null
        val title = selectFirst("span.title")?.text() ?: return null
        return newMovieSearchResponse(title, link, TvType.Movie) {
            posterUrl = fixUrlNull(selectFirst("img.video-img")?.attr("data-src"))
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = app.get(request.data + page).document
            .select("div.video-block").mapNotNull { it.toResult() }
        return newHomePageResponse(request.name, items)
    }

    override suspend fun search(query: String): List<SearchResponse> =
        app.get("$mainUrl/", params = mapOf("s" to query)).document
            .select("div.video-block").mapNotNull { it.toResult() }

    override suspend fun load(url: String): LoadResponse {
        val doc = app.get(url).document
        val title = doc.selectFirst("h1")?.text()
            ?: throw ErrorLoadingException("No title")
        return newMovieLoadResponse(title, url, TvType.Movie, url) {
            posterUrl = fixUrlNull(
                doc.selectFirst("meta[property=og:image]")?.attr("content")
                    ?: doc.selectFirst("meta[itemprop=thumbnailUrl]")?.attr("content")
            )
            plot = doc.selectFirst(".video-description .desc p")?.text()
                ?: doc.selectFirst("meta[name=description]")?.attr("content")
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val doc = app.get(data).document
        val iframe = fixUrlNull(
            doc.selectFirst("iframe")?.attr("src")
                ?: doc.selectFirst("meta[itemprop=embedUrl]")?.attr("content")
        ) ?: return false

        // pxnw.xyz is a  custom video host; try CloudStream's built-in extractor first
        // (it may not recognize pxnw.xyz — see "what you need to do" below)
        loadExtractor(iframe, data, subtitleCallback, callback)
        return true
    }
}