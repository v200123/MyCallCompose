package com.lastcoffee.top.oppo_call_compose.feature.home

import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lastcoffee.top.oppo_call_compose.R
import com.lastcoffee.top.oppo_call_compose.feature.contacts.ContactsScreen
import com.lastcoffee.top.oppo_call_compose.model.CallKind
import com.lastcoffee.top.oppo_call_compose.model.CallRecord
import com.lastcoffee.top.oppo_call_compose.model.ContactMatch
import com.lastcoffee.top.oppo_call_compose.ui.common.MissedRed
import com.lastcoffee.top.oppo_call_compose.ui.common.NavigationSelected
import com.lastcoffee.top.oppo_call_compose.ui.common.NavigationUnselected
import com.lastcoffee.top.oppo_call_compose.ui.common.SecondaryText
import com.lastcoffee.top.oppo_call_compose.ui.common.TagOrange
import com.lastcoffee.top.oppo_call_compose.ui.common.OppoDivider
import com.lastcoffee.top.oppo_call_compose.ui.common.OppoDividerColor
import com.lastcoffee.top.oppo_call_compose.ui.common.OppoDividerHeight
import com.lastcoffee.top.oppo_call_compose.ui.common.OppoGreen
import com.lastcoffee.top.oppo_call_compose.ui.common.OppoPrimary
import com.lastcoffee.top.oppo_call_compose.ui.common.OppoSecondary
import com.lastcoffee.top.oppo_call_compose.ui.common.indicatorColor
import com.lastcoffee.top.oppo_call_compose.ui.common.oppoIcon
import com.lastcoffee.top.oppo_call_compose.ui.common.oppoTextStyle
import com.lastcoffee.top.oppo_call_compose.ui.theme.OPPO_Call_ComposeTheme
import kotlinx.coroutines.launch

private enum class PhoneTab(val label: String, val icon: ImageVector) {
    CALLS("通话", Icons.Filled.Phone),
    CONTACTS("联系人", Icons.Filled.Contacts),
    STORE("营业厅", Icons.Filled.Storefront),
}

private val DialInputSaver = listSaver<DialInput, Any>(
    save = { listOf(it.number, it.selectionStart, it.selectionEnd) },
    restore = { DialInput(it[0] as String, it[1] as Int, it[2] as Int) },
)

@Composable
internal fun PhoneHomeScreen(
    records: List<CallRecord>,
    locationFor: (String) -> String?,
    onLookupLocation: (String) -> Unit = {},
    onShowDetail: (CallRecord) -> Unit,
    onShowContact: (ContactMatch) -> Unit,
    onStartCall: (String, Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    pendingDialNumber: String?,
    onDialRequestConsumed: () -> Unit,
    onClearCalls: suspend () -> Boolean,
    onDial: (String) -> Unit,
    contacts: List<ContactMatch> = emptyList(),
    onSaveContact: (ContactMatch) -> Unit = {},
    onDeleteRecords: suspend (List<CallRecord>) -> Boolean = { false },
    dialpadToneEnabled: Boolean = false,
    dualSimDisplayEnabled: Boolean = false,
    isActive: Boolean = true,
    dialClipboard: DialClipboardState = remember { DialClipboardState() },
) {
    var selectedTab by rememberSaveable { mutableStateOf(PhoneTab.CALLS) }
    var dialPadVisible by rememberSaveable { mutableStateOf(true) }
    var dialInput by rememberSaveable(stateSaver = DialInputSaver) { mutableStateOf(DialInput()) }
    val dialedNumber = dialInput.number
    var newContactNumber by rememberSaveable { mutableStateOf<String?>(null) }
    var existingContactNumber by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val simLabels = remember(context, dualSimDisplayEnabled) { homeSimLabels(context, dualSimDisplayEnabled) }
    LaunchedEffect(dialedNumber) { onLookupLocation(dialedNumber) }
    LaunchedEffect(pendingDialNumber) {
        if (pendingDialNumber != null) {
            selectedTab = PhoneTab.CALLS
            dialInput = DialInput(pendingDialNumber)
            dialPadVisible = true
            onDialRequestConsumed()
        }
    }
    BackHandler(enabled = dialPadVisible) {
        dialPadVisible = false
        dialInput = DialInput()
    }

    Surface(color = Color.White, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    PhoneTab.CALLS -> CallsScreen(
                        records = records,
                        locationFor = locationFor,
                        dialPadVisible = dialPadVisible,
                        isActive = isActive,
                        dialClipboard = dialClipboard,
                        dialInput = dialInput,
                        onShowDialPad = { dialPadVisible = true },
                        onHideDialPad = {
                            dialPadVisible = false
                            dialInput = DialInput()
                        },
                        onDialInputChange = { dialInput = it },
                        onDial = onDial,
                        onStartCall = onStartCall,
                        onShowDetail = onShowDetail,
                        onOpenSearch = onOpenSearch,
                        onOpenSettings = onOpenSettings,
                        onClearCalls = onClearCalls,
                        contacts = contacts,
                        simLabels = simLabels,
                        dialpadToneEnabled = dialpadToneEnabled,
                        onDeleteRecords = onDeleteRecords,
                        onCreateContact = { newContactNumber = it; selectedTab = PhoneTab.CONTACTS },
                        onSaveExisting = { existingContactNumber = it; selectedTab = PhoneTab.CONTACTS },
                    )
                    PhoneTab.CONTACTS -> ContactsScreen(
                        onShowContact = onShowContact,
                        contacts = contacts,
                        onSaveContact = onSaveContact,
                        newContactNumber = newContactNumber,
                        existingContactNumber = existingContactNumber,
                        onContactRequestConsumed = { newContactNumber = null; existingContactNumber = null },
                    )
                    PhoneTab.STORE -> SimpleDestination("营业厅", "套餐与便民服务将在这里显示", Icons.Filled.Storefront)
                }
            }
            BottomNavigationBar(selectedTab = selectedTab, onSelected = { tab ->
                selectedTab = tab
                if (tab != PhoneTab.CALLS) dialPadVisible = false
            })
        }
    }
}

