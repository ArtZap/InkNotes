package dev.inknotes.math

import dev.inknotes.data.tr
import dev.inknotes.math.Expr.Add
import dev.inknotes.math.Expr.Fn
import dev.inknotes.math.Expr.Integral
import dev.inknotes.math.Expr.Mat
import dev.inknotes.math.Expr.Mul
import dev.inknotes.math.Expr.Num
import dev.inknotes.math.Expr.Pow
import dev.inknotes.math.Expr.Sym
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

sealed interface Value

data class Scalar(val v: Double) : Value

class Matrix(val rows: Int, val cols: Int, val a: DoubleArray) : Value {
    operator fun get(i: Int, j: Int) = a[i * cols + j]

    companion object {
        fun identity(n: Int) = Matrix(n, n, DoubleArray(n * n) { if (it / n == it % n) 1.0 else 0.0 })
    }
}

/** Numeric evaluation of resolved expressions (no user functions or unknowns left). */
object Numeric {

    fun eval(e: Expr, vars: Map<String, Double> = emptyMap()): Value = when (e) {
        is Num -> Scalar(e.v)
        is Sym -> Scalar(
            vars[e.name] ?: when (e.name) {
                "pi" -> PI
                "e" -> Math.E
                else -> throw MathError(tr("неизвестно ${e.name}", "${e.name} is unknown"))
            },
        )
        is Add -> e.terms.map { eval(it, vars) }.reduce(::plus)
        is Mul -> e.factors.map { eval(it, vars) }.reduce(::times)
        is Pow -> power(e, vars)
        is Fn -> {
            val args = e.args.map { eval(it, vars) }
            val m = args.singleOrNull() as? Matrix
            when {
                m != null && (e.name == "det" || e.name == "abs") -> Scalar(det(m))
                m != null && e.name == "transpose" -> transpose(m)
                args.any { it is Matrix } -> throw MathError(tr("${e.name} от матрицы", "${e.name} of a matrix"))
                else -> Scalar(function(e.name, args.map { (it as Scalar).v }))
            }
        }
        is Mat -> {
            val r = e.rows.size
            val c = e.rows[0].size
            Matrix(r, c, DoubleArray(r * c) { scalar(e.rows[it / c][it % c], vars) })
        }
        is Integral -> {
            val lo = scalar(e.lo ?: throw MathError(tr("неопределённый интеграл", "indefinite integral")), vars)
            val hi = scalar(e.hi!!, vars)
            val inner = HashMap(vars)
            Scalar(integrate({ t -> inner[e.v] = t; scalar(e.body, inner) }, lo, hi))
        }
        is Expr.Series -> Scalar(series(e, vars))
        is Expr.Apply, is Expr.Deriv -> throw MathError(tr("не вычисляется", "cannot be computed"))
    }

    /** A sum, a product or a limit ([Expr.Series]), in numbers. */
    private fun series(e: Expr.Series, vars: Map<String, Double>): Double {
        // One budget of terms for the whole expression, sums inside sums included: Σ Σ of 10⁴
        // each would be 10⁸ terms on the one math thread.
        val outer = budget.get() == null
        if (outer) budget.set(intArrayOf(MAX_WORK))
        try {
            return seriesIn(e, vars)
        } finally {
            if (outer) budget.remove()
        }
    }

    private val budget = ThreadLocal<IntArray>()

    private fun spend() {
        val b = budget.get() ?: return
        if (--b[0] < 0) throw MathError(tr("слишком долго считать: слишком много слагаемых", "too long to compute: too many terms"))
    }

    private fun seriesIn(e: Expr.Series, vars: Map<String, Double>): Double {
        val inner = HashMap(vars)
        val f = { t: Double ->
            spend()
            inner[e.v] = t
            scalar(e.body, inner)
        }
        val from = scalar(e.from, vars)
        return if (e.op == "lim") limit(f, from, e.side) else sumOf(e.op == "prod", f, from, scalar(e.to ?: throw MathError(tr("нет верхнего предела", "no upper limit")), vars))
    }

