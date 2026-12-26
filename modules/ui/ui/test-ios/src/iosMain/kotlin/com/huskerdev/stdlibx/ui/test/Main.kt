package com.huskerdev.stdlibx.ui.test

import com.huskerdev.stdlibx.ui.input.Cursor
import com.huskerdev.stdlibx.ui.uikit.UIKitViewElement
import platform.UIKit.*

@Suppress("unused")
fun createViewController(): UIViewController {
    
    val element = UIKitViewElement()
    val view = element.view
    view.backgroundColor = UIColor.systemBackgroundColor

    val label = UILabel().apply {
        font = UIFont.systemFontOfSize(24.0)
        textColor = UIColor.labelColor
        numberOfLines = 0
        userInteractionEnabled = false
        translatesAutoresizingMaskIntoConstraints = false
    }
    view.addSubview(label)

    val safe = view.safeAreaLayoutGuide
    NSLayoutConstraint.activateConstraints(listOf(
        label.leadingAnchor.constraintEqualToAnchor(safe.leadingAnchor, constant = 16.0),
        label.trailingAnchor.constraintEqualToAnchor(safe.trailingAnchor, constant = -16.0),
        label.topAnchor.constraintEqualToAnchor(safe.topAnchor, constant = 16.0)
    ))

    var typedText = ""
    fun updateText() {
        label.text = buildString {
            appendLine("width: ${element.width}")
            appendLine("height: ${element.height}")
            appendLine("typedText: \"$typedText\"")
            appendLine("cursor: ${element.cursor}")
            append("pointers:")
            element.pointers.forEach { append("\n  - $it") }
        }
    }

    // Several input callbacks can describe the same change to the pointer list.
    var pendingUpdate = false
    fun requestTextUpdate() {
        if (pendingUpdate) return
        pendingUpdate = true
        element.application.invokeLater {
            pendingUpdate = false
            updateText()
        }
    }

    element.onResized += { _, _ -> requestTextUpdate() }
    element.onPointerEnter += { requestTextUpdate() }
    element.onPointerDown += { requestTextUpdate() }
    element.onPointerMove += { requestTextUpdate() }
    element.onPointerUp += { requestTextUpdate() }
    element.onPointerLeave += { requestTextUpdate() }
    element.onPointerCanceled += { requestTextUpdate() }
    element.onPointerClick += {
        element.cursor = Cursor.entries[(element.cursor.ordinal + 1) % Cursor.entries.size]
        element.requestFocus()
        requestTextUpdate()
    }
    element.onKeyTyped += {
        typedText += it.characters.orEmpty()
        requestTextUpdate()
    }

    updateText()
    return UIViewController().apply { this.view = view }
}