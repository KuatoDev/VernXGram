package id.vern.zetagram.core.common.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import id.vern.zetagram.core.models.NotifySettings
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.core.models.PushTokenType

class PushPayloadTest {
    @Test
    fun liveMessageRetainsValidForumTopic() {
        val payload = liveMessagePayload(
            -5L, 10, false, "hello", null, "Ada", 42L, "Group", PushChannelKind.Group, topicId = 7,
        )!!
        assertEquals(7, payload.topicId)
        val withoutTopic = liveMessagePayload(
            -5L, 10, false, "hello", null, "Ada", 42L, "Group", PushChannelKind.Group, topicId = 0,
        )!!
        assertEquals(null, withoutTopic.topicId)
    }

    @Test
    fun liveGroupMessageKeepsSenderAndConversationSeparate() {
        val payload = liveMessagePayload(
            -5L, 10, false, "hello", null, "Ada", 42L, "Group", PushChannelKind.Group,
        )!!
        val style = conversationStyle(payload, false, 0L, 10_000L)
        assertEquals("Group", style.conversationTitle)
        assertEquals("Ada", style.messageSenderName)
        assertEquals("peer:42", style.messagePersonKey)
        assertEquals("hello", payload.body)
    }

    @Test
    fun phoneCallRequestCarriesCallId() {
        val payload = parsePushPayload(
            "{\"loc_key\":\"PHONE_CALL_REQUEST\",\"loc_args\":[\"Ada\"]," +
                "\"custom\":{\"from_id\":7,\"call_id\":\"9001\"}}",
        )
        assertEquals(9001L, payload.callId)
        assertEquals(7L, payload.chatId)
        val noCall = parsePushPayload(
            "{\"loc_key\":\"MESSAGE_TEXT\",\"custom\":{\"from_id\":7}}",
        )
        assertEquals(null, noCall.callId)
    }

    @Test
    fun tokenTypesMatchTelegramDocs() {
        assertEquals(2, PushTokenType.Fcm.code)
        assertEquals(4, PushTokenType.Simple.code)
        assertEquals(10, PushTokenType.WebPush.code)
    }

    @Test
    fun webPushJsonUsesType10AndFallsBackToSimplePush() {
        val (webType, webToken) = webPushRegistration(
            "https://push.example/ep",
            "p256",
            "auth",
        )
        assertEquals(PushTokenType.WebPush, webType)
        assertEquals(10, webType.code)
        assertTrue(webToken.contains("\"endpoint\":\"https://push.example/ep\""))
        assertTrue(webToken.contains("\"p256dh\":\"p256\""))
        assertTrue(webToken.contains("\"auth\":\"auth\""))
        val (simpleType, simpleToken) = webPushRegistration("https://push.example/ep", null, null)
        assertEquals(PushTokenType.Simple, simpleType)
        assertEquals(4, simpleType.code)
        assertEquals("https://push.example/ep", simpleToken)
        val (blankType, blankToken) = webPushRegistration("https://push.example/ep", "", "auth")
        assertEquals(PushTokenType.Simple, blankType)
        assertEquals("https://push.example/ep", blankToken)
        val (_, escaped) = webPushRegistration("https://push.example/a\"b", "p\\256", "a uth")
        assertTrue(escaped.contains("\"endpoint\":\"https://push.example/a\\\"b\""))
        assertTrue(escaped.contains("\"p256dh\":\"p\\\\256\""))
    }

