package com.huskerdev.stdlibx.ui.uikit.controllers

import com.huskerdev.stdlibx.ui.input.KeyEvent
import com.huskerdev.stdlibx.ui.input.VirtualKey
import com.huskerdev.stdlibx.ui.input.VirtualKey.*
import com.huskerdev.stdlibx.ui.uikit.UIKitElement
import platform.UIKit.*

internal fun modifiers(flags: UIKeyModifierFlags): Int {
    var result = 0
    if (flags and UIKeyModifierAlternate != 0L) result = result or 1
    if (flags and UIKeyModifierControl != 0L) result = result or 2
    if (flags and UIKeyModifierShift != 0L) result = result or 4
    if (flags and UIKeyModifierCommand != 0L) result = result or 8
    return result
}

internal fun UIKitElement.keys(presses: Set<*>, down: Boolean) {
    for (press in presses.filterIsInstance<UIPress>()) {
        val key = press.key
        val code = key?.keyCode?.toInt() ?: press.type.toInt()
        val virtual = if (key != null)
            keyboardKey(code)
        else remoteKey(press.type)
        val text = key?.characters?.takeIf { it.isNotEmpty() }

        val event = KeyEvent.Impl(
            key = virtual,
            keyCode = code,
            characters = text,
            deviceId = 0,
            modifiers = modifiers(key?.modifierFlags ?: 0L)
        )
        val listeners = if (down) onKeyDown else onKeyUp
        listeners.invokeEach { it(event) }
    }
}

// UIKit delivers committed text independently of physical key presses.
internal fun UIKitElement.typed(text: String, key: VirtualKey = UNKNOWN) {
    if (text.isEmpty() || !enabled || !visible) return
    val event = KeyEvent.Impl(
        key = key,
        keyCode = 0,
        characters = text,
        deviceId = 0,
        modifiers = 0
    )
    onKeyTyped.invokeEach { it(event) }
}

internal fun remoteKey(type: UIPressType): VirtualKey = when (type) {
    UIPressTypeUpArrow -> UP
    UIPressTypeDownArrow -> DOWN
    UIPressTypeLeftArrow -> LEFT
    UIPressTypeRightArrow -> RIGHT
    UIPressTypeSelect -> DPAD_CENTER
    UIPressTypeMenu -> MENU
    UIPressTypePlayPause -> MEDIA_PLAY_PAUSE
    else -> UNKNOWN
}

// UIKey.keyCode uses the USB HID Keyboard/Keypad usage page.
internal fun keyboardKey(code: Int): VirtualKey = when (code) {
    in 0x04..0x1d -> entries[A.ordinal + code - 0x04]
    in 0x1e..0x26 -> entries[NUM_1.ordinal + code - 0x1e]
    0x27 -> NUM_0
    0x28 -> ENTER
    0x29 -> ESCAPE
    0x2a -> BACKSPACE
    0x2b -> TAB
    0x2c -> SPACE
    0x2d -> MINUS
    0x2e -> EQUAL
    0x2f -> LEFT_BRACKET
    0x30 -> RIGHT_BRACKET
    0x31 -> BACKSLASH
    0x33 -> SEMICOLON
    0x34 -> APOSTROPHE
    0x35 -> GRAVE_ACCENT
    0x36 -> COMMA
    0x37 -> PERIOD
    0x38 -> SLASH
    0x39 -> CAPS_LOCK
    in 0x3a..0x45 -> entries[F1.ordinal + code - 0x3a]
    0x46 -> PRINT_SCREEN
    0x47 -> SCROLL_LOCK
    0x48 -> MEDIA_PAUSE
    0x49 -> INSERT
    0x4a -> HOME
    0x4b -> PAGE_UP
    0x4c -> DELETE
    0x4d -> END
    0x4e -> PAGE_DOWN
    0x4f -> RIGHT
    0x50 -> LEFT
    0x51 -> DOWN
    0x52 -> UP
    0x53 -> NUM_LOCK
    0x54 -> KP_DIVIDE
    0x55 -> KP_MULTIPLY
    0x56 -> KP_SUBTRACT
    0x57 -> KP_ADD
    0x58 -> KP_ENTER
    in 0x59..0x61 -> entries[KP_1.ordinal + code - 0x59]
    0x62 -> KP_0
    0x63 -> KP_DECIMAL
    0x65 -> MENU
    0x66 -> POWER
    0x67 -> KP_EQUAL
    in 0x68..0x73 -> entries[F13.ordinal + code - 0x68]
    0x7f -> VOLUME_MUTE
    0x80 -> VOLUME_UP
    0x81 -> VOLUME_DOWN
    0xe0 -> LEFT_CONTROL
    0xe1 -> LEFT_SHIFT
    0xe2 -> LEFT_ALT
    0xe3 -> LEFT_COMMAND
    0xe4 -> RIGHT_CONTROL
    0xe5 -> RIGHT_SHIFT
    0xe6 -> RIGHT_ALT
    0xe7 -> RIGHT_COMMAND
    else -> UNKNOWN
}
