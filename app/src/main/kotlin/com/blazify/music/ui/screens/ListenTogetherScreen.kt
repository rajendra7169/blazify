/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import com.blazify.music.LocalListenTogetherManager
import com.blazify.music.LocalPlayerAwareWindowInsets
import com.blazify.music.R
import com.blazify.music.constants.AppBarHeight
import com.blazify.music.constants.ListenTogetherInTopBarKey
import com.blazify.music.constants.ListenTogetherUsernameKey
import com.blazify.music.listentogether.ConnectionState
import com.blazify.music.listentogether.JoinRequestPayload
import com.blazify.music.listentogether.ListenTogetherEvent
import com.blazify.music.listentogether.SuggestionReceivedPayload
import com.blazify.music.listentogether.TrackInfo
import com.blazify.music.listentogether.UserInfo
import com.blazify.music.ui.component.BlazeLoader
import com.blazify.music.ui.component.DefaultDialog
import com.blazify.music.ui.component.IconButton
import com.blazify.music.ui.menu.qrCode
import com.blazify.music.ui.utils.backToMain
import com.blazify.music.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.material3.IconButton as MaterialIconButton

/** The page a room invite opens; the app catches it and joins the room in the link. */
private fun inviteLink(roomCode: String) = "https://rajendra7169.github.io/blazify/listen?code=$roomCode"

/** A room code out of pasted text: from an invite link, or a bare 8-letter code. */
private fun roomCodeIn(text: String): String? {
    Regex("""[?&](?:code|room)=([A-Za-z0-9]{8})""").find(text)?.let { return it.groupValues[1].uppercase() }
    return Regex("""\b[A-Za-z0-9]{8}\b""").find(text.trim())?.value?.uppercase()
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
}

private fun shareInvite(context: Context, roomCode: String) {
    val text = context.getString(R.string.together_invite_text, roomCode, inviteLink(roomCode))
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.blaze_together)))
}