    /**
     * Σ or Π of f(k), k from [a] to [b] (integers). An infinite sum: partial sums of N, 2N and
     * 4N terms, each pair extrapolated for a tail ~C/N; the two must agree, else the series
     * diverges or converges too slowly to say.
     */
    private fun sumOf(product: Boolean, f: (Double) -> Double, a: Double, b: Double): Double {
        val what = if (product) tr("произведения", "of a product") else tr("суммы", "of a sum")
        if (!a.isFinite() || a != round(a) || (b.isFinite() && b != round(b)) || b == Double.NEGATIVE_INFINITY) throw MathError(tr("пределы $what — целые числа", "the limits $what are whole numbers"))
        if (b < a) return if (product) 1.0 else 0.0
        // Past 2⁵³ a double has no k + 1: k would never move.
        if (abs(a) > MAX_INDEX || b.isFinite() && abs(b) > MAX_INDEX) throw MathError(tr("слишком большие пределы $what", "the limits $what are too large"))
        if (b.isFinite()) {
            if (b - a + 1 > MAX_TERMS) throw MathError(tr("слишком много множителей или слагаемых", "too many terms"))
            var s = if (product) 1.0 else 0.0
            var c = 0.0
            val count = (b - a + 1).toLong()
            for (i in 0 until count) {
                val k = a + i
                val v = f(k)
                if (product) {
                    s *= v
                } else {
                    // Kahan: a long sum keeps its last digits.
                    val y = v - c
                    val t = s + y
                    c = (t - s) - y
                    s = t
                }
            }
            if (s.isNaN()) throw MathError(tr("не определено", "undefined"))
            return s
        }
        if (product) throw MathError(tr("бесконечное произведение не умею считать", "an infinite product cannot be computed"))
        val marks = intArrayOf(SERIES_TERMS, 2 * SERIES_TERMS, 4 * SERIES_TERMS)
        val partial = DoubleArray(marks.size)
        var s = 0.0
        var c = 0.0
        var count = 0
        var next = 0
        var last = 0.0
        while (next < marks.size) {
            last = f(a + count)
            val y = last - c
            val t = s + y
            c = (t - s) - y
            s = t
            if (!s.isFinite()) throw MathError(tr("ряд расходится", "the series diverges"))
            if (++count == marks[next]) partial[next++] = s
        }
        val e1 = 2 * partial[1] - partial[0]
        val e2 = 2 * partial[2] - partial[1]
        val slow = tr("ряд расходится или сходится слишком медленно", "the series diverges or converges too slowly")
        if (abs(e2 - e1) > SERIES_AGREE * max(1.0, abs(e2))) throw MathError(slow)
        // Terms that do not die away: no sum, though partial sums at even counts agree
        // (Σ (−1)ᵏ is 0, 0, 0 there).
        if (abs(last) > TERM_TAIL * max(1.0, abs(e2))) throw MathError(slow)
        return snap(e2)
    }

