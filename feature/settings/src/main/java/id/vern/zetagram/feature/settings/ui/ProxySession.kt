package id.vern.zetagram.feature.settings.ui

import id.vern.zetagram.core.common.Outcome
import id.vern.zetagram.network.bridge.MtprotoTransportMode
import id.vern.zetagram.network.bridge.ProxyConfig

interface ProxySession {
    fun configureProxy(config: ProxyConfig): Outcome<Unit>
    fun clearProxy(): Outcome<Unit>
    fun setTransportMode(mode: MtprotoTransportMode): Outcome<Unit>
    suspend fun testProxyConnection(): Outcome<Unit>
    suspend fun pingProxy(config: ProxyConfig): Outcome<Long>
}
