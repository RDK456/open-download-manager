package com.downloadhub.core

/** The browser shortcuts Brave and Chrome share. */
enum class BrowserAction {
    NEW_TAB, NEW_PRIVATE_TAB, CLOSE_TAB, REOPEN_TAB, NEXT_TAB, PREVIOUS_TAB, SELECT_TAB, LAST_TAB,
    ADDRESS, FIND, BOOKMARK, BOOKMARKS_BAR, HISTORY, RELOAD, BACK, FORWARD, ZOOM_IN, ZOOM_OUT, ZOOM_RESET, PRINT
}

object BrowserKeys {
    /** [code] is a Windows virtual-key code, which is what Chromium reports. Null: not a shortcut. */
    fun actionFor(code: Int, ctrl: Boolean, shift: Boolean, alt: Boolean): BrowserAction? {
        if (alt && !ctrl) return when (code) { 37 -> BrowserAction.BACK; 39 -> BrowserAction.FORWARD; else -> null }
        if (alt) return null
        if (code == 116 && !ctrl) return BrowserAction.RELOAD
        if (!ctrl) return null
        return when (code) {
            'T'.code -> if (shift) BrowserAction.REOPEN_TAB else BrowserAction.NEW_TAB
            'N'.code -> if (shift) BrowserAction.NEW_PRIVATE_TAB else null
            'W'.code, 115 -> BrowserAction.CLOSE_TAB
            9 -> if (shift) BrowserAction.PREVIOUS_TAB else BrowserAction.NEXT_TAB
            in '1'.code..'8'.code -> BrowserAction.SELECT_TAB
            '9'.code -> BrowserAction.LAST_TAB
            'L'.code -> BrowserAction.ADDRESS
            'F'.code -> BrowserAction.FIND
            'D'.code -> BrowserAction.BOOKMARK
            'B'.code -> if (shift) BrowserAction.BOOKMARKS_BAR else null
            'H'.code -> BrowserAction.HISTORY
            'R'.code -> BrowserAction.RELOAD
            'P'.code -> BrowserAction.PRINT
            187, 107 -> BrowserAction.ZOOM_IN
            189, 109 -> BrowserAction.ZOOM_OUT
            '0'.code, 96 -> BrowserAction.ZOOM_RESET
            else -> null
        }
    }
}
