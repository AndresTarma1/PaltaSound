package example.nucleus.innertube.models

/** Visibilidad de una playlist tal como la reporta YouTube Music. */
enum class PlaylistPrivacy {
    PUBLIC,
    PRIVATE,
    UNLISTED,
    UNKNOWN;

    val isPrivate: Boolean get() = this == PRIVATE

    companion object {
        fun from(raw: String?): PlaylistPrivacy = when (raw?.trim()?.uppercase()) {
            "PUBLIC" -> PUBLIC
            "PRIVATE" -> PRIVATE
            "UNLISTED" -> UNLISTED
            else -> UNKNOWN
        }
    }
}
