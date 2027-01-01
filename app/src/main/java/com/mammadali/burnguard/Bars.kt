package com.mammadali.burnguard

data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

data class SystemWindow(val area: Area, val focused: Boolean)

data class Bars(val status: Area? = null, val nav: Area? = null, val shadeOpen: Boolean = false)

// works out where the bars are from the system windows on screen.
// a hidden bar (full-screen video, games) has no window, so it gets no cover
fun findBars(screen: Area, windows: List<SystemWindow>, statusHeight: Int, navHeight: Int): Bars {
    val shadeOpen = windows.any {
        it.focused && it.area.width > screen.width / 2 && it.area.height > screen.height / 2
    }
    if (shadeOpen) return Bars(shadeOpen = true)

    val thin = minOf(screen.width, screen.height) / 4
    val areas = windows.map { it.area }

    fun wide(b: Area) = b.width > screen.width / 2 && b.height in 1..thin
    fun tall(b: Area) = b.height > screen.height / 2 && b.width in 1..thin

    val statusWindow = areas.find { wide(it) && it.top <= screen.top }
    val status = statusWindow?.let {
        val height = if (statusHeight > 0) statusHeight else it.height
        Area(screen.left, screen.top, screen.right, screen.top + height)
    }

    // three buttons sit at the bottom, or on a side in landscape
    val navWindow = areas.find { wide(it) && it.bottom >= screen.bottom }
        ?: areas.find { tall(it) && (it.left <= screen.left || it.right >= screen.right) }

    // with swipe gestures the nav bar has no window of its own,
    // but the handle comes and goes together with the status bar
    val handle = if (status != null && navHeight > 0) {
        Area(screen.left, screen.bottom - navHeight, screen.right, screen.bottom)
    } else null

    // in landscape both reach the same corner, don't dim it twice
    val trimmed = when {
        status == null || navWindow == null || !tall(navWindow) -> status
        navWindow.left <= screen.left -> status.copy(left = navWindow.right)
        else -> status.copy(right = navWindow.left)
    }

    return Bars(trimmed, navWindow ?: handle)
}
