package com.rushhour.highway.ui.theme

/** The smallest screen (dp) the menus and controls are designed for; ordinary phones are at least this big. */
private const val DESIGN_W = 360f
private const val DESIGN_H = 720f
/** Smaller phones shrink everything a little; below this it would be hard to read and tap, so screens scroll instead. */
private const val MIN_SCALE = 0.85f
/** Tablets enlarge everything, so the menus don't look lost and the buttons suit a bigger device. */
private const val TABLET_SIDE = 600f
private const val TABLET_W = 480f
private const val TABLET_H = 800f
private const val MAX_SCALE = 1.6f
/** Large system text is followed up to here; beyond it the wide pixel font no longer fits. */
const val MAX_FONT_SCALE = 1.2f

/** How much bigger or smaller than designed everything is drawn on a screen of this size (dp). */
fun uiScale(width: Float, height: Float): Float {
    val fit = minOf(width / DESIGN_W, height / DESIGN_H)
    return when {
        fit < 1f -> maxOf(MIN_SCALE, fit)
        minOf(width, height) >= TABLET_SIDE -> minOf(width / TABLET_W, height / TABLET_H).coerceIn(1f, MAX_SCALE)
        else -> 1f
    }
}