    @Test
    fun autoOnGmsUsesFcmButForceUnifiedPushDoesNot() {
        val auto = planPushProvider(
            requested = PushProviderMode.Auto,
            playServices = true,
            firebaseConfigured = true,
            unifiedPushAvailable = true,
        )
        assertEquals(PushProviderMode.Auto, auto.mode)
        assertEquals(PushTransport.Fcm, auto.register)

        val noFirebase = planPushProvider(
            requested = PushProviderMode.Auto,
            playServices = true,
            firebaseConfigured = false,
            unifiedPushAvailable = true,
        )
        assertEquals(PushTransport.UnifiedPush, noFirebase.register)

        val forced = planPushProvider(
            requested = PushProviderMode.ForceUnifiedPush,
            playServices = true,
            firebaseConfigured = true,
            unifiedPushAvailable = false,
        )
        assertEquals(PushProviderMode.ForceUnifiedPush, forced.mode)
        assertEquals(PushTransport.UnifiedPush, forced.register)

        val noPlay = planPushProvider(
            requested = PushProviderMode.ForceFcm,
            playServices = false,
            firebaseConfigured = false,
            unifiedPushAvailable = true,
        )
        assertEquals(PushProviderMode.Auto, noPlay.mode)
        assertEquals(PushTransport.UnifiedPush, noPlay.register)
        assertEquals(PLAY_SERVICES_UNAVAILABLE, noPlay.status)
        assertFalse(acceptsUnifiedPushEndpoint(PushProviderMode.ForceFcm, PushTransport.Fcm))
        assertFalse(acceptsUnifiedPushEndpoint(PushProviderMode.Off, null))
        assertTrue(acceptsUnifiedPushEndpoint(PushProviderMode.ForceUnifiedPush, PushTransport.UnifiedPush))
        assertFalse(acceptsFcmToken(PushTransport.UnifiedPush))
        assertFalse(acceptsFcmToken(null))
        assertTrue(acceptsFcmToken(PushTransport.Fcm))

        val nowhere = planPushProvider(
            requested = PushProviderMode.Auto,
            playServices = false,
            firebaseConfigured = false,
            unifiedPushAvailable = false,
        )
        assertEquals(null, nowhere.register)
        assertEquals(NO_PUSH_STATUS, nowhere.status)

        val off = planPushProvider(
            requested = PushProviderMode.Off,
            playServices = true,
            firebaseConfigured = true,
            unifiedPushAvailable = true,
        )
        assertEquals(PushProviderMode.Off, off.mode)
        assertEquals(null, off.register)
        assertEquals(PushProviderMode.Auto, PushProviderMode.fromStored(null))
        assertEquals(PushProviderMode.Auto, PushProviderMode.fromStored("nope"))
    }

