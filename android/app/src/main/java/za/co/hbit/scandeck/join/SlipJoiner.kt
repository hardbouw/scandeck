package za.co.hbit.scandeck.join

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A greyscale picture, one byte per pixel, row by row. */
class Gray(val width: Int, val height: Int, val pixels: ByteArray) {
    init {
        require(pixels.size == width * height) { "Wrong pixel count" }
    }

    operator fun get(x: Int, y: Int): Int = pixels[y * width + x].toInt() and 0xFF

    /** Half the size, each pixel the mean of a 2×2 block. */
    fun half(): Gray {
        val w = max(1, width / 2)
        val h = max(1, height / 2)
        val out = ByteArray(w * h)
        for (y in 0 until h) {
            val y0 = min(2 * y, height - 1)
            val y1 = min(2 * y + 1, height - 1)
            for (x in 0 until w) {
                val x0 = min(2 * x, width - 1)
                val x1 = min(2 * x + 1, width - 1)
                out[y * w + x] = ((this[x0, y0] + this[x1, y0] + this[x0, y1] + this[x1, y1] + 2) / 4).toByte()
            }
        }
        return Gray(w, h, out)
    }
}

object JoinParams {
    /** Width the sections are matched at. */
    const val MATCH_WIDTH = 800
    /** Levels of halving: the coarse search runs at MATCH_WIDTH / 8. */
    const val LEVELS = 4

    /**
     * Sections may differ this much in size after being brought to the same width (the scanner
     * crops each photo to the edges it finds, which are not always the same)…
     */
    val SCALES = doubleArrayOf(0.88, 0.92, 0.96, 1.0, 1.04, 1.08, 1.12)
    /** …and be turned this much (degrees) against each other: photos are never held quite straight. */
    val ANGLES = doubleArrayOf(-4.5, -3.0, -1.5, 0.0, 1.5, 3.0, 4.5)
    /** Sideways slip allowed between sections, as a part of the width. */
    const val SHIFT_FRACTION = 0.06
    /** Height of the strip of the next section that is looked for, as a part of the width. */
    const val TEMPLATE_FRACTION = 0.12
    /** The strip is chosen from this top part of the next section. */
    const val TEMPLATE_SEARCH_FRACTION = 0.35
    /** Distinct coarse positions that are each followed up at full detail. */
    const val CANDIDATES = 12

    /** Below this correlation of the strip the overlap counts as not found. */
    const val MIN_SCORE = 0.5
    /**
     * The band of B around the matched strip, compared pixel by pixel with A, must correlate at
     * least this well. Only a band: the scanner straightens each photo a little differently, so
     * two sections line up closely near the join but not always over the whole overlap.
     */
    const val MIN_OVERLAP_SCORE = 0.8
    /** Height of that band, as a part of the width (about six lines of till-roll print). */
    const val BAND_FRACTION = 0.35
    /** Candidates whose band is fine-tuned with a general (sheared) fit. */
    const val AFFINE_CANDIDATES = 3
    /** A clearly different position scoring within this of the best makes the match ambiguous. */
    const val AMBIGUITY_MARGIN = 0.05
    /**
     * Sections must overlap by at least this part of the width (about four lines of till-roll
     * print): a thinner overlap is too little to be sure of, so such sections are not cut.
     */
    const val MIN_OVERLAP_FRACTION = 0.18
    /** A strip whose grey levels barely vary (plain paper) cannot be matched. */
    const val MIN_TEMPLATE_STDDEV = 6.0
}

/** x' = a·x + b·y + tx, y' = c·x + d·y + ty. */
data class Affine(val a: Double, val b: Double, val c: Double, val d: Double, val tx: Double, val ty: Double) {
    fun x(x: Double, y: Double) = a * x + b * y + tx
    fun y(x: Double, y: Double) = c * x + d * y + ty

    /** This after [other]: first [other], then this. */
    operator fun times(other: Affine) = Affine(
        a * other.a + b * other.c, a * other.b + b * other.d,
        c * other.a + d * other.c, c * other.b + d * other.d,
        a * other.tx + b * other.ty + tx, c * other.tx + d * other.ty + ty,
    )

