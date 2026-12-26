package com.huskerdev.stdlibx.ui.android.controllers

import android.annotation.SuppressLint
import android.view.KeyCharacterMap
import android.view.KeyEvent as AndroidKeyEvent
import com.huskerdev.stdlibx.ui.android.AndroidViewElement
import com.huskerdev.stdlibx.ui.input.KeyEvent
import com.huskerdev.stdlibx.ui.input.VirtualKey

class KeyboardInputController(
    val element: AndroidViewElement
) {
    private val view = element.view

    init {
        view.setOnKeyListener { _, _, event ->
            handleKeyEvent(event)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun handleKeyEvent(event: AndroidKeyEvent) {
        val key = KeyEvent.Impl(
            key = virtualKey(event.keyCode),
            keyCode = event.keyCode,
            characters = if (event.action == AndroidKeyEvent.ACTION_MULTIPLE)
                event.characters ?: characters(event)
            else characters(event),
            deviceId = event.deviceId,
            modifiers = inputModifiers(event.metaState)
        )

        when (event.action) {
            AndroidKeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0)
                    element.onKeyDown.invokeEach { it(key) }
                element.onKeyTyped.invokeEach { it(key) }
            }

            AndroidKeyEvent.ACTION_UP ->
                element.onKeyUp.invokeEach { it(key) }

            AndroidKeyEvent.ACTION_MULTIPLE -> {
                val count = if (event.keyCode == AndroidKeyEvent.KEYCODE_UNKNOWN) 1 else event.repeatCount
                repeat(count) {
                    element.onKeyTyped.invokeEach { it(key) }
                }
            }
        }
    }

    private fun characters(event: AndroidKeyEvent): String? {
        val codePoint = event.unicodeChar and KeyCharacterMap.COMBINING_ACCENT_MASK
        if (codePoint == 0)
            return null
        return String(Character.toChars(codePoint))
    }

    @SuppressLint("InlinedApi")
    private fun virtualKey(code: Int): VirtualKey = when (code) {

        in AndroidKeyEvent.KEYCODE_A..AndroidKeyEvent.KEYCODE_Z ->
            VirtualKey.entries[VirtualKey.A.ordinal + (code - AndroidKeyEvent.KEYCODE_A)]

        in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 ->
            VirtualKey.entries[VirtualKey.NUM_0.ordinal + (code - AndroidKeyEvent.KEYCODE_0)]

        in AndroidKeyEvent.KEYCODE_F1..AndroidKeyEvent.KEYCODE_F12 ->
            VirtualKey.entries[VirtualKey.F1.ordinal + (code - AndroidKeyEvent.KEYCODE_F1)]

        in AndroidKeyEvent.KEYCODE_F13..AndroidKeyEvent.KEYCODE_F24 ->
            VirtualKey.entries[VirtualKey.F13.ordinal + (code - AndroidKeyEvent.KEYCODE_F13)]

        in AndroidKeyEvent.KEYCODE_NUMPAD_0..AndroidKeyEvent.KEYCODE_NUMPAD_9 ->
            VirtualKey.entries[VirtualKey.KP_0.ordinal + (code - AndroidKeyEvent.KEYCODE_NUMPAD_0)]

        AndroidKeyEvent.KEYCODE_SPACE -> VirtualKey.SPACE
        AndroidKeyEvent.KEYCODE_APOSTROPHE -> VirtualKey.APOSTROPHE
        AndroidKeyEvent.KEYCODE_COMMA -> VirtualKey.COMMA
        AndroidKeyEvent.KEYCODE_MINUS -> VirtualKey.MINUS
        AndroidKeyEvent.KEYCODE_PERIOD -> VirtualKey.PERIOD
        AndroidKeyEvent.KEYCODE_SLASH -> VirtualKey.SLASH
        AndroidKeyEvent.KEYCODE_SEMICOLON -> VirtualKey.SEMICOLON
        AndroidKeyEvent.KEYCODE_EQUALS -> VirtualKey.EQUAL
        AndroidKeyEvent.KEYCODE_LEFT_BRACKET -> VirtualKey.LEFT_BRACKET
        AndroidKeyEvent.KEYCODE_BACKSLASH -> VirtualKey.BACKSLASH
        AndroidKeyEvent.KEYCODE_RIGHT_BRACKET -> VirtualKey.RIGHT_BRACKET
        AndroidKeyEvent.KEYCODE_GRAVE -> VirtualKey.GRAVE_ACCENT

        AndroidKeyEvent.KEYCODE_ESCAPE -> VirtualKey.ESCAPE
        AndroidKeyEvent.KEYCODE_ENTER -> VirtualKey.ENTER
        AndroidKeyEvent.KEYCODE_TAB -> VirtualKey.TAB
        AndroidKeyEvent.KEYCODE_DEL -> VirtualKey.BACKSPACE
        AndroidKeyEvent.KEYCODE_INSERT -> VirtualKey.INSERT
        AndroidKeyEvent.KEYCODE_FORWARD_DEL -> VirtualKey.DELETE
        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> VirtualKey.RIGHT
        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> VirtualKey.LEFT
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> VirtualKey.DOWN
        AndroidKeyEvent.KEYCODE_DPAD_UP -> VirtualKey.UP
        AndroidKeyEvent.KEYCODE_DPAD_CENTER -> VirtualKey.DPAD_CENTER
        AndroidKeyEvent.KEYCODE_DPAD_UP_LEFT -> VirtualKey.DPAD_UP_LEFT
        AndroidKeyEvent.KEYCODE_DPAD_UP_RIGHT -> VirtualKey.DPAD_UP_RIGHT
        AndroidKeyEvent.KEYCODE_DPAD_DOWN_LEFT -> VirtualKey.DPAD_DOWN_LEFT
        AndroidKeyEvent.KEYCODE_DPAD_DOWN_RIGHT -> VirtualKey.DPAD_DOWN_RIGHT
        AndroidKeyEvent.KEYCODE_PAGE_UP -> VirtualKey.PAGE_UP
        AndroidKeyEvent.KEYCODE_PAGE_DOWN -> VirtualKey.PAGE_DOWN
        AndroidKeyEvent.KEYCODE_MOVE_HOME -> VirtualKey.HOME
        AndroidKeyEvent.KEYCODE_MOVE_END -> VirtualKey.END
        AndroidKeyEvent.KEYCODE_CAPS_LOCK -> VirtualKey.CAPS_LOCK
        AndroidKeyEvent.KEYCODE_SCROLL_LOCK -> VirtualKey.SCROLL_LOCK
        AndroidKeyEvent.KEYCODE_NUM_LOCK -> VirtualKey.NUM_LOCK
        AndroidKeyEvent.KEYCODE_SYSRQ -> VirtualKey.PRINT_SCREEN

        AndroidKeyEvent.KEYCODE_NUMPAD_DOT, AndroidKeyEvent.KEYCODE_NUMPAD_COMMA -> VirtualKey.KP_DECIMAL
        AndroidKeyEvent.KEYCODE_NUMPAD_DIVIDE -> VirtualKey.KP_DIVIDE
        AndroidKeyEvent.KEYCODE_NUMPAD_MULTIPLY -> VirtualKey.KP_MULTIPLY
        AndroidKeyEvent.KEYCODE_NUMPAD_SUBTRACT -> VirtualKey.KP_SUBTRACT
        AndroidKeyEvent.KEYCODE_NUMPAD_ADD -> VirtualKey.KP_ADD
        AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> VirtualKey.KP_ENTER
        AndroidKeyEvent.KEYCODE_NUMPAD_EQUALS -> VirtualKey.KP_EQUAL

        AndroidKeyEvent.KEYCODE_SHIFT_LEFT -> VirtualKey.LEFT_SHIFT
        AndroidKeyEvent.KEYCODE_SHIFT_RIGHT -> VirtualKey.RIGHT_SHIFT
        AndroidKeyEvent.KEYCODE_CTRL_LEFT -> VirtualKey.LEFT_CONTROL
        AndroidKeyEvent.KEYCODE_CTRL_RIGHT -> VirtualKey.RIGHT_CONTROL
        AndroidKeyEvent.KEYCODE_ALT_LEFT -> VirtualKey.LEFT_ALT
        AndroidKeyEvent.KEYCODE_ALT_RIGHT -> VirtualKey.RIGHT_ALT
        AndroidKeyEvent.KEYCODE_META_LEFT -> VirtualKey.LEFT_SUPER
        AndroidKeyEvent.KEYCODE_META_RIGHT -> VirtualKey.RIGHT_SUPER

        // Navigation
        AndroidKeyEvent.KEYCODE_BACK -> VirtualKey.BACK
        AndroidKeyEvent.KEYCODE_MENU -> VirtualKey.MENU
        AndroidKeyEvent.KEYCODE_SETTINGS -> VirtualKey.SETTINGS
        AndroidKeyEvent.KEYCODE_INFO -> VirtualKey.INFO
        AndroidKeyEvent.KEYCODE_CLEAR -> VirtualKey.CLEAR
        AndroidKeyEvent.KEYCODE_HOME -> VirtualKey.SYSTEM_HOME
        AndroidKeyEvent.KEYCODE_POWER -> VirtualKey.POWER

        // Media
        AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS -> VirtualKey.MEDIA_PREVIOUS
        AndroidKeyEvent.KEYCODE_MEDIA_NEXT -> VirtualKey.MEDIA_NEXT
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> VirtualKey.MEDIA_PLAY
        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> VirtualKey.MEDIA_PAUSE
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> VirtualKey.MEDIA_PLAY_PAUSE
        AndroidKeyEvent.KEYCODE_MEDIA_STOP -> VirtualKey.MEDIA_STOP
        AndroidKeyEvent.KEYCODE_MEDIA_RECORD -> VirtualKey.MEDIA_RECORD
        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> VirtualKey.MEDIA_REWIND
        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> VirtualKey.MEDIA_FAST_FORWARD
        AndroidKeyEvent.KEYCODE_MEDIA_EJECT -> VirtualKey.MEDIA_EJECT
        AndroidKeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> VirtualKey.MEDIA_AUDIO_TRACK
        AndroidKeyEvent.KEYCODE_MEDIA_TOP_MENU -> VirtualKey.MEDIA_TOP_MENU

        // Volume
        AndroidKeyEvent.KEYCODE_VOLUME_UP -> VirtualKey.VOLUME_UP
        AndroidKeyEvent.KEYCODE_VOLUME_DOWN -> VirtualKey.VOLUME_DOWN
        AndroidKeyEvent.KEYCODE_VOLUME_MUTE -> VirtualKey.VOLUME_MUTE

        // TV
        AndroidKeyEvent.KEYCODE_CHANNEL_UP -> VirtualKey.CHANNEL_UP
        AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> VirtualKey.CHANNEL_DOWN
        AndroidKeyEvent.KEYCODE_LAST_CHANNEL -> VirtualKey.LAST_CHANNEL
        AndroidKeyEvent.KEYCODE_GUIDE -> VirtualKey.GUIDE
        AndroidKeyEvent.KEYCODE_CAPTIONS -> VirtualKey.CAPTIONS
        AndroidKeyEvent.KEYCODE_TV_INPUT -> VirtualKey.TV_INPUT
        AndroidKeyEvent.KEYCODE_TV_CONTENTS_MENU -> VirtualKey.TV_CONTENTS_MENU
        AndroidKeyEvent.KEYCODE_TV_MEDIA_CONTEXT_MENU -> VirtualKey.TV_MEDIA_CONTEXT_MENU
        AndroidKeyEvent.KEYCODE_TV_NUMBER_ENTRY -> VirtualKey.TV_NUMBER_ENTRY
        AndroidKeyEvent.KEYCODE_TV_TIMER_PROGRAMMING -> VirtualKey.TV_TIMER_PROGRAMMING
        AndroidKeyEvent.KEYCODE_TV_DATA_SERVICE -> VirtualKey.TV_DATA_SERVICE
        AndroidKeyEvent.KEYCODE_TV_TERRESTRIAL_ANALOG -> VirtualKey.TV_TERRESTRIAL_ANALOG
        AndroidKeyEvent.KEYCODE_TV_TERRESTRIAL_DIGITAL -> VirtualKey.TV_TERRESTRIAL_DIGITAL
        AndroidKeyEvent.KEYCODE_TV_SATELLITE_BS -> VirtualKey.TV_SATELLITE_BS
        AndroidKeyEvent.KEYCODE_TV_SATELLITE_CS -> VirtualKey.TV_SATELLITE_CS
        AndroidKeyEvent.KEYCODE_TV_NETWORK -> VirtualKey.TV_NETWORK
        AndroidKeyEvent.KEYCODE_11 -> VirtualKey.TV_11
        AndroidKeyEvent.KEYCODE_12 -> VirtualKey.TV_12

        // Remote control color buttons
        AndroidKeyEvent.KEYCODE_PROG_RED -> VirtualKey.PROG_RED
        AndroidKeyEvent.KEYCODE_PROG_GREEN -> VirtualKey.PROG_GREEN
        AndroidKeyEvent.KEYCODE_PROG_YELLOW -> VirtualKey.PROG_YELLOW
        AndroidKeyEvent.KEYCODE_PROG_BLUE -> VirtualKey.PROG_BLUE

        else -> VirtualKey.UNKNOWN
    }
}

internal fun inputModifiers(state: Int): Int {
    var result = 0
    if (state and AndroidKeyEvent.META_ALT_ON != 0) result = result or 1
    if (state and AndroidKeyEvent.META_CTRL_ON != 0) result = result or 2
    if (state and AndroidKeyEvent.META_SHIFT_ON != 0) result = result or 4
    if (state and AndroidKeyEvent.META_META_ON != 0) result = result or 8
    return result
}
