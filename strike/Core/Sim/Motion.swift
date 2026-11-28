import Foundation

/// Spec 4. Circle motor, step height, no jump.
public enum Motion {
    // swiftlint:disable function_parameter_count
    public static func blocked(map: CompiledMap, x: Int32, y: Int32, openDoors: Set<Int>) -> Bool {
        let radius = Tuning.radius
        for prop in map.props where prop.blocks {
            if prop.doorCell >= 0 && openDoors.contains(prop.doorCell) { continue }
            if circleHits(x, y, radius, prop) { return true }
        }
        return false
    }

    public static func move(
        map: CompiledMap,
        x: inout Int32,
        y: inout Int32,
        feet: inout Int32,
        velX: inout Int32,
        velY: inout Int32,
        wishX: Int32,
        wishY: Int32,
        openDoors: Set<Int>
    ) {
        if wishX == 0 && wishY == 0 {
            velX = velX * (Tuning.bleedDen - Tuning.bleedNum) / Tuning.bleedDen
            velY = velY * (Tuning.bleedDen - Tuning.bleedNum) / Tuning.bleedDen
        } else {
            velX += (wishX - velX) * Tuning.accelNum / Tuning.accelDen
            velY += (wishY - velY) * Tuning.accelNum / Tuning.accelDen
        }
        tryAxis(map: map, x: &x, y: &y, feet: &feet, dx: velX, dy: 0, openDoors: openDoors)
        tryAxis(map: map, x: &x, y: &y, feet: &feet, dx: 0, dy: velY, openDoors: openDoors)
    }

    public static func wish(yaw: Int32, stickX: Int32, stickY: Int32, speed: Int32) -> (Int32, Int32) {
        let mag = isqrt(Int64(stickX) * Int64(stickX) + Int64(stickY) * Int64(stickY))
        if mag == 0 || speed == 0 { return (0, 0) }
        let fx = Trig.cos(yaw)
        let fy = Trig.sin(yaw)
        let rx = -fy
        let ry = fx
        let worldX = (Int64(fx) * Int64(stickY) + Int64(rx) * Int64(stickX)) / Int64(Trig.scale)
        let worldY = (Int64(fy) * Int64(stickY) + Int64(ry) * Int64(stickX)) / Int64(Trig.scale)
        let sx = Int32(worldX * Int64(speed) / Int64(mag))
        let sy = Int32(worldY * Int64(speed) / Int64(mag))
        return (sx, sy)
    }

    private static func tryAxis(
        map: CompiledMap,
        x: inout Int32,
        y: inout Int32,
        feet: inout Int32,
        dx: Int32,
        dy: Int32,
        openDoors: Set<Int>
    ) {
        let nx = x + dx
        let ny = y + dy
        guard let floor = floorIfLegal(map: map, x: nx, y: ny, feet: feet, openDoors: openDoors) else { return }
        x = nx
        y = ny
        feet = floor
    }

    private static func floorIfLegal(
        map: CompiledMap,
        x: Int32,
        y: Int32,
        feet: Int32,
        openDoors: Set<Int>
    ) -> Int32? {
        if blocked(map: map, x: x, y: y, openDoors: openDoors) { return nil }
        guard let index = map.cell(atX: x, y: y) else { return nil }
        let cell = map.cells[index]
        if !cell.walkable { return nil }
        if cell.door && !openDoors.contains(index) { return nil }
        if abs(cell.floor - feet) > Tuning.stepHeight { return nil }
        return cell.floor
    }

    private static func circleHits(_ x: Int32, _ y: Int32, _ radius: Int32, _ box: PropBox) -> Bool {
        let nearestX = clampInt(x, box.minX, box.maxX)
        let nearestY = clampInt(y, box.minY, box.maxY)
        let dx = Int64(x - nearestX)
        let dy = Int64(y - nearestY)
        return dx * dx + dy * dy < Int64(radius) * Int64(radius)
    }
}
