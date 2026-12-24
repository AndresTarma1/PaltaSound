package example.nucleus.innertube.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistPrivacyTest {
    @Test
    fun `parses known YouTube privacy values case-insensitively`() {
        assertEquals(PlaylistPrivacy.PUBLIC, PlaylistPrivacy.from("PUBLIC"))
        assertEquals(PlaylistPrivacy.PRIVATE, PlaylistPrivacy.from(" private "))
        assertEquals(PlaylistPrivacy.UNLISTED, PlaylistPrivacy.from("Unlisted"))
        assertEquals(PlaylistPrivacy.UNKNOWN, PlaylistPrivacy.from(null))
        assertEquals(PlaylistPrivacy.UNKNOWN, PlaylistPrivacy.from("SOMETHING_ELSE"))
    }

    @Test
    fun `only private is treated as private`() {
        assertTrue(PlaylistPrivacy.PRIVATE.isPrivate)
        assertFalse(PlaylistPrivacy.PUBLIC.isPrivate)
        assertFalse(PlaylistPrivacy.UNLISTED.isPrivate)
        assertFalse(PlaylistPrivacy.UNKNOWN.isPrivate)
    }
}
