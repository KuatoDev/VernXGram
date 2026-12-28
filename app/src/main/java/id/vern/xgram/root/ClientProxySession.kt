package id.vern.xgram.root

import id.vern.xgram.core.common.Outcome
import id.vern.xgram.feature.settings.ui.ProxySession
import id.vern.xgram.network.bridge.MtprotoClient
import id.vern.xgram.network.bridge.MtprotoTransportMode
import id.vern.xgram.network.bridge.ProxyConfig

internal class ClientProxySession(private val client: MtprotoClient) : ProxySession {
    override fun configureProxy(config: ProxyConfig): Outcome<Unit> = client.configureProxy(config)
    override fun clearProxy(): Outcome<Unit> = client.clearProxy()
    override fun setTransportMode(mode: MtprotoTransportMode): Outcome<Unit> =
        client.setTransportMode(mode)

    override suspend fun testProxyConnection(): Outcome<Unit> = client.connect()
    override suspend fun pingProxy(config: ProxyConfig): Outcome<Long> = client.pingProxy(config)
}
