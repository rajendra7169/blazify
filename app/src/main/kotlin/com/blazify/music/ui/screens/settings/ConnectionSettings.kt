/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.settings

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.blazify.innertube.NetworkRoute
import com.blazify.innertube.YouTube
import com.blazify.music.LocalPlayerAwareWindowInsets
import com.blazify.music.R
import com.blazify.music.constants.ProxyEnabledKey
import com.blazify.music.constants.ProxyPasswordKey
import com.blazify.music.constants.ProxyTypeKey
import com.blazify.music.constants.ProxyUrlKey
import com.blazify.music.constants.ProxyUsernameKey
import com.blazify.music.constants.SecureDnsKey
import com.blazify.music.ui.component.BlazeLoader
import com.blazify.music.ui.component.IconButton
import com.blazify.music.ui.utils.backToMain
import com.blazify.music.utils.rememberEnumPreference
import com.blazify.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.system.exitProcess

/** The old settings saved these words as stand-ins for an empty field. */
private val PLACEHOLDERS = setOf("host:port", "username", "password")

private fun String.orBlankIfPlaceholder() = if (this in PLACEHOLDERS) "" else this

/** "host:port", with or without http:// or socks5:// in front, or null when it is not one. */
internal fun parseProxyAddress(text: String): String? {
    val bare = text.trim().substringAfter("://").trimEnd('/')
    val host = bare.substringBeforeLast(':', "").trim()
    val port = bare.substringAfterLast(':', "").toIntOrNull() ?: return null
    if (host.isEmpty() || host.contains(' ') || port !in 1..65535) return null
    return "$host:$port"
}

private sealed interface TestResult {
    data class Answered(val millis: Long) : TestResult
    data object Failed : TestResult
}

/** One small request to YouTube the way the songs will go: the proxy being written, and Secure DNS. */
private suspend fun testConnection(
    proxy: Proxy?,
    username: String,
    password: String,
): TestResult = withContext(Dispatchers.IO) {
    val client =
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .proxy(proxy ?: Proxy.NO_PROXY)
            .dns(NetworkRoute.dns)
            .apply {
                if (proxy?.type() == Proxy.Type.HTTP && (username.isNotEmpty() || password.isNotEmpty())) {
                    val auth = Credentials.basic(username, password)
                    proxyAuthenticator { _, response ->
                        response.request.newBuilder().header("Proxy-Authorization", auth).build()
                    }
                }
            }.build()
    val started = System.nanoTime()
    runCatching {
        client.newCall(Request.Builder().url("https://www.youtube.com/generate_204").build()).execute().use {
            if (it.code in 200..399) TestResult.Answered((System.nanoTime() - started) / 1_000_000) else TestResult.Failed
        }
    }.getOrDefault(TestResult.Failed)
}

