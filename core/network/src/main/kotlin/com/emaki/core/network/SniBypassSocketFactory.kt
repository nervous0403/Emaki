package com.emaki.core.network

import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocketFactory

/**
 * Layers TLS over OkHttp's already-connected socket like the platform factory, but replaces the
 * peer host with the remote IP literal for SNI-filtered hosts. JSSE/Conscrypt skip the SNI
 * extension for IP literals, so the ClientHello avoids SNI resets while certificate chain and
 * hostname verification still run against the request host (OkHttp's hostname verifier).
 */
internal class SniBypassSocketFactory(
    private val delegate: SSLSocketFactory,
    private val shouldBypass: (String) -> Boolean,
) : SSLSocketFactory() {
    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket {
        val peerHost = if (shouldBypass(host)) {
            s.inetAddress?.hostAddress ?: NO_SNI_PEER_HOST
        } else {
            host
        }
        return delegate.createSocket(s, peerHost, port, autoClose)
    }

    override fun createSocket(host: String, port: Int): Socket = delegate.createSocket(host, port)

    override fun createSocket(
        host: String,
        port: Int,
        localHost: InetAddress,
        localPort: Int,
    ): Socket = delegate.createSocket(host, port, localHost, localPort)

    override fun createSocket(host: InetAddress, port: Int): Socket = delegate.createSocket(host, port)

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): Socket = delegate.createSocket(address, port, localAddress, localPort)

    internal companion object {
        const val NO_SNI_PEER_HOST = "0.0.0.0"
    }
}
