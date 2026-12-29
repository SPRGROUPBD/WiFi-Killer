package com.example.router

import com.example.data.db.PrayerName
import com.example.data.db.RouterConnectionStatus
import com.example.data.db.RouterIntegrationType
import com.example.data.db.WifiBand

data class RouterConfig(
    val id: Int = 0,
    val routerName: String,
    val routerIp: String,
    val port: Int,
    val useHttps: Boolean,
    val username: String,
    val password: String,
    val integrationType: RouterIntegrationType,
    val customOffEndpoint: String = "",
    val customOnEndpoint: String = "",
    val allowRemoteManagement: Boolean = false
)

data class RouterBandState(
    val band: WifiBand,
    val interfaceName: String,
    val enabled: Boolean,
    val ssid: String? = null
)

data class RouterSystemInfo(
    val connectionType: String = "",
    val connectionDuration: String = "",
    val wanMacAddress: String = "",
    val lanIpAddress: String = "",
    val firmwareVersion: String = "",
    val wanIpAddress: String = "",
    val subnetMask: String = "",
    val defaultGateway: String = "",
    val preferredDns: String = "",
    val alternateDns: String = ""
) {
    fun hasAnyData(): Boolean = listOf(
        connectionType,
        connectionDuration,
        wanMacAddress,
        lanIpAddress,
        firmwareVersion,
        wanIpAddress,
        subnetMask,
        defaultGateway,
        preferredDns,
        alternateDns
    ).any { it.isNotBlank() }
}

data class RouterRadioStatus(
    val reachable: Boolean,
    val authenticated: Boolean,
    val routerModel: String,
    val firmwareVersion: String = "",
    val bands: List<RouterBandState> = emptyList(),
    val errorMessage: String? = null,
    val systemInfo: RouterSystemInfo? = null
) {
    val isAnyWifiEnabled: Boolean
        get() = bands.any { it.enabled }

    fun isBandEnabled(band: WifiBand): Boolean? =
        bands.firstOrNull { it.band == band }?.enabled
}

data class RouterConnectionResult(
    val status: RouterConnectionStatus,
    val model: String,
    val firmwareVersion: String = "",
    val radioStatus: RouterRadioStatus? = null,
    val supportsNativeScheduling: Boolean = false,
    val message: String
)

data class RouterOperationResult(
    val success: Boolean,
    val verifiedStateEnabled: Boolean? = null,
    val routerStatusSummary: String,
    val errorMessage: String? = null,
    val unsupportedReason: String? = null
)

data class CompatibilityCheckItem(
    val label: String,
    val passed: Boolean,
    val detail: String
)

data class CompatibilityReport(
    val integrationType: RouterIntegrationType,
    val isCompatible: Boolean,
    val detectedModel: String,
    val supports24GhzControl: Boolean,
    val supports5GhzControl: Boolean,
    val supportsGuestWifiControl: Boolean,
    val supportsNativeScheduling: Boolean,
    val summary: String,
    val unsupportedExplanation: String? = null,
    val checks: List<CompatibilityCheckItem> = emptyList()
)

data class PrayerWifiWindowSpec(
    val prayerName: PrayerName,
    val offHour: Int,
    val offMinute: Int,
    val onHour: Int,
    val onMinute: Int,
    val bands: Set<WifiBand>
)

data class NativeScheduleResult(
    val installed: Boolean,
    val verified: Boolean,
    val installedJobCount: Int,
    val message: String
)

data class RouterBrandProbeResult(
    val reachable: Boolean,
    val isPublicIpError: Boolean = false,
    val detectedBrand: String,
    val suggestedType: RouterIntegrationType,
    val suggestedPort: Int,
    val suggestedUseHttps: Boolean = false,
    val detail: String
)

interface RouterAdapter {
    val type: RouterIntegrationType
    suspend fun testConnection(config: RouterConfig): RouterConnectionResult
    suspend fun getStatus(config: RouterConfig): RouterRadioStatus
    suspend fun setWifiEnabled(
        config: RouterConfig,
        enabled: Boolean,
        bands: Set<WifiBand>
    ): RouterOperationResult
    suspend fun checkCompatibility(config: RouterConfig): CompatibilityReport
    suspend fun installNativeSchedule(
        config: RouterConfig,
        windows: List<PrayerWifiWindowSpec>
    ): NativeScheduleResult
}