@Composable
fun ListenTogetherScreen(
    navController: NavController,
    showTopBar: Boolean = false,
) {
    val context = LocalContext.current
    val listenTogetherManager = LocalListenTogetherManager.current
    val windowInsets = LocalPlayerAwareWindowInsets.current

    if (listenTogetherManager == null) {
        NotConfiguredContent()
        return
    }

    val connectionState by listenTogetherManager.connectionState.collectAsStateWithLifecycle()
    val roomState by listenTogetherManager.roomState.collectAsStateWithLifecycle()
    val userId by listenTogetherManager.userId.collectAsStateWithLifecycle()
    val pendingJoinRequests by listenTogetherManager.pendingJoinRequests.collectAsStateWithLifecycle()
    val pendingSuggestions by listenTogetherManager.pendingSuggestions.collectAsStateWithLifecycle()

    val (listenTogetherInTopBar) = rememberPreference(ListenTogetherInTopBarKey, defaultValue = true)
    val shouldShowTopBar = showTopBar || listenTogetherInTopBar

    var savedUsername by rememberPreference(ListenTogetherUsernameKey, "")
    var roomCodeInput by rememberSaveable { mutableStateOf("") }
    var usernameInput by rememberSaveable { mutableStateOf(savedUsername) }
    var joinMode by rememberSaveable { mutableStateOf(false) }

    var isCreatingRoom by rememberSaveable { mutableStateOf(false) }
    var isJoiningRoom by rememberSaveable { mutableStateOf(false) }
    var joinErrorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    var selectedUserForMenu by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedUsername by rememberSaveable { mutableStateOf<String?>(null) }
    var showQr by rememberSaveable { mutableStateOf(false) }

    val invalidRoomCodeText = stringResource(R.string.invalid_room_code)
    val joinRequestDeniedText = stringResource(R.string.join_request_denied)

    LaunchedEffect(savedUsername) {
        if (usernameInput.isBlank() && savedUsername.isNotBlank()) {
            usernameInput = savedUsername
        }
    }

    // The free server sleeps when idle and can take most of a minute to wake. If no answer comes
    // even then, the button gives up its spinner so the person can try again.
    LaunchedEffect(isCreatingRoom) {
        if (isCreatingRoom) {
            delay(60_000)
            isCreatingRoom = false
        }
    }

    LaunchedEffect(isJoiningRoom) {
        if (isJoiningRoom) {
            delay(60_000)
            isJoiningRoom = false
        }
    }

    LaunchedEffect(listenTogetherManager) {
        listenTogetherManager.events.collect { event ->
            when (event) {
                is ListenTogetherEvent.JoinRejected -> {
                    val reason = event.reason
                    joinErrorMessage =
                        when {
                            reason.isNullOrBlank() -> joinRequestDeniedText
                            reason.contains("invalid", ignoreCase = true) -> invalidRoomCodeText
                            else -> "$joinRequestDeniedText: $reason"
                        }
                    isJoiningRoom = false
                    isCreatingRoom = false
                }

                is ListenTogetherEvent.JoinApproved -> {
                    isJoiningRoom = false
                    joinErrorMessage = null
                }

                is ListenTogetherEvent.RoomCreated -> {
                    isCreatingRoom = false
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("ListenTogetherRoom", event.roomCode))
                }

                is ListenTogetherEvent.ServerError -> {
                    // The server said no: say why, rather than leave "Start a room" spinning.
                    isCreatingRoom = false
                    isJoiningRoom = false
                    val text =
                        if (event.code == "host_not_allowed") {
                            context.getString(R.string.listen_together_host_not_allowed)
                        } else {
                            event.message
                        }
                    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                }

                is ListenTogetherEvent.ConnectionError -> {
                    isCreatingRoom = false
                    isJoiningRoom = false
                    joinErrorMessage = event.error
                }

                is ListenTogetherEvent.Disconnected -> {
                    isCreatingRoom = false
                    isJoiningRoom = false
                }

                else -> {}
            }
        }
    }

    val isInRoom = listenTogetherManager.isInRoom
    val isHost = roomState?.hostId == userId
    val adminUserIds by listenTogetherManager.adminUserIds.collectAsState()

    if (selectedUserForMenu != null && selectedUsername != null) {
        val selectedIsAdmin = selectedUserForMenu in adminUserIds
        UserActionDialog(
            username = selectedUsername ?: "",
            isAdmin = selectedIsAdmin,
            onToggleAdmin = {
                selectedUserForMenu?.let { listenTogetherManager.setUserAdmin(it, !selectedIsAdmin) }
                selectedUserForMenu = null
                selectedUsername = null
            },
            onKick = {
                selectedUserForMenu?.let { listenTogetherManager.kickUser(it, "Removed by host") }
                selectedUserForMenu = null
                selectedUsername = null
            },
            onPermanentKick = {
                selectedUserForMenu?.let { id ->
                    selectedUsername?.let { name ->
                        listenTogetherManager.blockUser(name)
                        listenTogetherManager.kickUser(id, context.getString(R.string.user_blocked_by_host))
                    }
                }
                selectedUserForMenu = null
                selectedUsername = null
            },
            onTransferOwnership = {
                selectedUserForMenu?.let { listenTogetherManager.transferHost(it) }
                selectedUserForMenu = null
                selectedUsername = null
            },
            onDismiss = {
                selectedUserForMenu = null
                selectedUsername = null
            },
        )
    }

    val room = roomState
    if (showQr && room != null) {
        InviteQrDialog(roomCode = room.roomCode, onDismiss = { showQr = false })
    }

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop = backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsStateWithLifecycle()

    // Joining or leaving swaps the whole page: start the new one at its top, room code first.
    LaunchedEffect(isInRoom) { lazyListState.scrollToItem(0) }

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazyListState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    val startRoom = {
        val finalUsername = (usernameInput.takeIf { it.isNotBlank() } ?: savedUsername).trim()
        if (finalUsername.isNotBlank()) {
            savedUsername = finalUsername
            isCreatingRoom = true
            isJoiningRoom = false
            joinErrorMessage = null
            listenTogetherManager.createRoom(finalUsername)
        } else {
            Toast.makeText(context, R.string.error_username_empty, Toast.LENGTH_SHORT).show()
        }
    }
    val joinRoom = {
        val finalUsername = (usernameInput.takeIf { it.isNotBlank() } ?: savedUsername).trim()
        if (finalUsername.isNotBlank()) {
            savedUsername = finalUsername
            isJoiningRoom = true
            isCreatingRoom = false
            joinErrorMessage = null
            listenTogetherManager.joinRoom(roomCodeInput, finalUsername)
        } else {
            Toast.makeText(context, R.string.error_username_empty, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding(),
        contentPadding =
            PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = windowInsets.asPaddingValues().calculateTopPadding() + 16.dp,
                bottom = windowInsets.asPaddingValues().calculateBottomPadding() + 16.dp + AppBarHeight,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (isInRoom && room != null) {
            item(key = "status") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ConnectionPill(
                        connectionState = connectionState,
                        onConnect = { listenTogetherManager.connect() },
                        onDisconnect = { listenTogetherManager.disconnect() },
                        onReconnect = { listenTogetherManager.forceReconnect() },
                    )
                }
            }

            item(key = "room") {
                RoomCard(
                    roomCode = room.roomCode,
                    isHost = isHost,
                    listenerCount = room.users.count { it.isConnected },
                    onCopyCode = { copyToClipboard(context, "Room Code", room.roomCode) },
                    onShare = { shareInvite(context, room.roomCode) },
                    onQr = { showQr = true },
                )
            }

            if (isHost && pendingJoinRequests.isNotEmpty()) {
                item(key = "requests") {
                    JoinRequestsCard(
                        requests = pendingJoinRequests,
                        onApprove = { listenTogetherManager.approveJoin(it) },
                        onReject = { listenTogetherManager.rejectJoin(it, "Rejected by host") },
                    )
                }
            }

            if (isHost && pendingSuggestions.isNotEmpty()) {
                item(key = "suggestions") {
                    SuggestionsCard(
                        suggestions = pendingSuggestions,
                        onApprove = { listenTogetherManager.approveSuggestion(it) },
                        onReject = { listenTogetherManager.rejectSuggestion(it, "Rejected by host") },
                    )
                }
            }

            item(key = "playing") {
                NowPlayingCard(
                    track = room.currentTrack,
                    isPlaying = room.isPlaying,
                    upNext = room.queue.size,
                    isHost = isHost,
                )
            }

            item(key = "listeners") {
                val currentUserId = userId ?: ""
                ListenersCard(
                    users = room.users.sortedWith(compareByDescending<UserInfo> { it.isHost }.thenByDescending { it.userId in adminUserIds }.thenByDescending { it.isConnected }),
                    isHost = isHost,
                    adminUserIds = adminUserIds,
                    currentUserId = currentUserId,
                    onUserClick = { clickedUserId, username ->
                        if (isHost && clickedUserId != currentUserId) {
                            selectedUserForMenu = clickedUserId
                            selectedUsername = username
                        }
                    },
                )
            }

            item(key = "leave") {
                OutlinedButton(
                    onClick = { listenTogetherManager.leaveRoom() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(painterResource(R.drawable.logout), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.leave_room), fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            item(key = "hero") { TogetherHero() }

            item(key = "status") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ConnectionPill(
                        connectionState = connectionState,
                        onConnect = { listenTogetherManager.connect() },
                        onDisconnect = { listenTogetherManager.disconnect() },
                        onReconnect = { listenTogetherManager.forceReconnect() },
                    )
                }
            }

            item(key = "start") {
                StartOrJoinCard(
                    joinMode = joinMode,
                    onModeChange = {
                        joinMode = it
                        joinErrorMessage = null
                    },
                    usernameInput = usernameInput,
                    onUsernameChange = { usernameInput = it },
                    roomCodeInput = roomCodeInput,
                    onRoomCodeChange = { roomCodeInput = it },
                    savedUsername = savedUsername,
                    isCreatingRoom = isCreatingRoom,
                    isJoiningRoom = isJoiningRoom,
                    joinErrorMessage = joinErrorMessage,
                    bringIntoViewRequester = bringIntoViewRequester,
                    onStart = startRoom,
                    onJoin = joinRoom,
                    onFieldFocused = { coroutineScope.launch { bringIntoViewRequester.bringIntoView() } },
                )
            }

            item(key = "how") { HowRoomsWork() }
        }

        item(key = "settings") {
            SettingsRow(onClick = { navController.navigate("settings/integrations/listen_together") })
        }
    }

    if (shouldShowTopBar) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.blaze_logo),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.blaze_together))
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain,
                ) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
        )
    }
}

