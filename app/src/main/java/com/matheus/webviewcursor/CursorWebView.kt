package com.matheus.webviewcursor

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.PointerIcon
import android.webkit.WebView

/**
 * WebView que FORÇA o ponteiro do mouse real: o cursor escolhido vale em qualquer site,
 * mesmo quando a página pede outro cursor via CSS.
 */
class CursorWebView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : WebView(context, attrs) {

    var cursorIcon: PointerIcon? = null

    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? {
        return cursorIcon ?: super.onResolvePointerIcon(event, pointerIndex)
    }
}
