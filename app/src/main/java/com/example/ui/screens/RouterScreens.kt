package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.data.db.RouterIntegrationType
import com.example.i18n.AppStrings
import com.example.i18n.UiText
import com.example.router.NetworkDiscoveryService
import com.example.ui.MainUiState
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.WiFiKillerTopBar
import com.example.ui.theme.JetBrainsMono

/**
 * Screen 4: Router Setup
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouterSetupScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onDetectGateway: () -> Unit,
    onAutoDetectBrand: (routerIp: String, port: Int, useHttps: Boolean) -> Unit,
    onRefreshStatus: () -> Unit,
    onTestRemote: (
        remoteHost: String,
        remotePort: Int,
        remoteUseHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOffEndpoint: String,
        customOnEndpoint: String
    ) -> Unit,
    onTestAndSave: (
        routerName: String,
        routerIp: String,
        port: Int,
        useHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOffEndpoint: String,
        customOnEndpoint: String,
        remoteManagementEnabled: Boolean,
        remoteHost: String,
        remotePort: Int,
        remoteUseHttps: Boolean
    ) -> Unit,
    onOpenCompatibility: () -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val existing = state.router

    var integrationType by remember(existing?.integrationType) {
        mutableStateOf(existing?.integrationType ?: RouterIntegrationType.OPENWRT_UBUS)
    }
    var routerName by remember(existing?.routerName) {
        mutableStateOf(existing?.routerName ?: "Home Router")
    }
    var routerIp by remember(existing?.routerIP) {
        mutableStateOf(existing?.routerIP ?: state.networkInfo.gatewayIp ?: "192.168.0.1")
    }
    var portText by remember(existing?.port) {
        mutableStateOf(
            (existing?.port ?: defaultPortFor(integrationType, existing?.useHttps ?: false)).toString()
        )
    }
    var useHttps by remember(existing?.useHttps) {
        mutableStateOf(existing?.useHttps ?: false)
    }
    var username by remember(existing?.username) {
        mutableStateOf(existing?.username ?: defaultUsernameFor(integrationType))
    }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var customOff by remember(existing?.customOffEndpoint) {
        mutableStateOf(existing?.customOffEndpoint ?: "/api/wifi/off")
    }
    var customOn by remember(existing?.customOnEndpoint) {
        mutableStateOf(existing?.customOnEndpoint ?: "/api/wifi/on")
    }
    var remoteEnabled by remember(existing?.remoteManagementEnabled) {
        mutableStateOf(existing?.remoteManagementEnabled ?: false)
    }
    var remoteHost by remember(existing?.remoteHost) {
        mutableStateOf(existing?.remoteHost ?: "")
    }
    var remotePortText by remember(existing?.remotePort) {
        mutableStateOf((existing?.remotePort ?: 8888).toString())
    }
    var remoteUseHttps by remember(existing?.remoteUseHttps) {
        mutableStateOf(existing?.remoteUseHttps ?: false)
    }
    var applyProbeNext by remember { mutableStateOf(false) }

    // Auto-fill gateway IP if no router is saved yet and Wi-Fi gateway becomes available
    LaunchedEffect(state.networkInfo.gatewayIp) {
        val gw = state.networkInfo.gatewayIp
        if (existing == null && !gw.isNullOrBlank()) {
            routerIp = gw
        }
    }

    // Apply auto-detected router brand when user clicked Detect Brand
    LaunchedEffect(state.detectedRouterProbe) {
        val probe = state.detectedRouterProbe
        if (applyProbeNext && probe != null && probe.reachable) {
            integrationType = probe.suggestedType
            portText = probe.suggestedPort.toString()
            useHttps = probe.suggestedUseHttps
            if (username.isBlank() || username == "root" || username == "admin") {
                username = defaultUsernameFor(probe.suggestedType)
            }
            if (routerName == "Home Router" || routerName.isBlank()) {
                routerName = probe.detectedBrand
            }
            applyProbeNext = false
        } else if (applyProbeNext && probe != null) {
            applyProbeNext = false
        }
    }

    val isPublicIpv4 = isLikelyPublicIpv4(routerIp)

    Scaffold(
        topBar = {
            WiFiKillerTopBar(title = strings.setupRouter, onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.isRouterBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            // Local LAN Privacy Banner
            item {
                SectionCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = strings.localNetworkNotice,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Gateway & Brand Auto-Detection
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBn) "লোকাল নেটওয়ার্ক ও রাউটার শনাক্তকরণ" else "Local Network Discovery",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            StatusPill(
                                label = if (state.networkInfo.onWifi) "WiFi Active" else "No WiFi",
                                containerColor = if (state.networkInfo.onWifi) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                                contentColor = if (state.networkInfo.onWifi) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onErrorContainer
                                }
                            )
                        }
                        Text(
                            text = if (state.networkInfo.gatewayIp != null) {
                                "${if (isBn) "শনাক্তকৃত গেটওয়ে:" else "Detected Gateway:"} ${state.networkInfo.gatewayIp}"
                            } else {
                                if (isBn) "গেটওয়ে IP পাওয়া যায়নি। ম্যানুয়ালি লিখুন (যেমন 192.168.0.1)।" else "No WiFi gateway detected. Enter router IP manually (e.g. 192.168.0.1)."
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onDetectGateway()
                                    state.networkInfo.gatewayIp?.let { routerIp = it }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("router_detect_gateway_button")
                            ) {
                                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isBn) "গেটওয়ে খুঁজুন" else "Detect Gateway",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val candidate = if (isPublicIpv4 || routerIp.isBlank()) {
                                        state.networkInfo.gatewayIp ?: "192.168.0.1"
                                    } else {
                                        routerIp
                                    }
                                    routerIp = candidate
                                    applyProbeNext = true
                                    val parsedPort = portText.toIntOrNull() ?: 80
                                    onAutoDetectBrand(candidate, parsedPort, useHttps)
                                },
                                enabled = !state.isRouterBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("router_auto_brand_button")
                            ) {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isBn) "ব্র্যান্ড খুঁজুন" else "Detect Brand",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        val probe = state.detectedRouterProbe
                        if (probe != null) {
                            Text(
                                text = "${probe.detectedBrand}: ${probe.detail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (probe.reachable) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }
                }
            }

            // Integration Type Selector
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBn) "রাউটার প্রোটোকল / ব্র্যান্ড নির্বাচন করুন" else "Router Brand / Protocol",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RouterIntegrationType.entries.forEach { type ->
                                FilterChip(
                                    selected = integrationType == type,
                                    onClick = {
                                        integrationType = type
                                        useHttps = false
                                        portText = defaultPortFor(type, false).toString()
                                        if (username.isBlank() || username == "root" || username == "admin") {
                                            username = defaultUsernameFor(type)
                                        }
                                    },
                                    label = { Text(AppStrings.integrationLabel(type, lang)) },
                                    modifier = Modifier.testTag("router_type_${type.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = when (integrationType) {
                                RouterIntegrationType.OPENWRT_UBUS ->
                                    "Requires OpenWrt /ubus RPC on LAN (usually 192.168.1.1, user: root)."
                                RouterIntegrationType.MIKROTIK_API ->
                                    "Uses RouterOS API port 8728 (TLS 8729) with native scheduling."
                                RouterIntegrationType.TENDA_LOCAL ->
                                    "Supports Tenda models (e.g. V12.01.01.xx, F3, N301, AC6/AC10) exposing /goform/ web APIs on your LAN IP (usually 192.168.0.1, port 80, user: admin)."
                                RouterIntegrationType.TPLINK_LOCAL ->
                                    "Supports legacy TP-Link userRpm HTTP models (usually 192.168.0.1 or 192.168.1.1, user: admin)."
                                RouterIntegrationType.CUSTOM_HTTP_API ->
                                    "For D-Link, Netis, ASUS, Mercusys, Huawei, or Home Assistant via local LAN HTTP POST endpoints."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Credentials & Endpoint Form
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = routerName,
                            onValueChange = { routerName = it },
                            label = { Text(if (isBn) "রাউটারের নাম" else "Router Label") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("router_name_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = routerIp,
                                onValueChange = { routerIp = it },
                                label = { Text(if (isBn) "লোকাল রাউটার IP" else "Local Router IP") },
                                isError = isPublicIpv4,
                                singleLine = true,
                                modifier = Modifier
                                    .weight(2f)
                                    .testTag("router_ip_input")
                            )
                            OutlinedTextField(
                                value = portText,
                                onValueChange = { portText = it.filter(Char::isDigit) },
                                label = { Text(if (isBn) "পোর্ট" else "Port") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("router_port_input")
                            )
                        }

                        if (isPublicIpv4) {
                            SectionCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isBn) {
                                                "$routerIp একটি পাবলিক/ISP IP। লোকাল রাউটার IP ব্যবহার করুন (যেমন ${state.networkInfo.gatewayIp ?: "192.168.0.1"})।"
                                            } else {
                                                "$routerIp is a public/WAN IP, not your local router LAN IP. Use ${state.networkInfo.gatewayIp ?: "192.168.0.1"}."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    val gw = state.networkInfo.gatewayIp
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (!gw.isNullOrBlank()) {
                                            TextButton(
                                                onClick = {
                                                    routerIp = gw
                                                    portText = defaultPortFor(integrationType, useHttps).toString()
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Use $gw")
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                remoteEnabled = true
                                                remoteHost = routerIp.trim()
                                                if (portText != "80" && portText.isNotBlank()) {
                                                    remotePortText = portText
                                                }
                                                remoteUseHttps = useHttps
                                                routerIp = gw ?: "192.168.0.1"
                                                useHttps = false
                                                portText = defaultPortFor(integrationType, false).toString()
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("router_move_to_remote_button")
                                        ) {
                                            Text(if (isBn) "রিমোটে সরান" else "Move to Remote")
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (integrationType == RouterIntegrationType.MIKROTIK_API) {
                                    "Use API-SSL (TLS 8729)"
                                } else {
                                    "Use HTTPS"
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Switch(
                                checked = useHttps,
                                onCheckedChange = {
                                    useHttps = it
                                    portText = defaultPortFor(integrationType, it).toString()
                                },
                                modifier = Modifier.testTag("router_https_switch")
                            )
                        }

                        if (integrationType != RouterIntegrationType.MIKROTIK_API && (useHttps || portText != "80")) {
                            SectionCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isBn) {
                                            "Tenda/TP-Link সাধারণত HTTP পোর্ট 80 ব্যবহার করে (HTTPS ছাড়া)।"
                                        } else {
                                            "Home routers (Tenda/TP-Link) usually use HTTP Port 80 without HTTPS."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            useHttps = false
                                            portText = "80"
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("router_reset_http80_button")
                                    ) {
                                        Text(if (isBn) "পোর্ট 80 ব্যবহার করুন" else "Use HTTP :80")
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(if (isBn) "ইউজারনেম" else "Username") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("router_username_input")
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = {
                                Text(
                                    if (existing != null && existing.encryptedCredentials.isNotEmpty()) {
                                        if (isBn) "পাসওয়ার্ড (অপরিবর্তিত রাখতে খালি রাখুন)" else "Password (leave blank to keep saved)"
                                    } else {
                                        if (isBn) "রাউটার পাসওয়ার্ড" else "Router Admin Password"
                                    }
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle password visibility"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("router_password_input")
                        )

                        if (integrationType == RouterIntegrationType.CUSTOM_HTTP_API) {
                            OutlinedTextField(
                                value = customOff,
                                onValueChange = { customOff = it },
                                label = { Text("WiFi OFF Endpoint Path") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = customOn,
                                onValueChange = { customOn = it },
                                label = { Text("WiFi ON Endpoint Path") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!state.routerActionFeedback.isNullOrBlank()) {
                            Text(
                                text = state.routerActionFeedback,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Button(
                            onClick = {
                                val parsedPort = portText.toIntOrNull() ?: defaultPortFor(integrationType, useHttps)
                                val parsedRemotePort = remotePortText.toIntOrNull() ?: if (remoteUseHttps) 443 else 8888
                                onTestAndSave(
                                    routerName,
                                    routerIp,
                                    parsedPort,
                                    useHttps,
                                    username,
                                    password,
                                    integrationType,
                                    customOff,
                                    customOn,
                                    remoteEnabled,
                                    remoteHost,
                                    parsedRemotePort,
                                    remoteUseHttps
                                )
                            },
                            enabled = !state.isRouterBusy && routerIp.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("router_test_save_button")
                        ) {
                            Icon(Icons.Default.Router, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.testAndSave)
                        }

                        OutlinedButton(
                            onClick = onOpenCompatibility,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("router_open_compat_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(strings.compatibilityCheck)
                        }
                    }
                }
            }

            // Remote Web-based Management (WAN IP / DDNS fallback for mobile data & WiFi ON recovery)
            item {
                val liveWanIp = state.radioStatus?.systemInfo?.wanIpAddress?.takeIf { it.isNotBlank() }
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isBn) "রিমোট ওয়েব ম্যানেজমেন্ট" else "Remote Web-based Management",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = remoteEnabled,
                                onCheckedChange = { remoteEnabled = it },
                                modifier = Modifier.testTag("router_remote_enabled_switch")
                            )
                        }
                        Text(
                            text = if (isBn) {
                                "ওয়াইফাই বন্ধ হওয়ার পর মোবাইল ডেটা দিয়ে রাউটারে সংযুক্ত হয়ে পুনরায় ওয়াইফাই চালু করতে এটি ব্যবহার করুন। রাউটার সেটিংসে (Administration → Remote Web-based Management) চালু থাকতে হবে।"
                            } else {
                                "Used as an automatic fallback over mobile data when LAN WiFi is turned OFF (for turning WiFi back ON or managing away from home). Enable it on your router under Administration → Remote Web-based Management."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (remoteEnabled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = remoteHost,
                                    onValueChange = { remoteHost = it.trim() },
                                    label = { Text(if (isBn) "WAN IP / DDNS হোস্ট" else "WAN IP / DDNS Host") },
                                    placeholder = { Text("203.0.113.10 or ddns") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(2f)
                                        .testTag("router_remote_host_input")
                                )
                                OutlinedTextField(
                                    value = remotePortText,
                                    onValueChange = { remotePortText = it.filter(Char::isDigit) },
                                    label = { Text(if (isBn) "পোর্ট" else "Port") },
                                    placeholder = { Text("8888") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("router_remote_port_input")
                                )
                            }

                            if (liveWanIp != null && remoteHost != liveWanIp) {
                                TextButton(
                                    onClick = { remoteHost = liveWanIp },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("router_use_live_wan_button")
                                ) {
                                    Text(
                                        if (isBn) "রাউটার থেকে WAN IP ব্যবহার করুন ($liveWanIp)"
                                        else "Use Live Router WAN IP ($liveWanIp)"
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isBn) "রিমোট HTTPS ব্যবহার করুন" else "Use HTTPS for Remote Access",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Switch(
                                    checked = remoteUseHttps,
                                    onCheckedChange = { remoteUseHttps = it },
                                    modifier = Modifier.testTag("router_remote_https_switch")
                                )
                            }

                            if (!remoteUseHttps) {
                                SectionCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (isBn) {
                                                "সতর্কতা: সাধারণ HTTP ইন্টারনেটে পাসওয়ার্ড এনক্রিপ্ট ছাড়াই পাঠায়। সম্ভব হলে HTTPS/VPN ব্যবহার করুন অথবা রাউটারে 'Specified IP' ও শক্তিশালী পাসওয়ার্ড দিন।"
                                            } else {
                                                "Security note: Plain HTTP sends credentials unencrypted over the internet. Prefer HTTPS/VPN when your router supports it, use a strong password, and restrict access to a trusted IP if available."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val parsedRemotePort = remotePortText.toIntOrNull() ?: if (remoteUseHttps) 443 else 8888
                                    onTestRemote(
                                        remoteHost,
                                        parsedRemotePort,
                                        remoteUseHttps,
                                        username,
                                        password,
                                        integrationType,
                                        customOff,
                                        customOn
                                    )
                                },
                                enabled = !state.isRouterBusy && remoteHost.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("router_test_remote_button")
                            ) {
                                Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isBn) "রিমোট সংযোগ পরীক্ষা করুন" else "Test Remote Connection")
                            }
                        }
                    }
                }
            }

            // Live Router System Information Panel
            item {
                val sysInfo = state.radioStatus?.systemInfo
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBn) "সিস্টেম তথ্য (লাইভ)" else "System Information",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = onRefreshStatus,
                                enabled = !state.isRouterBusy && state.router != null,
                                modifier = Modifier.testTag("router_sysinfo_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = if (isBn) "তথ্য রিফ্রেশ করুন" else "Refresh system information"
                                )
                            }
                        }
                        if (sysInfo != null && sysInfo.hasAnyData()) {
                            val rows = listOfNotNull(
                                sysInfo.connectionType.takeIf { it.isNotBlank() }?.let { (if (isBn) "সংযোগের ধরন" else "Connection Type") to it },
                                sysInfo.connectionDuration.takeIf { it.isNotBlank() }?.let { (if (isBn) "সংযোগের সময়কাল" else "Connection Duration") to it },
                                sysInfo.wanMacAddress.takeIf { it.isNotBlank() }?.let { (if (isBn) "WAN MAC ঠিকানা" else "WAN MAC Address") to it },
                                sysInfo.lanIpAddress.takeIf { it.isNotBlank() }?.let { (if (isBn) "LAN IP ঠিকানা" else "LAN IP Address") to it },
                                sysInfo.firmwareVersion.takeIf { it.isNotBlank() }?.let { (if (isBn) "ফার্মওয়্যার ভার্সন" else "Firmware Version") to it },
                                sysInfo.wanIpAddress.takeIf { it.isNotBlank() }?.let { (if (isBn) "WAN IP ঠিকানা" else "WAN IP Address") to it },
                                sysInfo.subnetMask.takeIf { it.isNotBlank() }?.let { (if (isBn) "সাবনেট মাস্ক" else "Subnet Mask") to it },
                                sysInfo.defaultGateway.takeIf { it.isNotBlank() }?.let { (if (isBn) "ডিফল্ট গেটওয়ে" else "Default Gateway") to it },
                                sysInfo.preferredDns.takeIf { it.isNotBlank() }?.let { (if (isBn) "প্রাথমিক DNS সার্ভার" else "Preferred DNS Server") to it },
                                sysInfo.alternateDns.takeIf { it.isNotBlank() }?.let { (if (isBn) "বিকল্প DNS সার্ভার" else "Alternate DNS Server") to it }
                            )
                            rows.forEachIndexed { index, (label, value) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                }
                                if (index < rows.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        } else {
                            Text(
                                text = if (isBn) {
                                    "লাইভ PPPoE, LAN IP, WAN MAC, ফার্মওয়্যার ও DNS তথ্য দেখতে আপনার রাউটারের LAN IP (যেমন 192.168.0.1) এবং পাসওয়ার্ড দিয়ে যাচাই ও সংরক্ষণ করুন। (WAN IP নয়, LAN IP ব্যবহার করুন।)"
                                } else {
                                    "Verify & Save with your router's LAN IP (e.g. 192.168.0.1) and admin password to load live PPPoE, WAN MAC, firmware, and DNS details. Always enter LAN IP Address, not WAN IP Address."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun defaultPortFor(type: RouterIntegrationType, useHttps: Boolean): Int = when (type) {
    RouterIntegrationType.MIKROTIK_API -> if (useHttps) 8729 else 8728
    else -> if (useHttps) 443 else 80
}

private fun defaultUsernameFor(type: RouterIntegrationType): String = when (type) {
    RouterIntegrationType.OPENWRT_UBUS -> "root"
    else -> "admin"
}

private fun isLikelyPublicIpv4(host: String): Boolean {
    val parts = host.trim().split(".")
    if (parts.size != 4) return false
    val octets = parts.map { it.toIntOrNull() ?: return false }
    if (octets.any { it !in 0..255 }) return false
    return !NetworkDiscoveryService.isPrivateIpv4Literal(host)
}

/**
 * Screen 5: Router Compatibility
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouterCompatibilityScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onDetectGateway: () -> Unit,
    onAutoDetectBrand: (routerIp: String, port: Int, useHttps: Boolean) -> Unit,
    onRunCheck: (
        routerIp: String,
        port: Int,
        useHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOff: String,
        customOn: String
    ) -> Unit
) {
    val lang = state.settings.language
    val strings = UiText.of(lang)
    val isBn = lang == AppLanguage.BENGALI
    val router = state.router
    val report = state.compatibilityReport

    var probeType by remember(router?.integrationType) {
        mutableStateOf(router?.integrationType ?: RouterIntegrationType.TENDA_LOCAL)
    }
    var probeIp by remember(router?.routerIP) {
        mutableStateOf(router?.routerIP ?: state.networkInfo.gatewayIp ?: "192.168.0.1")
    }
    var probeUseHttps by remember(router?.useHttps) {
        mutableStateOf(router?.useHttps ?: false)
    }
    var probePortText by remember(router?.port) {
        mutableStateOf((router?.port ?: defaultPortFor(probeType, router?.useHttps ?: false)).toString())
    }
    var probePassword by remember { mutableStateOf("") }
    var applyProbeNext by remember { mutableStateOf(false) }

    LaunchedEffect(state.networkInfo.gatewayIp) {
        val gw = state.networkInfo.gatewayIp
        if (router == null && !gw.isNullOrBlank()) {
            probeIp = gw
        }
    }

    LaunchedEffect(state.detectedRouterProbe) {
        val probe = state.detectedRouterProbe
        if (applyProbeNext && probe != null) {
            if (probe.reachable) {
                probeType = probe.suggestedType
                probePortText = probe.suggestedPort.toString()
                probeUseHttps = probe.suggestedUseHttps
            }
            applyProbeNext = false
        }
    }

    val isPublicIpv4 = isLikelyPublicIpv4(probeIp)

    Scaffold(
        topBar = {
            WiFiKillerTopBar(title = strings.compatibilityCheck, onBack = onBack)
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.isRouterBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBn) "রাউটার ডায়াগনস্টিক পরীক্ষা" else "Live Router Diagnostic Probe",
                            style = MaterialTheme.typography.titleMedium
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RouterIntegrationType.entries.forEach { type ->
                                FilterChip(
                                    selected = probeType == type,
                                    onClick = {
                                        probeType = type
                                        probeUseHttps = false
                                        probePortText = defaultPortFor(type, false).toString()
                                    },
                                    label = { Text(AppStrings.integrationLabel(type, lang)) },
                                    modifier = Modifier.testTag("compat_type_${type.name.lowercase()}")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = probeIp,
                                onValueChange = { probeIp = it },
                                label = { Text(if (isBn) "রাউটার IP" else "Router IP") },
                                isError = isPublicIpv4,
                                singleLine = true,
                                modifier = Modifier
                                    .weight(2f)
                                    .testTag("compat_ip_input")
                            )
                            OutlinedTextField(
                                value = probePortText,
                                onValueChange = { probePortText = it.filter(Char::isDigit) },
                                label = { Text(if (isBn) "পোর্ট" else "Port") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("compat_port_input")
                            )
                        }

                        if (isPublicIpv4) {
                            val gw = state.networkInfo.gatewayIp ?: "192.168.0.1"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$probeIp is a WAN IP; use local gateway $gw",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        onDetectGateway()
                                        probeIp = gw
                                        probePortText = defaultPortFor(probeType, false).toString()
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Use $gw")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (probeType == RouterIntegrationType.MIKROTIK_API) "Use API-SSL (TLS 8729)" else "Use HTTPS",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = probeUseHttps,
                                onCheckedChange = {
                                    probeUseHttps = it
                                    probePortText = defaultPortFor(probeType, it).toString()
                                },
                                modifier = Modifier.testTag("compat_https_switch")
                            )
                        }

                        if (probeType != RouterIntegrationType.MIKROTIK_API && (probeUseHttps || probePortText != "80")) {
                            TextButton(
                                onClick = {
                                    probeUseHttps = false
                                    probePortText = "80"
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("compat_reset_http80_button")
                            ) {
                                Text(if (isBn) "HTTP পোর্ট 80 ব্যবহার করুন" else "Use Standard HTTP (Port 80)")
                            }
                        }

                        OutlinedTextField(
                            value = probePassword,
                            onValueChange = { probePassword = it },
                            label = {
                                Text(
                                    if (router != null && router.encryptedCredentials.isNotEmpty()) {
                                        if (isBn) "পাসওয়ার্ড (সেভকৃতটি ব্যবহারে খালি রাখুন)" else "Admin Password (blank = use saved)"
                                    } else {
                                        if (isBn) "রাউটার পাসওয়ার্ড (ঐচ্ছিক)" else "Router Admin Password (optional)"
                                    }
                                )
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compat_password_input")
                        )

                        OutlinedButton(
                            onClick = {
                                val targetIp = if (isPublicIpv4 || probeIp.isBlank()) {
                                    state.networkInfo.gatewayIp ?: "192.168.0.1"
                                } else {
                                    probeIp
                                }
                                probeIp = targetIp
                                applyProbeNext = true
                                val parsedPort = probePortText.toIntOrNull() ?: 80
                                onAutoDetectBrand(targetIp, parsedPort, probeUseHttps)
                            },
                            enabled = !state.isRouterBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("compat_auto_detect_button")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBn) "স্বয়ংক্রিয়ভাবে রাউটার শনাক্ত করুন" else "Auto-Detect Router Brand")
                        }

                        val detectedProbe = state.detectedRouterProbe
                        if (detectedProbe != null) {
                            Text(
                                text = "${detectedProbe.detectedBrand}: ${detectedProbe.detail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (detectedProbe.reachable) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }

                        Button(
                            onClick = {
                                val parsedPort = probePortText.toIntOrNull() ?: defaultPortFor(probeType, probeUseHttps)
                                val effectiveUser = if (router != null && router.integrationType == probeType) {
                                    router.username
                                } else {
                                    defaultUsernameFor(probeType)
                                }
                                onRunCheck(
                                    probeIp,
                                    parsedPort,
                                    probeUseHttps,
                                    effectiveUser,
                                    probePassword,
                                    probeType,
                                    router?.customOffEndpoint.orEmpty(),
                                    router?.customOnEndpoint.orEmpty()
                                )
                            },
                            enabled = !state.isRouterBusy && probeIp.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("compat_run_check_button")
                        ) {
                            Text(if (isBn) "সামঞ্জস্যতা যাচাই করুন" else "Run Compatibility Check")
                        }
                    }
                }
            }

            if (report != null) {
                item {
                    SectionCard(
                        containerColor = if (report.isCompatible) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (report.isCompatible) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (report.isCompatible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Model: ${report.detectedModel}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "2.4GHz: ${yesNo(report.supports24GhzControl)} • 5GHz: ${yesNo(report.supports5GhzControl)} • Guest: ${yesNo(report.supportsGuestWifiControl)} • Native Schedule: ${yesNo(report.supportsNativeScheduling)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            if (!report.unsupportedExplanation.isNullOrBlank()) {
                                Text(
                                    text = report.unsupportedExplanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            report.checks.forEach { check ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (check.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (check.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(check.label, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            check.detail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Honest Compatibility Matrix
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isBn) "সমর্থিত রাউটার নির্দেশিকা" else "Supported Router Interfaces",
                            style = MaterialTheme.typography.titleMedium
                        )
                        CompatibilityMatrixRow(
                            brand = "OpenWrt (19.07 – 24.x)",
                            support = "Full 2.4GHz / 5GHz / Guest WiFi via /ubus RPC; optional cron native schedule."
                        )
                        CompatibilityMatrixRow(
                            brand = "MikroTik RouterOS (v6 & v7)",
                            support = "Full wireless/wifi radio control + autonomous /system/scheduler native scheduling."
                        )
                        CompatibilityMatrixRow(
                            brand = "Tenda (Supported Local /goform/ Firmware)",
                            support = "Supports Tenda models (e.g. F3, N301, AC6, AC8, AC10) exposing local /login/Auth + /goform/ wireless JSON APIs over LAN."
                        )
                        CompatibilityMatrixRow(
                            brand = "TP-Link (Legacy userRpm HTTP)",
                            support = "Supported on models with local userRpm/WlanNetworkRpm.htm. Cloud-only Tether, Deco, and encrypted stok firmware are reported honestly as unsupported."
                        )
                        CompatibilityMatrixRow(
                            brand = "Other Routers (D-Link, Netis, ASUS, Mercusys, Huawei, Xiaomi) / Bridge",
                            support = "Use Custom Local HTTP API or a Home Assistant LAN bridge when stock firmware lacks a documented local WiFi toggle API."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilityMatrixRow(brand: String, support: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(brand, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(
            support,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun yesNo(value: Boolean): String = if (value) "Yes" else "No"