/** Starts Blazify again, so every connection is made anew with the saved proxy. */
private fun restartApp(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    exitProcess(0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (proxyEnabled, onProxyEnabledChange) = rememberPreference(ProxyEnabledKey, defaultValue = false)
    val (proxyType, onProxyTypeChange) = rememberEnumPreference(ProxyTypeKey, defaultValue = Proxy.Type.HTTP)
    val (proxyUrl, onProxyUrlChange) = rememberPreference(ProxyUrlKey, defaultValue = "")
    val (proxyUsername, onProxyUsernameChange) = rememberPreference(ProxyUsernameKey, defaultValue = "")
    val (proxyPassword, onProxyPasswordChange) = rememberPreference(ProxyPasswordKey, defaultValue = "")
    val (secureDns, onSecureDnsChange) = rememberEnumPreference(SecureDnsKey, defaultValue = NetworkRoute.SecureDns.OFF)

    // What the app is using right now: the proxy is picked up when Blazify starts.
    val runningProxy = remember { (YouTube.proxy?.address() as? InetSocketAddress)?.let { "${it.hostString}:${it.port}" } }
    val savedProxy = if (proxyEnabled) parseProxyAddress(proxyUrl.orBlankIfPlaceholder()) else null
    val restartNeeded = runningProxy != savedProxy

    var draftType by rememberSaveable(proxyType) { mutableStateOf(proxyType) }
    var draftAddress by rememberSaveable(proxyUrl) { mutableStateOf(proxyUrl.orBlankIfPlaceholder()) }
    var draftUser by rememberSaveable(proxyUsername) { mutableStateOf(proxyUsername.orBlankIfPlaceholder()) }
    var draftPassword by rememberSaveable(proxyPassword) { mutableStateOf(proxyPassword.orBlankIfPlaceholder()) }
    var needsSignIn by rememberSaveable { mutableStateOf(draftUser.isNotEmpty() || draftPassword.isNotEmpty()) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var addressTouched by rememberSaveable { mutableStateOf(false) }

    val parsedAddress = parseProxyAddress(draftAddress)
    val addressError = addressTouched && draftAddress.isNotBlank() && parsedAddress == null
    val draftDiffers =
        draftType != proxyType ||
            parsedAddress != parseProxyAddress(proxyUrl.orBlankIfPlaceholder()) ||
            (if (needsSignIn) draftUser else "") != proxyUsername.orBlankIfPlaceholder() ||
            (if (needsSignIn) draftPassword else "") != proxyPassword.orBlankIfPlaceholder()

    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<TestResult?>(null) }

    fun save() {
        val address = parsedAddress ?: return
        onProxyTypeChange(draftType)
        onProxyUrlChange(address)
        draftAddress = address
        onProxyUsernameChange(if (needsSignIn) draftUser else "")
        onProxyPasswordChange(if (needsSignIn) draftPassword else "")
        testResult = null
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(LocalPlayerAwareWindowInsets.current),
        contentAlignment = Alignment.TopCenter,
    ) {
        val compactHero = maxHeight < 600.dp
        Column(
            modifier =
                Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ConnectionHero(throughProxy = runningProxy != null, compact = compactHero)

            // Where things stand, and a way to check it.
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(active = runningProxy != null || secureDns != NetworkRoute.SecureDns.OFF)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(if (runningProxy != null) R.string.connection_through_proxy else R.string.connection_direct),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text =
                                if (secureDns == NetworkRoute.SecureDns.OFF) {
                                    stringResource(R.string.connection_normal_dns)
                                } else {
                                    stringResource(R.string.connection_secure_dns_with, secureDns.label())
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        if (testing) return@FilledTonalButton
                        testing = true
                        testResult = null
                        val proxy =
                            if (proxyEnabled && parsedAddress != null) {
                                runCatching {
                                    val (host, port) = parsedAddress.substringBeforeLast(':') to parsedAddress.substringAfterLast(':').toInt()
                                    Proxy(draftType, InetSocketAddress.createUnresolved(host, port))
                                }.getOrNull()
                            } else {
                                null
                            }
                        scope.launch {
                            testResult = testConnection(proxy, if (needsSignIn) draftUser else "", if (needsSignIn) draftPassword else "")
                            testing = false
                        }
                    },
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    if (testing) {
                        BlazeLoader(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.connection_testing))
                    } else {
                        Icon(painterResource(R.drawable.speed), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.connection_test), fontWeight = FontWeight.SemiBold)
                    }
                }
                AnimatedVisibility(
                    visible = testResult != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    val result = testResult
                    val ok = result is TestResult.Answered
                    ResultBanner(
                        text =
                            when (result) {
                                is TestResult.Answered -> stringResource(R.string.connection_test_ok, result.millis.toInt())
                                else -> stringResource(R.string.connection_test_failed)
                            },
                        ok = ok,
                    )
                }
            }

            // Restart, only when the saved proxy is not the one in use.
            AnimatedVisibility(
                visible = restartNeeded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                        Icon(painterResource(R.drawable.refresh), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.connection_restart_needed),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { restartApp(context) }, shape = RoundedCornerShape(24.dp)) {
                            Text(stringResource(R.string.connection_restart), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // The proxy.
            SectionCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onProxyEnabledChange(!proxyEnabled) },
                ) {
                    IconBubble(R.drawable.wifi_proxy)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.connection_use_proxy), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.proxy_enabled_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = proxyEnabled, onCheckedChange = onProxyEnabledChange)
                }
                AnimatedVisibility(
                    visible = proxyEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SlidingChoice(
                            options = listOf("HTTP", "SOCKS"),
                            selected = if (draftType == Proxy.Type.SOCKS) 1 else 0,
                            onSelect = { draftType = if (it == 1) Proxy.Type.SOCKS else Proxy.Type.HTTP },
                        )
                        val fieldColors = insetFieldColors()
                        OutlinedTextField(
                            value = draftAddress,
                            onValueChange = {
                                draftAddress = it
                                addressTouched = true
                            },
                            singleLine = true,
                            isError = addressError,
                            placeholder = { Text("192.168.1.5:8080") },
                            label = { Text(stringResource(R.string.connection_proxy_address)) },
                            supportingText = {
                                Text(stringResource(if (addressError) R.string.connection_proxy_address_error else R.string.connection_proxy_address_hint))
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { needsSignIn = !needsSignIn },
                        ) {
                            Text(
                                stringResource(R.string.connection_proxy_sign_in),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = needsSignIn, onCheckedChange = { needsSignIn = it })
                        }
                        AnimatedVisibility(
                            visible = needsSignIn,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = draftUser,
                                    onValueChange = { draftUser = it },
                                    singleLine = true,
                                    label = { Text(stringResource(R.string.proxy_username)) },
                                    leadingIcon = { Icon(painterResource(R.drawable.person), null) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = draftPassword,
                                    onValueChange = { draftPassword = it },
                                    singleLine = true,
                                    label = { Text(stringResource(R.string.proxy_password)) },
                                    leadingIcon = { Icon(painterResource(R.drawable.key), null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }, onLongClick = {}) {
                                            Icon(painterResource(if (showPassword) R.drawable.lock_open else R.drawable.lock), null)
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        Button(
                            onClick = {
                                addressTouched = true
                                save()
                            },
                            enabled = draftDiffers && parsedAddress != null,
                            shape = RoundedCornerShape(28.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Text(
                                stringResource(if (draftDiffers || parsedAddress == null) R.string.connection_save else R.string.connection_saved),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Secure DNS.
            SectionCard {
                Row(verticalAlignment = Alignment.Top) {
                    IconBubble(R.drawable.security)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.secure_dns), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.secure_dns_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val choices = NetworkRoute.SecureDns.entries
                SlidingChoice(
                    options = choices.map { it.label() },
                    selected = choices.indexOf(secureDns),
                    onSelect = {
                        onSecureDnsChange(choices[it])
                        testResult = null
                    },
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    TopAppBar(
        title = { Text(stringResource(R.string.connection_title)) },
        navigationIcon = {
            IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

@Composable
private fun NetworkRoute.SecureDns.label(): String =
    when (this) {
        NetworkRoute.SecureDns.OFF -> stringResource(R.string.secure_dns_off)
        // Brand names stay as they are in every language.
        NetworkRoute.SecureDns.CLOUDFLARE -> "Cloudflare"
        NetworkRoute.SecureDns.GOOGLE -> "Google"
    }

/** A slow orbit around the route icon; the inner dot travels the path while a proxy is in use. */
@Composable
private fun ConnectionHero(throughProxy: Boolean, compact: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val ring = MaterialTheme.colorScheme.outlineVariant
    val turn = rememberInfiniteTransition(label = "route")
    val angle by turn.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    val heroSize by animateDpAsState(if (compact) 132.dp else 172.dp, label = "heroSize")

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(heroSize), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = center
                val outer = size.minDimension / 2f - 6.dp.toPx()
                val inner = outer * 0.7f
                drawCircle(ring.copy(alpha = 0.55f), radius = outer, center = c, style = Stroke(1.dp.toPx()))
                drawCircle(ring.copy(alpha = 0.85f), radius = inner, center = c, style = Stroke(1.dp.toPx()))
                drawCircle(primary.copy(alpha = 0.05f), radius = inner * 0.86f, center = c)
                val a = angle * 2f * PI.toFloat()
                fun dot(radius: Float, t: Float, dotRadius: Float, color: Color) =
                    drawCircle(color, radius = dotRadius, center = Offset(c.x + radius * cos(t), c.y + radius * sin(t)))
                dot(outer, a, 6.dp.toPx(), primary)
                if (throughProxy) dot(inner, -a * 2f, 4.5.dp.toPx(), tertiary)
            }
            Box(
                modifier =
                    Modifier
                        .size(heroSize * 0.44f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.5.dp, primary.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.wifi_proxy), contentDescription = null, tint = primary, modifier = Modifier.size(heroSize * 0.2f))
            }
        }
        Text(
            text = stringResource(R.string.connection_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.connection_tagline),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/** Green and breathing while a proxy or Secure DNS is in use, still and grey when going direct. */
@Composable
private fun StatusDot(active: Boolean) {
    val color by animateColorAsState(if (active) Color(0xFF43A047) else MaterialTheme.colorScheme.outline, label = "dot")
    val breathe = rememberInfiniteTransition(label = "breathe")
    val halo by breathe.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(1_400), RepeatMode.Reverse),
        label = "halo",
    )
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        if (active) Box(Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = halo)))
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun ResultBanner(text: String, ok: Boolean) {
    val container = if (ok) Color(0xFF43A047).copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer
    val content = if (ok) Color(0xFF43A047) else MaterialTheme.colorScheme.onErrorContainer
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = container) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Icon(painterResource(if (ok) R.drawable.check else R.drawable.error), contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (ok) MaterialTheme.colorScheme.onSurface else content, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            content()
        }
    }
}

@Composable
private fun IconBubble(icon: Int) {
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun insetFieldColors() =
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
        unfocusedBorderColor = Color.Transparent,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    )

/** A row of choices with a thumb that slides under the chosen one. */
@Composable
private fun SlidingChoice(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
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
        val part = maxWidth / options.size
        val thumbX by animateDpAsState(part * selected.coerceAtLeast(0), label = "thumb")
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToPx(), 0) }
                .width(part)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val color by animateColorAsState(
                    if (index == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "choice",
                )
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).clickable { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}
