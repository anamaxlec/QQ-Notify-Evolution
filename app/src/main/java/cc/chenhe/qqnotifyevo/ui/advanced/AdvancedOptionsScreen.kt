package cc.chenhe.qqnotifyevo.ui.advanced

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Adb
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NoAccounts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cc.chenhe.qqnotifyevo.R
import cc.chenhe.qqnotifyevo.ui.common.PreferenceDivider
import cc.chenhe.qqnotifyevo.ui.common.PreferenceGroup
import cc.chenhe.qqnotifyevo.ui.common.PreferenceGroupInterval
import cc.chenhe.qqnotifyevo.ui.common.PreferenceItem
import cc.chenhe.qqnotifyevo.ui.common.SingleSelectionDialog
import cc.chenhe.qqnotifyevo.ui.theme.AppTheme
import cc.chenhe.qqnotifyevo.utils.AvatarStyle
import cc.chenhe.qqnotifyevo.utils.AvatarCacheAge
import cc.chenhe.qqnotifyevo.utils.GroupNotificationStyle
import cc.chenhe.qqnotifyevo.utils.GroupUnreadPosition
import cc.chenhe.qqnotifyevo.utils.NOTIFY_SELF_TIPS_CHANNEL_ID
import cc.chenhe.qqnotifyevo.utils.SpecialGroupChannel
import cc.chenhe.qqnotifyevo.utils.SpecialGroupChannel.*

@Composable
fun AdvancedOptionsScreen(navigateUp: () -> Unit, model: AdvancedOptionsViewModel = viewModel()) {
    val uiState by model.uiState.collectAsStateWithLifecycle()
    AdvancedOptions(uiState = uiState, onIntent = { model.sendIntent(it) }, navigateUp = navigateUp)
}

@Composable
@Preview
private fun AdvancedOptionsPreview() {
    AppTheme {
        AdvancedOptions(AdvancedOptionsUiState(formatNickname = true, nicknameFormat = "[\$n]"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvancedOptions(
    uiState: AdvancedOptionsUiState,
    onIntent: (AdvancedOptionsIntent) -> Unit = {},
    navigateUp: () -> Unit = {}
) {
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(text = stringResource(id = R.string.pref_cate_advanced)) },
                navigationIcon = {
                    IconButton(onClick = navigateUp) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                })
        },
    ) { padding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 12.dp)
                .verticalScroll(scrollState)
        ) {
            NotificationGroup(
                groupNotificationStyle = uiState.groupNotificationStyle,
                groupUnreadPosition = uiState.groupUnreadPosition,
                specialPrefix = uiState.specialPrefix,
                specialInGroupChannel = uiState.specialInGroupChannel,
                formatNickname = uiState.formatNickname,
                nicknameFormat = uiState.nicknameFormat,
                avatarStyle = uiState.avatarStyle,
                onIntent = onIntent
            )
            PreferenceGroupInterval()
            OtherGroup(
                uiState.avatarCacheAge,
                uiState.deleteAvatarCacheDone,
                uiState.resetUsageTipDone,
                uiState.showInRecentApps,
                onIntent
            )
            PreferenceGroupInterval()
            DebugGroup(uiState.enableLog, uiState.logSize, onIntent)
            PreferenceGroupInterval()
        }
    }
}