@Composable
private fun NotConfiguredContent() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(
                painter = painterResource(R.drawable.group),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.listen_together),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.listen_together_not_configured),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Friends circling one song: two faint rings round a gradient disc, with a listener dot and a note
 * dot travelling each ring. The turn is read only while drawing, so it repaints the canvas and never
 * recomposes the screen.
 */
@Composable
private fun TogetherHero() {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val ring = MaterialTheme.colorScheme.outlineVariant
    val turn = rememberInfiniteTransition(label = "orbit")
    val angle by turn.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(196.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = center
                val outer = size.minDimension / 2f - 8.dp.toPx()
                val inner = outer * 0.68f
                drawCircle(ring.copy(alpha = 0.55f), radius = outer, center = c, style = Stroke(1.dp.toPx()))
                drawCircle(ring.copy(alpha = 0.85f), radius = inner, center = c, style = Stroke(1.dp.toPx()))
                drawCircle(primary.copy(alpha = 0.05f), radius = inner * 0.86f, center = c)
                val a = angle * 2f * PI.toFloat()
                fun dot(radius: Float, phase: Float, dotRadius: Float, color: Color) {
                    val t = a + phase
                    drawCircle(color, radius = dotRadius, center = Offset(c.x + radius * cos(t), c.y + radius * sin(t)))
                }
                dot(outer, 0f, 7.dp.toPx(), primary)
                dot(outer, PI.toFloat(), 5.dp.toPx(), tertiary)
                dot(inner, -a * 2.4f + 1.2f, 5.dp.toPx(), tertiary.copy(alpha = 0.8f))
                dot(inner, -a * 2.4f + 1.2f + PI.toFloat(), 4.dp.toPx(), primary.copy(alpha = 0.7f))
            }
            Box(
                modifier =
                    Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.5.dp, primary.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.group),
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Text(
            text = stringResource(R.string.listen_together),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.together_tagline),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/** Where the link to the server stands, in one line, with the action that fits it. */
@Composable
private fun ConnectionPill(
    connectionState: ConnectionState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onReconnect: () -> Unit,
) {
    val tint =
        when (connectionState) {
            ConnectionState.CONNECTED -> Color(0xFF43A047)
            ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> MaterialTheme.colorScheme.primary
            ConnectionState.ERROR -> MaterialTheme.colorScheme.error
            ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.outline
        }
    val busy = connectionState == ConnectionState.CONNECTING || connectionState == ConnectionState.RECONNECTING
    val offline = connectionState == ConnectionState.DISCONNECTED || connectionState == ConnectionState.ERROR
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.animateContentSize(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 4.dp).height(40.dp),
        ) {
            if (busy) {
                BlazeLoader(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = tint)
            } else {
                Box(Modifier.size(9.dp).clip(CircleShape).background(tint))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text =
                    when (connectionState) {
                        ConnectionState.CONNECTED -> stringResource(R.string.listen_together_connected)
                        ConnectionState.CONNECTING -> stringResource(R.string.listen_together_connecting)
                        ConnectionState.RECONNECTING -> stringResource(R.string.listen_together_reconnecting)
                        ConnectionState.ERROR -> stringResource(R.string.listen_together_error)
                        ConnectionState.DISCONNECTED -> stringResource(R.string.listen_together_disconnected)
                    },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (offline) {
                TextButton(onClick = onConnect) {
                    Text(stringResource(R.string.connect), fontWeight = FontWeight.SemiBold)
                }
            } else {
                Box {
                    MaterialIconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painterResource(R.drawable.more_vert),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.reconnect)) },
                            leadingIcon = { Icon(painterResource(R.drawable.refresh), null) },
                            onClick = {
                                menuOpen = false
                                onReconnect()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.disconnect)) },
                            leadingIcon = { Icon(painterResource(R.drawable.close), null) },
                            onClick = {
                                menuOpen = false
                                onDisconnect()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Host or Join, with a sliding thumb under the chosen side. */
@Composable
private fun ModeSwitch(
    joinMode: Boolean,
    onModeChange: (Boolean) -> Unit,
) {
    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(4.dp),
    ) {
        val half = maxWidth / 2
        val thumbX by animateDpAsState(if (joinMode) half else 0.dp, label = "thumb")
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToPx(), 0) }
                .width(half)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Row(Modifier.fillMaxSize()) {
            listOf(false to R.string.host_label, true to R.string.join_room).forEach { (isJoin, label) ->
                val selected = isJoin == joinMode
                val color by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "segment",
                )
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onModeChange(isJoin) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(label), color = color, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun StartOrJoinCard(
    joinMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    usernameInput: String,
    onUsernameChange: (String) -> Unit,
    roomCodeInput: String,
    onRoomCodeChange: (String) -> Unit,
    savedUsername: String,
    isCreatingRoom: Boolean,
    isJoiningRoom: Boolean,
    joinErrorMessage: String?,
    bringIntoViewRequester: BringIntoViewRequester,
    onStart: () -> Unit,
    onJoin: () -> Unit,
    onFieldFocused: () -> Unit,
) {
    val context = LocalContext.current
    val fieldColors =
        OutlinedTextFieldDefaults.colors(
            // An inset pill: no outline (and no label notch cut into one) until the field is in use.
            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
            unfocusedBorderColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        )

    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ModeSwitch(joinMode = joinMode, onModeChange = onModeChange)

            Text(
                text = stringResource(if (joinMode) R.string.together_join_hint else R.string.together_host_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = usernameInput,
                onValueChange = onUsernameChange,
                placeholder = { Text(stringResource(R.string.together_your_name)) },
                supportingText = { Text(stringResource(R.string.together_name_hint)) },
                leadingIcon = { Icon(painterResource(R.drawable.person), null, tint = MaterialTheme.colorScheme.primary) },
                trailingIcon = {
                    if (usernameInput.isNotBlank()) {
                        MaterialIconButton(onClick = { onUsernameChange("") }) {
                            Icon(painterResource(R.drawable.close), null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFieldFocused() },
            )

            AnimatedVisibility(visible = joinMode, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                OutlinedTextField(
                    value = roomCodeInput,
                    onValueChange = { text ->
                        // A whole invite link pasted in becomes its code.
                        val code = if (text.length > 8) roomCodeIn(text) else text.uppercase()
                        if (code != null && code.length <= 8) onRoomCodeChange(code.filter { it.isLetterOrDigit() })
                    },
                    placeholder = { Text(stringResource(R.string.together_code_hint)) },
                    leadingIcon = { Icon(painterResource(R.drawable.group), null, tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = {
                        if (roomCodeInput.isNotBlank()) {
                            MaterialIconButton(onClick = { onRoomCodeChange("") }) {
                                Icon(painterResource(R.drawable.close), null)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                    roomCodeIn(text)?.let(onRoomCodeChange)
                                        ?: Toast.makeText(context, R.string.invalid_room_code, Toast.LENGTH_SHORT).show()
                                },
                            ) {
                                Icon(painterResource(R.drawable.content_paste), null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.together_paste))
                            }
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, letterSpacing = 3.sp),
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = fieldColors,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(bringIntoViewRequester)
                            .onFocusChanged { if (it.isFocused) onFieldFocused() },
                )
            }

            AnimatedVisibility(visible = joinMode && isJoiningRoom, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Banner(
                    text = stringResource(R.string.waiting_for_approval),
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    loading = true,
                )
            }

            AnimatedVisibility(visible = joinErrorMessage != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Banner(
                    text = joinErrorMessage ?: "",
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                    icon = R.drawable.error,
                )
            }

            val hasUsername = usernameInput.trim().isNotBlank() || savedUsername.isNotBlank()
            val busy = if (joinMode) isJoiningRoom else isCreatingRoom
            val ready = hasUsername && !busy && (!joinMode || roomCodeInput.length == 8)
            // Dark themes give a pale primary, so a filled button becomes a bright slab there; in dark mode
            // it is a deep tinted button with the colour in the text and edge instead.
            val darkUi = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val primary = MaterialTheme.colorScheme.primary
            val buttonContent = if (darkUi) primary else MaterialTheme.colorScheme.onPrimary
            Button(
                onClick = if (joinMode) onJoin else onStart,
                enabled = ready,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(27.dp),
                border = if (darkUi && ready) BorderStroke(1.dp, primary.copy(alpha = 0.45f)) else null,
                colors =
                    if (darkUi) {
                        ButtonDefaults.buttonColors(containerColor = primary.copy(alpha = 0.16f), contentColor = primary)
                    } else {
                        ButtonDefaults.buttonColors(containerColor = primary)
                    },
            ) {
                if (busy) {
                    BlazeLoader(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = buttonContent)
                } else {
                    Icon(
                        painter = painterResource(if (joinMode) R.drawable.login else R.drawable.add),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(if (joinMode) R.string.listen_together_join_room else R.string.together_start_room),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
            }
        }
    }
}

@Composable
private fun Banner(
    text: String,
    container: Color,
    content: Color,
    loading: Boolean = false,
    icon: Int? = null,
) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = container) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            if (loading) {
                BlazeLoader(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = content)
            } else if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp), tint = content)
            }
            Spacer(Modifier.width(12.dp))
            Text(text = text, style = MaterialTheme.typography.bodyMedium, color = content, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun HowRoomsWork() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(R.string.together_how_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            HowRow(R.drawable.sync, R.string.together_how_sync_title, R.string.together_how_sync_desc)
            HowRow(R.drawable.qr_code, R.string.together_how_invite_title, R.string.together_how_invite_desc)
            HowRow(R.drawable.queue_music, R.string.together_how_suggest_title, R.string.together_how_suggest_desc)
            HowRow(R.drawable.person, R.string.together_how_free_title, R.string.together_how_free_desc)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text(
                text = stringResource(R.string.listen_together_background_disconnect_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HowRow(
    icon: Int,
    title: Int,
    desc: Int,
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The room's code, big and letter by letter, with every way to pass it on. */
@Composable
private fun RoomCard(
    roomCode: String,
    isHost: Boolean,
    listenerCount: Int,
    onCopyCode: () -> Unit,
    onShare: () -> Unit,
    onQr: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val softText = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.room_code),
                    style = MaterialTheme.typography.labelLarge,
                    color = softText,
                    modifier = Modifier.weight(1f),
                )
                Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.14f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(
                            painterResource(if (isHost) R.drawable.crown else R.drawable.person),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (isHost) R.string.listen_together_you_are_host else R.string.listen_together_you_are_guest),
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onCopyCode)) {
                roomCode.forEach { letter ->
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .aspectRatio(0.78f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = letter.toString(),
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.together_listeners, listenerCount),
                style = MaterialTheme.typography.bodyMedium,
                color = softText,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassAction(R.drawable.content_copy, R.string.copy_code, onCopyCode, Modifier.weight(1f))
                GlassAction(R.drawable.share, R.string.together_share_invite, onShare, Modifier.weight(1f))
                GlassAction(R.drawable.qr_code, R.string.together_qr, onQr, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GlassAction(
    icon: Int,
    label: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 10.dp)) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun InviteQrDialog(
    roomCode: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val link = inviteLink(roomCode)
    val bitmap = remember(link) { qrCode(link)?.asImageBitmap() }
    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.together_scan_to_join), fontWeight = FontWeight.Bold) },
        buttons = {
            TextButton(onClick = { copyToClipboard(context, "Listen Together Link", link) }) {
                Text(stringResource(R.string.copy_link))
            }
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) }
        },
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = link,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .size(232.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .padding(10.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = roomCode,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 4.sp,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.together_scan_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun NowPlayingCard(
    track: TrackInfo?,
    isPlaying: Boolean,
    upNext: Int,
    isHost: Boolean,
) {
    SectionCard(
        title = stringResource(R.string.together_now_playing),
        trailing = {
            if (track != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isPlaying) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(
                            painterResource(if (isPlaying) R.drawable.graphic_eq else R.drawable.pause),
                            contentDescription = null,
                            tint = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(if (isPlaying) R.string.together_playing else R.string.together_paused),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    ) {
        if (track == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.music_note), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(stringResource(R.string.together_nothing_playing), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        stringResource(if (isHost) R.string.together_nothing_playing_host else R.string.together_nothing_playing_guest),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = track.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    track.suggestedBy?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            stringResource(R.string.together_suggested_by, it),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (upNext > 0) {
                Text(
                    stringResource(R.string.together_up_next, upNext),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A steady colour per name, so each listener keeps the same badge colour everywhere. */
@Composable
private fun avatarColor(name: String): Color {
    val palette =
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.secondary,
            Color(0xFF26A69A),
            Color(0xFF5C6BC0),
            Color(0xFFEC407A),
        )
    // floorMod, not absoluteValue: Int.MIN_VALUE stays negative and would index below 0.
    return palette[Math.floorMod(name.hashCode(), palette.size)]
}

@Composable
private fun Avatar(
    name: String,
    size: Int = 44,
) {
    val color = avatarColor(name)
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().take(1).uppercase(),
            color = color,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun Badge(
    text: String,
    color: Color,
) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.15f)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun ListenersCard(
    users: List<UserInfo>,
    isHost: Boolean,
    adminUserIds: Set<String>,
    currentUserId: String,
    onUserClick: (String, String) -> Unit,
) {
    SectionCard(title = stringResource(R.string.together_listeners, users.count { it.isConnected })) {
        if (isHost && users.size > 1) {
            Text(
                stringResource(R.string.together_manage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column {
            users.forEach { user ->
                val isMe = user.userId == currentUserId
                val canManage = isHost && !isMe
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = canManage) { onUserClick(user.userId, user.username) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                ) {
                    Box {
                        Avatar(user.username)
                        if (user.isConnected) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF43A047)),
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = user.username,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isMe) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (user.isConnected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        if (user.isHost) {
                            Badge(stringResource(R.string.host_label), MaterialTheme.colorScheme.primary)
                        } else if (user.userId in adminUserIds) {
                            Badge(stringResource(R.string.admin_label), MaterialTheme.colorScheme.secondary)
                        }
                        if (isMe) Badge(stringResource(R.string.you_label), MaterialTheme.colorScheme.tertiary)
                        if (!user.isConnected) Badge(stringResource(R.string.together_away), MaterialTheme.colorScheme.outline)
                    }
                    if (canManage) {
                        Icon(
                            painterResource(R.drawable.more_vert),
                            contentDescription = stringResource(R.string.manage_user),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApproveRejectButtons(
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(onClick = onReject, shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.size(38.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.close),
                    contentDescription = stringResource(R.string.reject),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Surface(onClick = onApprove, shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.check),
                    contentDescription = stringResource(R.string.approve),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun JoinRequestsCard(
    requests: List<JoinRequestPayload>,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.listen_together_join_requests),
        trailing = { Badge(requests.size.toString(), MaterialTheme.colorScheme.primary) },
    ) {
        requests.forEach { request ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Avatar(request.username, size = 40)
                Spacer(Modifier.width(12.dp))
                Text(
                    request.username,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ApproveRejectButtons(onApprove = { onApprove(request.userId) }, onReject = { onReject(request.userId) })
            }
        }
    }
}

@Composable
private fun SuggestionsCard(
    suggestions: List<SuggestionReceivedPayload>,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.pending_suggestions),
        trailing = { Badge(suggestions.size.toString(), MaterialTheme.colorScheme.primary) },
    ) {
        suggestions.forEach { suggestion ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = suggestion.trackInfo.thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        suggestion.trackInfo.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.together_suggested_by, suggestion.fromUsername),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ApproveRejectButtons(
                    onApprove = { onApprove(suggestion.suggestionId) },
                    onReject = { onReject(suggestion.suggestionId) },
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.settings), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    stringResource(R.string.listen_together_settings_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(painterResource(R.drawable.arrow_forward), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun UserActionDialog(
    username: String,
    isAdmin: Boolean,
    onToggleAdmin: () -> Unit,
    onKick: () -> Unit,
    onPermanentKick: () -> Unit,
    onTransferOwnership: () -> Unit,
    onDismiss: () -> Unit,
) {
    DefaultDialog(
        onDismiss = onDismiss,
        icon = { Avatar(username, size = 52) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = stringResource(R.string.manage_user), fontWeight = FontWeight.Bold)
                Text(text = username, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        buttons = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ManageOption(
                icon = R.drawable.person,
                title = if (isAdmin) R.string.remove_admin else R.string.make_admin,
                desc = if (isAdmin) R.string.remove_admin_desc else R.string.make_admin_desc,
                tint = MaterialTheme.colorScheme.secondary,
                container = MaterialTheme.colorScheme.secondaryContainer,
                onClick = onToggleAdmin,
            )
            ManageOption(
                icon = R.drawable.crown,
                title = R.string.transfer_ownership,
                desc = R.string.transfer_ownership_desc,
                tint = MaterialTheme.colorScheme.primary,
                container = MaterialTheme.colorScheme.primaryContainer,
                onClick = onTransferOwnership,
            )
            ManageOption(
                icon = R.drawable.logout,
                title = R.string.kick_user,
                desc = R.string.kick_user_desc,
                tint = MaterialTheme.colorScheme.error,
                container = MaterialTheme.colorScheme.surfaceVariant,
                onClick = onKick,
            )
            ManageOption(
                icon = R.drawable.block_artist,
                title = R.string.permanently_kick_user,
                desc = R.string.permanently_kick_user_desc,
                tint = MaterialTheme.colorScheme.error,
                container = MaterialTheme.colorScheme.errorContainer,
                onClick = onPermanentKick,
            )
        }
    }
}

@Composable
private fun ManageOption(
    icon: Int,
    title: Int,
    desc: Int,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = container) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = tint)
                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