@Composable
private fun CallsScreen(
    records: List<CallRecord>,
    locationFor: (String) -> String?,
    dialPadVisible: Boolean,
    isActive: Boolean,
    dialClipboard: DialClipboardState,
    dialInput: DialInput,
    onShowDialPad: () -> Unit,
    onHideDialPad: () -> Unit,
    onDialInputChange: (DialInput) -> Unit,
    onDial: (String) -> Unit,
    onStartCall: (String, Int) -> Unit,
    onShowDetail: (CallRecord) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearCalls: suspend () -> Boolean,
    contacts: List<ContactMatch>,
    simLabels: List<String>,
    dialpadToneEnabled: Boolean,
    onDeleteRecords: suspend (List<CallRecord>) -> Boolean,
    onCreateContact: (String) -> Unit,
    onSaveExisting: (String) -> Unit,
) {
    val dialedNumber = dialInput.number
    var missedOnly by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(ClipboardManager::class.java) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val checkClipboard = isActive && dialPadVisible && !editing && windowFocused
    val clipboardNumber = rememberClipboardDialNumber(clipboard, enabled = checkClipboard)

    fun dial(number: String, slot: Int = 1) {
        if (number.isBlank()) return onDial(number)
        dialClipboard.onDial(number, clipboardNumber)
        onDialInputChange(DialInput())
        onStartCall(number, slot)
    }

    // Dismissing or pasting hides the suggestion for the current visit to the dialpad.
    var handledClipboardNumber by remember(checkClipboard, clipboard) { mutableStateOf<ClipboardDialNumber?>(null) }
    val pasteSuggestion: (@Composable () -> Unit)? = if (
        clipboardNumber != null && clipboardNumber != handledClipboardNumber && clipboardNumber != dialClipboard.dialedClip
    ) {
        {
            DialNumberPasteSuggestion(
                number = clipboardNumber.number,
                onPaste = {
                    if (clipboard?.readDialNumber() == clipboardNumber) {
                        handledClipboardNumber = clipboardNumber
                        onDialInputChange(dialInput.insert(clipboardNumber.number))
                    }
                },
                onDismiss = { handledClipboardNumber = clipboardNumber },
            )
        }
    } else null
    var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    val groups = remember(records, missedOnly) { groupHomeCalls(records, missedOnly) }
    BackHandler(enabled = editing) { editing = false; selectedKeys = emptySet() }
    LaunchedEffect(groups) { selectedKeys = selectedKeys.intersect(groups.map { it.key }.toSet()) }
    var menuVisible by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var clearFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val headerTravelPx = with(LocalDensity.current) { 55.dp.toPx() }
    var headerScrollPx by remember { mutableFloatStateOf(0f) }
    val headerScroll = remember(listState, headerTravelPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta > 0f && (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)) {
                    return Offset.Zero
                }
                val next = (headerScrollPx - delta).coerceIn(0f, headerTravelPx)
                val consumed = headerScrollPx - next
                headerScrollPx = next
                return Offset(0f, consumed)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f) return Offset.Zero
                val next = (headerScrollPx - available.y).coerceAtLeast(0f)
                val used = headerScrollPx - next
                headerScrollPx = next
                return Offset(0f, used)
            }
        }
    }
    val headerProgress = (headerScrollPx / headerTravelPx).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().then(
            if (dialedNumber.isBlank() && !editing && pasteSuggestion == null) Modifier.nestedScroll(headerScroll) else Modifier,
        )) {
            // Opening the dialpad alone keeps the call-page tabs visible; typing a
            // digit switches to the source-style number-search surface.
            if (editing) {
                SelectionTopBar(selectedKeys.size, groups.size, onCancel = { editing = false; selectedKeys = emptySet() },
                    onSelectAll = { selectedKeys = if (selectedKeys.size == groups.size) emptySet() else groups.map { it.key }.toSet() })
            } else if (!dialPadVisible || dialedNumber.isBlank()) {
                CallsTopBar(
                    collapseProgress = headerProgress,
                    showLargeTitle = pasteSuggestion == null,
                    missedOnly = missedOnly,
                    onFilterChange = { missedOnly = it },
                    onMenuClick = { menuVisible = true },
                    menuVisible = menuVisible,
                    onDismissMenu = { menuVisible = false },
                    onSettingsClick = onOpenSettings,
                    onSearchClick = onOpenSearch,
                    onEditClick = {
                        menuVisible = false
                        editing = true
                        onHideDialPad()
                    },
                    onClearClick = {
                        menuVisible = false
                        showClearDialog = true
                    },
                )
            }
            if (dialedNumber.isNotBlank()) {
                DialSearchResults(input = dialInput, records = records, allContacts = contacts,
                    onInfo = onShowDetail, onDial = { dial(it) }, locationFor = locationFor,
                    onInputChange = onDialInputChange,
                    pasteSuggestion = pasteSuggestion,
                    onCreateContact = onCreateContact, onSaveExisting = onSaveExisting)
            } else {
                pasteSuggestion?.invoke()
                CallList(
                    groups = groups,
                    locationFor = locationFor,
                    state = listState,
                    onInfo = onShowDetail,
                    onCall = { dial(it.homeNumber()) },
                    editing = editing,
                    selectedKeys = selectedKeys,
                    onSelect = { group -> selectedKeys = if (group.key in selectedKeys) selectedKeys - group.key else selectedKeys + group.key },
                    onLongPress = { group -> editing = true; selectedKeys = setOf(group.key); onHideDialPad() },
                    showSim = simLabels.size > 1,
                    contentBottomPadding = if (dialPadVisible) 370.dp else 72.dp,
                )
            }
        }

        if (!dialPadVisible && !editing) {
            DialPadFab(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 24.dp),
                onClick = onShowDialPad,
            )
        }

        AnimatedVisibility(
            visible = dialPadVisible && !editing,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            OppoDialPad(
                number = dialedNumber,
                onNumberChange = { onDialInputChange(DialInput(it)) },
                input = dialInput,
                onInputChange = onDialInputChange,
                onDial = { slot -> dial(dialedNumber, slot) },
                onDismiss = onHideDialPad,
                simLabels = simLabels,
                dialpadToneEnabled = dialpadToneEnabled,
            )
        }
        if (editing) {
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp).background(Color.White),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showDeleteSelected = true }, enabled = selectedKeys.isNotEmpty()) { Text("删除") }
            }
        }
    }
    if (showDeleteSelected) {
        AlertDialog(onDismissRequest = { if (!clearing) showDeleteSelected = false },
            title = { Text("删除所选通话记录？") },
            text = { Text(if (clearFailed) "删除失败，请重试" else "将删除所选号码的这些通话记录") },
            confirmButton = { TextButton(enabled = !clearing, onClick = {
                clearing = true
                scope.launch {
                    clearFailed = !onDeleteRecords(groups.filter { it.key in selectedKeys }.flatMap { it.calls })
                    clearing = false
                    if (!clearFailed) { showDeleteSelected = false; editing = false; selectedKeys = emptySet() }
                }
            }) { Text("删除") } },
            dismissButton = { TextButton(enabled = !clearing, onClick = { showDeleteSelected = false }) { Text("取消") } })
    }
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { if (!clearing) showClearDialog = false },
            title = { Text("要删除全部通话记录吗？") },
            text = { Text(if (clearFailed) "删除失败，请重试" else "全部通话记录将从本设备彻底删除") },
            confirmButton = {
                TextButton(onClick = {
                    clearing = true
                    scope.launch {
                        if (onClearCalls()) {
                            showClearDialog = false
                            clearFailed = false
                        } else {
                            clearFailed = true
                        }
                        clearing = false
                    }
                }, enabled = !clearing) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }, enabled = !clearing) { Text("取消") } },
        )
    }
}

