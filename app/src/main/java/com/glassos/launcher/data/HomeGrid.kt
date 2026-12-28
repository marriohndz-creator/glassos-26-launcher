package com.glassos.launcher.data

/** What the finger is carrying: one widget, or one or more apps and folders. The first one leads. */
data class Held(val items: List<HomeItem> = emptyList(), val widget: HomeWidgetItem? = null) {
    /** Only apps can go in the Dock or in a folder. */
    val appKeys: List<String>? =
        if (widget == null && items.isNotEmpty() && items.all { it is HomeItem.AppSlot }) {
            items.map { (it as HomeItem.AppSlot).appKey }
        } else null
}

/**
 * Where things are on Home: every app and folder takes one cell, widgets take several, and any cell may be
 * empty. Nothing here draws or saves; every function returns a new layout in which nothing overlaps.
 */
class HomeGrid(val cols: Int, val rows: Int) {

    fun widthOf(widget: HomeWidgetItem): Int =
        (widget.cols ?: if (widget.size == WidgetSize.SMALL_2X2) 2 else cols).coerceIn(1, cols)
    fun heightOf(widget: HomeWidgetItem): Int = (widget.rows ?: 2).coerceIn(1, rows)

    fun minWidthOf(widget: HomeWidgetItem) =
        if (widget.members().all { it.type == BuiltInWidgetType.ANDROID_WIDGET }) 1 else 2

    /** Another size in the same corner; what it reaches makes way. */
    fun resize(layout: PersistedLayout, widgetId: String, w: Int, h: Int): PersistedLayout {
        val widget = layout.widgets.firstOrNull { it.id == widgetId } ?: return layout
        val spot = widget.spot ?: return layout
        val sized = widget.copy(cols = w.coerceIn(minWidthOf(widget), cols), rows = h.coerceIn(1, minOf(rows, 6)))
        val held = Held(widget = sized)
        return put(without(layout, held), held, widget.pageIndex, spot)
    }

    /** Drops the held widget on another one: they share its place from then on. */
    fun pile(rest: PersistedLayout, held: Held, targetId: String): PersistedLayout? {
        val widget = held.widget ?: return null
        if (rest.widgets.none { it.id == targetId }) return null
        return rest.copy(widgets = rest.widgets.map {
            if (it.id == targetId) it.copy(stack = it.stack + widget.members()) else it
        })
    }

    private fun index(s: Spot) = s.row * cols + s.col
    private fun spotAt(i: Int) = Spot(i % cols, i / cols)

    private inner class Board {
        private val taken = BooleanArray(cols * rows)
        fun fits(s: Spot, w: Int = 1, h: Int = 1): Boolean {
            if (s.col < 0 || s.row < 0 || s.col + w > cols || s.row + h > rows) return false
            for (r in s.row until s.row + h) for (c in s.col until s.col + w) if (taken[r * cols + c]) return false
            return true
        }
        fun take(s: Spot, w: Int = 1, h: Int = 1) {
            for (r in s.row until s.row + h) for (c in s.col until s.col + w) taken[r * cols + c] = true
        }
        fun first(w: Int = 1, h: Int = 1, from: Int = 0): Spot? =
            (from.coerceAtLeast(0) until taken.size).firstOrNull { fits(spotAt(it), w, h) }?.let(::spotAt)
        fun nearest(to: Spot, w: Int = 1, h: Int = 1): Spot? =
            taken.indices.filter { fits(spotAt(it), w, h) }.minByOrNull {
                val s = spotAt(it)
                (s.col - to.col) * (s.col - to.col) + (s.row - to.row) * (s.row - to.row)
            }?.let(::spotAt)
        /** After everything else, so the gaps the user left stay empty while there is room. */
        fun atEnd(): Spot? = first(from = taken.lastIndexOf(true) + 1) ?: first()
    }

    private inner class Page(val items: MutableList<HomeItem>, val widgets: MutableList<HomeWidgetItem>) {
        val isEmpty get() = items.isEmpty() && widgets.isEmpty()
        fun board() = Board().also { b ->
            widgets.forEach { w -> w.spot?.let { b.take(it, widthOf(w), heightOf(w)) } }
            items.forEach { i -> i.spot?.let { b.take(it) } }
        }
    }

