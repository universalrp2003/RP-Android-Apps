package com.universalrp.tvguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn as ComposeLazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.tvguard.R
import com.universalrp.tvguard.settings.TvFeature
import com.universalrp.tvguard.settings.TvFeatureSettings

/** The master switch pauses extras without modifying favorites or saved selections. */
@Composable
fun TvExpertView(settings: TvFeatureSettings, onChange: (TvFeatureSettings) -> Unit, onBack: () -> Unit,
    pageButtons: Boolean, onPageButtonsChange: (Boolean) -> Unit) {
    val back = remember { FocusRequester() }
    val master = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusWhenReady(back) }

    Column(Modifier.fillMaxSize().focusGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TvFocusButton(
                stringResource(R.string.back_to_tools), onClick = onBack,
                modifier = Modifier.focusRequester(back).testTag("expert-back").focusProperties { down = master }
            )
            TvFeatureSwitch(
                title = stringResource(R.string.page_scroll_title),
                description = stringResource(R.string.page_scroll_desc),
                checked = pageButtons, onCheckedChange = onPageButtonsChange,
                modifier = Modifier.weight(1f).testTag("page-buttons-switch")
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            listTag = "expert-list",
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                TvFeatureSwitch(
                    title = stringResource(R.string.expert_master_title),
                    description = stringResource(R.string.expert_master_description),
                    checked = settings.expertMode,
                    onCheckedChange = { onChange(settings.copy(expertMode = it)) },
                    modifier = Modifier.focusRequester(master).testTag("expert-master").focusProperties {
                        up = back
                        if (!settings.expertMode) down = FocusRequester.Cancel
                    }
                )
            }
            item {
                Text(stringResource(R.string.expert_intro), color = Color(0xFFCBD5E1), fontSize = 13.sp)
            }
            item {
                Text(
                    stringResource(R.string.hub_security_warning),
                    color = Color(0xFFFFD180), fontSize = 13.sp,
                    modifier = Modifier.background(Color(0xFF33291B), RoundedCornerShape(8.dp)).padding(12.dp)
                )
            }
            if (settings.expertMode) {
                // Only real choices are listed. The readings are drawn by the single
                // status-pill switch, so separate switches for them were redundant.
                items(USER_SWITCHES, key = { it.key }) { feature ->
                    val waiting = settings.selected(feature) && !settings.enabled(feature)
                    TvFeatureSwitch(
                        title = stringResource(featureTitle(feature)),
                        description = stringResource(featureDescription(feature)) +
                            if (waiting) "\n" + stringResource(R.string.expert_waiting_for_parent) else "",
                        checked = settings.selected(feature),
                        onCheckedChange = { onChange(settings.withFeature(feature, it)) },
                        modifier = Modifier.testTag("feature-${feature.key}").focusProperties {
                            if (feature == USER_SWITCHES.last()) down = FocusRequester.Cancel
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun TvFeatureSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth()
            .background(if (focused) Color(0xFF0F2B48) else Color(0xFF111827), RoundedCornerShape(10.dp))
            .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFF00E5FF) else Color(0xFF334155), RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .toggleable(value = checked, role = Role.Switch, interactionSource = interaction, indication = null, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(description, color = Color(0xFFCBD5E1), fontSize = 12.sp)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            stringResource(if (checked) R.string.feature_on else R.string.feature_off),
            color = if (checked) Color(0xFF00E676) else Color(0xFF94A3B8),
            fontSize = 14.sp, fontWeight = FontWeight.ExtraBold
        )
    }
}

/** One switch per user-facing feature; the pill covers every reading. */
internal val USER_SWITCHES: List<TvFeature> = listOf(
    TvFeature.STATUS_BAR,
    TvFeature.STATUS_OVERLAY,
    TvFeature.SCREENSHOT,
    TvFeature.FILE_HUB,
    TvFeature.WEB_REMOTE,
    TvFeature.HARDWARE_AUDIT,
    TvFeature.DEBLOATER,
    TvFeature.NETWORK_TOOLS,
    TvFeature.RAM_BOOST,
    TvFeature.RUNNING_APPS,
    TvFeature.SECURITY_AUDIT,
)

private fun featureTitle(feature: TvFeature): Int = when (feature) {
    TvFeature.STATUS_BAR -> R.string.feature_status_bar
    TvFeature.SCREENSHOT -> R.string.feature_screenshot
    TvFeature.FILE_HUB -> R.string.feature_file_hub
    TvFeature.WEB_REMOTE -> R.string.feature_web_remote
    TvFeature.HARDWARE_AUDIT -> R.string.feature_hardware_audit
    TvFeature.DEBLOATER -> R.string.feature_debloater
    TvFeature.NETWORK_TOOLS -> R.string.feature_network_tools
    TvFeature.RAM_BOOST -> R.string.feature_ram_boost
    TvFeature.RUNNING_APPS -> R.string.feature_running_apps
    TvFeature.STATUS_OVERLAY -> R.string.feature_status_overlay
    TvFeature.SECURITY_AUDIT -> R.string.feature_security_audit
}

private fun featureDescription(feature: TvFeature): Int = when (feature) {
    TvFeature.STATUS_BAR -> R.string.feature_status_bar_desc
    TvFeature.SCREENSHOT -> R.string.feature_screenshot_desc
    TvFeature.FILE_HUB -> R.string.feature_file_hub_desc
    TvFeature.WEB_REMOTE -> R.string.feature_web_remote_desc
    TvFeature.HARDWARE_AUDIT -> R.string.feature_hardware_audit_desc
    TvFeature.DEBLOATER -> R.string.feature_debloater_desc
    TvFeature.NETWORK_TOOLS -> R.string.feature_network_tools_desc
    TvFeature.RAM_BOOST -> R.string.feature_ram_boost_desc
    TvFeature.RUNNING_APPS -> R.string.feature_running_apps_desc
    TvFeature.STATUS_OVERLAY -> R.string.feature_status_overlay_desc
    TvFeature.SECURITY_AUDIT -> R.string.feature_security_audit_desc
}

/** These controls scroll TV Guard's own content only; Android system screens are separate apps. */
internal val LocalPageButtons = staticCompositionLocalOf { false }

@Composable
internal fun PageScrollFrame(modifier: Modifier, state: ScrollableState, content: @Composable (Modifier) -> Unit) {
    val enabled = LocalPageButtons.current
    val scope = rememberCoroutineScope()
    var height by remember { mutableIntStateOf(0) }
    Box(modifier.onSizeChanged { height = it.height }) {
        content(Modifier.fillMaxSize().then(if (enabled) Modifier.padding(end = 48.dp) else Modifier))
        if (enabled) Column(Modifier.align(Alignment.CenterEnd), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TvFocusIconButton(Icons.Default.ArrowDropUp, { scope.launch { state.animateScrollBy(-height * 0.8f) } },
                stringResource(R.string.page_up), Modifier.testTag("page-up"))
            TvFocusIconButton(Icons.Default.ArrowDropDown, { scope.launch { state.animateScrollBy(height * 0.8f) } },
                stringResource(R.string.page_down), Modifier.testTag("page-down"))
        }
    }
}

@Composable
internal fun LazyColumn(modifier: Modifier = Modifier, verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    listTag: String? = null, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    PageScrollFrame(modifier, state) { child ->
        ComposeLazyColumn(modifier = if (listTag == null) child else child.testTag(listTag), state = state, verticalArrangement = verticalArrangement, content = content)
    }
}
