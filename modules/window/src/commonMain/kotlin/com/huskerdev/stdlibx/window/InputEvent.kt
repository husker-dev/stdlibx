package com.huskerdev.stdlibx.window

interface InputEvent {
    val modifiers: Int
}

interface KeyEvent: InputEvent {
    val key: VirtualKey
    val keyCode: Int
    val characters: String?

    data class Impl(
        override val key: VirtualKey,
        override val keyCode: Int,
        override val characters: String?,
        override val modifiers: Int
    ): KeyEvent
}

interface PointerEvent: InputEvent {
    val pointer: Pointer

    data class Impl(
        override val pointer: Pointer,
        override val modifiers: Int,
    ): PointerEvent
}

interface PointerButtonEvent: PointerEvent {
    val button: Int

    data class Impl(
        override val pointer: Pointer,
        override val button: Int,
        override val modifiers: Int,
    ): PointerButtonEvent
}

interface PointerScrollEvent: PointerEvent {
    val deltaX: Float
    val deltaY: Float

    data class Impl(
        override val pointer: Pointer,
        override val deltaX: Float,
        override val deltaY: Float,
        override val modifiers: Int,
    ): PointerScrollEvent
}

interface PointerZoomEvent: PointerEvent {
    val magnification: Float

    data class Impl(
        override val pointer: Pointer,
        override val magnification: Float,
        override val modifiers: Int,
    ): PointerZoomEvent
}

interface PointerRotationEvent: PointerEvent {
    val rotation: Float

    data class Impl(
        override val pointer: Pointer,
        override val rotation: Float,
        override val modifiers: Int,
    ): PointerRotationEvent
}