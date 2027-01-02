package com.mammadali.burnguard

// looks at small pictures of the screen and decides what rests and what moves
class Watcher(private val places: Places) {
    // what is dimmed by itself
    var still = DimMap(1, 1)
        private set

    // icons in their own shape, as fine as the small pictures
    var icons: DimMap? = null
        private set

    // where the smart mask works. nothing until we know what moves
    var where = DimMap(1, 1)
        private set
    var pageRests = false
        private set

    private var tracker: StillTracker? = null
    private var dimmed = FloatArray(0)
    private val motion = Motion()
    private var motionAt = 0L
    private var looks = 0
    private var startedAt = 0L

    private var known = Known()
    private var knownFor: Triple<String, Int, Int>? = null
    private val found = mutableSetOf<Int>()
    private var visitIsLong = false

    // some quick looks when an app opens, then only now and then
    fun pause(rules: Rules) = when {
        looks < 4 -> 2_500L
        rules.mask && rules.maskMode == MaskMode.Smart -> 10_000L
        else -> (rules.stillWait * 1000L / 6).coerceIn(5_000L, 20_000L)
    }

    fun forget() {
        knownFor?.takeIf { visitIsLong }?.let { (app, cols, rows) ->
            known.learn(found)
            places.save(app, cols, rows, known)
        }
        knownFor = null
        found.clear()
        visitIsLong = false
        tracker?.reset()
        motion.reset()
        looks = 0
        pageRests = false
        still = DimMap(still.cols, still.rows)
        icons = null
        dimmed = FloatArray(0)
        where = DimMap(where.cols, where.rows)
    }

    // somebody touched a page that rested as a whole
    fun wakePage() {
        pageRests = false
        still = DimMap(still.cols, still.rows)
    }

    fun see(
        width: Int, height: Int, luma: FloatArray, now: Long, settle: Boolean,
        app: String, rules: Rules, cols: Int, rows: Int, touchedAt: Long,
    ) {
        if (looks++ == 0) startedAt = now
        val points = tracker?.takeIf { it.width == width && it.height == height }
            ?: StillTracker(width, height).also { tracker = it }
        points.add(luma, now, settle)

        if (now - motionAt >= 2_000) {
            motionAt = now
            motion.add(points.movedCells(cols, rows))
        }
        where = if (motion.ready) maskAround(motion.moving(), cols, rows) else DimMap(cols, rows)
        if (!rules.still || rules.stillMode == StillMode.Zones) return

        val key = Triple(app, cols, rows)
        if (knownFor != key) {
            knownFor = key
            known = places.load(app, cols, rows)
        }
        val after = rules.stillWait * 1000L
        if (now - startedAt >= after + 20_000) visitIsLong = true

        val glow = points.glow(cols, rows, now, minOf(15_000L, after))
        val page = if (rules.restPages && now - touchedAt >= after) points.stillCells(cols, rows, now, after) else null
        val pick = pickStill(
            points.stillCells(cols, rows, now, after, outlived = 3),
            points.stillCells(cols, rows, now, after, outlived = 3, onlyBright = false),
            page, cols, rows, glow,
        )
        pageRests = pick.pageRests
        pick.icons.forEachIndexed { i, dim -> if (dim > 0f) found += i }

        // icons we know from earlier visits don't have to wait that long
        val soon = points.stillCells(cols, rows, now, minOf(15_000L, after), outlived = 1)
        val early = FloatArray(soon.size)
        for (cell in known.cells) {
            if (cell < soon.size && soon[cell] >= 0.05f && pick.all[cell] == 0f) {
                early[cell] = dimFor(glow[cell].toDouble())
                found += cell
            }
        }
        still = DimMap(cols, rows, pick.dims)
        // small errors in the pictures should not make an icon lighter and darker again
        if (dimmed.size != pick.icons.size) dimmed = FloatArray(pick.icons.size)
        for (i in dimmed.indices) {
            if (pick.icons[i] > 0f && dimmed[i] > 0f) pick.icons[i] = dimmed[i]
            if (early[i] > 0f && dimmed[i] > 0f) early[i] = dimmed[i]
            dimmed[i] = maxOf(pick.icons[i], early[i])
        }

        val shape = points.shapeOf(pick.icons, cols, rows, now, after, outlived = 3)
        if (early.any { it > 0f }) {
            val more = points.shapeOf(early, cols, rows, now, minOf(15_000L, after), outlived = 1)
            for (i in shape.indices) shape[i] = maxOf(shape[i], more[i])
        }
        icons = if (shape.any { it > 0f }) DimMap(width, height, shape) else null
    }
}
