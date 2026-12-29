package com.example

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.nicehttp.requestCreator

class XnowmeProvider : MainAPI() {
    override var mainUrl = "https://pornxnow.me"
    override var name = "PornXnow"
    override var lang = "si"
    override val supportedTypes = setOf(TvType.Movie)
    override val hasMainPage = true
    // Sort option used by the site -> row title
    override val mainPage = mainPageOf(
        "latest" to "Latest",
        "most-viewed" to "Most Viewed",
        "popular" to "Popular",
        "longest" to "Longest",
        "random" to "Random"
    )

    private fun Element.toResult(): SearchResponse? {
        val link = fixUrlNull(selectFirst("a.thumb")?.attr("href")) ?: return null
        val title = selectFirst("span.title")?.text() ?: return null
        return newMovieSearchResponse(title, link, TvType.Movie) {
            posterUrl = fixUrlNull(selectFirst("img.video-img")?.attr("data-src"))
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val doc = app.get("$mainUrl/page/$page/", params = mapOf("filter" to request.data)).document
        val items = doc.select("div.video-block").mapNotNull { it.toResult() }.distinctBy { it.url }
        return newHomePageResponse(
            HomePageList(request.name, items, isHorizontalImages = true),
            hasNext = doc.selectFirst("[rel=next]") != null
        )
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
        val userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36"

        // Step 1: Get iframe URL from the video page
        val doc = app.get(data).document
        val iframeUrl = fixUrlNull(
            doc.selectFirst("meta[itemprop=embedUrl]")?.attr("content")?.ifBlank { null }
                ?: doc.selectFirst("iframe[src*=/e/]")?.attr("src")
                ?: doc.selectFirst("iframe[data-src*=/e/]")?.attr("data-src")
        ) ?: return false

        // Step 2: Extract the host and file code from the iframe URL
        val host = Regex("""^https?://[^/]+""").find(iframeUrl)?.value ?: return false
        val videoId = Regex("""/e/([A-Za-z0-9]+)""").find(iframeUrl)?.groupValues?.get(1)
            ?: return false

        // Step 3: Request the player page
        val response = app.post(
            "$host/dl",
            data = mapOf(
                "op" to "embed",
                "file_code" to videoId,
                "auto" to "1",
                "referer" to data
            ),
            headers = mapOf(
                "Referer" to iframeUrl,
                "Origin" to host,
                "User-Agent" to userAgent
            )
        ).text

        // Step 4: Find the video URL, unpacking the player script if it is packed
        val videoRegex = Regex("""https?://[^"'\s\\<>]+\.(?:m3u8|mp4)[^"'\s\\<>]*""")
        fun findVideo(text: String) = videoRegex.find(text.replace("\\/", "/"))?.value
        val videoUrl = findVideo(response)
            ?: findVideo(getAndUnpack(response))
            ?: return false

        val type = if (videoUrl.contains(".m3u8")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
        callback(newExtractorLink(name, name, videoUrl, type) {
            this.referer = "$host/"
            this.headers = mapOf("User-Agent" to userAgent)
            this.quality = Qualities.Unknown.value
        })
        return true
    }
}
