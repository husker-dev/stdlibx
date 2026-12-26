package com.huskerdev.stdlibx.ui.input

enum class Cursor {
    NULL,
    DEFAULT,

    // Links & status
    CONTEXT_MENU,
    HELP,
    POINTER,
    PROGRESS,
    WAIT,

    // Selection
    CELL,
    CROSSHAIR,
    TEXT,
    VERTICAL_TEXT,

    // Drag & drop
    ALIAS,
    COPY,
    MOVE,
    NO_DROP,
    NOT_ALLOWED,
    GRAB,
    GRABBING,

    // Resizing & scrolling
    SCROLL_ALL,
    COLUMN_SIZE,
    ROW_SIZE,
    N_RESIZE,
    E_RESIZE,
    S_RESIZE,
    W_RESIZE,
    NE_RESIZE,
    NW_RESIZE,
    SE_RESIZE,
    SW_RESIZE,
    EW_RESIZE,
    NS_RESIZE,
    NESW_RESIZE,
    NWSE_RESIZE,

    // Zooming
    ZOOM_IN,
    ZOOM_OUT,
}