@Composable
private fun CallsTopBar(
    collapseProgress: Float,
    showLargeTitle: Boolean,
    missedOnly: Boolean,
    onFilterChange: (Boolean) -> Unit,
    onMenuClick: () -> Unit,
    menuVisible: Boolean,
    onDismissMenu: () -> Unit,
    onSettingsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onClearClick: () -> Unit,
    onEditClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp + if (showLargeTitle) 55.dp * (1f - collapseProgress) else 0.dp)
            .background(Color.White),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(52.dp)) {
            // FloatingTabFrameLayout reserves the action area on both sides of the tabs:
            // two 48dp IconButtons plus the toolbar's 8dp end padding.
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 104.dp),
                contentAlignment = Alignment.Center,
            ) {
                SegmentedFilter(missedOnly, onFilterChange)
            }
            Row(modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSearchClick) {
                    Image(painterResource(R.drawable.oppo_pb_ic_menu_search_normal), contentDescription = "搜索", modifier = Modifier.size(24.dp))
                }
                Box {
                    IconButton(onClick = onMenuClick) { Image(painterResource(R.drawable.oppo_coui_toolbar_menu_icon_more_normal), contentDescription = "更多", modifier = Modifier.size(24.dp)) }
                    DropdownMenu(expanded = menuVisible, onDismissRequest = onDismissMenu) {
                        DropdownMenuItem(text = { Text("编辑") }, onClick = onEditClick)
                        DropdownMenuItem(text = { Text("设置") }, onClick = {
                            onDismissMenu()
                            onSettingsClick()
                        })
                        DropdownMenuItem(text = { Text("清除通话记录") }, onClick = onClearClick)
                    }
                }
            }
        }
        if (showLargeTitle) {
            Box(
                modifier = Modifier.offset(x = 16.dp, y = 47.dp * (1f - collapseProgress)).height(53.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("通话", style = oppoTextStyle((32f - 14f * collapseProgress).sp, weight = if (collapseProgress < 0.5f) FontWeight.Bold else FontWeight.Medium), maxLines = 1)
            }
        }
        HorizontalDivider(
            color = OppoDividerColor.copy(alpha = OppoDividerColor.alpha * collapseProgress),
            thickness = OppoDividerHeight,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun SegmentedFilter(missedOnly: Boolean, onFilterChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    // FloatingTabView: equal item widths = max(widest padded label, 64dp),
    // with 2dp on either side. The parent can constrain this on narrow screens.
    Row(
        modifier = modifier.width(IntrinsicSize.Max).height(32.dp)
            .clip(RoundedCornerShape(16.dp)).background(Color(0xFFE9E9E9)).padding(2.dp),
    ) {
        FilterChoice("全部", selected = !missedOnly, modifier = Modifier.weight(1f).widthIn(min = 64.dp)) { onFilterChange(false) }
        FilterChoice("未接", selected = missedOnly, modifier = Modifier.weight(1f).widthIn(min = 64.dp)) { onFilterChange(true) }
    }
}

@Composable
private fun FilterChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color.White else Color.Transparent).clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = oppoTextStyle(12.sp, if (selected) OppoPrimary else OppoSecondary, FontWeight.Medium))
    }
}