    fun translated(dx: Double, dy: Double) = copy(tx = tx + dx, ty = ty + dy)
    val scale: Double get() = hypot(a, c)
    val angle: Double get() = atan2(c, a)

    companion object {
        val IDENTITY = Affine(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)

        /** Turned by [angle] radians about the origin, sized by [scale], then moved by (dx, dy). */
        fun of(scale: Double, angle: Double, dx: Double, dy: Double): Affine {
            val cs = scale * cos(angle)
            val sn = scale * sin(angle)
            return Affine(cs, -sn, sn, cs, dx, dy)
        }
    }
}

/**
 * Where section B sits on section A: B's pixels are turned by [angle] (radians), sized by
 * [scale] and moved by ([dx], [dy]). Units are pixels of the sections at the matched width.
 */
data class Overlap(
    val scale: Double,
    val angle: Double,
    val dx: Double,
    val dy: Double,
    val score: Double,
    /** The row of B to join at: the middle of the band that was checked. */
    val seamRow: Double = Double.NaN,
    /** A general fit (with shear) found near the join; when set it replaces scale, angle, dx and dy. */
    val fit: Affine? = null,
) {
    val transform: Affine get() = fit ?: Affine.of(scale, angle, dx, dy)
}

/**
 * One section on the joined picture: its rows [0, [srcBottom]) drawn through [transform]. Drawn
 * from the last section to the first, so each section covers the top of the one below it;
 * rows above [srcTop] end up covered and only count for the picture's size.
 * Units are pixels of a section at the plan's [JoinPlan.unitWidth].
 */
data class Slice(val page: Int, val srcTop: Double, val srcBottom: Double, val transform: Affine)

/**
 * @param seams one per pair of neighbouring sections: true when their overlap was found and
 *   the repeated part was left out, false when they were put one under the other in full.
 */
data class JoinPlan(val unitWidth: Int, val width: Double, val height: Double, val slices: List<Slice>, val seams: List<Boolean>) {
    val allSeamsFound: Boolean get() = seams.all { it }
}

/**
 * Joins photos of a long slip taken in overlapping sections, top to bottom. Each section is
 * brought to the same width; the top of each next section is looked for in the one above
 * (allowing for a little turning, size and sideways shift), and the join is put in the middle
 * of the overlap. When an overlap can't be found with confidence, nothing is cut: the sections
 * are put one under the other in full.
 */
object SlipJoiner {

    /**
     * @param sections each section at [JoinParams.MATCH_WIDTH] wide (height in proportion).
     * @param checkCancelled called often; throw from it to stop.
     */
    fun plan(sections: List<Gray>, checkCancelled: () -> Unit = {}): JoinPlan {
        require(sections.isNotEmpty())
        val unit = sections[0].width
        require(sections.all { it.width == unit }) { "Sections must have the same width" }

        val transforms = MutableList(sections.size) { Affine.IDENTITY }
        val tops = DoubleArray(sections.size)
        val bottoms = DoubleArray(sections.size) { sections[it].height.toDouble() }
        val seams = mutableListOf<Boolean>()

        for (i in 0 until sections.size - 1) {
            checkCancelled()
            val a = sections[i]
            val b = sections[i + 1]
            val overlap = find(a, b, checkCancelled)
            seams += overlap != null
            val o = overlap ?: Overlap(1.0, 0.0, 0.0, a.height.toDouble(), 0.0)
            val t = o.transform
            val mid = unit / 2.0
            // Join where the two were checked to line up: A is cut along the row that B's seam row
            // crosses A's middle column at, and B shows from there on.
            val seamA = if (overlap != null) t.y(mid, o.seamRow) else a.height.toDouble()
            bottoms[i] = max(tops[i], min(bottoms[i], seamA))
            val seamB = if (overlap != null) o.seamRow else 0.0
            tops[i + 1] = seamB.coerceIn(0.0, b.height.toDouble())
            transforms[i + 1] = transforms[i] * t
        }

        var minX = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE
        for (i in sections.indices) {
            val t = transforms[i]
            for ((x, y) in listOf(0.0 to tops[i], unit.toDouble() to tops[i], 0.0 to bottoms[i], unit.toDouble() to bottoms[i])) {
                minX = min(minX, t.x(x, y)); maxX = max(maxX, t.x(x, y))
                minY = min(minY, t.y(x, y)); maxY = max(maxY, t.y(x, y))
            }
        }
        val slices = sections.indices.map { i ->
            Slice(i, tops[i], bottoms[i], transforms[i].translated(-minX, -minY))
        }
        return JoinPlan(unit, maxX - minX, maxY - minY, slices, seams)
    }

