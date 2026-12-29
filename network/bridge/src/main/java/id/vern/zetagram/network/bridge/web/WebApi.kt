package id.vern.zetagram.network.bridge.web

import id.vern.zetagram.core.common.AppLog
import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.InstantViewPage
import id.vern.zetagram.network.bridge.session.SessionCore

internal class WebApi(private val core: SessionCore) : WebOps {
    override suspend fun getWebPage(url: String, hash: Int): Outcome<InstantViewPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        AppLog.api("instant view", "start hash=$hash")
        return core.rpc("instant view failed") { handle ->
            core.native.getWebPage(handle, url, hash).toModel().also {
                AppLog.api("instant view", "ok hash=$hash")
            }
        }
    }

    override suspend fun getWebPagePreview(message: String): Outcome<InstantViewPage> {
        when (val connected = core.ensureConnected()) {
            is Outcome.Err -> return connected
            is Outcome.Ok -> Unit
        }
        AppLog.api("link preview", "start")
        return core.rpcBackground("link preview failed") { handle ->
            core.native.getWebPagePreview(handle, message).toModel().also {
                AppLog.api("link preview", "ok")
            }
        }
    }
}