    @Test
    fun fcmTokenFailureNamesTheCauseAndClassifiesTransientErrors() {
        val unavailable = java.io.IOException("SERVICE_NOT_AVAILABLE")
        assertTrue(isTransientFcmTokenError(unavailable))
        // Installations classification uses the normalized Status enum
        // name, not message text: UNAVAILABLE and TOO_MANY_REQUESTS are
        // the refusals silence can clear, BAD_CONFIG is not, even when
        // its message sounds transient.
        val installationsUnavailable = FcmInstallationsException(
            "UNAVAILABLE",
            "Firebase Installations Service is unavailable. Please try again later.",
        )
        assertTrue(isTransientFcmTokenError(installationsUnavailable))
        assertTrue(
            isTransientFcmTokenError(RuntimeException("wrap", installationsUnavailable)),
        )
        assertEquals("UNAVAILABLE", fcmInstallationsStatus(installationsUnavailable))
        assertFalse(isFirebaseInstallationsAuthError(installationsUnavailable))
        assertTrue(
            isTransientFcmTokenError(
                FcmInstallationsException("TOO_MANY_REQUESTS", "too many requests"),
            ),
        )
        val badConfig = FcmInstallationsException(
            "BAD_CONFIG",
            "Firebase Installations Service is unavailable. Please try again later.",
        )
        assertFalse(isTransientFcmTokenError(badConfig))
        assertEquals("BAD_CONFIG", fcmInstallationsStatus(badConfig))
        // The Installations status is checked before the FIS_AUTH_ERROR
        // marker: BAD_CONFIG wrapped in the marker is not transient,
        // while UNAVAILABLE wrapped in it is.
        assertFalse(
            isTransientFcmTokenError(java.io.IOException("FIS_AUTH_ERROR", badConfig)),
        )
        assertTrue(
            isTransientFcmTokenError(
                java.io.IOException("FIS_AUTH_ERROR", installationsUnavailable),
            ),
        )
        // Final status is the pure error log: the whole throwable chain
        // exactly, never an obfuscated class name, no sentence added.
        val resetFailure = java.io.IOException(
            "FIS_AUTH_ERROR installation reset failed: " +
                "delete Firebase installation failed",
            installationsUnavailable,
        )
        assertEquals(
            "IOException: FIS_AUTH_ERROR installation " +
                "reset failed: delete Firebase installation failed " +
                "<- FirebaseInstallationsException(UNAVAILABLE): Firebase " +
                "Installations Service is unavailable. Please try again later.",
            fcmTokenFailureStatus(resetFailure),
        )
        // The wrapper keeps the Installations cause and the FIS_AUTH_ERROR
        // diagnosis, and suppressed non-Installations step failures (a
        // delete token timeout) also reach the final status.
        assertTrue(resetFailure.cause === installationsUnavailable)
        assertTrue(isFirebaseInstallationsAuthError(resetFailure))
        val withSuppressedTimeout = java.io.IOException(
            "FIS_AUTH_ERROR installation reset failed: " +
                "delete Firebase installation failed; delete FCM token failed",
            installationsUnavailable,
        )
        withSuppressedTimeout.addSuppressed(
            java.util.concurrent.TimeoutException(
                "delete FCM token did not complete within 15000ms",
            ),
        )
        val suppressedStatus = fcmTokenFailureStatus(withSuppressedTimeout)
        assertTrue(suppressedStatus.contains("FirebaseInstallationsException(UNAVAILABLE)"))
        assertTrue(
            suppressedStatus.contains(
                "TimeoutException: delete FCM token did not complete within 15000ms",
            ),
        )
        // FIS_AUTH_ERROR is transient for the pause and triggers no
        // auth-token refresh; abandoning the local entry has its own
        // gate, tested below. A plain IOException proves nothing
        // transient.
        assertTrue(isTransientFcmTokenError(RuntimeException("wrap", java.io.IOException("FIS_AUTH_ERROR"))))
        assertFalse(isTransientFcmTokenError(java.io.IOException("FCM returned an empty token")))
        assertTrue(isTransientFcmTokenError(java.util.concurrent.TimeoutException("hung")))
        assertFalse(isTransientFcmTokenError(IllegalStateException("FirebaseApp is not initialized")))
        assertEquals(
            "Meminta token FCM (percobaan 2/4)",
            fcmTokenAttemptStatus(2, 4),
        )
        assertEquals(
            "IOException: SERVICE_NOT_AVAILABLE",
            fcmTokenAttemptStatus(2, 4, unavailable),
        )
        assertEquals(
            "IOException: SERVICE_NOT_AVAILABLE",
            fcmTokenFailureStatus(unavailable),
        )
        // The whole chain exactly, wrapper included, nothing added.
        assertEquals(
            "RuntimeException: wrap <- IOException: FIS_AUTH_ERROR",
            fcmTokenFailureStatus(RuntimeException("wrap", java.io.IOException("FIS_AUTH_ERROR"))),
        )
        // The chain Firebase actually throws for a rejected installation,
        // exactly as thrown.
        val fisChain = java.util.concurrent.ExecutionException(
            java.io.IOException("FIS_AUTH_ERROR"),
        )
        assertEquals(
            "ExecutionException: java.io.IOException: FIS_AUTH_ERROR " +
                "<- IOException: FIS_AUTH_ERROR",
            fcmTokenFailureStatus(fisChain),
        )
        // The recorded pure log rethrown inside the pause shows itself
        // exactly, without a second wrapper.
        assertEquals(
            fcmTokenFailureStatus(fisChain),
            fcmTokenFailureStatus(
                java.io.IOException(fcmTokenFailureStatus(fisChain)),
            ),
        )
        assertTrue(isFcmErrorLog(fcmTokenFailureStatus(fisChain)))
        assertFalse(isFcmErrorLog("Meminta token FCM"))
        assertFalse(isFcmErrorLog("push registration failed: IOException: x"))
        assertEquals(
            fcmTokenFailureStatus(fisChain),
            fcmErrorLog(fcmTokenFailureStatus(fisChain)),
        )
        // A status recorded before the pure log shows the whole chain
        // recorded inside it, wrapper included, with only the added
        // sentences around it removed; nothing is synthesized.
        val fisLog = fcmTokenFailureStatus(fisChain)
        assertEquals(
            fisLog,
            fcmErrorLog(
                "Token FCM belum bisa didapat: $fisLog " +
                    "(Firebase tidak memberikan status Installations " +
                    "di belakang FIS_AUTH_ERROR ini)",
            ),
        )
        assertEquals(
            fisLog,
            fcmErrorLog(
                "Token FCM belum bisa didapat: $fisLog " +
                    "(status Firebase Installations di belakangnya: " +
                    "UNAVAILABLE)",
            ),
        )
        assertEquals(
            fisLog,
            fcmErrorLog("Permintaan token FCM gagal: $fisLog"),
        )
        assertEquals(
            fisLog,
            fcmErrorLog("Percobaan token FCM 1/1 gagal: $fisLog"),
        )
        // The recorded failure detail without the status prefix, as
        // the pause path stored it, keeps its whole chain too.
        assertEquals(
            fisLog,
            fcmErrorLog(
                "$fisLog (Firebase tidak memberikan status " +
                    "Installations di belakang FIS_AUTH_ERROR ini)",
            ),
        )
        // A pause status recorded the earlier failure inside its own
        // sentence; that recorded chain is shown whole.
        assertEquals(
            fisLog,
            fcmErrorLog(
                "Token FCM belum bisa didapat: IOException: Firebase " +
                    "Installations sedang jeda 30 menit lagi sesudah " +
                    "$fisLog; belum meminta lagi ke Firebase",
            ),
        )
        assertEquals(
            fisLog,
            fcmErrorLog(
                "IOException: Firebase Installations sedang jeda 30 " +
                    "menit lagi sesudah $fisLog; Retry tidak meminta " +
                    "lagi selama jeda supaya penolakan Firebase tidak " +
                    "makin lama, permintaan berikutnya jalan otomatis " +
                    "sesudah jeda selesai",
            ),
        )
        assertEquals(
            fisLog,
            fcmErrorLog(
                "Token FCM belum bisa didapat: IOException: Firebase " +
                    "Installations sedang jeda 30 menit lagi sesudah " +
                    "$fisLog (Firebase tidak memberikan status " +
                    "Installations di belakang FIS_AUTH_ERROR ini); " +
                    "belum meminta lagi ke Firebase (Firebase tidak " +
                    "memberikan status Installations di belakang " +
                    "FIS_AUTH_ERROR ini)",
            ),
        )
        // The abandoned-installation wrapper sentence is removed and
        // the original chain behind it survives whole.
        assertEquals(
            fisLog,
            fcmErrorLog(
                "Token FCM belum bisa didapat: IOException: " +
                    "FIS_AUTH_ERROR: catatan installation Firebase " +
                    "lama di HP sudah ditinggalkan sekali; token FCM " +
                    "diminta lagi sesudah jeda dan SDK mendaftar " +
                    "seperti pertama kali <- $fisLog",
            ),
        )
        assertEquals(
            "IOException: SERVICE_NOT_AVAILABLE",
            fcmErrorLog(
                "Token FCM belum bisa didapat: " +
                    "IOException: SERVICE_NOT_AVAILABLE",
            ),
        )
        // A chain longer than the old 1024-char store cap is shown
        // whole, never cut.
        val longLog = "IOException: " + "x".repeat(2048)
        assertEquals(
            longLog,
            fcmErrorLog("Token FCM belum bisa didapat: $longLog"),
        )
        assertEquals(longLog, fcmErrorLog(longLog))
        assertEquals(null, fcmErrorLog("Meminta token FCM"))
        assertEquals(
            null,
            fcmErrorLog("push registration failed: IOException: x"),
        )
        assertTrue(isFirebaseInstallationsAuthError(java.io.IOException("FIS_AUTH_ERROR")))
        assertTrue(
            isFirebaseInstallationsAuthError(
                RuntimeException("wrap", java.io.IOException("FIS_AUTH_ERROR")),
            ),
        )
        assertFalse(isFirebaseInstallationsAuthError(unavailable))
        assertEquals(
            "push registration failed: IllegalStateException: channels broken",
            pushRegistrationFailureStatus(IllegalStateException("channels broken")),
        )
    }

