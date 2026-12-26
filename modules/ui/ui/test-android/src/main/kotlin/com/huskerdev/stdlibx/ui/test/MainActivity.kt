package com.huskerdev.stdlibx.ui.test

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import com.huskerdev.stdlibx.ui.input.Cursor
import com.huskerdev.stdlibx.ui.android.AndroidViewElement
import kotlin.math.roundToInt

class MainActivity : Activity() {

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val element = AndroidViewElement(this)
        element.view.isFocusableInTouchMode = true

        val textView = TextView(this).apply {
            text = "Hello"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        }

        var typedText = ""
        fun updateText() {
            textView.text = buildString {
                append("""
                    width: ${element.width}
                    height: ${element.height}
                    typedText: "$typedText"
                    cursor: ${element.cursor}
                    pointers:
                """.trimIndent())
                element.pointers.forEach {
                    append("\n  - $it")
                }
            }
        }

        element.onPointerClick += {
            updateText()
            element.cursor = Cursor.entries[(element.cursor.ordinal + 1) % Cursor.entries.size]
        }
        element.onPointerMove += {
            updateText()
        }
        element.onPointerUp += {
            updateText()
        }
        element.onPointerCanceled += {
            updateText()
        }
        element.onKeyTyped += {
            typedText += it.characters
            updateText()
        }

        val margin = (16 * resources.displayMetrics.density).roundToInt()
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(element.view, MATCH_PARENT, MATCH_PARENT)
            addView(textView, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = margin
                topMargin = margin
            })
        })
    }
}
