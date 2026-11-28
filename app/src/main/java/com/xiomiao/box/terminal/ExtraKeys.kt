package com.xiomiao.box.terminal

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiomiao.box.audio.LocalUiSounds
import com.xiomiao.box.ui.components.GlassCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface KeyAction {
    data class Code(val keyCode: Int) : KeyAction
    data class Text(val text: String) : KeyAction
}

private class XKey(val label: String, val action: KeyAction, val repeat: Boolean = false)

private val Row1 = listOf(
    XKey("ESC", KeyAction.Text("\u001b")),
    XKey("/", KeyAction.Text("/"), repeat = true),
    XKey("—", KeyAction.Text("-"), repeat = true),
    XKey("HOME", KeyAction.Code(KeyEvent.KEYCODE_MOVE_HOME)),
    XKey("↑", KeyAction.Code(KeyEvent.KEYCODE_DPAD_UP), repeat = true),
    XKey("END", KeyAction.Code(KeyEvent.KEYCODE_MOVE_END)),
    XKey("PGUP", KeyAction.Code(KeyEvent.KEYCODE_PAGE_UP), repeat = true),
)

private val Row2Left = XKey("TAB", KeyAction.Text("\t"))
private val Row2Right = listOf(
    XKey("←", KeyAction.Code(KeyEvent.KEYCODE_DPAD_LEFT), repeat = true),
    XKey("↓", KeyAction.Code(KeyEvent.KEYCODE_DPAD_DOWN), repeat = true),
    XKey("→", KeyAction.Code(KeyEvent.KEYCODE_DPAD_RIGHT), repeat = true),
    XKey("PGDN", KeyAction.Code(KeyEvent.KEYCODE_PAGE_DOWN), repeat = true),
)

private fun dispatchKey(k: XKey) {
    val view = TerminalManager.view
    val term = TerminalManager.current?.term ?: return
    val ctrl = TerminalManager.ctrl != ModMode.Off
    val alt = TerminalManager.alt != ModMode.Off

    when (val a = k.action) {
        is KeyAction.Code -> {
            if (view != null) {
                var meta = 0
                if (ctrl) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
                if (alt) meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
                val t = System.currentTimeMillis()
                view.onKeyDown(a.keyCode, KeyEvent(t, t, KeyEvent.ACTION_DOWN, a.keyCode, 0, meta))
                view.onKeyUp(a.keyCode, KeyEvent(t, t, KeyEvent.ACTION_UP, a.keyCode, 0, meta))
            }
        }
        is KeyAction.Text -> {
            var s = a.text
            if (ctrl && s.length == 1) {
                val c = s[0]
                val code = when (c) {
                    in '@'..'_' -> c.code - 64
                    in 'a'..'z' -> c.code - 96
                    else -> -1
                }
                if (code >= 0) s = code.toChar().toString()
            }
            if (alt) s = "\u001b$s"
            term.write(s)
        }
    }
    if (TerminalManager.ctrl == ModMode.Once) TerminalManager.ctrl = ModMode.Off
    if (TerminalManager.alt == ModMode.Once) TerminalManager.alt = ModMode.Off
}

@Composable
fun ExtraKeysBar(modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), cornerRadius = 24.dp) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Row1.forEach { RepeatKey(it, Modifier.weight(1f)) }
            }
            Row(Modifier.fillMaxWidth()) {
                RepeatKey(Row2Left, Modifier.weight(1f))
                ModKey("CTRL", TerminalManager.ctrl, Modifier.weight(1f)) { m -> TerminalManager.ctrl = m }
                ModKey("ALT", TerminalManager.alt, Modifier.weight(1f)) { m -> TerminalManager.alt = m }
                Row2Right.forEach { RepeatKey(it, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun KeyBox(
    label: String,
    highlight: Float,
    modifier: Modifier,
    inner: Modifier,
) {
    Box(
        modifier
            .height(46.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = highlight))
            .then(inner),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
    }
}

@Composable
private fun RepeatKey(k: XKey, modifier: Modifier) {
    var pressed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val sounds = LocalUiSounds.current
    KeyBox(
        label = k.label,
        highlight = if (pressed) 0.28f else 0f,
        modifier = modifier,
        inner = Modifier.pointerInput(k) {
            awaitEachGesture {
                awaitFirstDown()
                pressed = true
                sounds.tap()
                dispatchKey(k)
                val job = if (k.repeat) scope.launch {
                    delay(380)
                    while (true) {
                        dispatchKey(k)
                        delay(55)
                    }
                } else null
                waitForUpOrCancellation()
                job?.cancel()
                pressed = false
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModKey(label: String, mode: ModMode, modifier: Modifier, onChange: (ModMode) -> Unit) {
    val sounds = LocalUiSounds.current
    KeyBox(
        label = label,
        highlight = when (mode) {
            ModMode.Off -> 0f
            ModMode.Once -> 0.28f
            ModMode.Locked -> 0.5f
        },
        modifier = modifier,
        inner = Modifier.combinedClickable(
            onClick = {
                sounds.tap()
                onChange(if (mode == ModMode.Off) ModMode.Once else ModMode.Off)
            },
            onLongClick = {
                sounds.tap()
                onChange(if (mode == ModMode.Locked) ModMode.Off else ModMode.Locked)
            },
        ),
    )
}
