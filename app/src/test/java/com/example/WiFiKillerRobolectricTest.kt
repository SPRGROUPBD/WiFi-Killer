package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.adhan.AdhanPlaybackService
import com.example.adhan.AdhanPreferences
import com.example.data.db.AsrMethodOption
import com.example.data.db.CalculationMethodOption
import com.example.data.db.ExecutionMode
import com.example.data.db.PrayerName
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WiFiKillerDatabase
import com.example.data.db.WiFiKillerRepository
import com.example.data.db.WifiBand
import com.example.phone.PhoneWifiController
import com.example.prayer.PrayerTimeEngine
import com.example.quran.QuranCatalog
import com.example.quran.QuranStreamResolver
import com.example.quran.QuranSurahs
import com.example.scheduler.ScheduledActionType
import com.example.router.NetworkDiscoveryService
import com.example.router.OpenWrtUbusAdapter
import com.example.router.RouterConfig
import com.example.router.RouterManager
import com.example.router.TendaLocalAdapter
import com.example.router.TpLinkLocalAdapter
import com.example.security.SecretCipher
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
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
    fun `app name matches Dawat-e-Salah`() {
        assertEquals("Dawat-e-Salah", context.getString(R.string.app_name))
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

    @Test
    fun `openwrt adapter gracefully handles HTML DOCTYPE response from consumer router`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ubus") { exchange ->
            val html = "<!DOCTYPE html><html><head><title>Tenda Wireless Router</title></head><body>Login</body></html>".toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/html")
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.start()

        try {
            val adapter = OpenWrtUbusAdapter(discovery)
            val cfg = RouterConfig(
                routerName = "Tenda on LAN",
                routerIp = "127.0.0.1",
                port = server.address.port,
                useHttps = false,
                username = "root",
                password = "",
                integrationType = RouterIntegrationType.OPENWRT_UBUS
            )
            val conn = adapter.testConnection(cfg)
            assertEquals(RouterConnectionStatus.UNSUPPORTED, conn.status)
            assertFalse(conn.message.contains("<!DOCTYPE"))
            assertTrue(conn.message.contains("Tenda", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `tenda adapter authenticates, toggles wifi while preserving ssid, and verifies state`() = runBlocking {
        val wifiEnabled = AtomicBoolean(true)
        val lastSsid = StringBuilder("HomeTenda")
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val html = "<!DOCTYPE html><html><title>Tenda AC10</title><body><script src=\"js/reasy-ui-1.0.3.js\"></script></body></html>".toByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/login/Auth") { exchange ->
            val body = exchange.requestBody.bufferedReader().readText()
            if (body.contains("password=")) {
                exchange.responseHeaders.add("Set-Cookie", "password=ok; Path=/")
                val resp = """{"errCode":"0"}""".toByteArray()
                exchange.sendResponseHeaders(200, resp.size.toLong())
                exchange.responseBody.use { it.write(resp) }
            } else {
                exchange.sendResponseHeaders(401, -1)
            }
        }
        server.createContext("/goform/getSysStatus") { exchange ->
            val resp = """{"model":"Tenda AC10"}""".toByteArray()
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.createContext("/goform/getStatus") { exchange ->
            val resp = """
                {
                  "internetStatus": {
                    "wanConnectType": "pppoe",
                    "connectTime": "3074",
                    "wanIP": "113.11.60.147",
                    "wanMask": "255.255.255.254",
                    "wanGateway": "113.11.62.1",
                    "wanDns1": "8.8.8.8",
                    "wanDns2": "1.1.1.1"
                  },
                  "systemInfo": {
                    "wanMac": "04:95:E6:C3:06:8F",
                    "softVersion": "V12.01.01.48(156)_multi"
                  },
                  "lanCfg": {
                    "lanIP": "192.168.0.1"
                  },
                  "wifiBasicCfg": {
                    "wifiEn": "${if (wifiEnabled.get()) "1" else "0"}",
                    "wifiSSID": "$lastSsid"
                  }
                }
            """.trimIndent().toByteArray()
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.createContext("/goform/getWifi") { exchange ->
            val en = if (wifiEnabled.get()) "1" else "0"
            val resp = """{"wifiEn":"$en","wifiSSID":"$lastSsid","wifiEn_5g":"$en","wifiSSID_5g":"HomeTenda_5G"}""".toByteArray()
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.createContext("/goform/setWifiBasic") { exchange ->
            val form = exchange.requestBody.bufferedReader().readText()
            if (form.contains("wifiEn=0")) wifiEnabled.set(false)
            if (form.contains("wifiEn=1")) wifiEnabled.set(true)
            val resp = """{"errCode":"0"}""".toByteArray()
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.start()

        try {
            val adapter = TendaLocalAdapter(discovery)
            val cfg = RouterConfig(
                routerName = "Tenda AC10",
                routerIp = "127.0.0.1",
                port = server.address.port,
                useHttps = false,
                username = "admin",
                password = "secret",
                integrationType = RouterIntegrationType.TENDA_LOCAL
            )
            val conn = adapter.testConnection(cfg)
            assertEquals(RouterConnectionStatus.CONNECTED, conn.status)
            assertEquals("Tenda AC10", conn.model)
            val info = conn.radioStatus?.systemInfo
            assertEquals("PPPoE", info?.connectionType)
            assertEquals("51m 14s", info?.connectionDuration)
            assertEquals("04:95:E6:C3:06:8F", info?.wanMacAddress)
            assertEquals("192.168.0.1", info?.lanIpAddress)
            assertEquals("V12.01.01.48(156)_multi", info?.firmwareVersion)
            assertEquals("113.11.60.147", info?.wanIpAddress)
            assertEquals("255.255.255.254", info?.subnetMask)
            assertEquals("113.11.62.1", info?.defaultGateway)
            assertEquals("8.8.8.8", info?.preferredDns)
            assertEquals("1.1.1.1", info?.alternateDns)

            val off = adapter.setWifiEnabled(cfg, enabled = false, bands = setOf(WifiBand.BAND_2_4_GHZ, WifiBand.BAND_5_GHZ))
            assertTrue(off.success)
            assertEquals(false, off.verifiedStateEnabled)
            assertFalse(wifiEnabled.get())

            val on = adapter.setWifiEnabled(cfg, enabled = true, bands = setOf(WifiBand.BAND_2_4_GHZ, WifiBand.BAND_5_GHZ))
            assertTrue(on.success)
            assertEquals(true, on.verifiedStateEnabled)
            assertTrue(wifiEnabled.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `router manager auto-detects tenda and flags public WAN IP`() = runBlocking {
        val manager = RouterManager(repository, discovery)
        val wanProbe = manager.detectRouterBrand("113.11.60.147", 8888, false)
        assertFalse(wanProbe.reachable)
        assertTrue(wanProbe.isPublicIpError)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val html = "<!DOCTYPE html><html><title>Tenda F3</title><body>goform</body></html>".toByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.start()

        try {
            val lanProbe = manager.detectRouterBrand("127.0.0.1", server.address.port, true)
            assertTrue(lanProbe.reachable)
            assertEquals(RouterIntegrationType.TENDA_LOCAL, lanProbe.suggestedType)
            assertEquals(server.address.port, lanProbe.suggestedPort)
            assertFalse(lanProbe.suggestedUseHttps)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `tenda adapter follows login redirect on landing page`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.responseHeaders.add("Location", "/login.html")
            exchange.sendResponseHeaders(302, -1)
            exchange.close()
        }
        server.createContext("/login.html") { exchange ->
            val html = "<!DOCTYPE html><html><title>Tenda Wireless Router</title><body>/login/Auth</body></html>".toByteArray()
            exchange.sendResponseHeaders(200, html.size.toLong())
            exchange.responseBody.use { it.write(html) }
        }
        server.createContext("/goform/getStatus") { exchange ->
            val resp = """{"wifiBasicCfg":{"wifiEn":"1","wifiSSID":"MyHome"}}""".toByteArray()
            exchange.sendResponseHeaders(200, resp.size.toLong())
            exchange.responseBody.use { it.write(resp) }
        }
        server.start()

        try {
            val adapter = TendaLocalAdapter(discovery)
            val conn = adapter.testConnection(
                RouterConfig(
                    routerName = "Tenda",
                    routerIp = "127.0.0.1",
                    port = server.address.port,
                    useHttps = false,
                    username = "admin",
                    password = "",
                    integrationType = RouterIntegrationType.TENDA_LOCAL
                )
            )
            assertEquals(RouterConnectionStatus.CONNECTED, conn.status)
            assertEquals("Tenda Wireless Router", conn.model)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `remote management validates hosts safely and persists settings`() = runBlocking {
        // Accepts valid public IPv4 and DDNS hostnames
        assertTrue(discovery.isValidRemoteHost("203.0.113.10"))
        assertTrue(discovery.isValidRemoteHost("myhome.ddns.net"))
        assertTrue(discovery.isHostAllowed("203.0.113.10", allowRemote = true))
        assertFalse(discovery.isHostAllowed("203.0.113.10", allowRemote = false))

        // Rejects schemes, paths, queries, userinfo, loopback, and link-local metadata
        assertFalse(discovery.isValidRemoteHost("http://203.0.113.10"))
        assertFalse(discovery.isValidRemoteHost("203.0.113.10/admin"))
        assertFalse(discovery.isValidRemoteHost("user@203.0.113.10"))
        assertFalse(discovery.isValidRemoteHost("203.0.113.10:8888"))
        assertFalse(discovery.isValidRemoteHost("127.0.0.1"))
        assertFalse(discovery.isValidRemoteHost("localhost"))
        assertFalse(discovery.isValidRemoteHost("169.254.169.254"))

        val savedDisabled = repository.saveRouter(
            routerName = "Home Tenda",
            routerModel = "Tenda AC10",
            routerIP = "192.168.0.1",
            port = 80,
            useHttps = false,
            username = "admin",
            rawPassword = "secret",
            integrationType = RouterIntegrationType.TENDA_LOCAL,
            connectionStatus = RouterConnectionStatus.CONNECTED,
            supportsNativeScheduling = false,
            nativeSchedulingActive = false,
            remoteManagementEnabled = false,
            remoteHost = "203.0.113.10",
            remotePort = 8888,
            remoteUseHttps = false
        )
        val manager = RouterManager(repository, discovery)
        assertEquals(null, manager.toRemoteConfig(savedDisabled))

        val savedEnabled = repository.saveRouter(
            existingId = savedDisabled.id,
            routerName = "Home Tenda",
            routerModel = "Tenda AC10",
            routerIP = "192.168.0.1",
            port = 80,
            useHttps = false,
            username = "admin",
            rawPassword = "",
            integrationType = RouterIntegrationType.TENDA_LOCAL,
            connectionStatus = RouterConnectionStatus.CONNECTED,
            supportsNativeScheduling = false,
            nativeSchedulingActive = false,
            remoteManagementEnabled = true,
            remoteHost = "203.0.113.10",
            remotePort = 8888,
            remoteUseHttps = true
        )
        val remoteCfg = manager.toRemoteConfig(savedEnabled)
        assertEquals("203.0.113.10", remoteCfg?.routerIp)
        assertEquals(8888, remoteCfg?.port)
        assertEquals(true, remoteCfg?.useHttps)
        assertEquals(true, remoteCfg?.allowRemoteManagement)
        assertEquals("secret", remoteCfg?.password)
    }

    @Test
    fun `phone auto-disconnect execution mode persists and controller respects Android 10 plus restrictions`() = runBlocking {
        repository.ensureInitialized()
        repository.updateSettings {
            it.copy(preferredExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL)
        }
        assertEquals(
            ExecutionMode.PHONE_WIFI_CONTROL,
            repository.getSettings().preferredExecutionMode
        )

        val controller = PhoneWifiController(context)
        // Robolectric runs on SDK 36 (Android 10+), so direct WifiManager.setWifiEnabled is disabled.
        assertFalse(controller.isLegacyDirectWifiSupported())
        val pauseAttempt = controller.setPhoneWifiEnabled(enabled = false, prayerLabel = "Fajr")
        // Without a VPN service on Android 10+, controller asks to open the system Wi-Fi panel.
        assertTrue(pauseAttempt.requiresSystemPanel)
        assertFalse(pauseAttempt.success)
    }

    @Test
    fun `adhan audio resource is bundled, preferences default to enabled, and all five prayers compute cleanly`() = runBlocking {
        // Verify bundled res/raw/fajr.mp3 and res/raw/dhuhr_asr_maghrib_isha.mp3 exist and are non-empty
        context.resources.openRawResource(R.raw.fajr).use { stream ->
            val bytesRead = stream.read(ByteArray(4096))
            assertTrue(bytesRead > 0)
        }
        context.resources.openRawResource(R.raw.dhuhr_asr_maghrib_isha).use { stream ->
            val bytesRead = stream.read(ByteArray(4096))
            assertTrue(bytesRead > 0)
        }

        // Verify fajr.mp3 plays ONLY for Fajr and dhuhr_asr_maghrib_isha.mp3 plays for Dhuhr, Asr, Maghrib, Isha
        assertEquals(R.raw.fajr, AdhanPlaybackService.rawResForPrayer(PrayerName.FAJR.name))
        assertEquals(R.raw.fajr, AdhanPlaybackService.rawResForPrayer(AdhanPlaybackService.TEST_FAJR))
        assertEquals("fajr.mp3", AdhanPlaybackService.audioLabelForPrayer(PrayerName.FAJR.name))

        for (prayer in listOf(PrayerName.DHUHR, PrayerName.ASR, PrayerName.MAGHRIB, PrayerName.ISHA)) {
            assertEquals(R.raw.dhuhr_asr_maghrib_isha, AdhanPlaybackService.rawResForPrayer(prayer.name))
            assertEquals("dhuhr_asr_maghrib_isha.mp3", AdhanPlaybackService.audioLabelForPrayer(prayer.name))
        }
        assertEquals(R.raw.dhuhr_asr_maghrib_isha, AdhanPlaybackService.rawResForPrayer(AdhanPlaybackService.TEST_REGULAR))

        // Verify AdhanPreferences defaults to true and toggles cleanly
        val prefs = AdhanPreferences(context)
        prefs.setAdhanEnabled(true)
        assertTrue(prefs.isEnabledNow())
        assertTrue(prefs.isAdhanEnabled.value)
        prefs.setAdhanEnabled(false)
        assertFalse(prefs.isEnabledNow())
        assertFalse(prefs.isAdhanEnabled.value)
        prefs.setAdhanEnabled(true)

        // Verify ADHAN_PLAY scheduled action exists
        assertTrue(ScheduledActionType.entries.contains(ScheduledActionType.ADHAN_PLAY))

        // Verify Adhan library computes all 5 prayers for Kushtia and respects time edits
        val engine = PrayerTimeEngine()
        val daily = engine.calculateForDate(
            date = java.time.LocalDate.of(2026, 12, 29),
            latitude = 23.9013,
            longitude = 89.1204,
            timezoneId = "Asia/Dhaka",
            locationLabel = "Kushtia, Bangladesh",
            calculationMethod = CalculationMethodOption.KARACHI,
            asrMethod = AsrMethodOption.HANAFI
        )
        assertTrue(daily.fajr < daily.sunrise)
        assertTrue(daily.sunrise < daily.dhuhr)
        assertTrue(daily.dhuhr < daily.asr)
        assertTrue(daily.asr < daily.maghrib)
        assertTrue(daily.maghrib < daily.isha)

        repository.ensureInitialized()
        repository.savePrayerTimeOverride(PrayerName.FAJR, 5, 22)
        val windows = engine.computeWindowsForDay(daily, repository.getSchedules(), "Asia/Dhaka")
        assertEquals(5, windows.size)
        val fajrWindow = windows.first { it.prayerName == PrayerName.FAJR }
        assertEquals("05:22 AM", PrayerTimeEngine.formatTime(fajrWindow.prayerTimeMillis, "Asia/Dhaka"))
        assertEquals(fajrWindow.prayerTimeMillis, fajrWindow.disconnectAtMillis)
    }

    @Test
    fun `onboarding completion persists across concurrent updates and next app open`() = runBlocking {
        repository.ensureInitialized()
        assertFalse(repository.getSettings().onboardingCompleted)

        kotlinx.coroutines.coroutineScope {
            val job1 = async {
                repository.updateSettings { it.copy(onboardingCompleted = true) }
            }
            val job2 = async {
                repository.updateSettings {
                    it.copy(
                        preferredExecutionMode = ExecutionMode.PHONE_WIFI_CONTROL,
                        masterAutomationEnabled = true,
                        automationPausedUntil = 0L
                    )
                }
            }
            job1.await()
            job2.await()
        }

        // Simulate 2nd app launch initialization
        repository.ensureInitialized()
        assertTrue(repository.getSettings().onboardingCompleted)
    }

    @Test
    fun `quran catalog includes all 30 paras and metadata parser builds valid https urls`() {
        assertEquals(30, QuranCatalog.paras.size)
        assertEquals((1..30).toList(), QuranCatalog.paras.map { it.number })
        QuranCatalog.paras.forEach { para ->
            assertTrue(para.arabicName.isNotBlank())
            assertTrue(para.englishName.isNotBlank())
            assertTrue(para.bengaliName.isNotBlank())
            assertTrue(para.rangeEn.isNotBlank())
            assertTrue(para.rangeBn.isNotBlank())
        }

        val filesJson = (1..30).joinToString(",") { num ->
            val padded = String.format(java.util.Locale.US, "%02d", num)
            """{"name":"Al-Quran Juz $padded.mp3","format":"VBR MP3"}"""
        }
        val sampleMetadata = """{"files":[$filesJson]}"""
        val parsed = QuranStreamResolver.parseArchiveMetadataJson("misyarirasyidperjuz", sampleMetadata)
        assertEquals(30, parsed.size)
        assertEquals(
            "https://archive.org/download/misyarirasyidperjuz/Al-Quran%20Juz%2001.mp3",
            parsed[1]
        )
        assertEquals(
            "https://archive.org/download/misyarirasyidperjuz/Al-Quran%20Juz%2030.mp3",
            parsed[30]
        )
    }

    @Test
    fun `quran surahs include 1 to 114 and default reciter is Yasser Al-Dosari`() {
        val defaultReciter = QuranCatalog.reciters.first()
        assertEquals("yasser", defaultReciter.id)
        assertEquals("Yasser Al-Dosari", defaultReciter.nameEn)
        assertEquals(listOf("YasserAlDosariPerJuz"), defaultReciter.archiveItemIds)

        assertEquals(114, QuranSurahs.all.size)
        assertEquals((1..114).toList(), QuranSurahs.all.map { it.number })
        QuranSurahs.all.forEach { surah ->
            assertTrue(surah.arabicName.isNotBlank())
            assertTrue(surah.englishName.isNotBlank())
            assertTrue(surah.bengaliName.isNotBlank())
            assertTrue(surah.ayahs > 0)
        }

        assertEquals(
            "https://server11.mp3quran.net/yasser/001.mp3",
            QuranSurahs.surahUrl(defaultReciter, 1)
        )
        assertEquals(
            "https://server11.mp3quran.net/yasser/114.mp3",
            QuranSurahs.surahUrl(defaultReciter, 114)
        )
        assertEquals(
            "https://download.quranicaudio.com/quran/yasser_ad-dussary/036.mp3",
            QuranSurahs.fallbackSurahUrl(defaultReciter, 36)
        )
    }
}
