import Foundation

/// Spec 19. Wave plan and farthest-border spawns. No currency.
public enum HordeTable {
    public static func count(wave: Int) -> Int {
        let n = max(1, wave)
        return Tuning.hordeBase + (n - 1) * Tuning.hordePerWave
    }

    public static func hpBps(wave: Int) -> Int {
        let n = max(1, wave)
        return 10000 + (n - 1) * Tuning.hordeHpStep
    }

    public static func kind(index: Int) -> HordeKind {
        if index % 5 == 4 { return .waelzer }
        if index % 3 == 2 { return .klopfer }
        return .huscher
    }

    public static func kinds(wave: Int) -> [HordeKind] {
        (0..<count(wave: wave)).map(kind)
    }

    public static func baseHp(_ kind: HordeKind) -> Int {
        switch kind {
        case .huscher: return Tuning.huscherHp
        case .klopfer: return Tuning.klopferHp
        case .waelzer: return Tuning.waelzerHp
        }
    }

    public static func speed(_ kind: HordeKind) -> Int32 {
        switch kind {
        case .huscher: return Tuning.huscherSpeed
        case .klopfer: return Tuning.klopferSpeed
        case .waelzer: return Tuning.waelzerSpeed
        }
    }

    public static func scaledHp(_ kind: HordeKind, wave: Int) -> Int {
        baseHp(kind) * hpBps(wave: wave) / 10000
    }
}

public struct Barricade: Sendable, Equatable {
    public var cell: Int
    public var waypoint: Int
    public var hp: Int
}

private struct Ranked {
    var distance: Int
    var tie: Int
    var index: Int
}

public enum HordeSpawn {
    /// Border waypoints, farthest from defenders first. Occupied cells are skipped.
    public static func choose(
        map: CompiledMap,
        defenderWaypoints: [Int],
        occupied: Set<Int>,
        count: Int,
        rng: inout PCG32
    ) -> [Int] {
        let borders = map.waypoints.indices.filter { isBorder(map, $0) && !occupied.contains(map.waypoints[$0].cell) }
        let ranked = borders.map { index -> Ranked in
            let point = map.waypoints[index]
            var best = Int.max
            for defender in defenderWaypoints where map.waypoints.indices.contains(defender) {
                let other = map.waypoints[defender]
                let dx = Int(point.x - other.x)
                let dy = Int(point.y - other.y)
                best = min(best, dx * dx + dy * dy)
            }
            return Ranked(distance: best, tie: rng.below(1000), index: index)
        }
        let sorted = ranked.sorted { lhs, rhs in
            if lhs.distance != rhs.distance { return lhs.distance > rhs.distance }
            return lhs.tie < rhs.tie
        }
        return Array(sorted.prefix(count).map(\.index))
    }

    private static func isBorder(_ map: CompiledMap, _ waypoint: Int) -> Bool {
        let cell = map.waypoints[waypoint].cell
        let col = cell % map.width
        let row = cell / map.width
        for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
            let nx = col + dx
            let ny = row + dy
            if nx < 0 || ny < 0 || nx >= map.width || ny >= map.height { return true }
            if !map.cells[ny * map.width + nx].walkable { return true }
        }
        return false
    }
}
