package com.deskpad.app.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskpad.app.input.ControlMode
import com.deskpad.app.input.DeskpadController
import com.deskpad.app.input.DeskpadUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class DeskpadMode { Trackpad, Keyboard }

@Composable
fun DeskpadApp() {
    val status by DeskpadController.state.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var landscapeMode by remember { mutableStateOf(DeskpadMode.Trackpad) }
    var cursor by remember { mutableStateOf(Offset(.5f, .5f)) }

    CompositionLocalProvider(LocalContentColor provides TextPrimary) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B1928), Ink, Color(0xFF050B13)),
                    ),
                )
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
        ) {
            Column(Modifier.fillMaxSize()) {
                DeskpadTopBar(status)
                BackendSwitcher(status.mode)
                if (isLandscape) {
                    LandscapeLayout(
                        mode = landscapeMode,
                        onModeChange = { landscapeMode = it },
                        status = status,
                        cursor = cursor,
                        onCursorChange = { cursor = it },
                    )
                } else {
                    PortraitLayout(
                        status = status,
                        cursor = cursor,
                        onCursorChange = { cursor = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun DeskpadTopBar(status: DeskpadUiState) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = RoundedCornerShape(12.dp), color = Mint) {
            Icon(
                Icons.Default.Mouse,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.padding(8.dp).size(22.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("deskpad", fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp)
            Text(
                text = when {
                    status.backendReady && status.hasExternalDisplay -> status.displayName ?: "Pantalla externa"
                    else -> status.statusLabel
                },
                color = TextMuted,
                fontSize = 11.sp,
            )
        }
        StatusPill(status)
        IconButton(onClick = {
            DeskpadController.openBackendSettings(context)
        }) {
            Icon(Icons.Default.Settings, contentDescription = "Abrir ajustes", tint = TextMuted)
        }
    }
}

@Composable
private fun StatusPill(status: DeskpadUiState) {
    val connected = status.backendReady && status.hasExternalDisplay
    val color = if (connected) Mint else Warning
    Surface(
        color = color.copy(alpha = .12f),
        shape = CircleShape,
        modifier = Modifier.border(1.dp, color.copy(alpha = .25f), CircleShape),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(
                if (connected) "Listo" else if (status.backendReady) "Sin pantalla" else "Activar",
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun BackendSwitcher(mode: ControlMode) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 2.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = .045f))
            .padding(3.dp),
    ) {
        BackendSwitchItem(
            selected = mode == ControlMode.Direct,
            label = "Directo · Shizuku",
            icon = { Icon(Icons.Default.Bolt, null, Modifier.size(15.dp)) },
            modifier = Modifier.weight(1f),
            onClick = { DeskpadController.setMode(ControlMode.Direct) },
        )
        BackendSwitchItem(
            selected = mode == ControlMode.Compatibility,
            label = "Compatible",
            icon = { Icon(Icons.Default.AccessibilityNew, null, Modifier.size(15.dp)) },
            modifier = Modifier.weight(1f),
            onClick = { DeskpadController.setMode(ControlMode.Compatibility) },
        )
    }
}

@Composable
private fun BackendSwitchItem(
    selected: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        onClick = onClick,
        color = if (selected) Color(0xFF263A4F) else Color.Transparent,
        contentColor = if (selected) TextPrimary else TextMuted,
        shape = RoundedCornerShape(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(6.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PortraitLayout(
    status: DeskpadUiState,
    cursor: Offset,
    onCursorChange: (Offset) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TrackpadCard(
            status = status,
            cursor = cursor,
            onCursorChange = onCursorChange,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        KeyboardCard(
            status = status,
            modifier = Modifier.fillMaxWidth().heightIn(min = 252.dp, max = 270.dp),
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun LandscapeLayout(
    mode: DeskpadMode,
    onModeChange: (DeskpadMode) -> Unit,
    status: DeskpadUiState,
    cursor: Offset,
    onCursorChange: (Offset) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ModeSwitcher(mode, onModeChange)
        Spacer(Modifier.height(10.dp))
        AnimatedContent(targetState = mode, label = "deskpad-mode", modifier = Modifier.weight(1f)) { selected ->
            when (selected) {
                DeskpadMode.Trackpad -> TrackpadCard(status, cursor, onCursorChange, Modifier.fillMaxSize())
                DeskpadMode.Keyboard -> KeyboardCard(status, Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ModeSwitcher(mode: DeskpadMode, onModeChange: (DeskpadMode) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = .05f))
            .padding(4.dp),
    ) {
        ModeSwitchItem(
            selected = mode == DeskpadMode.Trackpad,
            label = "Trackpad",
            icon = { Icon(Icons.Default.Mouse, null, Modifier.size(17.dp)) },
            modifier = Modifier.weight(1f),
            onClick = { onModeChange(DeskpadMode.Trackpad) },
        )
        ModeSwitchItem(
            selected = mode == DeskpadMode.Keyboard,
            label = "Teclado",
            icon = { Icon(Icons.Default.Keyboard, null, Modifier.size(17.dp)) },
            modifier = Modifier.weight(1f),
            onClick = { onModeChange(DeskpadMode.Keyboard) },
        )
    }
}

@Composable
private fun ModeSwitchItem(
    selected: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        onClick = onClick,
        color = if (selected) Mint else Color.Transparent,
        contentColor = if (selected) Ink else TextMuted,
        shape = RoundedCornerShape(11.dp),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(Modifier.width(7.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}

@Composable
private fun TrackpadCard(
    status: DeskpadUiState,
    cursor: Offset,
    onCursorChange: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var lastTapAt by remember { mutableLongStateOf(0L) }
    var pendingTap by remember { mutableStateOf<Job?>(null) }
    var touching by remember { mutableStateOf(false) }
    val latestCursor by rememberUpdatedState(cursor)
    val latestOnCursorChange by rememberUpdatedState(onCursorChange)
    val touchGlow by animateFloatAsState(if (touching) 1f else 0f, spring(), label = "touch")

    Surface(
        modifier = modifier,
        color = InkRaised.copy(alpha = .86f),
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 2.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(status.backendReady, status.mode) {
                    awaitEachGesture {
                        val startedAt = System.currentTimeMillis()
                        val down = awaitFirstDown(requireUnconsumed = false)
                        touching = true
                        var maxPointers = 1
                        var movement = 0f
                        var lastCenter = down.position
                        var scrollAccumulator = 0f
                        var gestureCursor = latestCursor

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            maxPointers = maxOf(maxPointers, pressed.size)
                            if (pressed.isNotEmpty()) {
                                val center = pressed.map { it.position }.reduce { a, b -> a + b } / pressed.size.toFloat()
                                val delta = center - lastCenter
                                movement += delta.getDistance()
                                if (pressed.size == 1 && maxPointers == 1) {
                                    val next = Offset(
                                        (gestureCursor.x + delta.x / size.width * 1.35f).coerceIn(.015f, .985f),
                                        (gestureCursor.y + delta.y / size.height * 1.35f).coerceIn(.015f, .985f),
                                    )
                                    gestureCursor = next
                                    latestOnCursorChange(next)
                                    DeskpadController.movePointer(next.x, next.y)
                                } else if (pressed.size >= 2) {
                                    scrollAccumulator += delta.y
                                    if (abs(scrollAccumulator) > 30f) {
                                        DeskpadController.scroll(
                                            gestureCursor.x,
                                            gestureCursor.y,
                                            -scrollAccumulator / 70f,
                                        )
                                        scrollAccumulator = 0f
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                lastCenter = center
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })

                        touching = false
                        val duration = System.currentTimeMillis() - startedAt
                        if (maxPointers == 1 && duration < 240 && movement < 24f) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapAt < 310) {
                                pendingTap?.cancel()
                                pendingTap = null
                                lastTapAt = 0
                                DeskpadController.tap(gestureCursor.x, gestureCursor.y, double = true)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            } else {
                                lastTapAt = now
                                pendingTap = scope.launch {
                                    delay(315)
                                    DeskpadController.tap(gestureCursor.x, gestureCursor.y)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val step = 28.dp.toPx()
                var x = step
                while (x < size.width) {
                    var y = step
                    while (y < size.height) {
                        drawCircle(Color.White.copy(alpha = .055f), radius = 1.2.dp.toPx(), center = Offset(x, y))
                        y += step
                    }
                    x += step
                }
                val center = Offset(cursor.x * size.width, cursor.y * size.height)
                drawCircle(Mint.copy(alpha = .08f + touchGlow * .08f), 31.dp.toPx(), center)
                drawCircle(Mint.copy(alpha = .22f), 18.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                drawCircle(Mint, 5.5.dp.toPx(), center)
                drawCircle(Color.White.copy(alpha = .75f), 1.8.dp.toPx(), center)
            }
            Column(
                Modifier.align(Alignment.TopStart).padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Mouse, null, tint = Mint, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("SUPERFICIE TÁCTIL", color = Mint, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                }
                Spacer(Modifier.height(5.dp))
                Text("Desliza para mover · toca para hacer clic", color = TextMuted, fontSize = 12.sp)
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                GestureHint("1 dedo", "mover y tocar")
                GestureHint("2 dedos", "desplazar")
            }
            if (!status.backendReady || !status.hasExternalDisplay) {
                ConnectionOverlay(status)
            }
        }
    }
}

@Composable
private fun GestureHint(title: String, subtitle: String) {
    Surface(color = Color.Black.copy(alpha = .22f), shape = CircleShape) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Text("  $subtitle", color = TextMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ConnectionOverlay(status: DeskpadUiState) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(Ink.copy(alpha = .78f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Surface(color = Warning.copy(alpha = .13f), shape = CircleShape) {
                Icon(
                    if (status.backendReady) Icons.Default.Mouse
                    else if (status.mode == ControlMode.Direct) Icons.Default.Bolt
                    else Icons.Default.AccessibilityNew,
                    null,
                    tint = Warning,
                    modifier = Modifier.padding(12.dp).size(24.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (status.backendReady) "Conecta una pantalla" else status.activationTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (status.backendReady) "Inicia el modo escritorio de tu Pixel para controlar el display externo."
                else status.activationMessage,
                color = TextMuted,
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
            )
            if (!status.backendReady && status.activationButton != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    onClick = { DeskpadController.activate(context) },
                    color = Mint,
                    contentColor = Ink,
                    shape = CircleShape,
                ) {
                    Text(status.activationButton, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

private data class KeySpec(
    val label: String,
    val value: String = label,
    val weight: Float = 1f,
    val kind: KeyKind = KeyKind.Normal,
)

private enum class KeyKind { Normal, Shift, Backspace, Space, Enter, Symbols }

@Composable
private fun KeyboardCard(status: DeskpadUiState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var shift by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }

    val letterRows = listOf(
        "qwertyuiop".map { KeySpec(it.toString()) },
        "asdfghjkl".map { KeySpec(it.toString()) },
        listOf(KeySpec("⇧", kind = KeyKind.Shift, weight = 1.25f)) +
            "zxcvbnm".map { KeySpec(it.toString()) } +
            KeySpec("⌫", kind = KeyKind.Backspace, weight = 1.25f),
    )
    val symbolRows = listOf(
        "1234567890".map { KeySpec(it.toString()) },
        listOf("@", "#", "€", "_", "&", "-", "+", "(", ")").map { KeySpec(it) },
        listOf(KeySpec("#+=", kind = KeyKind.Symbols, weight = 1.25f)) +
            listOf("*", "\"", "'", ":", ";", "!", "?").map { KeySpec(it) } +
            KeySpec("⌫", kind = KeyKind.Backspace, weight = 1.25f),
    )
    val rows = if (symbols) symbolRows else letterRows

    Surface(modifier = modifier, color = InkRaised.copy(alpha = .92f), shape = RoundedCornerShape(26.dp)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Keyboard, null, tint = Sky, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("TECLADO", color = Sky, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(!status.canType && status.backendReady) {
                    Text(if (status.hasExternalDisplay) "Toca antes un campo de texto" else "Sin pantalla externa", color = Warning, fontSize = 9.sp)
                }
            }
            rows.forEach { row ->
                KeyboardRow(row, shift) { key ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    when (key.kind) {
                        KeyKind.Shift -> shift = !shift
                        KeyKind.Backspace -> DeskpadController.deleteBackward()
                        KeyKind.Symbols -> symbols = !symbols
                        else -> {
                            val text = if (shift && !symbols) key.value.uppercase() else key.value
                            if (!DeskpadController.type(text)) {
                                Toast.makeText(context, "Toca un campo de texto en la pantalla externa", Toast.LENGTH_SHORT).show()
                            }
                            if (shift) shift = false
                        }
                    }
                }
            }
            KeyboardRow(
                listOf(
                    KeySpec(if (symbols) "ABC" else "123", kind = KeyKind.Symbols, weight = 1.3f),
                    KeySpec(","),
                    KeySpec("espacio", " ", weight = 4f, kind = KeyKind.Space),
                    KeySpec("."),
                    KeySpec("↵", "\n", weight = 1.3f, kind = KeyKind.Enter),
                ),
                shift,
            ) { key ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                when (key.kind) {
                    KeyKind.Symbols -> symbols = !symbols
                    KeyKind.Enter -> if (!DeskpadController.enter()) {
                        Toast.makeText(context, "Toca un campo de texto en la pantalla externa", Toast.LENGTH_SHORT).show()
                    }
                    else -> if (!DeskpadController.type(key.value)) {
                        Toast.makeText(context, "Toca un campo de texto en la pantalla externa", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardRow(keys: List<KeySpec>, shift: Boolean, onKey: (KeySpec) -> Unit) {
    Row(Modifier.fillMaxWidth().height(46.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        keys.forEach { key ->
            val active = key.kind == KeyKind.Shift && shift
            val special = key.kind != KeyKind.Normal
            Surface(
                modifier = Modifier
                    .weight(key.weight)
                    .fillMaxHeight()
                    .heightIn(min = 38.dp),
                onClick = { onKey(key) },
                color = when {
                    active -> Mint
                    special -> Color(0xFF25384D)
                    else -> Color(0xFF1A2B3E)
                },
                contentColor = if (active) Ink else TextPrimary,
                shape = RoundedCornerShape(10.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when (key.kind) {
                        KeyKind.Backspace -> Icon(Icons.AutoMirrored.Filled.Backspace, key.label, Modifier.size(18.dp))
                        KeyKind.Shift -> Icon(Icons.Default.ArrowUpward, key.label, Modifier.size(18.dp))
                        KeyKind.Enter -> Icon(Icons.AutoMirrored.Filled.KeyboardReturn, key.label, Modifier.size(18.dp))
                        else -> Text(
                            if (shift && key.kind == KeyKind.Normal) key.label.uppercase() else key.label,
                            fontSize = if (key.label.length > 1) 11.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
