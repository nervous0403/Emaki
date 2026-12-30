package com.emaki.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSettingSegmentedRow
import com.emaki.core.designsystem.components.FolioSettingSwitchRow
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.network.HostsRejectReason
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice

@Composable
internal fun SettingsSiteNetworkContent(
    state: SettingsUiState,
    actions: SettingsActions,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val network = state.network
    val pending = state.pendingScrollTarget
    val consume = actions.onScrollTargetConsumed
    val sites = SiteChoice.entries
    val imageSources = ImageSourceChoice.entries
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsGroupHeader(stringResource(R.string.settings_network_section_site))
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_entry_site),
            options = sites.map { stringResource(it.labelRes) },
            selectedIndex = sites.indexOf(network.site),
            onSelect = { index -> actions.onSelectSite(sites[index]) },
            segmentedWidth = if (expanded) 230.dp else 190.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_site")
                .searchTarget("site", pending, consume),
        )
        if (network.site == SiteChoice.EXHENTAI) {
            Text(
                text = stringResource(R.string.settings_network_site_hint_ex),
                style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.textTertiary,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("settings_site_ex_hint"),
            )
        }

        SettingsGroupHeader(stringResource(R.string.settings_network_section_image))
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_network_image_source),
            subtitle = stringResource(R.string.settings_network_image_source_sub),
            options = imageSources.map { stringResource(it.labelRes) },
            selectedIndex = imageSources.indexOf(network.imageSource),
            onSelect = { index -> actions.onSelectImageSource(imageSources[index]) },
            segmentedWidth = if (expanded) 190.dp else 160.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_image_source")
                .searchTarget("network_image_source", pending, consume),
        )
        Text(
            text = stringResource(network.imageSource.descriptionRes),
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = colors.textTertiary,
            modifier = Modifier
                .padding(top = 8.dp)
                .testTag("settings_network_image_source_desc"),
        )

        SettingsGroupHeader(stringResource(R.string.settings_network_section_dns))
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_network_doh),
            subtitle = stringResource(R.string.settings_network_doh_sub),
            checked = network.dohEnabled,
            onCheckedChange = actions.onSetDohEnabled,
            switchModifier = Modifier.testTag("settings_network_doh_switch"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_doh")
                .searchTarget("network_doh", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_network_doh_endpoint),
            subtitle = stringResource(R.string.settings_network_doh_endpoint_sub),
            value = network.dohEndpoint,
            icon = FolioIcons.Glob,
            onClick = actions.onOpenDohEditor,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_doh_endpoint")
                .searchTarget("network_doh_endpoint", pending, consume),
        )
        val proxyEnabled = network.proxyMode == ProxyMode.MANUAL && network.manualProxyConfigured
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_network_proxy_enable),
            subtitle = stringResource(R.string.settings_network_proxy_enable_sub),
            checked = proxyEnabled,
            onCheckedChange = actions.onSetProxyEnabled,
            switchModifier = Modifier.testTag("settings_network_proxy_switch"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_proxy_enable")
                .searchTarget("network_proxy", pending, consume),
        )
        val proxyValue = if (network.manualProxyConfigured) {
            stringResource(
                R.string.settings_network_proxy_value,
                network.proxyHost.orEmpty(),
                network.proxyPort ?: 0,
            )
        } else {
            stringResource(R.string.settings_network_proxy_unset)
        }
        FolioSettingRow(
            title = stringResource(R.string.settings_network_proxy_server),
            subtitle = stringResource(R.string.settings_network_proxy_server_sub),
            value = proxyValue,
            icon = FolioIcons.Wifi,
            onClick = actions.onOpenProxyEditor,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_proxy_server")
                .searchTarget("network_proxy", pending, consume),
        )
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_network_builtin_hosts),
            subtitle = stringResource(R.string.settings_network_builtin_hosts_sub),
            checked = network.builtInHostsEnabled,
            onCheckedChange = actions.onSetBuiltInHostsEnabled,
            switchModifier = Modifier.testTag("settings_network_builtin_hosts_switch"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_builtin_hosts")
                .searchTarget("network_builtin_hosts", pending, consume),
        )
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_network_hosts),
            subtitle = stringResource(R.string.settings_network_hosts_sub),
            checked = network.hostsOverrideEnabled,
            onCheckedChange = actions.onSetHostsOverrideEnabled,
            switchModifier = Modifier.testTag("settings_network_hosts_switch"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_network_hosts")
                .searchTarget("network_hosts", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_network_hosts_entries),
            subtitle = stringResource(R.string.settings_network_hosts_entries_sub),
            value = if (network.hostsOverrides.isEmpty()) {
                stringResource(R.string.settings_network_hosts_unset)
            } else {
                stringResource(R.string.settings_network_hosts_count, network.hostsOverrides.size)
            },
            icon = FolioIcons.Edit,
            onClick = actions.onOpenHostsEditor,
            showDivider = false,
            modifier = Modifier.testTag("settings_row_network_hosts_entries"),
        )

        NetworkDiagnosticsHeader(onRefresh = actions.onRefreshDiagnostics)
        NetworkDiagnosticsCard(
            state = state,
            modifier = Modifier.searchTarget("network_diagnostics", pending, consume),
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun NetworkDiagnosticsHeader(
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth().semantics { heading() }) {
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolioKicker(
                text = stringResource(R.string.settings_network_section_diagnostics),
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .clip(FolioShapes.Pill)
                    .clickable(role = Role.Button, onClick = onRefresh)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("settings_diagnostics_refresh"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = FolioIcons.Refresh,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.settings_network_diagnostics_refresh),
                    style = FolioTypography.Tag,
                    color = colors.primary,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun NetworkDiagnosticsCard(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val diagnostics = state.diagnostics
    val dns = diagnostics.dns
    val hosts = diagnostics.hosts
    val proxy = diagnostics.proxy
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(14.dp)
            .testTag("settings_diagnostics_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_site),
            value = stringResource(
                R.string.settings_diagnostics_site_value,
                stringResource(diagnostics.site.labelRes),
                diagnostics.siteHost,
            ),
            tag = "settings_diagnostics_site",
        )
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_image),
            value = stringResource(
                R.string.settings_diagnostics_image_value,
                stringResource(diagnostics.imageSource.primary.labelRes),
                stringResource(diagnostics.imageSource.active.labelRes),
            ),
            tag = "settings_diagnostics_image",
        )
        diagnostics.imageSource.health
            .filter { it.consecutiveFailures > 0 || it.coolingDown }
            .forEach { health ->
                Text(
                    text = if (health.coolingDown) {
                        stringResource(
                            R.string.settings_diagnostics_image_cooling,
                            stringResource(health.source.labelRes),
                        )
                    } else {
                        stringResource(
                            R.string.settings_diagnostics_image_failure,
                            stringResource(health.source.labelRes),
                            health.consecutiveFailures,
                        )
                    },
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                )
            }
        val dnsStatus = when {
            !dns.dohEnabled -> stringResource(R.string.settings_diagnostics_dns_off)
            !dns.endpointValid -> stringResource(R.string.settings_diagnostics_dns_invalid)
            dns.fallbackActive || !dns.dohHealthy -> {
                stringResource(R.string.settings_diagnostics_dns_fallback, dns.consecutiveFailures)
            }
            else -> stringResource(R.string.settings_diagnostics_dns_on)
        }
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_dns),
            value = dnsStatus,
            tag = "settings_diagnostics_doh",
            secondary = dns.endpoint,
        )
        val lastFailureHost = dns.lastFailureHost
        val lastFailureKind = dns.lastFailureKind
        if (dns.dohEnabled && lastFailureHost != null && lastFailureKind != null) {
            Text(
                text = stringResource(
                    R.string.settings_diagnostics_dns_last_failure,
                    lastFailureHost,
                    lastFailureKind,
                ),
                style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.textTertiary,
            )
        }
        val hostsStatus = if (hosts.enabled) {
            stringResource(R.string.settings_diagnostics_hosts_on, hosts.acceptedCount, hosts.configuredCount)
        } else {
            stringResource(R.string.settings_diagnostics_hosts_off, hosts.configuredCount)
        }
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_hosts),
            value = hostsStatus,
            tag = "settings_diagnostics_hosts",
        )
        hosts.rejected.forEach { rejected ->
            Text(
                text = stringResource(
                    R.string.settings_diagnostics_hosts_rejected,
                    rejected.host,
                    stringResource(rejected.reason.messageRes()),
                ),
                style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.textTertiary,
            )
        }
        val proxyHost = proxy.host
        val proxyPort = proxy.port
        val proxyValue = when {
            proxy.mode == ProxyMode.SYSTEM -> stringResource(R.string.settings_diagnostics_proxy_system)
            proxy.mode == ProxyMode.NONE -> stringResource(R.string.settings_diagnostics_proxy_none)
            proxy.fallbackToSystem -> stringResource(R.string.settings_diagnostics_proxy_fallback)
            proxyHost != null && proxyPort != null -> {
                stringResource(R.string.settings_network_proxy_value, proxyHost, proxyPort)
            }
            else -> stringResource(R.string.settings_proxy_mode_manual)
        }
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_proxy),
            value = proxyValue,
            tag = "settings_diagnostics_proxy",
        )
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_rate_limit),
            value = stringResource(R.string.settings_diagnostics_rate_limit_value, diagnostics.rateLimitMaxConcurrent),
            tag = "settings_diagnostics_rate_limit",
        )
        if (diagnostics.rateLimitCoolingHosts.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.settings_diagnostics_rate_limit_cooling,
                    diagnostics.rateLimitCoolingHosts.joinToString(", "),
                ),
                style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.textTertiary,
            )
        }
        DiagnosticsRow(
            label = stringResource(R.string.settings_diagnostics_verbose_label),
            value = stringResource(
                if (diagnostics.verboseLogging) R.string.settings_value_on else R.string.settings_value_off,
            ),
            tag = "settings_diagnostics_verbose",
        )
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        if (diagnostics.recentFailures.isEmpty()) {
            DiagnosticsRow(
                label = stringResource(R.string.settings_diagnostics_failures),
                value = stringResource(R.string.settings_diagnostics_failures_empty),
                tag = "settings_diagnostics_failures_empty",
            )
        } else {
            Text(
                text = stringResource(R.string.settings_diagnostics_failures),
                style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                color = colors.text,
                modifier = Modifier.padding(top = 2.dp),
            )
            Column(
                modifier = Modifier.testTag("settings_diagnostics_failures"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                diagnostics.recentFailures.take(5).forEach { failure ->
                    val outcome = failure.statusCode?.let {
                        stringResource(R.string.settings_diagnostics_failure_http, it)
                    } ?: failure.errorType?.let {
                        stringResource(R.string.settings_diagnostics_failure_error, it)
                    }.orEmpty()
                    val row = stringResource(
                        R.string.settings_diagnostics_failure_row,
                        failure.host,
                        failure.method,
                        outcome,
                        failure.durationMillis,
                    )
                    val attempt = stringResource(
                        R.string.settings_diagnostics_failure_attempt,
                        failure.attempt,
                        failure.maxAttempts,
                    )
                    Text(
                        text = "$row · $attempt",
                        style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsRow(
    label: String,
    value: String,
    tag: String,
    secondary: String? = null,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = FolioTypography.Meta,
            color = colors.textSecondary,
            modifier = Modifier.width(72.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            if (value.isNotEmpty()) {
                Text(
                    text = value,
                    style = FolioTypography.Meta.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                )
            }
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@androidx.annotation.StringRes
internal fun HostsRejectReason.messageRes(): Int = when (this) {
    HostsRejectReason.DISABLED -> R.string.settings_hosts_reason_disabled
    HostsRejectReason.EMPTY_HOST -> R.string.settings_hosts_reason_empty_host
    HostsRejectReason.HOST_NOT_ALLOWED -> R.string.settings_hosts_reason_not_allowed
    HostsRejectReason.EMPTY_ADDRESSES -> R.string.settings_hosts_reason_empty_addresses
    HostsRejectReason.INVALID_ADDRESS -> R.string.settings_hosts_reason_invalid_address
}