    @Test
    fun installationsFailurePausesLaterTokenFetches() {
        val now = 1_700_000_000_000L
        // No recorded failure, an elapsed pause, and a backwards clock all
        // allow the fetch; inside the pause the remaining wait is named
        // instead of asking Firebase again.
        assertEquals(0L, fcmTokenFetchBlockedForMs(0L, now))
        assertEquals(
            0L,
            fcmTokenFetchBlockedForMs(now - FCM_TOKEN_FETCH_COOLDOWN_MS, now),
        )
        assertEquals(0L, fcmTokenFetchBlockedForMs(now + 60_000L, now))
        assertEquals(
            FCM_TOKEN_FETCH_COOLDOWN_MS - 60_000L,
            fcmTokenFetchBlockedForMs(now - 60_000L, now),
        )
        // The pause doubles per consecutive failure and caps at six
        // hours, so a refusal that lasts is asked about less and less
        // often instead of every ten minutes.
        assertEquals(30 * 60_000L, fcmInstallationsPauseMs(1))
        assertEquals(60 * 60_000L, fcmInstallationsPauseMs(2))
        assertEquals(2 * 60 * 60_000L, fcmInstallationsPauseMs(3))
        assertEquals(4 * 60 * 60_000L, fcmInstallationsPauseMs(4))
        assertEquals(FCM_TOKEN_FETCH_COOLDOWN_MAX_MS, fcmInstallationsPauseMs(5))
        assertEquals(FCM_TOKEN_FETCH_COOLDOWN_MAX_MS, fcmInstallationsPauseMs(50))
        assertEquals(
            60 * 60_000L - 60_000L,
            fcmTokenFetchBlockedForMs(now - 60_000L, now, consecutiveFailures = 2),
        )
        assertEquals(
            "Meminta token FCM",
            fcmTokenAttemptStatus(1, 1),
        )
    }

