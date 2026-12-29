package id.vern.zetagram.network.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import id.vern.zetagram.core.common.TelegramCredentials
import id.vern.zetagram.mtproto.MtprotoNative

class NearbyAccountSessionKeyTest {
    private fun client(
        sessionPath: String,
        providerAccountId: Long? = null,
    ) = BridgedMtprotoClient(
        credentials = TelegramCredentials(1, "test"),
        sessionPath = sessionPath,
        native = MtprotoNative.Stub,
        refreshDcSidecar = {},
        providerAccountId = providerAccountId,
    )

    @Test
    fun unboundClientsShareNoKeyEvenOnTheSameSessionPath() {
        val first = client("mtproto.session.json")
        val second = client("mtproto.session.json")
        try {
            assertEquals("", first.accountSessionKey)
            assertEquals("", second.accountSessionKey)
        } finally {
            first.close()
            second.close()
        }
    }

    @Test
    fun sameAccountKeepsKeyAcrossClientPathsAndBinding() {
        val boundAtCreation = client("accounts/11/mtproto.session.json", 11L)
        val boundOnAdoption = client("mtproto.session.json")
        val otherAccount = client("accounts/22/mtproto.session.json", 22L)
        try {
            boundOnAdoption.bindProviderAccountId(11L)
            assertEquals("account:11", boundAtCreation.accountSessionKey)
            assertEquals(boundAtCreation.accountSessionKey, boundOnAdoption.accountSessionKey)
            assertNotEquals(boundAtCreation.accountSessionKey, otherAccount.accountSessionKey)
        } finally {
            boundAtCreation.close()
            boundOnAdoption.close()
            otherAccount.close()
        }
    }
}
