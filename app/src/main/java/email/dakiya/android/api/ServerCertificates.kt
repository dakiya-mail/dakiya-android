package email.dakiya.android.api

import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.WeakHashMap
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/** The authorities this phone trusts: what every https connection is checked against, but for one the person excepted. */
internal val phoneTrust: X509TrustManager by lazy {
    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
        .trustManagers.filterIsInstance<X509TrustManager>().first()
}

/** Takes any certificate. Used only for the server whose check the person turned off (a test server of their own). */
@Suppress("CustomX509TrustManager", "TrustAllX509TrustManager")
private object TakesAny : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = throw java.security.cert.CertificateException()
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** A connection made while its server's certificate went unchecked, found after the check came back on. Nothing was sent over it. */
internal class MadeUnchecked(host: String) : SSLPeerUnverifiedException("The certificate of $host was not checked.")

/**
 * Connections checked as the phone checks them, except those to the one server [unchecked] names (host and port).
 * The two kinds share nothing, so a session begun unchecked is never taken up again by a checked one.
 */
internal class ServerSockets(private val unchecked: (String, Int) -> Boolean) : SSLSocketFactory() {
    private val checked = context(phoneTrust)
    private val any = context(TakesAny)

    private fun context(trust: X509TrustManager) = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }.socketFactory

    // How OkHttp asks, always: over a connection it has made, naming the server.
    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket =
        if (unchecked(host, port)) any.createSocket(socket, host, port, autoClose).also { synchronized(loose) { loose[it] = Unit } }
        else checked.createSocket(socket, host, port, autoClose)

    private val loose = WeakHashMap<Socket, Unit>()

    /** Whether [socket] was made without a check of its server's certificate. */
    fun madeUnchecked(socket: Socket): Boolean = synchronized(loose) { loose.containsKey(socket) }

    override fun createSocket(): Socket = checked.createSocket()
    override fun createSocket(host: String, port: Int): Socket = checked.createSocket(host, port)
    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket = checked.createSocket(host, port, localHost, localPort)
    override fun createSocket(host: InetAddress, port: Int): Socket = checked.createSocket(host, port)
    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket = checked.createSocket(address, port, localAddress, localPort)
    override fun getDefaultCipherSuites(): Array<String> = checked.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = checked.supportedCipherSuites
}