    @Test
    fun localInstallationEntryAbandonedOnceOnlyAfterFisAuthError() {
        // The rejected old entry is abandoned locally, never deleted
        // on the server: that delete needs the old entry's own
        // refresh token. Bare FIS_AUTH_ERROR and FIS_AUTH_ERROR over
        // UNAVAILABLE open the gate exactly once per failure run.
        assertTrue(
            shouldAbandonLocalFcmInstallationAfterFailure(
                java.io.IOException("FIS_AUTH_ERROR"),
                localEntryAlreadyAbandoned = false,
            ),
        )
        assertTrue(
            shouldAbandonLocalFcmInstallationAfterFailure(
                java.io.IOException(
                    "FIS_AUTH_ERROR",
                    FcmInstallationsException("UNAVAILABLE", "unavailable"),
                ),
                localEntryAlreadyAbandoned = false,
            ),
        )
        assertFalse(
            shouldAbandonLocalFcmInstallationAfterFailure(
                java.io.IOException("FIS_AUTH_ERROR"),
                localEntryAlreadyAbandoned = true,
            ),
        )
        // Silence and config rejections never open it, and neither
        // does a failure without the FIS_AUTH_ERROR marker.
        assertFalse(
            shouldAbandonLocalFcmInstallationAfterFailure(
                java.io.IOException(
                    "FIS_AUTH_ERROR",
                    FcmInstallationsException("TOO_MANY_REQUESTS", "too many"),
                ),
                localEntryAlreadyAbandoned = false,
            ),
        )
        assertFalse(
            shouldAbandonLocalFcmInstallationAfterFailure(
                java.io.IOException(
                    "FIS_AUTH_ERROR",
                    FcmInstallationsException("BAD_CONFIG", "bad config"),
                ),
                localEntryAlreadyAbandoned = false,
            ),
        )
        assertFalse(
            shouldAbandonLocalFcmInstallationAfterFailure(
                FcmInstallationsException("UNAVAILABLE", "unavailable"),
                localEntryAlreadyAbandoned = false,
            ),
        )
        assertFalse(
            shouldAbandonLocalFcmInstallationAfterFailure(
                java.io.IOException("SERVICE_NOT_AVAILABLE"),
                localEntryAlreadyAbandoned = false,
            ),
        )
        // The local entry file and its NOT_GENERATED status are the
        // SDK's own persisted format.
        assertEquals(
            "PersistedInstallation.KEY.json",
            fcmLocalInstallationEntryFileName("KEY"),
        )
        assertEquals(1, FCM_LOCAL_INSTALLATION_NOT_GENERATED_STATUS)
    }

