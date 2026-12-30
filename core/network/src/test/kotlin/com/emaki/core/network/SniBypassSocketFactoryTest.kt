package com.emaki.core.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import javax.net.ssl.SSLSocketFactory

class SniBypassSocketFactoryTest {
    private class RecordingSocketFactory : SSLSocketFactory() {
        val peerHosts = mutableListOf<String>()
        val returned = Socket()
        private val cipherSuites = arrayOf("TLS_AES_128_GCM_SHA256")

        override fun getDefaultCipherSuites(): Array<String> = cipherSuites

        override fun getSupportedCipherSuites(): Array<String> = cipherSuites

        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket {
            peerHosts += host
            return returned
        }

        override fun createSocket(host: String?, port: Int): Socket = returned

        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket = returned

        override fun createSocket(host: InetAddress?, port: Int): Socket = returned

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int,
        ): Socket = returned
    }

    @Test
    fun suppressedHostsUseRemoteIpLiteralAsPeerHostWhileKeepingDelegateSocket() {
        val delegate = RecordingSocketFactory()
        val factory = SniBypassSocketFactory(delegate) { host -> host == "e-hentai.org" }
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        try {
            val client = Socket("127.0.0.1", server.localPort)
            val accepted = server.accept()
            try {
                assertSame(
                    delegate.returned,
                    factory.createSocket(client, "e-hentai.org", 443, true),
                )
                assertEquals(listOf("127.0.0.1"), delegate.peerHosts)

                factory.createSocket(client, "example.org", 443, true)
                assertEquals(listOf("127.0.0.1", "example.org"), delegate.peerHosts)
            } finally {
                accepted.close()
                client.close()
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun fallsBackToUnspecifiedIpWhenRemoteAddressIsMissingAndDelegatesCipherSuites() {
        val delegate = RecordingSocketFactory()
        val factory = SniBypassSocketFactory(delegate) { true }

        factory.createSocket(Socket(), "e-hentai.org", 443, true)

        assertEquals(listOf(SniBypassSocketFactory.NO_SNI_PEER_HOST), delegate.peerHosts)
        assertArrayEquals(delegate.defaultCipherSuites, factory.defaultCipherSuites)
        assertArrayEquals(delegate.supportedCipherSuites, factory.supportedCipherSuites)
    }
}
