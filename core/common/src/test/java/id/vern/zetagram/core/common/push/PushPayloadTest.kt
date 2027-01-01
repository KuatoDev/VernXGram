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
        // name, not message text: UNAVAILABLE and TOO_MANY_REQUESTS retry,
        // BAD_CONFIG stops named even when its message sounds transient.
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
        // Final status names the status and the FIS_AUTH_ERROR wrapper,
        // never an obfuscated class name.
        val resetFailure = java.io.IOException(
            "FIS_AUTH_ERROR installation reset failed: " +
                "delete Firebase installation failed",
            installationsUnavailable,
        )
        assertEquals(
            "fcm token unavailable: IOException: FIS_AUTH_ERROR installation " +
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
        // FIS_AUTH_ERROR gets one installation reset, not transient retries,
        // and a plain IOException proves nothing transient.
        assertFalse(isTransientFcmTokenError(RuntimeException("wrap", java.io.IOException("FIS_AUTH_ERROR"))))
        assertFalse(isTransientFcmTokenError(java.io.IOException("FCM returned an empty token")))
        assertTrue(isTransientFcmTokenError(java.util.concurrent.TimeoutException("hung")))
        assertFalse(isTransientFcmTokenError(IllegalStateException("FirebaseApp is not initialized")))
        assertEquals(
            "fcm token fetching (attempt 2/4)",
            fcmTokenAttemptStatus(2, 4),
        )
        assertEquals(
            "fcm token attempt 2/4 failed: IOException: SERVICE_NOT_AVAILABLE",
            fcmTokenAttemptStatus(2, 4, unavailable),
        )
        assertEquals(
            "fcm token attempt 1/4 failed: IOException: FIS_AUTH_ERROR; " +
                "resetting Firebase installation once",
            fcmTokenResetStatus(1, 4, java.io.IOException("FIS_AUTH_ERROR")),
        )
        assertEquals(
            "fcm installation reset: delete Firebase installation failed: " +
                "IOException: FIS_AUTH_ERROR",
            fcmInstallationResetFailureStatus(
                "delete Firebase installation",
                java.io.IOException("FIS_AUTH_ERROR"),
            ),
        )
        assertEquals(
            "fcm token unavailable: IOException: SERVICE_NOT_AVAILABLE",
            fcmTokenFailureStatus(unavailable),
        )
        assertEquals(
            "fcm token unavailable: IOException: FIS_AUTH_ERROR",
            fcmTokenFailureStatus(RuntimeException("wrap", java.io.IOException("FIS_AUTH_ERROR"))),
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
    fun installationDeleteCooldownAndResetStepsNeverRepeatADelete() {
        val now = 1_700_000_000_000L
        // No recorded attempt, an elapsed cooldown, and a backwards clock
        // all allow the delete; inside the cooldown it is refused so a
        // startup fetch plus manual Retry cannot churn the installation
        // while Installations answers UNAVAILABLE.
        assertTrue(fcmInstallationDeleteAllowed(0L, now))
        assertTrue(
            fcmInstallationDeleteAllowed(now - FCM_INSTALLATION_DELETE_COOLDOWN_MS, now),
        )
        assertTrue(fcmInstallationDeleteAllowed(now + 60_000L, now))
        assertFalse(fcmInstallationDeleteAllowed(now - 60_000L, now))
        // A fresh reset runs both steps in order.
        assertEquals(
            listOf(FcmResetStep.DeleteInstallation, FcmResetStep.DeleteToken),
            fcmResetStepsRemaining(
                installationDeleted = false,
                tokenDeleted = false,
                deleteAllowed = true,
            ),
        )
        // The screenshot case: delete succeeded, a later step failed
        // UNAVAILABLE. The retry must not delete the fresh installation
        // again; only the unfinished step remains.
        assertEquals(
            listOf(FcmResetStep.DeleteToken),
            fcmResetStepsRemaining(
                installationDeleted = true,
                tokenDeleted = false,
                deleteAllowed = true,
            ),
        )
        assertEquals(
            listOf(FcmResetStep.DeleteInstallation),
            fcmResetStepsRemaining(
                installationDeleted = false,
                tokenDeleted = true,
                deleteAllowed = true,
            ),
        )
        assertEquals(
            emptyList<FcmResetStep>(),
            fcmResetStepsRemaining(
                installationDeleted = true,
                tokenDeleted = true,
                deleteAllowed = true,
            ),
        )
        // Inside the cooldown only the FCM token clear remains.
        assertEquals(
            listOf(FcmResetStep.DeleteToken),
            fcmResetStepsRemaining(
                installationDeleted = false,
                tokenDeleted = false,
                deleteAllowed = false,
            ),
        )
        assertEquals(
            "fcm token attempt 1/4 failed: IOException: FIS_AUTH_ERROR; " +
                "Firebase installation reset was already attempted recently, " +
                "not deleting it again",
            fcmTokenResetSkippedStatus(1, 4, java.io.IOException("FIS_AUTH_ERROR")),
        )
        val afterRecentReset =
            fcmAuthErrorAfterRecentReset(java.io.IOException("FIS_AUTH_ERROR"))
        assertTrue(isFirebaseInstallationsAuthError(afterRecentReset))
        assertTrue(
            fcmTokenFailureStatus(afterRecentReset)
                .contains("already attempted recently; not deleting it again"),
        )
    }

    @Test
    fun fisAuthRecoveryRefreshesAuthTokenAfterResetInsteadOfGivingUp() {
        // First FIS_AUTH_ERROR: reset the installation.
        assertEquals(
            FcmAuthRecovery.ResetInstallation,
            fcmAuthRecovery(
                attempt = 1,
                totalAttempts = 4,
                installationResetDone = false,
                authRefreshDone = false,
            ),
        )
        // FIS_AUTH_ERROR again after the reset, the cooldown screenshot
        // case included: force-refresh the auth token instead of asking
        // Messaging again with the same rejected one or giving up.
        assertEquals(
            FcmAuthRecovery.RefreshAuthToken,
            fcmAuthRecovery(
                attempt = 2,
                totalAttempts = 4,
                installationResetDone = true,
                authRefreshDone = false,
            ),
        )
        // Still rejected after the refresh: retry the token fetch after
        // backoff while attempts remain, then stop named.
        assertEquals(
            FcmAuthRecovery.RetryAfterBackoff,
            fcmAuthRecovery(
                attempt = 3,
                totalAttempts = 4,
                installationResetDone = true,
                authRefreshDone = true,
            ),
        )
        assertEquals(
            FcmAuthRecovery.GiveUp,
            fcmAuthRecovery(
                attempt = 4,
                totalAttempts = 4,
                installationResetDone = true,
                authRefreshDone = true,
            ),
        )
        assertEquals(
            FcmAuthRecovery.GiveUp,
            fcmAuthRecovery(
                attempt = 4,
                totalAttempts = 4,
                installationResetDone = false,
                authRefreshDone = false,
            ),
        )
        // The refresh recovery mints a fresh auth token first, then clears
        // the FCM token; it never deletes the installation, and a step
        // that already succeeded does not run again on retry.
        assertEquals(
            listOf(FcmResetStep.RefreshAuthToken, FcmResetStep.DeleteToken),
            fcmResetStepsRemaining(
                installationDeleted = false,
                tokenDeleted = false,
                deleteAllowed = false,
                authRefreshPending = true,
                authRefreshed = false,
            ),
        )
        assertEquals(
            listOf(FcmResetStep.DeleteToken),
            fcmResetStepsRemaining(
                installationDeleted = true,
                tokenDeleted = false,
                deleteAllowed = true,
                authRefreshPending = true,
                authRefreshed = true,
            ),
        )
        assertEquals(
            "fcm token attempt 2/4 failed: IOException: FIS_AUTH_ERROR; " +
                "refreshing Firebase installation auth token once",
            fcmTokenAuthRefreshStatus(2, 4, java.io.IOException("FIS_AUTH_ERROR")),
        )
    }

    @Test
    fun externalFcmTokenGenerationGuardsRegistration() {
        // First token, no reset yet, currentToken unknown: accepted.
        assertTrue(
            acceptsExternalFcmToken(
                token = "token-a",
                staleToken = null,
                currentToken = null,
                resetGeneration = 0,
                resetInProgress = false,
                fetchInProgress = false,
            ),
        )
        // After a reset with no fetch-confirmed current token, an unknown
        // token cannot register directly.
        assertFalse(
            acceptsExternalFcmToken(
                token = "token-b",
                staleToken = "token-a",
                currentToken = null,
                resetGeneration = 1,
                resetInProgress = false,
                fetchInProgress = false,
            ),
        )
        // During reset or fetch, and the known pre-reset token: refused.
        assertFalse(
            acceptsExternalFcmToken("token-b", "token-a", "token-b", 1, true, false),
        )
        assertFalse(
            acceptsExternalFcmToken("token-b", "token-a", "token-b", 1, false, true),
        )
        assertFalse(
            acceptsExternalFcmToken("token-a", "token-a", "token-b", 1, false, false),
        )
        // Captured in generation 0, reset to 1 before processing: no
        // longer current, including after registerDevice.
        assertTrue(isFcmTokenCurrent("token-a", 0, 0, false, "token-a", null))
        assertFalse(isFcmTokenCurrent("token-a", 0, 1, false, null, "token-a"))
        assertFalse(isFcmTokenCurrent("token-a", 0, 1, true, null, "token-a"))
        // Fetched token of the new generation stays current until a reset.
        assertTrue(isFcmTokenCurrent("token-b", 1, 1, false, "token-b", "token-a"))
        assertFalse(isFcmTokenCurrent("token-b", 1, 2, false, null, "token-b"))
        // Sequence: token-a reset, fetch fails (currentToken null), a
        // second reset keeps token-a as the stale token instead of
        // forgetting it, fetch then succeeds with token-b. Token-a
        // delivered afterwards is still refused.
        assertFalse(
            acceptsExternalFcmToken(
                token = "token-a",
                staleToken = "token-a",
                currentToken = "token-b",
                resetGeneration = 2,
                resetInProgress = false,
                fetchInProgress = false,
            ),
        )
        assertFalse(isFcmTokenCurrent("token-a", 0, 2, false, "token-b", "token-a"))
        assertTrue(isFcmTokenCurrent("token-b", 2, 2, false, "token-b", "token-a"))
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
