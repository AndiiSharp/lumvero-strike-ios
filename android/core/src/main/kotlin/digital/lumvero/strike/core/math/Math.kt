package digital.lumvero.strike.core.math

/** Spec 1.5. Public-domain PCG32 (O'Neill). The only random stream in the sim. */
class PCG32(seed: ULong, sequence: ULong = 1uL) {
    var state: ULong = 0uL
        private set
    var increment: ULong = (sequence shl 1) or 1uL
        private set

    init {
        next()
        state += seed
        next()
    }

    fun next(): UInt {
        val old = state
        state = old * 6_364_136_223_846_793_005uL + increment
        val mixed = (((old shr 18) xor old) shr 27).toUInt()
        val rotation = (old shr 59).toInt() and 31
        return (mixed shr rotation) or (mixed shl ((-rotation) and 31))
    }

    fun below(bound: Int): Int {
        if (bound <= 1) return 0
        return (next() % bound.toUInt()).toInt()
    }

    fun sign(): Int = if ((next() and 1u) == 0u) 1 else -1
}

/** Spec 4.8. A full turn is 65536 units so yaw wraps without floating point. */
class Angle(rawIn: Int) {
    val raw: Int

    init {
        var value = rawIn % TURN
        if (value < 0) value += TURN
        raw = value
    }

    val degrees: Int get() = ((raw.toLong() * 360L) / TURN.toLong()).toInt()

    fun delta(toward: Angle): Int {
        var gap = toward.raw - raw
        if (gap > TURN / 2) gap -= TURN
        if (gap < -TURN / 2) gap += TURN
        return gap
    }

    companion object {
        const val TURN: Int = 65536
        const val RIGHT: Int = 16384
    }
}

/** Spec 3. Integer sine and arctangent. The sim does not call libm. */
object Trig {
    const val SCALE: Int = 16384
    const val TURN: Int = Angle.TURN
    const val RIGHT: Int = Angle.RIGHT

    fun sin(raw: Int): Int {
        val wrapped = Angle(raw).raw
        val quarter = RIGHT
        val half = quarter * 2
        if (wrapped < quarter) return quarterSin(wrapped)
        if (wrapped < half) return quarterSin(half - wrapped)
        if (wrapped < half + quarter) return -quarterSin(wrapped - half)
        return -quarterSin(TURN - wrapped)
    }

    fun cos(raw: Int): Int = sin(raw + RIGHT)

    fun quarterSin(unit: Int): Int {
        val yNum = unit.toLong()
        val yDen = 32768L
        val product = yNum * (yDen - yNum)
        val numerator = 16L * product * SCALE.toLong()
        val denominator = 5L * yDen * yDen - 4L * product
        if (denominator == 0L) return 0
        return (numerator / denominator).toInt()
    }

    fun atan2(y: Int, x: Int): Int {
        if (x == 0 && y == 0) return 0
        val ax = abs64(x)
        val ay = abs64(y)
        val acute = if (ax >= ay) {
            atanRatio(ay, maxOf(ax, 1L))
        } else {
            RIGHT - atanRatio(ax, ay)
        }
        if (x >= 0 && y >= 0) return acute
        if (x < 0 && y >= 0) return TURN / 2 - acute
        if (x < 0 && y < 0) return TURN / 2 + acute
        return TURN - acute
    }

    fun atanRatio(num: Long, den: Long): Int {
        if (den <= 0L || num <= 0L) return 0
        val million = 1_000_000L
        val ratio = num * million / den
        val piOver4 = 785_398L
        val bend = 244_700L
        val bendSlope = 66_300L
        val first = piOver4 * ratio / million
        val inner = bend + bendSlope * ratio / million
        val second = ratio * (ratio - million) / million * inner / million
        val micro = first - second
        val brads = micro * TURN.toLong() / 6_283_185L
        return brads.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }
}

fun abs64(value: Int): Long = if (value < 0) -value.toLong() else value.toLong()

fun isqrt(value: Long): Int {
    if (value <= 0L) return 0
    var guess = value
    var next = (guess + 1L) / 2L
    while (next < guess) {
        guess = next
        next = (guess + value / guess) / 2L
    }
    return guess.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
}

fun clampInt(value: Int, low: Int, high: Int): Int = value.coerceIn(low, high)

data class Vec3(var x: Int, var y: Int, var z: Int) {
    fun length(): Int = isqrt(x.toLong() * x + y.toLong() * y + z.toLong() * z)
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
}

data class Vec2(var x: Int, var y: Int) {
    fun length(): Int = isqrt(x.toLong() * x + y.toLong() * y)
}