@Composable
private fun SelectionTopBar(count: Int, total: Int, onCancel: () -> Unit, onSelectAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onCancel) { Text("取消") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(if (count == 0) "选择通话记录" else "已选择 $count 项", style = oppoTextStyle(18.sp, weight = FontWeight.Medium))
        }
        TextButton(onClick = onSelectAll) { Text(if (total > 0 && count == total) "全不选" else "全选") }
    }
}

@Composable
private fun CallList(
    groups: List<HomeCallGroup>,
    locationFor: (String) -> String?,
    state: androidx.compose.foundation.lazy.LazyListState,
    onInfo: (CallRecord) -> Unit,
    onCall: (CallRecord) -> Unit,
    editing: Boolean,
    selectedKeys: Set<String>,
    onSelect: (HomeCallGroup) -> Unit,
    onLongPress: (HomeCallGroup) -> Unit,
    showSim: Boolean,
    contentBottomPadding: androidx.compose.ui.unit.Dp,
) {
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        if (groups.isEmpty()) item {
            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Text("暂无通话记录", style = oppoTextStyle(16.sp, OppoSecondary))
            }
        }
        itemsIndexed(groups) { index, group ->
            val record = group.latest
            CallRow(record, location = record.homeAttribution(locationFor(record.homeNumber())),
                onInfo = { onInfo(record) }, onCall = { if (editing) onSelect(group) else onCall(record) },
                onLongPress = { onLongPress(group) }, showDivider = index < groups.lastIndex,
                callCount = group.calls.count { it.kind == CallKind.MISSED }, showSim = showSim, editing = editing,
                selected = group.key in selectedKeys)
        }
        item { Spacer(modifier = Modifier.height(contentBottomPadding)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CallRow(record: CallRecord, location: String?, onInfo: () -> Unit, onCall: () -> Unit,
                    onLongPress: () -> Unit, showDivider: Boolean = true, callCount: Int = 1,
                    showSim: Boolean = false, editing: Boolean = false, selected: Boolean = false) {
    val missed = record.kind == CallKind.MISSED
    val primaryColor = if (missed) MissedRed else OppoPrimary
    val displayName = if (record.number.any(Char::isLetter)) record.number else formatDialNumber(record.number)
    val title = displayName + if (missed && callCount > 1) " ($callCount)" else ""
    Box(Modifier.fillMaxWidth().combinedClickable(onClick = onCall, onLongClick = onLongPress)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp), verticalAlignment = Alignment.Top) {
            if (editing) {
                Checkbox(checked = selected, onCheckedChange = { onCall() }, modifier = Modifier.padding(top = 8.dp).size(24.dp))
            } else {
                Icon(painterResource(record.kind.oppoIcon), null,
                    tint = record.kind.indicatorColor,
                    modifier = Modifier.padding(top = 12.dp).size(16.dp))
            }
            Column(Modifier.weight(1f).padding(start = 8.dp, top = 10.dp, end = 5.dp, bottom = 10.dp)) {
                Text(title, style = oppoTextStyle(16.sp, primaryColor, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                FlowRow(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.Center) {
                    if (showSim) {
                        Box(
                            Modifier.align(Alignment.CenterVertically).size(10.dp, 11.dp)
                                .clip(RoundedCornerShape(2.dp)).background(Color(0xFFB8B8B8)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("1", color = Color.White, fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    val breeno = record.description.contains("小布通话")
                    if (breeno) Text("小布通话  ", style = oppoTextStyle(14.sp, OppoSecondary))
                    Text(location.orEmpty().removePrefix("小布通话").trim(),
                        style = oppoTextStyle(14.sp, OppoSecondary))
                    record.tag?.let {
                        Spacer(Modifier.width(6.dp))
                        Text(it, style = oppoTextStyle(14.sp, TagOrange))
                    }
                }
            }
            Text(homeCallDate(record), Modifier.align(Alignment.CenterVertically), style = oppoTextStyle(14.sp, OppoSecondary))
            if (!editing) {
                Box(Modifier.align(Alignment.CenterVertically).padding(end = 6.dp).width(44.dp).height(64.dp).clickable(onClick = onInfo), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.oppo_pb_dr_detail_normal), "详情", Modifier.size(24.dp))
                }
            } else Spacer(Modifier.width(16.dp))
        }
        if (showDivider) OppoDivider(start = 41.dp, end = 16.dp, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun DialSearchResults(input: DialInput, records: List<CallRecord>, allContacts: List<ContactMatch>,
                              onInfo: (CallRecord) -> Unit, onDial: (String) -> Unit, locationFor: (String) -> String?,
                              onInputChange: (DialInput) -> Unit,
                              pasteSuggestion: (@Composable () -> Unit)?,
                              onCreateContact: (String) -> Unit, onSaveExisting: (String) -> Unit) {
    val context = LocalContext.current
    val number = input.number
    val contacts = remember(allContacts, number) { matchingDialContacts(allContacts, number) }
    val matches = remember(records, contacts, number) {
        val contactNumbers = contacts.map { dialSearchNumberKey(it.number) }.toSet()
        records.filter { record ->
            val digits = record.searchPhoneNumber()
            dialMatchesNumber(digits, number) && dialSearchNumberKey(digits) !in contactNumbers
        }.distinctBy { dialSearchNumberKey(it.searchPhoneNumber()) }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        // DialtactsFragment replaces the XML's initial 70dp margin with the measured
        // app bar height. Input hides its title and actions, leaving the 52dp toolbar.
        Spacer(modifier = Modifier.height(52.dp))
        val resultsState = rememberLazyListState()
        val location = if (number.length in 7..20) {
            locationFor(number) ?: contacts.firstOrNull()?.location
        } else null
        OppoDialNumberHeader(number, location, showDivider = resultsState.canScrollBackward, input = input,
            onInputChange = onInputChange)
        pasteSuggestion?.invoke()
        LazyColumn(state = resultsState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(contacts) { index, contact ->
                DialSearchRow(
                    onCall = { onDial(contact.number) },
                    name = contact.name,
                    number = contact.number,
                    location = locationFor(contact.number) ?: contact.location,
                    query = number,
                    onInfo = { onInfo(CallRecord(contact.number, contact.location, "联系人", CallKind.INCOMING)) },
                    showDivider = index < contacts.lastIndex || matches.isNotEmpty(),
                )
            }
            itemsIndexed(matches) { index, record ->
                DialSearchRow(
                    onCall = { onDial(record.searchPhoneNumber()) },
                    name = null,
                    number = record.searchPhoneNumber(),
                    location = record.homeAttribution(locationFor(record.searchPhoneNumber())),
                    onInfo = { onInfo(record) },
                    showDivider = index < matches.lastIndex,
                    query = number,
                    recentCall = true,
                )
            }
            if (matches.isEmpty() && contacts.isEmpty()) {
                item {
                    listOf("视频通话" to R.drawable.oppo_pb_ic_video_call,
                        "新建联系人" to R.drawable.oppo_pb_ic_add_contact,
                        "保存到已有联系人" to R.drawable.oppo_pb_ic_save_to_exist_contact).forEachIndexed { index, (label, drawable) ->
                        Row(Modifier.fillMaxWidth().clickable {
                            when (index) {
                                0 -> android.widget.Toast.makeText(context, "暂不支持视频通话", android.widget.Toast.LENGTH_SHORT).show()
                                1 -> onCreateContact(number)
                                else -> onSaveExisting(number)
                            }
                        }.padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(drawable), null, Modifier.size(24.dp))
                            Text(label, Modifier.padding(start = 16.dp), style = oppoTextStyle(16.sp, weight = FontWeight.Medium))
                        }
                        if (index < 2) OppoDivider(start = 56.dp, end = 16.dp)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(354.dp)) }
        }
    }
}

private fun CallRecord.searchPhoneNumber(): String =
    (if (number.any(Char::isLetter)) description else number).filter(Char::isDigit)

@Composable
private fun DialSearchRow(
    name: String?,
    number: String,
    location: String?,
    query: String,
    onInfo: () -> Unit,
    showDivider: Boolean,
    recentCall: Boolean = false,
    onCall: () -> Unit,
) {
    val displayNumber = remember(number) { number.filter { it.isDigit() || it in "+*#" } }
    // CallLogAdapter.bindViewInSearchMode hides the call-type icon and replaces
    // call_time with attribution. The name/number starts at 16dp in this mode.
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).clickable(onClick = onCall).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 10.dp, end = 5.dp)) {
                if (name != null) {
                    Text(name, style = oppoTextStyle(16.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    HighlightedNumber(displayNumber, query)
                } else {
                    HighlightedNumber(displayNumber, query, primary = true)
                    if (recentCall) Text(location.orEmpty(), style = oppoTextStyle(14.sp, OppoSecondary),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(if (recentCall) "陌生号码" else location.orEmpty(), style = oppoTextStyle(14.sp, OppoSecondary),
                modifier = Modifier.widthIn(max = 100.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
            Box(Modifier.padding(end = 6.dp).size(width = 44.dp, height = 64.dp).clickable(onClick = onInfo), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.oppo_pb_dr_detail_normal), "详情", Modifier.size(24.dp))
            }
        }
        if (showDivider) OppoDivider(start = 0.dp, end = 0.dp)
    }
}

@Composable
private fun HighlightedNumber(number: String, query: String, primary: Boolean = false) {
    val digitIndices = number.indices.filter { number[it].isDigit() }
    val match = digitIndices.map(number::get).joinToString("").indexOf(query)
    val start = if (query.isNotEmpty() && match >= 0) digitIndices[match] else -1
    val end = if (start >= 0) digitIndices[match + query.length - 1] + 1 else -1
    val text = buildAnnotatedString {
        if (start < 0) append(number) else {
            append(number.take(start))
            withStyle(SpanStyle(color = OppoGreen)) { append(number.substring(start, end)) }
            append(number.drop(end))
        }
    }
    Text(text, style = if (primary) oppoTextStyle(16.sp, weight = FontWeight.Medium) else oppoTextStyle(14.sp, OppoSecondary),
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun DialPadFab(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.size(56.dp).shadow(6.dp, RoundedCornerShape(56.dp)),
        shape = RoundedCornerShape(56.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00BD13)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
    ) {
        Image(painterResource(R.drawable.oppo_pb_ic_floating_dial_show), contentDescription = "打开拨号盘", modifier = Modifier.size(36.dp))
    }
}

@Composable
private fun BottomNavigationBar(selectedTab: PhoneTab, onSelected: (PhoneTab) -> Unit) {
    // ContactsTabActivity uses contact_bottom_tab_height=56dp, 24dp icons and 10sp labels.
    Column(Modifier.fillMaxWidth().background(Color(0xFFFAFAFA))) {
        OppoDivider(start = 0.dp, end = 0.dp)
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PhoneTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelected(tab) },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val drawable = when (tab) {
                        PhoneTab.CALLS -> if (selected) R.drawable.oppo_pb_dr_dialer_selected else R.drawable.oppo_pb_dr_dialer_normal
                        PhoneTab.CONTACTS -> if (selected) R.drawable.oppo_pb_dr_contacts_selected else R.drawable.oppo_pb_dr_contacts_normal
                        PhoneTab.STORE -> if (selected) R.drawable.oppo_pb_dr_business_selected else R.drawable.oppo_pb_dr_business_normal
                    }
                    Image(painterResource(drawable), contentDescription = tab.label, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(tab.label, fontSize = 10.sp, color = if (selected) NavigationSelected else NavigationUnselected)
                }
            }
        }
    }
}

@Composable
private fun SimpleDestination(title: String, subtitle: String, icon: ImageVector) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(title, fontSize = 42.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 42.dp))
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = Color(0xFFB7B7B7), modifier = Modifier.size(64.dp))
            Text(subtitle, color = SecondaryText, fontSize = 20.sp, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@Preview(name = "OPPO 拨号主页", showBackground = true, widthDp = 540, heightDp = 1176)
@Composable
private fun PhoneHomePreview() {
    OPPO_Call_ComposeTheme(darkTheme = false, dynamicColor = false) {
        PhoneHomeScreen(
            records = emptyList(),
            locationFor = { null },
            onShowDetail = {},
            onShowContact = {},
            onStartCall = { _, _ -> },
            onOpenSearch = {},
            onOpenSettings = {},
            pendingDialNumber = null,
            onDialRequestConsumed = {},
            onClearCalls = { true },
            onDial = {},
        )
    }
}

@Preview(name = "OPPO 拨号盘及匹配记录", showBackground = true, widthDp = 540, heightDp = 1176)
@Composable
private fun PhoneDialPadPreview() {
    OPPO_Call_ComposeTheme(darkTheme = false, dynamicColor = false) {
        PhoneHomeScreen(
            records = emptyList(),
            locationFor = { null },
            onShowDetail = {},
            onShowContact = {},
            onStartCall = { _, _ -> },
            onOpenSearch = {},
            onOpenSettings = {},
            pendingDialNumber = "136",
            onDialRequestConsumed = {},
            onClearCalls = { true },
            onDial = {},
        )
    }
}
