package io.github.semuyi.hyperkit.hook.systemui

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Some customized panels position their own cells without using GridLayoutManager's spans.
 * Fit just their small-tile rows into the space reserved for them. Keep cards, scroll bounds,
 * the edit layout and all click listeners under the panel's control. */
internal class TileGrid(private val ui: UiRuntime) {
    private val grids = IdentityHashMap<ViewGroup, Grid>()

    fun watch(list: ViewGroup, columns: Int) {
        val active = grids[list]
        if (active?.columns == columns) {
            active.dirty = true
            return
        }
        grids.remove(list)?.stop()
        if (columns == 0 || ui.detached) return
        val grid = Grid(list, columns)
        grids[list] = grid
        list.addOnAttachStateChangeListener(grid)
        if (list.isAttachedToWindow) grid.onViewAttachedToWindow(list)
    }

    fun clear() {
        grids.values.toList().forEach { it.stop() }
        grids.clear()
    }

    private inner class Grid(val list: ViewGroup, val columns: Int) :
        ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        private val cells = IdentityHashMap<View, Cell>()
        private val visible = mutableListOf<Cell>()
        private val icons = IdentityHashMap<View, Icon>()
        var dirty = true
        private val changed = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> dirty = true }
        private val scroll = ViewTreeObserver.OnScrollChangedListener { dirty = true }

        override fun onViewAttachedToWindow(v: View) {
            dirty = true
            list.addOnLayoutChangeListener(changed)
            list.viewTreeObserver.addOnPreDrawListener(this)
            list.viewTreeObserver.addOnScrollChangedListener(scroll)
        }

        override fun onViewDetachedFromWindow(v: View) {
            list.removeOnLayoutChangeListener(changed)
            if (list.viewTreeObserver.isAlive) {
                list.viewTreeObserver.removeOnPreDrawListener(this)
                list.viewTreeObserver.removeOnScrollChangedListener(scroll)
            }
            cells.values.forEach { it.restore() }
            cells.clear()
            icons.values.forEach { it.restore() }
            icons.clear()
            visible.clear()
        }

        fun stop() {
            list.removeOnAttachStateChangeListener(this)
            onViewDetachedFromWindow(list)
        }

        override fun onPreDraw(): Boolean {
            if (!ui.detached && list.isShown && list.width > 0) {
                if (dirty || cells.values.any { it.changed() || it.view.parent !== list }) {
                    dirty = false
                    ui.safely { layout() }
                }
                // OS4 animates scale on the tile itself during every open / close.
                // Compose our fit with that scale, without multiplying an already fitted value.
                cells.values.forEach { it.fit() }
            }
            return true
        }

        private fun layout() {
            visible.clear()
            val width = list.width - list.paddingLeft - list.paddingRight
            val previous = icons.keys.toMutableSet()
            for (index in 0 until list.childCount) {
                val child = list.getChildAt(index) ?: continue
                if (child.javaClass.name != TILE || child.visibility != View.VISIBLE) continue
                val existing = cells[child]
                val sourceWidth = if (existing?.applied() == true) existing.source.width() else child.width
                if (child.height <= 0) continue
                if (columns > 4 && abs(sourceWidth * columns - width) <= 8) {
                    // Fixed-size OS4 icon artwork extends past the cell in a dense grid.
                    // Scale only its frame, keeping the full rectangular tile touchable.
                    val icon = icons[child] ?: run {
                        val frame = (child.call("getIcon") as? View)?.parent as? View ?: continue
                        Icon(frame).also { icons[child] = it }
                    }
                    previous.remove(child)
                    icon.fit(child.read("containerHeight") as Int, columns, child.height)
                    continue
                }
                if (abs(sourceWidth * 4 - width) > 8) continue
                val cell = existing ?: Cell(child).also { cells[child] = it }
                cell.sync()
                visible += cell
            }
            previous.forEach { icons.remove(it)?.restore() }
            val removed = cells.values.filter { it !in visible }
            removed.forEach { cell ->
                cells.remove(cell.view)
                cell.restore()
            }
            if (visible.isEmpty()) return
            visible.sortWith(compareBy<Cell> { it.source.top }.thenBy { it.source.left })
            var first = 0
            for (end in 1..visible.size) {
                if (end < visible.size && visible[end].source.top <= visible[end - 1].source.bottom + 2) continue
                val top = visible[first].source.top
                val bottom = visible[end - 1].source.bottom
                val rows = (end - first + columns - 1) / columns
                val height = min((bottom - top).toFloat() / rows, visible[first].source.height().toFloat())
                if (height > 0f) for (i in first until end) {
                    val x = (i - first) % columns
                    val row = (i - first) / columns
                    val left = list.paddingLeft + width * x / columns
                    val right = list.paddingLeft + width * (x + 1) / columns
                    val y = top + (row * height).roundToInt()
                    val next = top + ((row + 1) * height).roundToInt()
                    visible[i].place(left, y, right, next)
                }
                first = end
            }
        }
    }

    private class Icon(private val frame: View) {
        private val scaleX = frame.scaleX
        private val scaleY = frame.scaleY
        private val offset = frame.translationY

        fun fit(size: Int, columns: Int, height: Int) {
            val scale = 4f / columns
            frame.scaleX = scaleX * scale
            frame.scaleY = scaleY * scale
            val rowHeight = if (height < size) tilePitch(size, columns) else size
            frame.translationY = offset + rowHeight / 2f - frame.top - frame.height / 2f
        }

        fun restore() {
            frame.scaleX = scaleX
            frame.scaleY = scaleY
            frame.translationY = offset
        }
    }

    private class Cell(val view: View) {
        val source = Rect(view.left, view.top, view.right, view.bottom)
        private val last = Rect(source)
        private var baseX = view.scaleX
        private var baseY = view.scaleY
        private var fittedX = baseX
        private var fittedY = baseY
        private var factor = 1f
        fun applied() = last.left == view.left && last.right == view.right && last.height() == view.height
        fun changed() = !applied() || view.top != last.top

        fun sync() {
            if (applied()) source.offset(0, view.top - last.top)
            else source.set(view.left, view.top, view.right, view.bottom)
        }

        fun place(left: Int, top: Int, right: Int, bottom: Int) {
            val x = (right + left - source.width()) / 2
            val y = (bottom + top - source.height()) / 2
            val scale = min(1f, min((right - left).toFloat() / source.width(), (bottom - top).toFloat() / source.height()))
            last.set(x, y, x + source.width(), y + source.height())
            if (changed()) view.layout(last.left, last.top, last.right, last.bottom)
            factor = scale
        }

        fun fit() {
            if (view.scaleX != fittedX) baseX = view.scaleX
            if (view.scaleY != fittedY) baseY = view.scaleY
            fittedX = baseX * factor
            fittedY = baseY * factor
            if (view.scaleX != fittedX) view.scaleX = fittedX
            if (view.scaleY != fittedY) view.scaleY = fittedY
        }

        fun restore() {
            if (applied()) {
                sync()
                view.layout(source.left, source.top, source.right, source.bottom)
            }
            if (view.scaleX == fittedX) view.scaleX = baseX
            if (view.scaleY == fittedY) view.scaleY = baseY
        }
    }

}
