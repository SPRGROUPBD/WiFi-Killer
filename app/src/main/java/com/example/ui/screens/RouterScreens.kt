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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.data.db.AppLanguage
import com.example.data.db.RouterIntegrationType
import com.example.i18n.AppStrings
import com.example.i18n.UiText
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
    onTestAndSave: (
        routerName: String,
        routerIp: String,
        port: Int,
        useHttps: Boolean,
        username: String,
        password: String,
        integrationType: RouterIntegrationType,
        customOffEndpoint: String,
        customOnEndpoint: String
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
    var routerIp by remember(existing?.routerIP, state.networkInfo.gatewayIp) {
        mutableStateOf(existing?.routerIP ?: state.networkInfo.gatewayIp ?: "192.168.1.1")
    }
    var portText by remember(existing?.port, integrationType) {
        mutableStateOf(
            (existing?.port ?: defaultPortFor(integrationType, existing?.useHttps ?: false)).toString()
        )
    }
    var useHttps by remember(existing?.useHttps) {
        mutableStateOf(existing?.useHttps ?: false)
    }
    var username by remember(existing?.username) {
        mutableStateOf(existing?.username ?: if (integrationType == RouterIntegrationType.MIKROTIK_API) "admin" else "root")
    }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var customOff by remember(existing?.customOffEndpoint) {
        mutableStateOf(existing?.customOffEndpoint ?: "/api/wifi/off")
    }
    var customOn by remember(existing?.customOnEndpoint) {
        mutableStateOf(existing?.customOnEndpoint ?: "/api/wifi/on")
    }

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

            // Gateway Auto-Detection
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBn) "লোকাল নেটওয়ার্ক শনাক্তকরণ" else "Local Network Discovery",
                                style = MaterialTheme.typography.titleMedium
                            )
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
                                if (isBn) "গেটওয়ে IP পাওয়া যায়নি। ম্যানুয়ালি লিখুন।" else "No WiFi gateway detected. Enter router IP manually."
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                onDetectGateway()
                                state.networkInfo.gatewayIp?.let { routerIp = it }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("router_detect_gateway_button")
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(strings.detectGatewayIp)
                        }
                    }
                }
            }

            // Integration Type Selector
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isBn) "রাউটার প্রোটোকল নির্বাচন করুন" else "Router Integration Engine",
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
                                        portText = defaultPortFor(type, useHttps).toString()
                                    },
                                    label = { Text(AppStrings.integrationLabel(type, lang)) },
                                    modifier = Modifier.testTag("router_type_${type.name.lowercase()}")
                                )
                            }
                        }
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
                                label = { Text(if (isBn) "রাউটার IP" else "Router IP") },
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
                                        if (isBn) "পাসওয়ার্ড" else "Password"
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
                                onTestAndSave(
                                    routerName,
                                    routerIp,
                                    parsedPort,
                                    useHttps,
                                    username,
                                    password,
                                    integrationType,
                                    customOff,
                                    customOn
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
        }
    }
}

private fun defaultPortFor(type: RouterIntegrationType, useHttps: Boolean): Int = when (type) {
    RouterIntegrationType.MIKROTIK_API -> if (useHttps) 8729 else 8728
    else -> if (useHttps) 443 else 80
}

/**
 * Screen 5: Router Compatibility
 */
@Composable
fun RouterCompatibilityScreen(
    state: MainUiState,
    onBack: () -> Unit,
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
                        Text(
                            text = if (router != null) {
                                "${AppStrings.integrationLabel(router.integrationType, lang)} • ${router.routerIP}:${router.port}"
                            } else {
                                if (isBn) "প্রথমে রাউটার সেটআপ করুন বা বর্তমান গেটওয়ে পরীক্ষা করুন।" else "Configure a router first, or probe the current gateway."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                val target = router
                                if (target != null) {
                                    onRunCheck(
                                        target.routerIP,
                                        target.port,
                                        target.useHttps,
                                        target.username,
                                        "",
                                        target.integrationType,
                                        target.customOffEndpoint,
                                        target.customOnEndpoint
                                    )
                                } else {
                                    onRunCheck(
                                        state.networkInfo.gatewayIp ?: "192.168.1.1",
                                        80,
                                        false,
                                        "root",
                                        "",
                                        RouterIntegrationType.OPENWRT_UBUS,
                                        "",
                                        ""
                                    )
                                }
                            },
                            enabled = !state.isRouterBusy,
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
                            brand = "TP-Link (Legacy userRpm HTTP)",
                            support = "Supported only on models with local userRpm/WlanNetworkRpm.htm. Cloud-only Tether, Deco, and encrypted stok firmware are reported as unsupported."
                        )
                        CompatibilityMatrixRow(
                            brand = "Custom LAN Bridge / Home Assistant",
                            support = "Supported via local documented HTTP POST endpoints."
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