    /** Where [b] sits on [a], or null when the overlap is not clear enough to cut anything. */
    fun find(a: Gray, b: Gray, checkCancelled: () -> Unit = {}): Overlap? {
        // Pyramids, finest first.
        val levelsA = mutableListOf(a)
        val levelsB = mutableListOf(b)
        repeat(JoinParams.LEVELS - 1) {
            levelsA += levelsA.last().half()
            levelsB += levelsB.last().half()
        }
        val templates = levelsB.map { Template.choose(it) }
        if (templates.any { it == null }) return null

        // Coarse: every position, size and turn.
        val ca = levelsA.last()
        val cb = levelsB.last()
        val template = templates.last()!!
        val shift = max(1, (cb.width * JoinParams.SHIFT_FRACTION).roundToInt())
        val minOverlap = cb.width * JoinParams.MIN_OVERLAP_FRACTION
        val found = mutableListOf<Overlap>()
        for (s in JoinParams.SCALES) for (deg in JoinParams.ANGLES) {
            checkCancelled()
            val angle = Math.toRadians(deg)
            // Keep B's middle column in about the same place whatever the size and turn.
            val centreX = cb.width / 2.0 - s * cos(angle) * cb.width / 2.0
            val dyMax = ca.height - minOverlap
            var dy = 0
            while (dy <= dyMax) {
                for (dx in (centreX - shift).roundToInt()..(centreX + shift).roundToInt()) {
                    val o = Overlap(s, angle, dx.toDouble(), dy.toDouble(), 0.0)
                    val score = template.score(ca, o)
                    if (!score.isNaN()) found += o.copy(score = score)
                }
                dy++
            }
        }

        // The best few clearly different positions, each followed up at full detail.
        val apart = template.height.toDouble()
        val candidates = mutableListOf<Overlap>()
        for (o in found.sortedByDescending { it.score }) {
            if (candidates.size == JoinParams.CANDIDATES) break
            if (candidates.none { abs(it.dy - o.dy) <= apart }) candidates += o
        }
        // The band to check: from a little above the strip, about six lines down, within A.
        val strip = templates[0]!!
        val bandTop = max(0.0, strip.top - strip.height / 2.0)
        val bandRows = a.width * JoinParams.BAND_FRACTION
        val rigid = candidates.mapNotNull { start -> refine(start, levelsA, templates, checkCancelled) }
            .filter { it.score >= JoinParams.MIN_SCORE && a.height - it.dy >= a.width * JoinParams.MIN_OVERLAP_FRACTION }
            .map { o ->
                // B's rows that still fall on A (through the middle column).
                val lastOnA = (a.height - o.dy - o.transform.c * a.width / 2) / o.transform.d
                val bandBottom = min(bandTop + bandRows, min(lastOnA, b.height.toDouble()))
                o.copy(score = overlapScore(a, b, o, bandTop, bandBottom), seamRow = (bandTop + bandBottom) / 2)
            }
            .sortedByDescending { it.score }
        // The scanner straightens each photo a little differently (a slight shear or keystone),
        // so the best few are fine-tuned with a general fit on the band itself.
        val refined = (
            rigid.take(JoinParams.AFFINE_CANDIDATES).map { o ->
                checkCancelled()
                fitBand(a, b, o, bandTop, 2 * o.seamRow - bandTop)
            } + rigid.drop(JoinParams.AFFINE_CANDIDATES)
            ).sortedByDescending { it.score }
        val best = refined.firstOrNull() ?: return null
        if (best.score < JoinParams.MIN_OVERLAP_SCORE) return null
        // Another clearly different position nearly as good: a repeated pattern, not safe to cut.
        val rival = refined.drop(1).firstOrNull { abs(it.dy - best.dy) > a.width * JoinParams.TEMPLATE_FRACTION }
        if (rival != null && rival.score > best.score - JoinParams.AMBIGUITY_MARGIN) return null
        return best
    }