    @Test
    fun simplePushUsesGatewayOnlyWithoutKeys() {
        val (webType, webToken) = webPushRegistration("https://up.example/a", "p256", "auth")
        assertEquals(PushTokenType.WebPush, webType)
        assertFalse(webToken.contains("gateway.example"))
        val raw = simplePushEndpoint("https://up.example/a", "")
        assertEquals("https://up.example/a", raw.token)
        assertEquals(SIMPLE_PUSH_PUT_WARNING, raw.warning)
        val proxied = simplePushEndpoint("https://up.example/a", "https://gateway.example/base")
        assertEquals(
            "https://gateway.example/base/?endpoint=https%3A%2F%2Fup.example%2Fa",
            proxied.token,
        )
        assertEquals(null, proxied.warning)
        assertEquals("up.example", endpointHost(webToken, PushTokenType.WebPush))
        assertFalse(endpointHost(webToken, PushTokenType.WebPush).contains("p256"))
        assertEquals("up.example", endpointHost("https://up.example/secret", PushTokenType.Simple))
        assertTrue(
            showsUnifiedPushSettings(PushProviderMode.ForceUnifiedPush, playServices = true, transport = "fcm"),
        )
        assertFalse(showsUnifiedPushSettings(PushProviderMode.ForceFcm, playServices = true, transport = "fcm"))
        assertFalse(showsUnifiedPushSettings(PushProviderMode.Auto, playServices = true, transport = "fcm"))
        assertTrue(showsUnifiedPushSettings(PushProviderMode.Auto, playServices = false, transport = "none"))
    }

    @Test
    fun providerSwitchUnregistersPreviousTokenOnlyWhenItChanges() {
        assertEquals(
            PushRegistrationChange(),
            pushRegistrationChange(null, "", PushTokenType.Fcm, "fcm-1"),
        )
        assertEquals(
            PushRegistrationChange(),
            pushRegistrationChange(PushTokenType.Fcm, "fcm-1", PushTokenType.Fcm, "fcm-1"),
        )
        assertEquals(
            PushRegistrationChange(previous = PushTokenType.Fcm to "fcm-1"),
            pushRegistrationChange(PushTokenType.Fcm, "fcm-1", PushTokenType.WebPush, "{\"endpoint\"}"),
        )
        assertEquals(
            PushRegistrationChange(
                previous = PushTokenType.WebPush to "{\"endpoint\"}",
                unregisterUnifiedPush = true,
            ),
            pushRegistrationChange(PushTokenType.WebPush, "{\"endpoint\"}", PushTokenType.Fcm, "fcm-1"),
        )
        assertEquals(
            PushRegistrationChange(previous = PushTokenType.WebPush to "old"),
            pushRegistrationChange(PushTokenType.WebPush, "old", PushTokenType.WebPush, "new"),
        )
        assertEquals(
            PushRegistrationChange(previous = PushTokenType.Simple to "https://push.example/ep"),
            pushRegistrationChange(PushTokenType.Simple, "https://push.example/ep", PushTokenType.WebPush, "{\"endpoint\"}"),
        )
    }

    @Test
    fun parsesWrappedDataAndResolvesChannelId() {
        val json = """{"data":{"loc_key":"CHANNEL_MESSAGE_TEXT","loc_args":["News","hello"],"custom":{"channel_id":42,"msg_id":9,"silent":1}}}"""
        val payload = parsePushPayload(json)
        assertEquals("CHANNEL_MESSAGE_TEXT", payload.locKey)
        assertEquals(-(CHANNEL_ID_OFFSET + 42), payload.chatId)
        assertEquals(9, payload.messageId)
        assertTrue(payload.silent)
        assertEquals(PushAction.Show, payload.action)
        assertEquals(PushChannelKind.Channel, payload.channelKind)
        assertEquals("News", payload.title)
        assertTrue(payload.body.contains("hello"))
    }

