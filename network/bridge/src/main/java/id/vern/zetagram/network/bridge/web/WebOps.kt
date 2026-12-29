package id.vern.zetagram.network.bridge.web

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.core.models.InstantViewPage

interface WebOps {
    suspend fun getWebPage(url: String, hash: Int = 0): Outcome<InstantViewPage> =
        Outcome.Err("unsupported")

    suspend fun getWebPagePreview(message: String): Outcome<InstantViewPage> =
        getWebPage(message, 0)
}