    private fun open(layout: PersistedLayout): MutableList<Page> {
        val count = maxOf(1, layout.pages.size, (layout.widgets.maxOfOrNull { it.pageIndex } ?: 0) + 1)
        return MutableList(count) { i ->
            Page(
                layout.pages.getOrElse(i) { emptyList() }.toMutableList(),
                layout.widgets.filter { it.pageIndex.coerceAtLeast(0) == i }.toMutableList()
            )
        }
    }

    private fun PersistedLayout.closedWith(pages: List<Page>) = copy(
        pages = pages.map { p -> p.items.sortedBy { it.spot?.let(::index) ?: Int.MAX_VALUE } },
        widgets = pages.flatMapIndexed { i, p ->
            p.widgets.sortedBy { it.spot?.let(::index) ?: Int.MAX_VALUE }.map { it.copy(pageIndex = i) }
        }
    )

    /**
     * Gives a cell to whatever has none or whose cell is gone or taken, and moves on to the next page what no
     * longer fits. A page saved before the grid existed keeps the order it had: widgets first, apps below.
     */
    fun settle(layout: PersistedLayout): PersistedLayout {
        val pages = open(layout)
        var carriedItems = emptyList<HomeItem>()
        var carriedWidgets = emptyList<HomeWidgetItem>()
        var i = 0
        while (i < pages.size || carriedItems.isNotEmpty() || carriedWidgets.isNotEmpty()) {
            if (i == pages.size) pages.add(Page(mutableListOf(), mutableListOf()))
            val page = pages[i]
            val untouched = page.items.all { it.spot == null } && page.widgets.all { it.spot == null }
            val board = Board()
            val widgets = mutableListOf<HomeWidgetItem>()
            val looseWidgets = carriedWidgets.toMutableList()
            for (w in page.widgets) {
                val s = w.spot
                if (s != null && board.fits(s, widthOf(w), heightOf(w))) {
                    board.take(s, widthOf(w), heightOf(w)); widgets.add(w)
                } else looseWidgets.add(w)
            }
            val items = mutableListOf<HomeItem>()
            val loose = mutableListOf<HomeItem>()
            for (item in page.items) {
                val s = item.spot
                if (s != null && board.fits(s)) { board.take(s); items.add(item) } else loose.add(item)
            }
            val nextWidgets = mutableListOf<HomeWidgetItem>()
            for (w in looseWidgets) {
                val s = board.first(widthOf(w), heightOf(w))
                if (s == null) nextWidgets.add(w)
                else { board.take(s, widthOf(w), heightOf(w)); widgets.add(w.copy(spot = s)) }
            }
            val nextItems = mutableListOf<HomeItem>()
            // Below the widgets, not beside a lone small one
            var from = if (untouched) cols * (widgets.maxOfOrNull { (it.spot?.row ?: 0) + heightOf(it) } ?: 0) else -1
            for (item in if (untouched) carriedItems + loose else loose + carriedItems) {
                val s = if (from >= 0) board.first(from = from) ?: board.first() else board.atEnd()
                if (s == null) nextItems.add(item.at(null))
                else {
                    board.take(s)
                    items.add(item.at(s))
                    if (from >= 0) from = index(s) + 1
                }
            }
            page.items.replaceWith(items)
            page.widgets.replaceWith(widgets)
            carriedItems = nextItems
            carriedWidgets = nextWidgets
            i++
        }
        return layout.closedWith(pages)
    }

    /** For another number of columns: same reading order, packed again. */
    fun repour(layout: PersistedLayout): PersistedLayout {
        val pages = open(layout)
        // The old cells only give the order: a wider grid than any keeps rows apart
        fun order(s: Spot?) = s?.let { it.row * 100 + it.col } ?: Int.MAX_VALUE
        var carried = emptyList<Any>()
        var i = 0
        while (i < pages.size || carried.isNotEmpty()) {
            if (i == pages.size) pages.add(Page(mutableListOf(), mutableListOf()))
            val page = pages[i]
            val pieces = carried + (page.widgets + page.items).sortedBy {
                order(if (it is HomeWidgetItem) it.spot else (it as HomeItem).spot)
            }
            val board = Board()
            val next = mutableListOf<Any>()
            page.items.clear()
            page.widgets.clear()
            for (piece in pieces) if (piece is HomeWidgetItem) {
                val s = board.first(widthOf(piece), heightOf(piece))
                if (s == null) next.add(piece)
                else { board.take(s, widthOf(piece), heightOf(piece)); page.widgets.add(piece.copy(spot = s)) }
            } else {
                val s = board.first()
                if (s == null) next.add(piece) else { board.take(s); page.items.add((piece as HomeItem).at(s)) }
            }
            carried = next
            i++
        }
        return layout.closedWith(pages)
    }