    /** Telegram sends some numeric custom fields as quoted strings. */
    @Test
    fun quotedNumericCustomFieldsStillResolve() {
        val json = """{"loc_key":"MESSAGE_TEXT","loc_args":["Ada","hi"],"user_id":"7","custom":{"channel_id":"42","msg_id":"9","max_id":"11","silent":"1","mention":"1"}}"""
        val payload = parsePushPayload(json)
        assertEquals(-(CHANNEL_ID_OFFSET + 42), payload.chatId)
        assertEquals(9, payload.messageId)
        assertEquals(11, payload.maxId)
        assertEquals(7L, payload.userId)
        assertTrue(payload.silent)
        assertTrue(payload.mention)
    }

    @Test
    fun serviceKeysDoNotShow() {
        assertEquals(PushAction.Delete, parsePushPayload("""{"loc_key":"MESSAGE_DELETED","custom":{"from_id":7,"messages":"1,2"}}""").action)
        assertEquals(PushAction.ReadHistory, actionFor("READ_HISTORY"))
        assertEquals(PushAction.SessionRevoke, actionFor("SESSION_REVOKE"))
        assertEquals(PushAction.Wake, actionFor("MESSAGE_MUTED"))
    }

    @Test
    fun mutePolicyHidesMutedPeerUnlessMention() {
        val payload = parsePushPayload("""{"loc_key":"MESSAGE_TEXT","loc_args":["Ada","hi"],"custom":{"from_id":7}}""")
        val muted = NotificationPolicyState(
            users = NotifySettings(muteUntil = Int.MAX_VALUE),
            exceptions = mapOf(7L to NotifySettings(muteUntil = Int.MAX_VALUE)),
        )
        val hidden = decideNotification(payload, muted, nowSeconds = 10, appInForeground = false)
        assertFalse(hidden.show)
        val mention = parsePushPayload("""{"loc_key":"MESSAGE_TEXT","loc_args":["Ada","hi"],"custom":{"from_id":7,"mention":1}}""")
        val shown = decideNotification(mention, muted, nowSeconds = 10, appInForeground = false)
        assertTrue(shown.show)
    }

    @Test
    fun folderMuteAndOpenChatSuppressBanner() {
        val payload = parsePushPayload("""{"loc_key":"CHAT_MESSAGE_TEXT","loc_args":["Ada","Group","hi"],"custom":{"chat_id":5}}""")
        val foldered = NotificationPolicyState(folderMutedChatIds = setOf(-5L))
        assertFalse(decideNotification(payload, foldered, 10, false).show)
        val open = decideNotification(payload, NotificationPolicyState(), 10, true, openChatId = -5L)
        assertFalse(open.show)
    }

    @Test
    fun unescapesJsonForwardSlashesInMessageText() {
        val json = """{"loc_key":"MESSAGE_TEXT","loc_args":["Mama","https:\/\/market.yandex.ru\/cc\/B2ZzsM"],"custom":{"from_id":7,"msg_id":1}}"""
        val payload = parsePushPayload(json)
        assertEquals("Mama", payload.title)
        assertEquals("https://market.yandex.ru/cc/B2ZzsM", payload.body)
        assertEquals("https://market.yandex.ru/cc/B2ZzsM", notificationHttpUrl(payload.body))
    }

    @Test
    fun payloadFieldsUnescapeQuotesNewlinesAndUnicode() {
        val json = """{"loc_key":"MESSAGE_TEXT","loc_args":["a\/b","say \"hi\"","line\nbreak","\u003c","back\\slash"]}"""
        val args = parsePushPayload(json).locArgs
        assertEquals("a/b", args[0])
        assertEquals("say \"hi\"", args[1])
        assertEquals("line\nbreak", args[2])
        assertEquals("<", args[3])
        assertEquals("back\\slash", args[4])
        assertEquals(null, notificationHttpUrl("hello https://example.com"))
        assertEquals(null, notificationHttpUrl("not a url"))
    }

    @Test
    fun formatUnknownLocKeyJoinsArgs() {
        val formatted = formatLocKey("CUSTOM_KEY", listOf("Ada", "hi"))
        assertEquals("Ada", formatted.first)
        assertTrue(formatted.second.contains("hi"))
    }

