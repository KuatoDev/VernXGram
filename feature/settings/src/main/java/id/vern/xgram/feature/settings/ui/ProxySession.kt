package id.vern.xgram.feature.settings.ui

import id.vern.xgram.core.common.Outcome
import id.vern.xgram.network.bridge.MtprotoTransportMode
import id.vern.xgram.network.bridge.ProxyConfig

interface ProxySession {
    fun configureProxy(config: ProxyConfig): Outcome<Unit>
    fun clearProxy(): Outcome<Unit>
    fun setTransportMode(mode: MtprotoTransportMode): Outcome<Unit>
    suspend fun testProxyConnection(): Outcome<Unit>
    suspend fun pingProxy(config: ProxyConfig): Outcome<Long>
}