    /**
     * Fine-tunes all six numbers of [start]'s placement (turn, both stretches, shear and shift)
     * to fit B's rows [fromRow, toRow) onto [a] as well as possible, by small steps.
     */
    private fun fitBand(a: Gray, b: Gray, start: Overlap, fromRow: Double, toRow: Double): Overlap {
        var t = start.transform
        fun score(x: Affine) = overlapScore(a, b, start.copy(fit = x), fromRow, toRow)
        var best = score(t)
        // a, b, c, d move a far corner by about 3 px; tx, ty by 1 px.
        val steps = doubleArrayOf(0.004, 0.004, 0.004, 0.004, 1.0, 1.0)
        fun moved(x: Affine, p: Int, by: Double) = when (p) {
            0 -> x.copy(a = x.a + by)
            1 -> x.copy(b = x.b + by)
            2 -> x.copy(c = x.c + by)
            3 -> x.copy(d = x.d + by)
            4 -> x.copy(tx = x.tx + by)
            else -> x.copy(ty = x.ty + by)
        }
        repeat(4) {
            for (p in 0 until 6) for (dir in intArrayOf(1, -1)) {
                var tries = 0
                while (tries++ < 8) {
                    val next = moved(t, p, dir * steps[p])
                    val s = score(next)
                    if (s <= best) break
                    best = s
                    t = next
                }
            }
            for (p in steps.indices) steps[p] /= 2
        }
        return start.copy(score = best, fit = t)
    }

    /** Follows [start] from the coarse level down to full detail with a small search at each level. */
    private fun refine(start: Overlap, levelsA: List<Gray>, templates: List<Template?>, checkCancelled: () -> Unit): Overlap? {
        var best = start
        var angleStep = Math.toRadians(0.75)
        var scaleStep = 0.025
        for (level in levelsA.size - 2 downTo 0) {
            checkCancelled()
            val t = templates[level]!!
            val la = levelsA[level]
            var next: Overlap? = null
            for (si in -1..1) for (ai in -1..1) {
                val s = best.scale + si * scaleStep
                val angle = best.angle + ai * angleStep
                for (ddy in -2..2) for (ddx in -2..2) {
                    val o = Overlap(s, angle, best.dx * 2 + ddx, best.dy * 2 + ddy, 0.0)
                    val score = t.score(la, o)
                    if (!score.isNaN() && (next == null || score > next.score)) next = o.copy(score = score)
                }
            }
            best = next ?: return null
            angleStep /= 2
            scaleStep /= 2
        }
        return best
    }

    /** Correlation of B's rows [fromRow, toRow) that lie on [a] when placed by [o] (sides left out). */
    fun overlapScore(
        a: Gray,
        b: Gray,
        o: Overlap,
        fromRow: Double = 0.0,
        toRow: Double = b.height.toDouble(),
        fromColumn: Int = max(1, (b.width * JoinParams.SHIFT_FRACTION).roundToInt()),
        toColumn: Int = b.width - fromColumn,
    ): Double {
        val t = o.transform
        var n = 0
        var sa = 0.0
        var sb = 0.0
        var saa = 0.0
        var sbb = 0.0
        var sab = 0.0
        for (r in max(0, fromRow.toInt()) until min(b.height, toRow.toInt())) {
            // Entirely below A's bottom edge: the rest of B is not on A.
            if (min(t.y(0.0, r.toDouble()), t.y(b.width.toDouble(), r.toDouble())) >= a.height) break
            for (c in fromColumn until toColumn) {
                val ax = (t.x(c.toDouble(), r.toDouble()) + 0.5).toInt()
                val ay = (t.y(c.toDouble(), r.toDouble()) + 0.5).toInt()
                if (ax < 0 || ax >= a.width || ay < 0 || ay >= a.height) continue
                val va = a[ax, ay].toDouble()
                val vb = b[c, r].toDouble()
                sa += va; sb += vb; saa += va * va; sbb += vb * vb; sab += va * vb
                n++
            }
        }
        if (n == 0) return 0.0
        val cov = sab - sa * sb / n
        val varA = saa - sa * sa / n
        val varB = sbb - sb * sb / n
        if (varA <= 0 || varB <= 0) return 0.0
        return cov / sqrt(varA * varB)
    }

