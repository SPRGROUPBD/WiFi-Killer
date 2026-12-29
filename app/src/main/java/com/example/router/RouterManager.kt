package com.example.router

import com.example.data.db.RouterEntity
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WiFiKillerRepository
import com.example.data.db.WifiBand

/**
 * Coordinates modular RouterAdapter instances without exposing or logging raw credentials.
 */
class RouterManager(
    private val repository: WiFiKillerRepository,
    val networkDiscovery: NetworkDiscoveryService
) {
    private val adapters: Map<RouterIntegrationType, RouterAdapter> = mapOf(
        RouterIntegrationType.OPENWRT_UBUS to OpenWrtUbusAdapter(networkDiscovery),
        RouterIntegrationType.MIKROTIK_API to MikroTikRouterOsAdapter(networkDiscovery),
        RouterIntegrationType.TPLINK_LOCAL to TpLinkLocalAdapter(networkDiscovery),
        RouterIntegrationType.CUSTOM_HTTP_API to CustomCompatibleApiAdapter(networkDiscovery)
    )

    fun adapterFor(type: RouterIntegrationType): RouterAdapter =
        adapters.getValue(type)

    fun toConfig(router: RouterEntity): RouterConfig {
        val decryptedPassword = repository.decryptRouterPassword(router)
        return RouterConfig(
            id = router.id,
            routerName = router.routerName,
            routerIp = router.routerIP,
            port = router.port,
            useHttps = router.useHttps,
            username = router.username,
            password = decryptedPassword,
            integrationType = router.integrationType,
            customOffEndpoint = router.customOffEndpoint,
            customOnEndpoint = router.customOnEndpoint
        )
    }

    suspend fun testConnection(config: RouterConfig): RouterConnectionResult =
        adapterFor(config.integrationType).testConnection(config)

    suspend fun getStatus(router: RouterEntity): RouterRadioStatus =
        adapterFor(router.integrationType).getStatus(toConfig(router))

    suspend fun setWifiEnabled(
        router: RouterEntity,
        enabled: Boolean,
        bands: Set<WifiBand>
    ): RouterOperationResult =
        adapterFor(router.integrationType).setWifiEnabled(toConfig(router), enabled, bands)

    suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport =
        adapterFor(config.integrationType).checkCompatibility(config)

    suspend fun installNativeSchedule(
        router: RouterEntity,
        windows: List<PrayerWifiWindowSpec>
    ): NativeScheduleResult =
        adapterFor(router.integrationType).installNativeSchedule(toConfig(router), windows)
}