@Composable
private fun NotificationGroup(
    groupNotificationStyle: GroupNotificationStyle,
    groupUnreadPosition: GroupUnreadPosition,
    specialPrefix: Boolean,
    specialInGroupChannel: SpecialGroupChannel,
    formatNickname: Boolean,
    nicknameFormat: String,
    avatarStyle: AvatarStyle,
    onIntent: (AdvancedOptionsIntent) -> Unit,
) {
    PreferenceGroup(groupTitle = stringResource(id = R.string.pref_cate_advanced_notify)) {
        var showStyleDialog by rememberSaveable { mutableStateOf(false) }
        if (showStyleDialog) {
            val options = GroupNotificationStyle.entries
            var selected by rememberSaveable(groupNotificationStyle) {
                mutableIntStateOf(options.indexOf(groupNotificationStyle))
            }
            SingleSelectionDialog(
                title = stringResource(R.string.pref_group_notification_style),
                data = options.map { stringResource(it.strId) },
                currentSelectedIndex = selected,
                onSelected = { selected = it },
                onDismiss = { showStyleDialog = false },
                onConfirm = {
                    onIntent(AdvancedOptionsIntent.SetGroupNotificationStyle(options[selected]))
                    showStyleDialog = false
                },
                preview = { GroupNotificationPreview(options[selected], groupUnreadPosition) },
                itemContent = { index, label ->
                    Column(Modifier.padding(top = 8.dp, bottom = 8.dp, end = 12.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(options[index].summaryId),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
        PreferenceItem(
            title = stringResource(R.string.pref_group_notification_style),
            icon = Icons.Rounded.TableRows,
            description = stringResource(groupNotificationStyle.strId),
            onClick = { showStyleDialog = true },
        )
        PreferenceDivider()

        if (groupNotificationStyle.usesCustomLayout) {
            var showUnreadPositionDialog by rememberSaveable { mutableStateOf(false) }
            if (showUnreadPositionDialog) {
                val options = GroupUnreadPosition.entries
                var selected by rememberSaveable(groupUnreadPosition) {
                    mutableIntStateOf(options.indexOf(groupUnreadPosition))
                }
                SingleSelectionDialog(
                    title = stringResource(R.string.pref_group_unread_position),
                    data = options.map { stringResource(it.strId) },
                    currentSelectedIndex = selected,
                    onSelected = { selected = it },
                    onDismiss = { showUnreadPositionDialog = false },
                    onConfirm = {
                        onIntent(AdvancedOptionsIntent.SetGroupUnreadPosition(options[selected]))
                        showUnreadPositionDialog = false
                    },
                    preview = { GroupNotificationPreview(groupNotificationStyle, options[selected]) },
                )
            }
            PreferenceItem(
                title = stringResource(R.string.pref_group_unread_position),
                icon = Icons.Rounded.Schedule,
                description = stringResource(groupUnreadPosition.strId),
                onClick = { showUnreadPositionDialog = true },
            )
            PreferenceDivider()
        }

        // 显示特别关心前缀
        PreferenceItem(title = stringResource(id = R.string.pref_advanced_show_special_prefix),
            icon = Icons.Rounded.Favorite,
            description = stringResource(id = R.string.pref_advanced_show_special_prefix_summary),
            button = { Switch(checked = specialPrefix, onCheckedChange = null) },
            onClick = { onIntent(AdvancedOptionsIntent.SetSpecialPrefix(!specialPrefix)) }
        )
        PreferenceDivider()

        // 特别关心群消息通知渠道
        var showSpecialGroupChannelDialog by remember { mutableStateOf(false) }
        if (showSpecialGroupChannelDialog) {
            SpecialInGroupChannelSelectionDialog(
                current = specialInGroupChannel,
                onDismiss = { showSpecialGroupChannelDialog = false },
                onConfirm = {
                    onIntent(AdvancedOptionsIntent.SetSpecialGroupChannel(it))
                    showSpecialGroupChannelDialog = false
                }
            )
        }
        PreferenceItem(
            title = stringResource(id = R.string.pref_advanced_special_group_channel),
            icon = Icons.Rounded.Bookmark,
            description = stringResource(id = specialInGroupChannel.strId),
            onClick = { showSpecialGroupChannelDialog = true }
        )
        PreferenceDivider()
        // 格式化昵称
        PreferenceItem(
            title = stringResource(id = R.string.pref_advanced_wrap_nickname),
            icon = Icons.Rounded.FormatQuote,
            button = { Switch(checked = formatNickname, onCheckedChange = null) },
            onClick = { onIntent(AdvancedOptionsIntent.SetFormatNickname(!formatNickname)) }
        )
        // 昵称格式
        var showNicknameFormatEditDialog by remember { mutableStateOf(false) }
        if (showNicknameFormatEditDialog) {
            NicknameFormatDialog(
                nicknameFormat = nicknameFormat,
                onConfirm = {
                    onIntent(AdvancedOptionsIntent.SetNicknameFormat(it))
                    showNicknameFormatEditDialog = false
                },
                onDismiss = { showNicknameFormatEditDialog = false }
            )
        }
        AnimatedVisibility(visible = formatNickname) {
            PreferenceItem(
                title = stringResource(id = R.string.pref_advanced_nickname_wrapper),
                description = nicknameFormat,
                enabled = formatNickname,
                onClick = { showNicknameFormatEditDialog = true }
            )
        }
        PreferenceDivider()
        var showAvatarStyleDialog by remember { mutableStateOf(false) }
        if (showAvatarStyleDialog) {
            AvatarStyleSelectionDialog(
                current = avatarStyle,
                onDismiss = { showAvatarStyleDialog = false },
                onConfirm = {
                    onIntent(AdvancedOptionsIntent.SetAvatarStyle(it))
                    showAvatarStyleDialog = false
                }
            )
        }
        PreferenceItem(
            title = stringResource(id = R.string.pref_advanced_group_avatar_style),
            icon = Icons.Rounded.Style,
            description = stringResource(id = avatarStyle.strId),
            onClick = { showAvatarStyleDialog = true }
        )
    }
}

@Composable
private fun OtherGroup(
    avatarCacheAge: AvatarCacheAge,
    deleteAvatarCacheDone: Boolean,
    resetUsageTipDone: Boolean,
    showInRecentApps: Boolean,
    onIntent: (AdvancedOptionsIntent) -> Unit
) {
    val ctx = LocalContext.current
    PreferenceGroup(groupTitle = stringResource(id = R.string.pref_cate_advanced_other)) {
        // 头像缓存有效期
        var showAvatarCacheAgeDialog by remember { mutableStateOf(false) }
        if (showAvatarCacheAgeDialog) {
            AvatarCacheAgeSelectionDialog(
                current = avatarCacheAge,
                onDismiss = { showAvatarCacheAgeDialog = false },
                onConfirm = {
                    onIntent(AdvancedOptionsIntent.SetAvatarCacheAge(it))
                    showAvatarCacheAgeDialog = false
                }
            )
        }
        PreferenceItem(
            title = stringResource(id = R.string.pref_avatar_cache_period),
            icon = Icons.Rounded.AccountCircle,
            description = stringResource(id = avatarCacheAge.strId),
            onClick = { showAvatarCacheAgeDialog = true },
        )
        PreferenceDivider()
        // 删除头像缓存
        PreferenceItem(
            title = stringResource(id = R.string.pref_delete_avatar_cache),
            icon = Icons.Rounded.NoAccounts,
            enabled = !deleteAvatarCacheDone,
            onClick = { onIntent(AdvancedOptionsIntent.DeleteAvatarCache) },
            button = {
                AnimatedVisibility(visible = deleteAvatarCacheDone) {
                    OperationDoneTip(text = stringResource(id = R.string.pref_delete_avatar_cache_done))
                }
            }
        )
        PreferenceDivider()
        // 重置使用提示
        var showNotificationDisabledDialog by remember { mutableStateOf(false) }
        if (showNotificationDisabledDialog) {
            val dismiss = { showNotificationDisabledDialog = false }
            AlertDialog(
                title = { Text(text = stringResource(id = R.string.pref_reset_tips_notify_dialog_title)) },
                icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                text = { Text(text = stringResource(id = R.string.pref_reset_tips_notify_dialog_text)) },
                onDismissRequest = dismiss,
                confirmButton = {
                    TextButton(onClick = {
                        openTipsNotificationSetting(ctx)
                        dismiss()
                    }) {
                        Text(text = stringResource(id = R.string.pref_reset_tips_notify_dialog_allow))
                    }
                },
                dismissButton = {
                    TextButton(onClick = dismiss) {
                        Text(text = stringResource(id = R.string.pref_reset_tips_notify_dialog_deny))
                    }
                },
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                )
            )
        }
        PreferenceItem(
            title = stringResource(id = R.string.pref_reset_tips),
            icon = Icons.Rounded.Refresh,
            enabled = !resetUsageTipDone,
            onClick = {
                onIntent(AdvancedOptionsIntent.ResetUsageTips)
                if (NotificationManagerCompat.from(ctx)
                        .getNotificationChannel(NOTIFY_SELF_TIPS_CHANNEL_ID)?.importance ==
                    NotificationManagerCompat.IMPORTANCE_NONE
                ) {
                    showNotificationDisabledDialog = true
                }
            },
            button = {
                AnimatedVisibility(visible = resetUsageTipDone) {
                    OperationDoneTip(text = stringResource(id = R.string.pref_reset_tips_done))
                }
            }
        )
        PreferenceDivider()
        // 在最近应用列表显示
        PreferenceItem(
            title = stringResource(id = R.string.pref_show_in_recent),
            icon = Icons.Rounded.TableRows,
            description = if (showInRecentApps) {
                stringResource(id = R.string.pref_show_in_recent_on)
            } else {
                stringResource(id = R.string.pref_show_in_recent_off)
            },
            onClick = {
                onIntent(AdvancedOptionsIntent.SetShowInRecentApps(!showInRecentApps))
            },
            button = { Switch(checked = showInRecentApps, onCheckedChange = null) },
        )
    }
}

@Composable
private fun DebugGroup(
    enableLog: Boolean,
    logSize: String,
    onIntent: (AdvancedOptionsIntent) -> Unit,
) {
    PreferenceGroup(groupTitle = stringResource(id = R.string.pref_cat_debug)) {
        // 开启日志
        var showLogWarningDialog by remember { mutableStateOf(false) }
        if (showLogWarningDialog) {
            AlertDialog(
                title = { Text(text = stringResource(id = R.string.tip)) },
                icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                text = { Text(text = stringResource(id = R.string.pref_log_dialog_message)) },
                onDismissRequest = { showLogWarningDialog = false },
                confirmButton = {
                    TextButton(onClick = {
                        onIntent(AdvancedOptionsIntent.SetEnableLog(true))
                        showLogWarningDialog = false
                    }) {
                        Text(text = stringResource(id = R.string.pref_log_dialog_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showLogWarningDialog = false }) {
                        Text(text = stringResource(id = R.string.pref_log_dialog_cancel))
                    }
                },
            )
        }
        PreferenceItem(
            title = stringResource(id = R.string.pref_log),
            icon = Icons.Rounded.Adb,
            onClick = {
                if (enableLog) {
                    onIntent(AdvancedOptionsIntent.SetEnableLog(false))
                } else {
                    showLogWarningDialog = true
                }
            },
            button = { Switch(checked = enableLog, onCheckedChange = null) },
        )
        PreferenceDivider()
        // 删除日志
        var showDeleteLogConfirm by remember { mutableStateOf(false) }
        if (showDeleteLogConfirm) {
            AlertDialog(
                title = { Text(text = stringResource(id = R.string.pref_delete_log_dialog_message)) },
                icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                onDismissRequest = { showDeleteLogConfirm = false },
                confirmButton = {
                    TextButton(onClick = {
                        onIntent(AdvancedOptionsIntent.DeleteLog)
                        showDeleteLogConfirm = false
                    }) {
                        Text(text = stringResource(id = R.string.pref_delete_log_dialog_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteLogConfirm = false }) {
                        Text(text = stringResource(id = R.string.cancel))
                    }
                },
            )
        }
        PreferenceItem(
            title = stringResource(id = R.string.pref_delete_log),
            icon = Icons.Rounded.FolderDelete,
            onClick = { showDeleteLogConfirm = true },
            description = logSize,
        )
    }
}

@Composable
private fun OperationDoneTip(text: String) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
        Row {
            Text(text = text)
            Icon(
                Icons.Rounded.CheckCircleOutline,
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun SpecialInGroupChannelSelectionDialog(
    current: SpecialGroupChannel,
    onDismiss: () -> Unit,
    onConfirm: (SpecialGroupChannel) -> Unit,
) {
    val options = SpecialGroupChannel.values()
    val titles = options.map { stringResource(id = it.strId) }
    var currentIndex by remember { mutableIntStateOf(options.indexOf(current)) }
    SingleSelectionDialog(
        title = stringResource(id = R.string.pref_advanced_special_group_channel),
        data = titles,
        currentSelectedIndex = currentIndex,
        onSelected = { currentIndex = it },
        onConfirm = { onConfirm(options[currentIndex]) },
        onDismiss = onDismiss
    )
}

@Composable
@Preview
private fun NicknameFormatDialogPreview() {
    NicknameFormatDialog(nicknameFormat = "[\$n]", onConfirm = {}, onDismiss = {})
}

@Composable
private fun NicknameFormatDialog(
    nicknameFormat: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var current by remember { mutableStateOf(nicknameFormat) }
    val isError: Boolean = remember(current) { !current.contains("\$n") }
    val supportingText: (@Composable () -> Unit)? = remember(isError) {
        if (isError) {
            @Composable {
                Text(text = stringResource(id = R.string.pref_advanced_nickname_wrapper_invalid_message))
            }
        } else {
            null
        }
    }
    AlertDialog(
        title = { Text(text = stringResource(id = R.string.pref_advanced_nickname_wrapper)) },
        onDismissRequest = onDismiss,
        text = {
            Column {
                Text(text = stringResource(id = R.string.pref_advanced_nickname_wrapper_message))
                TextField(
                    value = current,
                    onValueChange = { current = it },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Rounded.FormatQuote, contentDescription = null)
                    },
                    isError = isError,
                    supportingText = supportingText,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }, enabled = !isError) {
                Text(text = stringResource(id = R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.cancel))
            }
        }
    )
}

@Composable
private fun AvatarCacheAgeSelectionDialog(
    current: AvatarCacheAge,
    onDismiss: () -> Unit,
    onConfirm: (AvatarCacheAge) -> Unit,
) {
    val options = AvatarCacheAge.values()
    val titles = options.map { stringResource(id = it.strId) }
    var currentIndex by remember { mutableIntStateOf(options.indexOf(current)) }

    SingleSelectionDialog(
        title = stringResource(id = R.string.pref_avatar_cache_period),
        data = titles,
        currentSelectedIndex = currentIndex,
        onSelected = { currentIndex = it },
        onDismiss = onDismiss,
        onConfirm = { onConfirm(options[currentIndex]) })
}

@Composable
private fun AvatarStyleSelectionDialog(
    current: AvatarStyle,
    onDismiss: () -> Unit,
    onConfirm: (AvatarStyle) -> Unit,
) {
    val options = AvatarStyle.values()
    val titles = options.map { stringResource(id = it.strId) }
    var currentIndex by remember { mutableIntStateOf(options.indexOf(current)) }

    SingleSelectionDialog(
        title = stringResource(id = R.string.pref_advanced_group_avatar_style),
        icon = { Icon(Icons.Rounded.Style, contentDescription = null) },
        data = titles,
        currentSelectedIndex = currentIndex,
        onSelected = { currentIndex = it },
        onDismiss = onDismiss,
        onConfirm = { onConfirm(options[currentIndex]) },
        itemContent = { index, title ->
            AvatarStyleOptionPreview(style = options[index], title = title)
        }
    )
}

@Composable
private fun AvatarStyleOptionPreview(style: AvatarStyle, title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarStylePreview(style)
        Text(
            text = title,
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun AvatarStylePreview(style: AvatarStyle) {
    val size = 44.dp
    val initial = "测"
    when (style) {
        AvatarStyle.Soft -> AvatarChip(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(0xFFB3E5FC)),
            text = initial,
            textColor = Color(0xFF245269),
        )

        AvatarStyle.Ink -> AvatarChip(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(0xFF37474F)),
            text = initial,
            textColor = Color.White,
        )

        AvatarStyle.Aurora -> AvatarChip(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF8FC8F7), Color(0xFFD08BDC), Color(0xFFFFCA78))
                    )
                ),
            text = initial,
            textColor = Color(0xFF27445C),
        )

        AvatarStyle.Tile -> AvatarChip(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFFCC80)),
            text = initial,
            textColor = Color(0xFF704214),
        )

        AvatarStyle.Outline -> AvatarChip(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(2.dp, Color(0xFF2D858B), CircleShape),
            text = initial,
            textColor = Color(0xFF2D858B),
        )

        AvatarStyle.M3e -> AvatarChip(
            modifier = Modifier
                .size(size)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 9.dp,
                        bottomEnd = 14.dp,
                        bottomStart = 7.dp,
                    )
                )
                .background(Color(0xFFD7F0ED)),
            text = initial,
            textColor = Color(0xFF16494C),
        )

        AvatarStyle.NoAvatar -> Row(
            modifier = Modifier
                .width(74.dp)
                .height(size),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.width(32.dp)) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "成员",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "消息…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AvatarChip(modifier: Modifier, text: String, textColor: Color) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = textColor,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun openTipsNotificationSetting(ctx: Context) {
    val intent = Intent().apply {
        action = Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
        putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        putExtra(Settings.EXTRA_CHANNEL_ID, NOTIFY_SELF_TIPS_CHANNEL_ID)
    }
    try {
        ctx.startActivity(intent)
    } catch (e: Exception) {
        val b = Intent().apply {
            action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
            putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        }
        ctx.startActivity(b)
    }
}
