package id.vern.zetagram.core.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileExtrasTest {
    @Test
    fun parseCountsPhoneAndBadges() {
        val extra = ProfileExtras.parse(
            """{"members":12,"online":3,"common":4,"phone":"+1","bot":true,"verified":true,"scam":false,"premium":true}""",
        )
        assertEquals(12, extra.membersCount)
        assertEquals(3, extra.onlineCount)
        assertEquals(4, extra.commonChatsCount)
        assertEquals("+1", extra.phone)
        assertTrue(extra.isBot)
        assertTrue(extra.isVerified)
        assertFalse(extra.isScam)
        assertTrue(extra.isPremium)
    }

    @Test
    fun parseEmpty() {
        val extra = ProfileExtras.parse(null)
        assertEquals(null, extra.membersCount)
        assertFalse(extra.isBot)
    }

    @Test
    fun explicitNullAndAbsentOptionalFieldsBehaveTheSame() {
        assertEquals(null, ProfileExtras.parse("""{"phone":null}""").phone)
        assertEquals(null, ProfileExtras.parse("""{"members":1}""").phone)
        assertEquals(null, ProfileExtras.parse("""{"phone":""}""").phone)
        assertEquals(null, ProfileExtras.parse("""{"participants":null}""").canViewParticipants)
        assertEquals(null, ProfileExtras.parse("""{"members":1}""").canViewParticipants)
        assertEquals(true, ProfileExtras.parse("""{"participants":true}""").canViewParticipants)
        assertEquals(false, ProfileExtras.parse("""{"participants":false}""").canViewParticipants)
    }

    @Test
    fun parsesCompleteAccessSnapshotAndRejectsPartialSnapshot() {
        val access = ProfileExtras.parse(
            """{"access":{"left":false,"view":true,"plain":true,"photos":false,"polls":true,"forward":true,"delete_others":false,"manage_topics":true}}""",
        ).chatAccess
        assertEquals(
            ChatAccess(
                left = false,
                canView = true,
                canSendPlain = true,
                canSendPhotos = false,
                canSendPolls = true,
                canForward = true,
                canDeleteOthers = false,
                canManageTopics = true,
            ),
            access,
        )
        assertEquals(
            null,
            ProfileExtras.parse("""{"access":{"left":false,"view":true}}""").chatAccess
        )
    }

    @Test
    fun serializeRoundtripsFullProfile() {
        val extra = ProfileExtra(
            phone = "+1",
            membersCount = 12,
            isBot = true,
            isPremium = true,
        )
        val parsed = ProfileExtras.parse(ProfileExtras.serialize(extra))
        assertEquals("+1", parsed.phone)
        assertEquals(12, parsed.membersCount)
        assertTrue(parsed.isBot)
        assertTrue(parsed.isPremium)
        assertFalse(parsed.isVerified)
    }

    @Test
    fun serializePreservesSparseNamesAndOrder() {
        assertEquals(
            """{"phone":"+1","members":12,"online":3,"common":4,"bot":true,"verified":true,"scam":true,"premium":true,"emoji":9223372036854775807,"participants":false,"blocked":true}""",
            ProfileExtras.serialize(
                ProfileExtra(
                    phone = "+1",
                    membersCount = 12,
                    onlineCount = 3,
                    commonChatsCount = 4,
                    isBot = true,
                    isVerified = true,
                    isScam = true,
                    isPremium = true,
                    emojiStatusDocumentId = Long.MAX_VALUE,
                    canViewParticipants = false,
                    blockedByMe = true,
                ),
            ),
        )
        assertEquals(
            """{"emoji":0,"participants":true}""",
            ProfileExtras.serialize(ProfileExtra(emojiStatusDocumentId = 0, canViewParticipants = true)),
        )
    }

    @Test
    fun serializeReturnsNullForEmptyValuesAndNeverEmitsAccess() {
        val access = ChatAccess(false, true, true, false, true, true, false, true)
        for (extra in listOf(
            ProfileExtra(),
            ProfileExtra(phone = " \t", membersCount = 0, onlineCount = -1, commonChatsCount = 0),
            ProfileExtra(chatAccess = access),
        )) {
            assertEquals(null, ProfileExtras.serialize(extra))
        }
        assertEquals("""{"bot":true}""", ProfileExtras.serialize(ProfileExtra(isBot = true, chatAccess = access)))
    }

    @Test
    fun phoneEscapesJsonControlsAndRoundtrips() {
        val extra = ProfileExtra(phone = "quote\" slash\\ /\n\r\t\b\u000C\u0001 },{ 😀")
        val encoded = ProfileExtras.serialize(extra)
        assertEquals("""{"phone":"quote\" slash\\ /\n\r\t\b\f\u0001 },{ 😀"}""", encoded)
        assertEquals(extra, ProfileExtras.parse(encoded))
    }

    @Test
    fun parseToleratesUnknownAndWrongTypedFieldsIndependently() {
        assertEquals(
            ProfileExtra(onlineCount = 3, isPremium = true, canViewParticipants = false),
            ProfileExtras.parse(
                """{"phone":123,"members":"12","online":3,"common":2147483648,"bot":"true","verified":[],"scam":{},"premium":true,"emoji":"99","participants":false,"blocked":1,"access":{"left":false},"future":{"bot":true}}""",
            ),
        )
        assertEquals(
            ProfileExtra(membersCount = 12, onlineCount = 2, emojiStatusDocumentId = Long.MIN_VALUE),
            ProfileExtras.parse("""{"members":12.5,"online":2.9,"common":-1,"emoji":-9223372036854775808}"""),
        )
        assertEquals(
            null,
            ProfileExtras.parse(
                """{"access":{"left":false,"view":true,"plain":true,"photos":false,"polls":true,"forward":true,"delete_others":false,"manage_topics":"true"}}""",
            ).chatAccess,
        )
    }

    @Test
    fun parseInvalidOrNonObjectJsonReturnsDefaults() {
        for (raw in listOf(null, "", " \n", "null", "[]", "true", "{", "{\"phone\":", "{} trailing")) {
            assertEquals(ProfileExtra(), ProfileExtras.parse(raw))
        }
    }

    @Test
    fun parseNamePartsFromNativeAccessAndCachedTopLevel() {
        val native = ProfileExtras.parse(
            """{"access":{"first_name":"Vern","last_name":"Warsono"}}""",
        )
        assertEquals("Vern", native.firstName)
        assertEquals("Warsono", native.lastName)
        val cached = ProfileExtras.parse("""{"first_name":"Vern","last_name":""}""")
        assertEquals("Vern", cached.firstName)
        assertEquals("", cached.lastName)
    }

    @Test
    fun namePartsDistinguishKnownEmptyFromUnknown() {
        val knownEmpty = ProfileExtras.parse(
            """{"access":{"first_name":null,"last_name":null}}""",
        )
        assertEquals("", knownEmpty.firstName)
        assertEquals("", knownEmpty.lastName)
        val unknown = ProfileExtras.parse("""{"access":{"left":false}}""")
        assertEquals(null, unknown.firstName)
        assertEquals(null, unknown.lastName)
        assertEquals(null, ProfileExtras.parse("""{"members":1}""").firstName)
    }

    @Test
    fun namePartsRoundtripThroughSerializeIncludingKnownEmpty() {
        val extra = ProfileExtra(firstName = "Vern", lastName = "")
        assertEquals(extra, ProfileExtras.parse(ProfileExtras.serialize(extra)))
        assertEquals(
            ProfileExtra(firstName = "", lastName = ""),
            ProfileExtras.parse(
                ProfileExtras.serialize(ProfileExtra(firstName = "", lastName = "")),
            ),
        )
    }

    @Test
    fun mergeFullKnownEmptyNameClearsStaleCacheAndUnknownKeepsIt() {
        val prior = ProfileExtra(firstName = "Old", lastName = "Name")
        val cleared = ProfileExtras.mergeFull(prior, ProfileExtra(firstName = "", lastName = ""))
        assertEquals("", cleared.firstName)
        assertEquals("", cleared.lastName)
        val kept = ProfileExtras.mergeFull(prior, ProfileExtra())
        assertEquals("Old", kept.firstName)
        assertEquals("Name", kept.lastName)
    }

    @Test
    fun mergeFullKeepsPriorPhoneAndAppliesIncomingPremium() {
        val merged = ProfileExtras.mergeFull(
            ProfileExtra(phone = "+1", isPremium = true, membersCount = 9),
            ProfileExtra(isPremium = false, membersCount = 10),
        )
        assertEquals("+1", merged.phone)
        assertEquals(10, merged.membersCount)
        assertFalse(merged.isPremium)
    }
}