    @Test
    fun incomingBodiesCoverBase64QuotedJsonBinaryAndPOnly() {
        val json = """{"loc_key":"MESSAGE_TEXT","loc_args":["Ada","hi"],"custom":{"from_id":7}}"""
        val plain = normalizeIncomingBody(fcm = false, json.encodeToByteArray())
        assertEquals("MESSAGE_TEXT", presentKey(plain))

        val quoted = "\"" + json.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        assertEquals("MESSAGE_TEXT", presentKey(normalizeIncomingBody(fcm = false, quoted.encodeToByteArray())))

        val brittle = "\"{\"loc_key\":\"READ_HISTORY\",\"custom\":{\"max_id\":4}}\""
        assertEquals(PushAction.ReadHistory, parsePushPayload(presentJson(normalizeIncomingBody(fcm = false, brittle.encodeToByteArray()))).action)

        val encoded = java.util.Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
        assertEquals("MESSAGE_TEXT", presentKey(normalizeIncomingBody(fcm = false, encoded.encodeToByteArray())))

        val pOnly = "{\"p\":\"{\\\"loc_key\\\":\\\"MESSAGE_DELETED\\\",\\\"custom\\\":{\\\"from_id\\\":7}}\"}"
        assertEquals(
            PushAction.Delete,
            parsePushPayload(presentJson(normalizeIncomingBody(fcm = false, pOnly.encodeToByteArray()))).action,
        )
        assertTrue(normalizeIncomingBody(fcm = false, "{\"p\":\"not-a-payload\"}".encodeToByteArray()) is IncomingPush.Wake)
        assertTrue(normalizeIncomingBody(fcm = false, "noise loc_key noise".encodeToByteArray()) is IncomingPush.Wake)
        assertTrue(normalizeIncomingBody(fcm = false, byteArrayOf(0x00, 0xff.toByte(), 0xfe.toByte())) is IncomingPush.Wake)
        assertTrue(normalizeIncomingBody(fcm = false, ByteArray(0)) is IncomingPush.Wake)
        assertTrue(normalizeIncomingBody(fcm = true, null) is IncomingPush.Wake)
        val cipher = normalizeIncomingBody(fcm = true, "cipher".encodeToByteArray())
        assertTrue(cipher is IncomingPush.Decrypt)
        assertEquals("cipher", (cipher as IncomingPush.Decrypt).cipher)
        assertTrue(normalizeDecrypted("not json") is IncomingPush.Wake)
        assertEquals("MESSAGE_TEXT", presentKey(normalizeDecrypted(json)))
        assertEquals(PushAction.SessionRevoke, actionFor("SESSION_REVOKE"))
        assertEquals(PushAction.ReadReaction, actionFor("READ_REACTION"))
        assertEquals(PushAction.Show, actionFor("MESSAGE_TEXT"))
    }

    private fun presentKey(incoming: IncomingPush): String = parsePushPayload(presentJson(incoming)).locKey

    private fun presentJson(incoming: IncomingPush): String {
        assertTrue(incoming is IncomingPush.Present)
        return (incoming as IncomingPush.Present).json
    }

    @Test
    fun giftsAndCallTogglesChangeTheDecision() {
        val gift = parsePushPayload("""{"loc_key":"MESSAGE_GIFT","loc_args":["Ada"],"custom":{"from_id":7}}""")
        val hidden = decideNotification(gift, NotificationPolicyState(giftsEnabled = false), 10, false)
        assertFalse(hidden.show)
        val call = parsePushPayload("""{"loc_key":"PHONE_CALL_MISSED","loc_args":["Ada"],"custom":{"from_id":7}}""")
        val quiet = decideNotification(
            call,
            NotificationPolicyState(callsRingtone = "none", callsVibrate = "off"),
            10,
            false,
        )
        assertTrue(quiet.show)
        assertFalse(quiet.sound)
        assertFalse(quiet.vibrate)
    }

    @Test
    fun redactTokenHidesMiddle() {
        assertEquals("abcd…wxyz", redactToken("abcdefghijklmnopqrstuvwxyz"))
        assertEquals("", redactToken(""))
    }

    @Test
    fun folderMemberIdsDropExclusions() {
        val ids = folderMemberIds(listOf(PeerId(1), PeerId(2)), listOf(PeerId(2)))
        assertEquals(setOf(1L), ids)
    }
}
