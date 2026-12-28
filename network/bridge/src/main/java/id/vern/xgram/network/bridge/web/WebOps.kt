package id.vern.xgram.network.bridge.web

import id.vern.xgram.core.common.Outcome
import id.vern.xgram.core.models.InstantViewPage

interface WebOps {
    suspend fun getWebPage(url: String, hash: Int = 0): Outcome<InstantViewPage> =
        Outcome.Err("unsupported")

    suspend fun getWebPagePreview(message: String): Outcome<InstantViewPage> =
        getWebPage(message, 0)
}
