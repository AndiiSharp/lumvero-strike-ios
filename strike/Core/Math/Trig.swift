import Foundation

/// Spec 3. Integer sine and arctangent. The sim does not call libm.
public enum Trig {
    public static let scale: Int32 = 16384

    public static func sin(_ raw: Int32) -> Int32 {
        let wrapped = Angle(wrapping: raw).raw
        let quarter = Self.right
        let half = quarter * 2
        if wrapped < quarter {
            return quarterSin(wrapped)
        }
        if wrapped < half {
            return quarterSin(half - wrapped)
        }
        if wrapped < half + quarter {
            return -quarterSin(wrapped - half)
        }
        return -quarterSin(Self.turn - wrapped)
    }

    public static func cos(_ raw: Int32) -> Int32 {
        sin(raw + Self.right)
    }

    public static let turn: Int32 = Angle.turn
    public static let right: Int32 = Angle.right

    /// Bhaskara on a quarter turn. Input 0...16384 maps to 0...90 degrees.
    static func quarterSin(_ unit: Int32) -> Int32 {
        let yNum = Int64(unit)
        let yDen = Int64(32768)
        let product = yNum * (yDen - yNum)
        let numerator = 16 * product * Int64(scale)
        let denominator = 5 * yDen * yDen - 4 * product
        if denominator == 0 {
            return 0
        }
        return Int32(numerator / denominator)
    }

    public static func atan2(y: Int32, x: Int32) -> Int32 {
        if x == 0 && y == 0 {
            return 0
        }
        let ax = abs64(x)
        let ay = abs64(y)
        let acute: Int32
        if ax >= ay {
            acute = atanRatio(num: ay, den: max(ax, 1))
        } else {
            acute = right - atanRatio(num: ax, den: ay)
        }
        if x >= 0 && y >= 0 {
            return acute
        }
        if x < 0 && y >= 0 {
            return turn / 2 - acute
        }
        if x < 0 && y < 0 {
            return turn / 2 + acute
        }
        return turn - acute
    }

    /// atan(num/den) in turn units, for num <= den, result about 0...8192.
    static func atanRatio(num: Int64, den: Int64) -> Int32 {
        if den <= 0 || num <= 0 {
            return 0
        }
        let million: Int64 = 1_000_000
        let ratio = num * million / den
        let piOver4: Int64 = 785_398
        let bend: Int64 = 244_700
        let bendSlope: Int64 = 66_300
        let first = piOver4 * ratio / million
        let inner = bend + bendSlope * ratio / million
        let second = ratio * (ratio - million) / million * inner / million
        let micro = first - second
        let brads = micro * Int64(turn) / 6_283_185
        return Int32(clamping: brads)
    }
}

func abs64(_ value: Int32) -> Int64 {
    Int64(value < 0 ? -value : value)
}

public func isqrt(_ value: Int64) -> Int32 {
    if value <= 0 {
        return 0
    }
    var guess = value
    var next = (guess + 1) / 2
    while next < guess {
        guess = next
        next = (guess + value / guess) / 2
    }
    return Int32(clamping: guess)
}

public func clampInt(_ value: Int32, _ low: Int32, _ high: Int32) -> Int32 {
    min(max(value, low), high)
}