    /** Pages that stay when the empty ones go. The first one always stays. */
    fun keptPages(layout: PersistedLayout): List<Int> =
        open(layout).withIndex().filter { (i, p) -> i == 0 || !p.isEmpty }.map { it.index }

    fun withoutEmptyPages(layout: PersistedLayout): PersistedLayout {
        val kept = keptPages(layout)
        val pages = open(layout)
        return if (kept.size == layout.pages.size) layout else layout.closedWith(kept.map { pages[it] })
    }

    // --- Moving ---

    /** The layout once [held] has been picked up. Its cells are left empty. */
    fun without(layout: PersistedLayout, held: Held): PersistedLayout {
        val ids = held.items.mapTo(HashSet()) { it.id }
        val keys = held.appKeys.orEmpty().toSet()
        return layout.copy(
            pages = layout.pages.map { page -> page.filter { it.id !in ids } },
            dockAppKeys = layout.dockAppKeys.filter { it !in keys },
            widgets = layout.widgets.filter { it.id != held.widget?.id }
        )
    }

    /** Drops [held] at [at]; whatever is there makes way. [rest] comes from [without]. */
    fun put(rest: PersistedLayout, held: Held, pageIndex: Int, at: Spot): PersistedLayout {
        val pages = open(rest)
        while (pages.size <= pageIndex) pages.add(Page(mutableListOf(), mutableListOf()))
        held.widget?.let { putWidget(pages, pageIndex, it, at) }
        val lead = held.items.firstOrNull()
        if (lead != null) {
            val spot = Spot(at.col.coerceIn(0, cols - 1), at.row.coerceIn(0, rows - 1))
            var last = putItem(pages, pageIndex, lead, spot)
            for (item in held.items.drop(1)) {
                val board = pages[pageIndex].board()
                val next = board.first(from = index(last) + 1) ?: board.nearest(last)
                if (next == null) spill(pages, pageIndex + 1, item)
                else { pages[pageIndex].items.add(item.at(next)); last = next }
            }
        }
        return rest.closedWith(pages)
    }

    private fun putWidget(pages: MutableList<Page>, pageIndex: Int, widget: HomeWidgetItem, at: Spot) {
        val w = widthOf(widget)
        val h = heightOf(widget)
        val spot = Spot(at.col.coerceIn(0, cols - w), at.row.coerceIn(0, rows - h))
        fun covered(s: Spot?, sw: Int = 1, sh: Int = 1) = s != null &&
            s.col < spot.col + w && spot.col < s.col + sw && s.row < spot.row + h && spot.row < s.row + sh
        val page = pages[pageIndex]
        val pushedWidgets = page.widgets.filter { covered(it.spot, widthOf(it), heightOf(it)) }
        val pushed = page.items.filter { covered(it.spot) }.sortedBy { index(it.spot!!) }
        page.widgets.removeAll(pushedWidgets)
        page.items.removeAll(pushed)
        page.widgets.add(widget.copy(spot = spot, pageIndex = pageIndex))
        for (other in pushedWidgets) {
            val s = page.board().nearest(other.spot!!, widthOf(other), heightOf(other))
            if (s == null) spill(pages, pageIndex + 1, other) else page.widgets.add(other.copy(spot = s))
        }
        for (item in pushed) {
            val s = page.board().nearest(item.spot!!)
            if (s == null) spill(pages, pageIndex + 1, item) else page.items.add(item.at(s))
        }
    }

