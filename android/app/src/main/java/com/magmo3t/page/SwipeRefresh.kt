package com.magmo3t.page

import android.content.Context
import android.util.AttributeSet
import android.webkit.WebView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/**
 * SwipeRefreshLayout مش عارف لوحده إن WebView اتسكرولت، فبنقوله.
 * من غير ده السحب بيفتح التحديث حتى لو انت في نص الصفحة.
 */
class SwipeRefresh @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SwipeRefreshLayout(context, attrs) {

    var scrollableChild: WebView? = null

    override fun canChildScrollUp(): Boolean {
        val child = scrollableChild
        return if (child != null) child.scrollY > 0 else super.canChildScrollUp()
    }
}
