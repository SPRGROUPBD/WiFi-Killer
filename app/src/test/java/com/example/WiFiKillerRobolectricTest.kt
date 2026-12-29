package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PrayerName
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WiFiKillerDatabase
import com.example.data.db.WiFiKillerRepository
import com.example.data.db.WifiBand
import com.example.prayer.PrayerTimeEngine
import com.example.router.NetworkDiscoveryService
import com.example.router.OpenWrtUbusAdapter
import com.example.router.RouterConfig
import com.example.router.TpLinkLocalAdapter
import com.example.security.SecretCipher
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WiFiKillerRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: WiFiKillerDatabase
    private lateinit var repository: WiFiKillerRepository
    private lateinit var discovery: NetworkDiscoveryService

    private val testCipher = object : SecretCipher {
        override fun encrypt(plaintext: String): String = "enc:$plaintext"
        override fun decrypt(ciphertext: String): String = ciphertext.removePrefix("enc:")
        override fun isHardwareBackedOrKeystoreReady(): Boolean = true
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = WiFiKillerDatabase.buildInMemory(context)
        repository = WiFiKillerRepository(db, testCipher, PrayerTimeEngine())
        discovery = NetworkDiscoveryService(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches WiFi Killer`() {
        assertEquals("WiFi Killer", context.getString(R.string.app_name))
    }

    @Test
    fun `repository initializes Kushtia defaults and deduplicates executed events`() = runBlocking {
        repository.ensureInitialized()
        val settings = repository.getSettings()
        assertEquals("Kushtia, Bangladesh", settings.locationName)
        assertEquals("Asia/Dhaka", settings.timezoneId)
        assertEquals(5, repository.getSchedules().size)
        assertEquals(7, repository.getUpcomingWeek(settings.timezoneId).size)

        val key = "2026-12-28_FAJR_WIFI_OFF"
        assertFalse(repository.wasEventAlreadyExecuted(key))
        repository.logEvent("FAJR", "WIFI_OFF", "WiFi Radio OFF", "SUCCESS", eventKey = key)
        assertTrue(repository.wasEventAlreadyExecuted(key))
    }

    @Test
    fun `repository saves and resets manual prayer time override`() = runBlocking {
        repository.ensureInitialized()
        val edited = repository.savePrayerTimeOverride(PrayerName.FAJR, 5, 18)
        assertEquals(5, edited.overrideHour)
        assertEquals(18, edited.overrideMinute)
        assertEquals(0, edited.manualTimeAdjustment)

        val loaded = repository.getSchedules().first { it.prayerName == PrayerName.FAJR }
        assertEquals(5, loaded.overrideHour)
        assertEquals(18, loaded.overrideMinute)

        val reset = repository.resetPrayerTimeToAuto(PrayerName.FAJR)
        assertEquals(null, reset.overrideHour)
        assertEquals(null, reset.overrideMinute)
        assertEquals(0, reset.manualTimeAdjustment)
    }

    @Test
    fun `network discovery restricts hosts to safe local LAN addresses`() {
        assertTrue(discovery.isSafeLocalOrPrivateHost("192.168.1.1"))
        assertTrue(discovery.isSafeLocalOrPrivateHost("10.0.0.1"))
        assertTrue(discovery.isSafeLocalOrPrivateHost("127.0.0.1"))
        assertFalse(discovery.isSafeLocalOrPrivateHost("8.8.8.8"))
        assertFalse(discovery.isSafeLocalOrPrivateHost("example.com"))
    }

    @Test
    fun `openwrt adapter authenticates, toggles radio, verifies state, and handles bad credentials`() = runBlocking {
        val radioDisabled = AtomicBoolean(false)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ubus") { exchange ->
            val reqJson = JSONObject(exchange.requestBody.bufferedReader().readText())
            val params = reqJson.getJSONArray("params")
            val obj = params.getString(1)
            val method = params.getString(2)
            val args = params.getJSONObject(3)

            val respJson = when {
                obj == "session" && method == "login" -> {
                    val user = args.optString("username")
                    val pass = args.optString("password")
                    if (user == "root" && pass == "secret123") {
                        JSONObject().put("result", JSONArray().put(0).put(JSONObject().put("ubus_rpc_session", "tok_1")))
                    } else {
                        JSONObject().put("result", JSONArray().put(6))
                    }
                }
                obj == "system" && method == "board" -> {
                    JSONObject().put(
                        "result",
                        JSONArray().put(0).put(
                            JSONObject().put("model", "GL.iNet GL-MT3000")
                                .put("release", JSONObject().put("description", "OpenWrt 23.05"))
                        )
                    )
                }
                obj == "network.wireless" && method == "status" -> {
                    val disabled = radioDisabled.get()
                    val radio = JSONObject()
                        .put("up", !disabled)
                        .put("disabled", disabled)
                        .put("config", JSONObject().put("band", "2g").put("channel", 6))
                        .put("interfaces", JSONArray())
                    JSONObject().put("result", JSONArray().put(0).put(JSONObject().put("radio0", radio)))
                }
                obj == "uci" && method == "get" -> {
                    val radioSec = JSONObject()
                        .put(".type", "wifi-device")
                        .put("band", "2g")
                        .put("disabled", if (radioDisabled.get()) "1" else "0")
                    JSONObject().put(
                        "result",
                        JSONArray().put(0).put(JSONObject().put("values", JSONObject().put("radio0", radioSec)))
                    )
                }
                obj == "uci" && method == "set" -> {
                    val d = args.getJSONObject("values").optString("disabled")
                    radioDisabled.set(d == "1")
                    JSONObject().put("result", JSONArray().put(0))
                }
                else -> JSONObject().put("result", JSONArray().put(0))
            }
            val bytes = respJson.toString().toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()

        try {
            val adapter = OpenWrtUbusAdapter(discovery)
            val validCfg = RouterConfig(
                routerName = "Test OpenWrt",
                routerIp = "127.0.0.1",
                port = server.address.port,
                useHttps = false,
                username = "root",
                password = "secret123",
                integrationType = RouterIntegrationType.OPENWRT_UBUS
            )

            val conn = adapter.testConnection(validCfg)
            assertEquals(RouterConnectionStatus.CONNECTED, conn.status)
            assertEquals("GL.iNet GL-MT3000", conn.model)

            val offResult = adapter.setWifiEnabled(validCfg, enabled = false, bands = setOf(WifiBand.BAND_2_4_GHZ))
            assertTrue(offResult.success)
            assertEquals(false, offResult.verifiedStateEnabled)
            assertTrue(radioDisabled.get())

            val onResult = adapter.setWifiEnabled(validCfg, enabled = true, bands = setOf(WifiBand.BAND_2_4_GHZ))
            assertTrue(onResult.success)
            assertEquals(true, onResult.verifiedStateEnabled)
            assertFalse(radioDisabled.get())

            val badCreds = adapter.testConnection(validCfg.copy(password = "wrong"))
            assertEquals(RouterConnectionStatus.AUTH_FAILED, badCreds.status)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `tplink adapter honestly marks encrypted firmware as unsupported`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val html = "<html><title>TP-Link Archer C6</title><script>su.encrypt.rsa()</script></html>".toByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.start()

        try {
            val adapter = TpLinkLocalAdapter(discovery)
            val cfg = RouterConfig(
                routerName = "Archer C6",
                routerIp = "127.0.0.1",
                port = server.address.port,
                useHttps = false,
                username = "admin",
                password = "password",
                integrationType = RouterIntegrationType.TPLINK_LOCAL
            )
            val conn = adapter.testConnection(cfg)
            assertEquals(RouterConnectionStatus.UNSUPPORTED, conn.status)
            assertTrue(conn.message.contains("encrypted", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }
}
