package example.nucleus.utils

import example.nucleus.innertube.models.AlbumItem
import example.nucleus.innertube.models.ArtistItem
import example.nucleus.innertube.models.YTItem

/**
 * Returns true if the thumbnail URL corresponds to a wide (16:9) image,
 * as opposed to a square album/artist cover.
 */
fun YTItem.isWideThumbnail(): Boolean {
    return !(this is ArtistItem || this is AlbumItem) && thumbnail?.let { url ->
        url.contains("ytimg.com/vi/") ||
                url.contains("hqdefault") ||
                url.contains("mqdefault") ||
                url.contains("maxresdefault") ||
                url.contains("sddefault")
    } == true
}

fun isWideThumbnail(url: String?) : Boolean{
    return url?.let { url ->
        url.contains("ytimg.com/vi/") ||
        url.contains("hqdefault") ||
        url.contains("mqdefault") ||
        url.contains("maxresdefault") ||
        url.contains("sddefault")
    }  == true
}

/**
 * Returns the correct aspect ratio for a YTItem thumbnail.
 * - Artists and albums → 1:1
 * - Songs / playlists with video thumbnails → 16:9
 */
fun YTItem.thumbnailAspectRatio(): Float = if (isWideThumbnail()) 16f / 9f else 1f

/**
 * Las miniaturas de video de i.ytimg.com/img.ytimg.com (/vi/<id>/hqdefault.jpg) no
 * admiten sufijos =wN-hN: devuelven 404. Hay que dejarlas tal cual.
 */
private fun String?.isYtImgVideoThumbnail(): Boolean {
    val url = this ?: return false
    return url.contains("i.ytimg.com/vi/") || url.contains("img.ytimg.com/vi/")
}

private val ytVideoThumbnailRegex =
    Regex("""^https?://(?:i|img)\.ytimg\.com/vi/([^/?#]+)/""", RegexOption.IGNORE_CASE)

/** Target decode size from which a YouTube video thumbnail deserves a high-res variant. */
const val YT_HIGH_RES_THUMBNAIL_MIN_PX = 512

fun ytVideoIdFromThumbnailUrl(url: String?): String? =
    url?.let { ytVideoThumbnailRegex.find(it)?.groupValues?.get(1) }

private fun ytVideoThumbnail(id: String, variant: String): String =
    "https://i.ytimg.com/vi/$id/$variant.jpg"

/**
 * Candidate URLs ordered from best available quality to the guaranteed fallback.
 * maxresdefault/hq720 are much sharper than hqdefault for video songs, but old
 * uploads can answer 404, so callers must retry the following candidates.
 */
fun thumbnailUrlCandidates(url: String?, targetSize: Int): List<String> {
    if (url.isNullOrBlank()) return emptyList()
    val videoId = ytVideoIdFromThumbnailUrl(url)
    if (videoId != null) {
        val variants = if (targetSize >= YT_HIGH_RES_THUMBNAIL_MIN_PX) {
            listOf("maxresdefault", "hq720", "sddefault", "hqdefault")
        } else {
            listOf("hqdefault")
        }
        return variants.map { ytVideoThumbnail(videoId, it) }.distinct()
    }
    return listOfNotNull(upscaleThumbnailUrl(url, targetSize), url).distinct()
}

/**
 * Resizes a YouTube thumbnail URL by appending/replacing width and height parameters.
 */
fun String?.resize(width: Int, height: Int): String? {
    if (this == null) return null
    if (isYtImgVideoThumbnail()) return this
    // =s1200 (portadas de playlist): sustituir, no apilar sufijos (=s1200=w544... → 400).
    if (Regex("=s\\d+").containsMatchIn(this)) {
        return this.replaceFirst(Regex("=s\\d+"), "=s$width")
    }
    return if (this.contains("=w") || this.contains("-w")) {
        this.replaceFirst(Regex("([=-])w\\d+"), "$1w$width")
            .replaceFirst(Regex("([=-])h\\d+"), "$1h$height")
    } else {
        "$this=w$width-h$height"
    }
}


/**
 * Upscales a YouTube thumbnail URL to a target size.
 * Handles `w226-h226`, `=w120-h120` and `=s120` formats.
 */
fun upscaleThumbnailUrl(url: String?, targetSize: Int): String? {
    if (url == null) return null
    val videoId = ytVideoIdFromThumbnailUrl(url)
    if (videoId != null) {
        val variant = if (targetSize >= YT_HIGH_RES_THUMBNAIL_MIN_PX) "maxresdefault" else "hqdefault"
        return ytVideoThumbnail(videoId, variant)
    }
    if (url.isYtImgVideoThumbnail()) return url
    return url
        .replace(Regex("w\\d+-h\\d+"), "w${targetSize}-h${targetSize}")
        .replace(Regex("=w\\d+-h\\d+"), "=w${targetSize}-h${targetSize}")
        .replace(Regex("=s\\d+"), "=s${targetSize}")
}