    /** A strip of rows near the top of a section, with some of each side left out for the sideways search. */
    private class Template(val top: Int, val height: Int, val left: Int, val right: Int, val values: DoubleArray) {

        /**
         * Normalised cross-correlation with [a] when the strip is placed by [o], over the strip's
         * pixels that land on [a]. NaN when too few do (the strip is mostly off the picture).
         */
        fun score(a: Gray, o: Overlap): Double {
            val cs = o.scale * cos(o.angle)
            val sn = o.scale * sin(o.angle)
            var n = 0
            var sumA = 0.0
            var sumAA = 0.0
            var sumT = 0.0
            var sumTT = 0.0
            var sumAT = 0.0
            var k = 0
            for (r in top until top + height) {
                // Step along the row: x' = cs·c − sn·r + dx, y' = sn·c + cs·r + dy.
                var fx = cs * left - sn * r + o.dx
                var fy = sn * left + cs * r + o.dy
                for (c in left until right) {
                    if (fx >= -0.5 && fy >= -0.5) {
                        val ax = (fx + 0.5).toInt()
                        val ay = (fy + 0.5).toInt()
                        if (ax < a.width && ay < a.height) {
                            val v = (a.pixels[ay * a.width + ax].toInt() and 0xFF).toDouble()
                            val t = values[k]
                            sumA += v; sumAA += v * v; sumT += t; sumTT += t * t; sumAT += v * t
                            n++
                        }
                    }
                    k++
                    fx += cs
                    fy += sn
                }
            }
            if (n < values.size * MIN_INSIDE) return Double.NaN
            val varA = sumAA - sumA * sumA / n
            val varT = sumTT - sumT * sumT / n
            if (varA <= 0 || varT <= 0) return Double.NaN
            return (sumAT - sumA * sumT / n) / sqrt(varA * varT)
        }

        companion object {
            /** At least this part of the strip must land on the picture above. */
            private const val MIN_INSIDE = 0.9

            /** The first strip with real print in it, or null when the top of [b] is blank. */
            fun choose(b: Gray): Template? {
                val height = max(4, (b.width * JoinParams.TEMPLATE_FRACTION).roundToInt())
                val margin = max(1, (b.width * JoinParams.SHIFT_FRACTION).roundToInt())
                val left = margin
                val right = b.width - margin
                if (right - left < 4 || height >= b.height) return null
                val lastTop = min(b.height - height, (b.height * JoinParams.TEMPLATE_SEARCH_FRACTION).roundToInt())
                val step = max(1, height / 2)
                val candidates = (0..lastTop step step).map { top -> top to stddev(b, top, height, left, right) }
                val most = candidates.maxOfOrNull { it.second } ?: return null
                if (most < JoinParams.MIN_TEMPLATE_STDDEV) return null
                // The highest strip with enough print: a small overlap still contains it.
                val top = candidates.first { it.second >= most * 0.5 }.first
                val values = DoubleArray(height * (right - left))
                var k = 0
                for (r in top until top + height) for (c in left until right) values[k++] = b[c, r].toDouble()
                return Template(top, height, left, right, values)
            }

            private fun stddev(g: Gray, top: Int, height: Int, left: Int, right: Int): Double {
                var sum = 0.0
                var sumSq = 0.0
                var n = 0
                for (r in top until top + height) for (c in left until right) {
                    val v = g[c, r].toDouble()
                    sum += v
                    sumSq += v * v
                    n++
                }
                val mean = sum / n
                return sqrt(max(0.0, sumSq / n - mean * mean))
            }
        }
    }
}