    /**
     * lim f(t) as t → [a] (from above for [side] +1, below for −1, both for 0): f near [a] at
     * steps 10⁻¹…10⁻⁶ (or out to 10⁸ for ±∞), extrapolated; ±∞ when it grows without bound.
     * No answer (an error) when it does not settle or the two sides differ.
     */
    private fun limit(f: (Double) -> Double, a: Double, side: Int): Double {
        fun at(t: Double): Double? = runCatching { f(t) }.getOrNull()?.takeIf { !it.isNaN() }
        /** Toward [a] by steps of [c]·10ᵏ: c not a round number, or sin(2πx) at x = 10ᵏ is 0. */
        fun approach(dir: Int, c: Double): Double? {
            val steps = if (a.isInfinite()) 1..9 else 1..8
            // Nearer and nearer, while the numbers last (1/x² overflows near 0).
            val v = ArrayList<Double>()
            for (k in steps) {
                val t = if (a.isInfinite()) Math.copySign(c * Math.pow(10.0, k.toDouble()), a) else a + dir * c * Math.pow(10.0, -k.toDouble()) * max(1.0, abs(a))
                v += at(t) ?: break
                if (v.last().isInfinite()) return v.last()
            }
            if (v.size < 4) return null
            // Growing without bound: one sign, at least threefold a step, already large…
            val last = v.takeLast(4)
            val grows = abs(last[3]) > 1e4 && abs(last[3]) > 3 * abs(last[2]) && abs(last[2]) > 3 * abs(last[1]) && (last.all { it > 0 } || last.all { it < 0 })
            if (grows) return Math.copySign(Double.POSITIVE_INFINITY, last[3])
            // …or slowly, by steps that do not get smaller (ln x: ln 10 a step).
            val d = (1 until last.size).map { last[it] - last[it - 1] }
            val creeps = abs(last[3]) > 20 && (d.all { it > 0 } || d.all { it < 0 }) && abs(d[2]) >= 0.8 * abs(d[1]) && abs(d[1]) >= 0.8 * abs(d[0])
            if (creeps) return Math.copySign(Double.POSITIVE_INFINITY, last[3])
            // Steps a tenth apart: an error ~step goes with (10·v(h/10) − v(h)) / 9. The two
            // estimates that agree best are taken: too near, rounding spoils the numbers.
            val r = (0 until v.size - 1).map { (10 * v[it + 1] - v[it]) / 9 }
            var best = -1
            var bestDiff = Double.POSITIVE_INFINITY
            for (k in 0 until r.size - 1) {
                val diff = abs(r[k + 1] - r[k])
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = k + 1
                }
            }
            if (best < 0 || bestDiff > LIMIT_AGREE * max(1.0, abs(r[best]))) return null
            return r[best].let { if (abs(it) < LIMIT_AGREE) 0.0 else it }
        }
        /** Two ways toward [a] must give the same: one alone can be fooled by a wave. */
        fun twice(dir: Int): Double? {
            val p = approach(dir, SQRT2) ?: return null
            val q = approach(dir, PHI) ?: return null
            val same = if (p.isInfinite() || q.isInfinite()) p == q else abs(p - q) <= SIDES_AGREE * max(1.0, abs(p))
            return if (same) p else null
        }
        val sides = when {
            a.isInfinite() -> listOf(twice(1))
            side != 0 -> listOf(twice(side))
            else -> listOf(twice(1), twice(-1))
        }
        if (sides.any { it == null }) throw MathError(tr("предел не найден", "no limit found"))
        val v = sides.map { it!! }
        if (v.size == 2) {
            val (r, l) = v
            val same = if (r.isInfinite() || l.isInfinite()) r == l else abs(r - l) <= SIDES_AGREE * max(1.0, abs(r))
            if (!same) throw MathError(tr("слева и справа пределы разные", "the limits from the left and the right differ"))
        }
        return if (v[0].isInfinite()) v[0] else snap(v.average())
    }

    /** A computed number at a whole one, if within its last digits. */
    private fun snap(v: Double): Double {
        val r = round(v)
        return if (abs(v - r) <= 1e-8 * max(1.0, abs(v))) r else v
    }

    fun scalar(e: Expr, vars: Map<String, Double>): Double =
        (eval(e, vars) as? Scalar)?.v ?: throw MathError(tr("ожидалось число, а не матрица", "expected a number, not a matrix"))

    private fun plus(a: Value, b: Value): Value = when {
        a is Scalar && b is Scalar -> Scalar(a.v + b.v)
        a is Matrix && b is Matrix -> {
            if (a.rows != b.rows || a.cols != b.cols) throw MathError(tr("размеры матриц не совпадают", "matrix sizes differ"))
            Matrix(a.rows, a.cols, DoubleArray(a.a.size) { a.a[it] + b.a[it] })
        }
        else -> throw MathError(tr("число + матрица", "number + matrix"))
    }

    private fun times(a: Value, b: Value): Value = when {
        a is Scalar && b is Scalar -> Scalar(a.v * b.v)
        a is Scalar && b is Matrix -> Matrix(b.rows, b.cols, DoubleArray(b.a.size) { a.v * b.a[it] })
        a is Matrix && b is Scalar -> Matrix(a.rows, a.cols, DoubleArray(a.a.size) { a.a[it] * b.v })
        else -> matmul(a as Matrix, b as Matrix)
    }

    private fun matmul(a: Matrix, b: Matrix): Matrix {
        if (a.cols != b.rows) throw MathError(tr("матрицы ${a.rows}×${a.cols} и ${b.rows}×${b.cols} не перемножаются", "${a.rows}×${a.cols} and ${b.rows}×${b.cols} matrices cannot be multiplied"))
        return Matrix(a.rows, b.cols, DoubleArray(a.rows * b.cols) { idx ->
            val i = idx / b.cols
            val j = idx % b.cols
            var s = 0.0
            for (k in 0 until a.cols) s += a[i, k] * b[k, j]
            s
        })
    }

    private fun power(e: Pow, vars: Map<String, Double>): Value {
        val base = eval(e.base, vars)
        if (base is Matrix) {
            if (e.exp == Sym("T") && "T" !in vars) return transpose(base)
            val n = scalar(e.exp, vars)
            if (n != round(n) || abs(n) > MAX_MATRIX_POWER) throw MathError(tr("степень матрицы", "matrix power"))
            if (base.rows != base.cols) throw MathError(tr("матрица не квадратная", "the matrix is not square"))
            val m = if (n < 0) inverse(base) else base
            var r = Matrix.identity(base.rows)
            repeat(abs(n).toInt()) { r = matmul(r, m) }
            return r
        }
        val b = (base as Scalar).v
        val x = scalar(e.exp, vars)
        return Scalar(pow(b, x))
    }

    /**
     * Real power; an odd root of a negative number stays real: (−8)^(1/3) = −2,
     * (−8)^(2/3) = 4. The exponent is taken as a fraction p/q with a small odd q.
     */
    fun pow(b: Double, x: Double): Double {
        if (b < 0 && x != round(x)) {
            for (q in 3..MAX_ROOT step 2) {
                val p = round(x * q)
                // Exactly a fraction (1/3 is 0.333…3 to the last digit), not 0.333333333 typed.
                if (abs(x * q - p) < 1e-13 * q) {
                    val m = Math.pow(-b, x)
                    return if (p.toLong() % 2L != 0L) -m else m
                }
            }
            throw MathError(tr("не определено", "undefined"))
        }
        if (b == 0.0 && x < 0) throw MathError(tr("деление на ноль", "division by zero"))
        return Math.pow(b, x)
    }

    /** The largest odd root of a negative number taken as real. */
    private const val MAX_ROOT = 99

    fun function(name: String, a: List<Double>): Double {
        val x = a.last()
        fun domain(ok: Boolean) {
            if (!ok) throw MathError(tr("не определено", "undefined"))
        }
        if (a.size != 1 && name != "log" && name != "max" && name != "min") throw MathError(tr("$name: аргументы", "$name: arguments"))
        return when (name) {
            "sin" -> Math.sin(x)
            "cos" -> Math.cos(x)
            "tan" -> { domain(abs(Math.cos(x)) > 1e-15); Math.tan(x) }
            "cot" -> { domain(abs(Math.sin(x)) > 1e-15); 1 / Math.tan(x) }
            "asin" -> { domain(x in -1.0..1.0); Math.asin(x) }
            "acos" -> { domain(x in -1.0..1.0); Math.acos(x) }
            "atan" -> Math.atan(x)
            "acot" -> PI / 2 - Math.atan(x)
            "sinh" -> Math.sinh(x)
            "cosh" -> Math.cosh(x)
            "tanh" -> Math.tanh(x)
            "ln" -> { domain(x > 0); Math.log(x) }
            "lg" -> { domain(x > 0); Math.log10(x) }
            "log" -> {
                if (a.size != 2) throw MathError(tr("log: аргументы", "log: arguments"))
                domain(x > 0 && a[0] > 0 && a[0] != 1.0)
                Math.log(x) / Math.log(a[0])
            }
            "exp" -> Math.exp(x)
            "sqrt" -> { domain(x >= 0); Math.sqrt(x) }
            "abs" -> abs(x)
            "fact" -> {
                domain(x >= 0 && x == round(x) && x <= 170)
                var r = 1.0
                for (k in 2..x.toInt()) r *= k
                r
            }
            "max" -> a.max()
            "min" -> a.min()
            "det" -> x
            else -> throw MathError(tr("неизвестная функция $name", "unknown function $name"))
        }
    }

    // ------------------------------------------------------------ matrices

    fun transpose(m: Matrix) = Matrix(m.cols, m.rows, DoubleArray(m.a.size) { m[it % m.rows, it / m.rows] })

    fun det(m: Matrix): Double {
        if (m.rows != m.cols) throw MathError(tr("определитель неквадратной матрицы", "determinant of a non-square matrix"))
        val n = m.rows
        val a = m.a.copyOf()
        var d = 1.0
        for (col in 0 until n) {
            var p = col
            for (r in col + 1 until n) if (abs(a[r * n + col]) > abs(a[p * n + col])) p = r
            if (a[p * n + col] == 0.0) return 0.0
            if (p != col) {
                for (k in 0 until n) a[p * n + k] = a[col * n + k].also { a[col * n + k] = a[p * n + k] }
                d = -d
            }
            d *= a[col * n + col]
            for (r in col + 1 until n) {
                val f = a[r * n + col] / a[col * n + col]
                for (k in col until n) a[r * n + k] -= f * a[col * n + k]
            }
        }
        return d
    }

    fun inverse(m: Matrix): Matrix {
        if (m.rows != m.cols) throw MathError(tr("обратная к неквадратной матрице", "inverse of a non-square matrix"))
        val n = m.rows
        val a = m.a.copyOf()
        val inv = Matrix.identity(n).a
        val scale = max(m.a.maxOf { abs(it) }, 1e-300)
        for (col in 0 until n) {
            var p = col
            for (r in col + 1 until n) if (abs(a[r * n + col]) > abs(a[p * n + col])) p = r
            if (abs(a[p * n + col]) < 1e-12 * scale) throw MathError(tr("матрица вырожденная", "the matrix is singular"))
            for (k in 0 until n) {
                a[p * n + k] = a[col * n + k].also { a[col * n + k] = a[p * n + k] }
                inv[p * n + k] = inv[col * n + k].also { inv[col * n + k] = inv[p * n + k] }
            }
            val piv = a[col * n + col]
            for (k in 0 until n) {
                a[col * n + k] /= piv
                inv[col * n + k] /= piv
            }
            for (r in 0 until n) {
                if (r == col) continue
                val f = a[r * n + col]
                if (f == 0.0) continue
                for (k in 0 until n) {
                    a[r * n + k] -= f * a[col * n + k]
                    inv[r * n + k] -= f * inv[col * n + k]
                }
            }
        }
        return Matrix(n, n, inv)
    }

    // ------------------------------------------------------------ integrals

    /** Adaptive Gauss–Kronrod (7/15), infinite limits by a change of variable. */
    private const val MAX_TERMS = 1_000_000
    private const val SERIES_TERMS = 20_000
    private const val SERIES_AGREE = 1e-7
    private const val LIMIT_AGREE = 1e-6
    private const val SIDES_AGREE = 1e-4
    /** All the terms of sums and products in one expression, at most. */
    private const val MAX_WORK = 4_000_000
    /** 2⁵³: past it a double has no next whole number. */
    private const val MAX_INDEX = 9.007199254740992e15
    /** An infinite series' last term must be this small against its sum. */
    private const val TERM_TAIL = 1e-4
    /** Steps toward a limit: never whole numbers times 10ᵏ (a wave sin 2πx is 0 at those). */
    private const val SQRT2 = 1.4142135623730951
    private const val PHI = 1.618033988749895

    fun integrate(f: (Double) -> Double, a: Double, b: Double): Double {
        if (a == b) return 0.0
        if (a > b) return -integrate(f, b, a)
        val budget = intArrayOf(MAX_EVALUATIONS)
        val g: (Double) -> Double
        val lo: Double
        val hi: Double
        when {
            a.isInfinite() && b.isInfinite() -> {
                g = { t -> val d = 1 - t * t; f(t / d) * (1 + t * t) / (d * d) }
                lo = -1.0; hi = 1.0
            }
            b.isInfinite() -> {
                g = { t -> val d = 1 - t; f(a + t / d) / (d * d) }
                lo = 0.0; hi = 1.0
            }
            a.isInfinite() -> {
                g = { t -> f(b - (1 - t) / t) / (t * t) }
                lo = 0.0; hi = 1.0
            }
            else -> {
                g = f
                lo = a; hi = b
            }
        }
        val (whole, _) = kronrod(g, lo, hi, budget)
        val r = adaptive(g, lo, hi, whole, 0, budget)
        if (!r.isFinite()) throw MathError(tr("интеграл расходится", "the integral diverges"))
        return r
    }

    private fun adaptive(g: (Double) -> Double, a: Double, b: Double, whole: Double, depth: Int, budget: IntArray): Double {
        val m = (a + b) / 2
        val (left, el) = kronrod(g, a, m, budget)
        val (right, er) = kronrod(g, m, b, budget)
        val sum = left + right
        val err = abs(sum - whole) + el + er
        if (err <= max(1e-11, 1e-11 * abs(sum))) return sum
        if (depth >= MAX_DEPTH || budget[0] <= 0) {
            // Still far from converged: a divergent integral, not a precision problem.
            if (err > 1e-6 * max(1.0, abs(sum))) throw MathError(tr("интеграл расходится", "the integral diverges"))
            return sum
        }
        return adaptive(g, a, m, left, depth + 1, budget) + adaptive(g, m, b, right, depth + 1, budget)
    }

    private fun kronrod(g: (Double) -> Double, a: Double, b: Double, budget: IntArray): Pair<Double, Double> {
        budget[0] -= 15
        val c = (a + b) / 2
        val h = (b - a) / 2
        val fc = g(c)
        if (!fc.isFinite()) throw MathError(tr("интеграл расходится", "the integral diverges"))
        var k = fc * WGK[7]
        var gs = fc * WG[3]
        for (j in 0 until 7) {
            val dx = h * XGK[j]
            val f1 = g(c - dx)
            val f2 = g(c + dx)
            if (!f1.isFinite() || !f2.isFinite()) throw MathError(tr("интеграл расходится", "the integral diverges"))
            k += WGK[j] * (f1 + f2)
            if (j % 2 == 1) gs += WG[j / 2] * (f1 + f2)
        }
        return k * h to abs((k - gs) * h)
    }

    private val XGK = doubleArrayOf(
        0.991455371120812639206854697526329, 0.949107912342758524526189684047851,
        0.864864423359769072789712788640926, 0.741531185599394439863864773280788,
        0.586087235467691130294144845693013, 0.405845151377397166906606412076961,
        0.207784955007898467600689403773245, 0.0,
    )
    private val WGK = doubleArrayOf(
        0.022935322010529224963732008058970, 0.063092092629978553290700663189204,
        0.104790010322250183839876322541518, 0.140653259715525918745189590510238,
        0.169004726639267902826583426598550, 0.190350578064785409913256402421014,
        0.204432940075298892414161999234649, 0.209482141084727828012999174891714,
    )
    private val WG = doubleArrayOf(
        0.129484966168869693270611432679082, 0.279705391489276667901467771423780,
        0.381830050505118944950369775488975, 0.417959183673469387755102040816327,
    )

    private const val MAX_DEPTH = 40
    private const val MAX_EVALUATIONS = 400_000
    private const val MAX_MATRIX_POWER = 1000
}
