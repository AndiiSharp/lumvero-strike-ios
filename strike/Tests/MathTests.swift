import XCTest
@testable import LumveroCore

final class MathTests: XCTestCase {
    func testPCGRepeats() {
        var a = PCG32(seed: 42)
        var b = PCG32(seed: 42)
        for _ in 0..<20 { XCTAssertEqual(a.next(), b.next()) }
    }

    func testQuadrants() {
        XCTAssertEqual(Trig.sin(0), 0)
        XCTAssertEqual(Trig.sin(Angle.right), Trig.scale)
        XCTAssertEqual(Trig.cos(0), Trig.scale)
        XCTAssertEqual(Trig.atan2(y: 0, x: 1), 0)
        XCTAssertEqual(Trig.atan2(y: 1, x: 0), Angle.right)
        XCTAssertEqual(Trig.atan2(y: 0, x: -1), Angle.turn / 2)
        XCTAssertEqual(Trig.atan2(y: -1, x: 0), Angle.turn * 3 / 4)
        let diagonal = Trig.atan2(y: 100, x: 100)
        XCTAssertLessThan(abs(diagonal - Angle.right / 2), 200)
    }
}
