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
        // Step 1: Get iframe URL from the video page
        val doc = app.get(data).document
        val iframeUrl = doc.selectFirst("meta[itemprop=embedUrl]")?.attr("content")
            ?: doc.selectFirst("iframe")?.attr("src")
            ?: return false

        // Step 2: Extract the video ID from the iframe URL
        // iframeUrl looks like: https://pxnw.xyz/e/739mjk34i6gv?s1.pxnw.xyz/i/01/00000/739mjk34i6gv
        val videoId = Regex("""/e/([a-z0-9]+)""").find(iframeUrl)?.groupValues?.get(1)
            ?: return false

        // Step 3: POST to /dl with the form fields to get the actual video URL
        val dlUrl = "https://pxnw.xyz/dl"
        val response = app.post(
            dlUrl,
            data = mapOf(
                "op" to "embed",
                "file_code" to videoId,
                "auto" to "1",
                "referer" to data  // or iframeUrl; try both
            ),
            headers = mapOf(
                "Referer" to iframeUrl,
                "Origin" to "https://pxnw.xyz",
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36"
            )
        ).text

        // Step 4: Extract the .mp4 URL from the response
        val videoUrl = Regex("""https?://[^"'\s]+\.mp4[^"'\s]*""").find(response)?.value
            ?: return false

        callback(newExtractorLink(name, name, videoUrl, ExtractorLinkType.VIDEO) {
            this.headers = mapOf(
                "Accept-Language" to "en-GB,en-US;q=0.9,en;q=0.8",
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36"
            )
            this.quality = Qualities.Unknown.value
        })
        return true
    }
}