    /** Returns the cell it ended up in. */
    private fun putItem(pages: MutableList<Page>, pageIndex: Int, item: HomeItem, at: Spot): Spot {
        val page = pages[pageIndex]
        val board = page.board()
        if (board.fits(at)) {
            page.items.add(item.at(at))
            return at
        }
        val widgetCells = Board().also { b -> page.widgets.forEach { w -> w.spot?.let { b.take(it, widthOf(w), heightOf(w)) } } }
        if (!widgetCells.fits(at)) {
            val near = board.nearest(at) ?: (cols * rows - 1 downTo 0).map(::spotAt).firstOrNull { widgetCells.fits(it) }
            if (near == null) { // Only widgets on this page
                spill(pages, pageIndex + 1, item)
                return at
            }
            return putItem(pages, pageIndex, item, near)
        }
        // The apps between here and the closest gap move over by one
        val line = (0 until cols * rows).filter { widgetCells.fits(spotAt(it)) }
        val target = line.indexOf(index(at))
        val byCell = page.items.associateBy { index(it.spot!!) }
        fun isFree(k: Int) = byCell[line[k]] == null
        val ahead = (target + 1..line.lastIndex).firstOrNull(::isFree)
        val behind = (target - 1 downTo 0).firstOrNull(::isFree)
        val forward = ahead != null && (behind == null || ahead - target <= target - behind)
        val moved = HashMap<String, Spot>()
        when {
            forward -> for (k in target until ahead!!) moved[byCell.getValue(line[k]).id] = spotAt(line[k + 1])
            behind != null -> for (k in target downTo behind + 1) moved[byCell.getValue(line[k]).id] = spotAt(line[k - 1])
            else -> {
                val lastOne = byCell.getValue(line.last())
                page.items.remove(lastOne)
                spill(pages, pageIndex + 1, lastOne)
                for (k in target until line.lastIndex) moved[byCell.getValue(line[k]).id] = spotAt(line[k + 1])
            }
        }
        page.items.replaceAll { moved[it.id]?.let(it::at) ?: it }
        page.items.add(item.at(at))
        return at
    }

    /** To the first page from [from] on with room, or a new one. */
    private fun spill(pages: MutableList<Page>, from: Int, piece: Any) {
        var i = from
        while (true) {
            if (i >= pages.size) pages.add(Page(mutableListOf(), mutableListOf()))
            val page = pages[i]
            if (piece is HomeWidgetItem) {
                page.board().first(widthOf(piece), heightOf(piece))?.let {
                    page.widgets.add(piece.copy(spot = it, pageIndex = i))
                    return
                }
            } else {
                page.board().atEnd()?.let {
                    page.items.add((piece as HomeItem).at(it))
                    return
                }
            }
            i++
        }
    }

    /**
     * Drops [held] in the Dock, or null if it cannot go there. With the Dock full, the app under the finger
     * trades places with it and goes to [cameFrom].
     */
    fun intoDock(rest: PersistedLayout, held: Held, slot: Int, cameFrom: Pair<Int, Spot>?): PersistedLayout? {
        val keys = held.appKeys ?: return null
        val dock = rest.dockAppKeys.toMutableList()
        if (dock.size + keys.size <= DOCK_SIZE) {
            dock.addAll(slot.coerceIn(0, dock.size), keys)
            return rest.copy(dockAppKeys = dock)
        }
        if (keys.size > 1 || cameFrom == null || dock.isEmpty()) return null
        val k = slot.coerceIn(0, dock.lastIndex)
        val out = HomeItem.AppSlot(id = held.items.first().id + "~", appKey = dock[k])
        dock[k] = keys.first()
        return put(rest.copy(dockAppKeys = dock), Held(listOf(out)), cameFrom.first, cameFrom.second)
    }

    /** Drops the held apps on an app, making a folder called [name], or on a folder. */
    fun merge(rest: PersistedLayout, held: Held, targetId: String, folderId: String, name: String): PersistedLayout? {
        val keys = held.appKeys ?: return null
        var found = false
        val pages = rest.pages.map { page ->
            page.map { item ->
                if (item.id != targetId) item else {
                    found = true
                    when (item) {
                        is HomeItem.AppSlot -> HomeItem.FolderSlot(folderId, name, listOf(item.appKey) + keys, item.spot)
                        is HomeItem.FolderSlot -> item.copy(appKeys = (item.appKeys + keys).distinct())
                    }
                }
            }
        }
        return if (found) rest.copy(pages = pages) else null
    }

    private fun <T> MutableList<T>.replaceWith(other: List<T>) {
        clear()
        addAll(other)
    }

    companion object {
        const val DOCK_SIZE = 4
    }
}

fun HomeItem.at(spot: Spot?): HomeItem = when (this) {
    is HomeItem.AppSlot -> copy(spot = spot)
    is HomeItem.FolderSlot -> copy(spot = spot)
}
