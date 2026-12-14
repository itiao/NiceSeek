package io.github.nodyssey.core.net

import android.content.SharedPreferences
import io.github.nodyssey.data.dns.DohConfig
import io.github.nodyssey.data.dns.DohProvider
import io.github.nodyssey.data.dns.DohServer
import io.github.plaza.core.AppClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.Address
import okhttp3.Connection
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Route
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class AppDnsSmartRouteTest {
    private val host = SmartRoute.HOST
    private val request = Dns.Request(host, 443)
    private val one = Dns.Record.IpAddress(host, InetAddress.getByName("192.0.2.11"))
    private val two = Dns.Record.IpAddress(host, InetAddress.getByName("192.0.2.12"))
    private val ech = "ECH payload".encodeUtf8()
    private val service = Dns.Record.ServiceMetadata(host, port = 443, echConfigList = ech)
    private val prefs = MemorySharedPreferences()

    @Test
    fun `DoH disabled uses system DNS`() = runTest {
        val system = RecordsDns(backgroundScope) { listOf(one) }
        var ordinary = 0
        var smart = 0
        val route = route {
            smart++
            listOf(two, service)
        }
        val dns = AppDns(
            backgroundScope,
            MutableStateFlow(DohConfig(enabled = false)),
            resolvers = {
                ordinary++
                RecordsDns(backgroundScope) { listOf(one) }
            },
            system = system,
            smartRoute = route,
        )
        runCurrent()
        assertEquals(listOf(one), dns.newCall(request).awaitRecords())
        assertEquals(1, system.queries)
        assertEquals(0, ordinary)
        assertEquals(0, smart)
    }

    @Test
    fun `only eligible WEISHIAIR selection and NodeSeek port 443 use SmartRoute`() = runTest {
        assertEquals(
            listOf(DohProvider.WEISHIAIR.url, "https://resolver-jp.weishiair.de/dns-query"),
            eligible().smartRouteResolverSpecs().map { it.url },
        )
        assertTrue(DohConfig(enabled = false).smartRouteResolverSpecs().isEmpty())
        val dns = AppDns(
            backgroundScope,
            MutableStateFlow(eligible()),
            resolvers = { RecordsDns(backgroundScope) { listOf(one) } },
            smartRoute = route { listOf(two, service) },
        )
        runCurrent()
        assertEquals(listOf(two, service), dns.newCall(request).awaitRecords())
        assertEquals(listOf(one), dns.newCall(Dns.Request("cdn.example.net", 443)).awaitRecords())
        assertEquals(listOf(one), dns.newCall(Dns.Request(host, 8443)).awaitRecords())
    }

    @Test
    fun `custom bootstrap and other selected providers use ordinary DoH only`() = runTest {
        val configs = listOf(
            DohConfig(enabled = true, servers = listOf(DohServer.preset(DohProvider.WEISHIAIR, true).copy(bootstrapOverride = "192.0.2.53"))),
            DohConfig(enabled = true, servers = listOf(DohServer.preset(DohProvider.ALIDNS, true))),
            DohConfig(enabled = true, servers = listOf(DohServer.preset(DohProvider.WEISHIAIR, true), DohServer.preset(DohProvider.DNSPOD, true))),
            DohConfig(enabled = true, servers = listOf(DohServer(id = "custom-test", customUrl = "https://resolver.example/dns-query", checked = true))),
        )
        for (config in configs) {
            var ordinary = 0
            var smart = 0
            val dns = AppDns(
                backgroundScope,
                MutableStateFlow(config),
                resolvers = {
                    ordinary++
                    RecordsDns(backgroundScope) { listOf(one) }
                },
                smartRoute = route {
                    smart++
                    listOf(two, service)
                },
            )
            runCurrent()
            assertEquals(listOf(one), dns.newCall(request).awaitRecords())
            assertTrue(ordinary > 0)
            assertEquals(0, smart)
        }
    }

    @Test
    fun `local proxy bypasses SmartRoute and uses platform DNS`() = runTest {
        var proxied = true
        var smart = 0
        val system = RecordsDns(backgroundScope) { listOf(one, service) }
        val route = SmartRoute(
            backgroundScope,
            prefs,
            AppClock { 10L },
            { 1L },
            resolver = {
                RecordsDns(backgroundScope) {
                    smart++
                    listOf(two, service)
                }
            },
            directRouteAllowed = { !proxied },
        )
        val dns = AppDns(
            backgroundScope,
            MutableStateFlow(eligible()),
            resolvers = { RecordsDns(backgroundScope) { listOf(two, service) } },
            system = system,
            proxyActive = { proxied },
            smartRoute = route,
        )
        runCurrent()
        assertEquals(listOf(one, service), dns.newCall(request).awaitRecords())
        assertEquals(1, system.queries)
        assertEquals(0, smart)
        proxied = false
        assertEquals(listOf(two, service), dns.newCall(request).awaitRecords())
        assertTrue(smart > 0)
    }

    @Test
    fun `VPN keeps explicit DoH but bypasses SmartRoute`() = runTest {
        var smart = 0
        var ordinary = 0
        val dns = AppDns(
            backgroundScope,
            MutableStateFlow(eligible()),
            resolvers = {
                ordinary++
                RecordsDns(backgroundScope) { listOf(one, service) }
            },
            smartRoute = route {
                smart++
                listOf(two, service)
            },
            smartRouteAllowed = { false },
        )
        runCurrent()
        assertEquals(listOf(one, service), dns.newCall(request).awaitRecords())
        assertEquals(1, ordinary)
        assertEquals(0, smart)
    }

    @Test
    fun `only direct winner is persisted and cached answers are network scoped`() = runTest {
        prefs.edit().clear().commit()
        var network = 1L
        var queried = 0
        val resolver: (DohResolverSpec) -> Dns? = {
            RecordsDns(backgroundScope) {
                queried++
                listOf(one, two, service)
            }
        }
        val spec = listOf(DohResolverSpec(DohProvider.WEISHIAIR.url, emptyList(), true))
        val route = SmartRoute(backgroundScope, prefs, AppClock { 100L }, { network }, resolver)
        assertEquals(listOf(one, two, service), route.resolve(spec))
        assertTrue(prefs.all.isEmpty())
        val client = OkHttpClient()
        val call = client.newCall(Request.Builder().url("https://$host/").build())
        val listener = route.create(call)
        listener.dnsEnd(call, host, listOf(one.address, two.address))
        listener.connectionAcquired(call, connected(client, two.address))
        assertEquals("192.0.2.12,192.0.2.11", prefs.getString("niceseek.route.ips", null))
        assertEquals(ech.base64(), prefs.getString("niceseek.route.ech", null))
        val restored = SmartRoute(backgroundScope, prefs, AppClock { 101L }, { network }, resolver)
        assertEquals(listOf(two, one, service), restored.resolve(spec))
        val count = queried
        network++
        assertEquals(listOf(one, two, service), restored.resolve(spec))
        assertEquals(count + 1, queried)
    }

    private fun eligible() = DohConfig(enabled = true, servers = listOf(DohServer.preset(DohProvider.WEISHIAIR, true)))
    private fun TestScope.route(answer: () -> List<Dns.Record>) =
        SmartRoute(
            backgroundScope,
            prefs,
            AppClock { 10L },
            { 1L },
            resolver = { RecordsDns(backgroundScope, answer) },
        )
    private fun connected(client: OkHttpClient, ip: InetAddress) = object : Connection {
        override fun route(): Route {
            val address = with(client) {
                Address(
                    host, 443, Dns.SYSTEM, socketFactory, sslSocketFactory, hostnameVerifier,
                    certificatePinner, proxyAuthenticator, proxy, protocols, connectionSpecs, proxySelector,
                )
            }
            return Route(address, Proxy.NO_PROXY, InetSocketAddress(ip, 443), ech)
        }
        override fun protocol() = Protocol.HTTP_2
        override fun socket() = error("unused")
        override fun handshake() = error("unused")
    }
    private class MemorySharedPreferences : SharedPreferences {
        private val values = mutableMapOf<String, Any>()

        override fun getAll(): MutableMap<String, *> = synchronized(values) { values.toMutableMap() }
        override fun getString(key: String?, defValue: String?): String? = synchronized(values) { values[key] as? String ?: defValue }
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            synchronized(values) { (values[key] as? Set<String>)?.toMutableSet() ?: defValues?.toMutableSet() }
        override fun getInt(key: String?, defValue: Int): Int = synchronized(values) { values[key] as? Int ?: defValue }
        override fun getLong(key: String?, defValue: Long): Long = synchronized(values) { values[key] as? Long ?: defValue }
        override fun getFloat(key: String?, defValue: Float): Float = synchronized(values) { values[key] as? Float ?: defValue }
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(values) { values[key] as? Boolean ?: defValue }
        override fun contains(key: String?): Boolean = synchronized(values) { key in values }
        override fun edit(): SharedPreferences.Editor = Editor()
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private object Removed

        private inner class Editor : SharedPreferences.Editor {
            private val changes = mutableMapOf<String, Any?>()
            private var clear = false
            override fun putString(key: String?, value: String?): SharedPreferences.Editor = put(key, value)
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = put(key, values?.toSet())
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = put(key, value)
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = put(key, value)
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = put(key, value)
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = put(key, value)
            override fun remove(key: String?): SharedPreferences.Editor = put(key, Removed)
            override fun clear(): SharedPreferences.Editor = apply { clear = true }
            override fun commit(): Boolean = apply().let { true }
            override fun apply() {
                synchronized(values) {
                    if (clear) values.clear()
                    changes.forEach { (key, value) ->
                        if (value === Removed || value == null) values.remove(key) else values[key] = value
                    }
                }
            }
            private fun put(key: String?, value: Any?): SharedPreferences.Editor = apply { if (key != null) changes[key] = value }
        }
    }

    private class RecordsDns(
        private val scope: kotlinx.coroutines.CoroutineScope,
        private val answer: () -> List<Dns.Record>,
    ) : Dns {
        var queries = 0
        override fun lookup(hostname: String): List<InetAddress> = throw UnknownHostException(hostname)
        override fun newCall(request: Dns.Request): Dns.Call =
            AppDnsCall(scope, request) {
                queries++
                answer()
            }
    }
}
