import Foundation
// swiftlint:disable cyclomatic_complexity function_parameter_count

/// Spec 9.2. Turns a text grid into boxes and a waypoint graph.
public enum PropRole: String, Sendable, Equatable {
    case floor
    case wall
    case crate
    case low
    case ramp
    case door
    case pilaster
}

public struct PropBox: Sendable, Equatable {
    public var minX: Int32
    public var minY: Int32
    public var minZ: Int32
    public var maxX: Int32
    public var maxY: Int32
    public var maxZ: Int32
    public var blocks: Bool
    public var cover: Bool
    public var role: PropRole
    public var palette: Int
    public var doorCell: Int
}

public struct MapCell: Sendable, Equatable {
    public var floor: Int32
    public var walkable: Bool
    public var door: Bool
    public var surface: SurfaceKind
}

public struct CompiledMap: Sendable {
    public var id: MapId
    public var width: Int
    public var height: Int
    public var cells: [MapCell]
    public var props: [PropBox]
    public var waypoints: [Waypoint]
    public var cellWaypoint: [Int]
    public var spawnsNord: [Int]
    public var spawnsSud: [Int]
    public var center: Int
    public var sites: [Int]
    public var pads: [Int]
    public var dummies: [Int]
    public var lanes: [[GridPoint]]
    public var connectors: [[GridPoint]]
    public var vertical: [GridPoint]

    public func index(_ col: Int, _ row: Int) -> Int { row * width + col }

    public func cell(atX x: Int32, y: Int32) -> Int? {
        let col = Int(x / Tuning.cell)
        let row = Int(y / Tuning.cell)
        guard col >= 0, row >= 0, col < width, row < height else { return nil }
        return index(col, row)
    }
}

public enum MapCompile {
    public static func build(_ source: MapSource) -> CompiledMap {
        let width = source.rows[0].count
        let height = source.rows.count
        var cells: [MapCell] = []
        var props: [PropBox] = []
        var nord: [Int] = []
        var sud: [Int] = []
        var sites: [Int] = []
        var pads: [Int] = []
        var dummies: [Int] = []
        var centerCell = 0
        cells.reserveCapacity(width * height)
        for row in 0..<height {
            let chars = Array(source.rows[row])
            for col in 0..<width {
                let parsed = parse(chars[col])
                cells.append(parsed.cell)
                let originX = Int32(col) * Tuning.cell
                let originY = Int32(row) * Tuning.cell
                props.append(contentsOf: boxes(parsed, x: originX, y: originY, cell: row * width + col))
                if parsed.spawn == .nordlicht { nord.append(row * width + col) }
                if parsed.spawn == .suedwall { sud.append(row * width + col) }
                if let site = parsed.site { sites.append(site == 0 ? row * width + col : row * width + col) }
                if parsed.site == 0 || parsed.site == 1 { /* stored above */ }
                if parsed.pad { pads.append(row * width + col) }
                if parsed.dummy { dummies.append(row * width + col) }
                if parsed.center { centerCell = row * width + col }
            }
        }
        props.append(contentsOf: pilasters(cells: cells, width: width, height: height))
        var waypoints: [Waypoint] = []
        var cellWaypoint = Array(repeating: -1, count: cells.count)
        for index in cells.indices where cells[index].walkable {
            let col = index % width
            let row = index / width
            cellWaypoint[index] = waypoints.count
            waypoints.append(Waypoint(
                x: Int32(col) * Tuning.cell + Tuning.cell / 2,
                y: Int32(row) * Tuning.cell + Tuning.cell / 2,
                z: cells[index].floor,
                cell: index,
                neighbors: [],
                door: cells[index].door
            ))
        }
        for index in waypoints.indices {
            let cell = waypoints[index].cell
            let col = cell % width
            let row = cell / width
            for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
                let nx = col + dx
                let ny = row + dy
                guard nx >= 0, ny >= 0, nx < width, ny < height else { continue }
                let next = ny * width + nx
                let link = cellWaypoint[next]
                guard link >= 0 else { continue }
                if abs(cells[cell].floor - cells[next].floor) <= Tuning.stepHeight {
                    waypoints[index].neighbors.append(link)
                }
            }
        }
        func wps(_ list: [Int]) -> [Int] { list.compactMap { cellWaypoint[$0] >= 0 ? cellWaypoint[$0] : nil } }
        return CompiledMap(
            id: source.id, width: width, height: height, cells: cells, props: props,
            waypoints: waypoints, cellWaypoint: cellWaypoint,
            spawnsNord: wps(nord), spawnsSud: wps(sud),
            center: cellWaypoint[centerCell], sites: wps(sites), pads: wps(pads),
            dummies: wps(dummies), lanes: source.lanes, connectors: source.connectors,
            vertical: source.vertical
        )
    }

    private struct Parsed {
        var cell: MapCell
        var spawn: Team?
        var site: Int?
        var pad: Bool
        var dummy: Bool
        var center: Bool
        var kind: String
    }

    private static func parse(_ ch: Character) -> Parsed {
        var floor: Int32 = 0
        var walk = true
        var door = false
        var surface = SurfaceKind.stone
        var spawn: Team?
        var site: Int?
        var pad = false
        var dummy = false
        var center = false
        switch ch {
        case "#": walk = false
        case "c", "w": walk = false
        case "d": door = true
        case "n": spawn = .nordlicht
        case "s": spawn = .suedwall
        case "a": site = 0
        case "b": site = 1
        case "+": center = true
        case "p": pad = true
        case "t": dummy = true
        case "m": surface = .metal
        case "o": surface = .wood
        case "K": floor = Tuning.catwalk
        case "1", "2", "3", "4", "5", "6":
            floor = Int32(ch.wholeNumberValue ?? 0) * Tuning.rampStep
        default: break
        }
        return Parsed(
            cell: MapCell(floor: floor, walkable: walk, door: door, surface: surface),
            spawn: spawn, site: site, pad: pad, dummy: dummy, center: center, kind: String(ch)
        )
    }

    private static func boxes(_ parsed: Parsed, x: Int32, y: Int32, cell: Int) -> [PropBox] {
        let size = Tuning.cell
        var list: [PropBox] = []
        if parsed.cell.walkable {
            list.append(box(x, y, parsed.cell.floor - Tuning.floorSlab, size, Tuning.floorSlab, false, false, .floor, 1, -1))
        }
        switch parsed.kind {
        case "#":
            list.append(box(x, y, 0, size, Tuning.ceiling, true, false, .wall, 0, -1))
        case "c":
            list.append(box(x, y, 0, size, Tuning.crateHeight, true, true, .crate, 2, -1))
        case "w":
            list.append(box(x, y, 0, size, Tuning.lowHeight, true, true, .low, 2, -1))
        case "d":
            list.append(box(x, y, 0, size, Tuning.ceiling, true, false, .door, 1, cell))
        case "K", "1", "2", "3", "4", "5", "6":
            list.append(box(x, y, parsed.cell.floor, size, Tuning.floorSlab, false, false, .ramp, 1, -1))
        default: break
        }
        return list
    }

    private static func pilasters(cells: [MapCell], width: Int, height: Int) -> [PropBox] {
        var list: [PropBox] = []
        for index in cells.indices where !cells[index].walkable {
            let col = index % width
            let row = index / width
            let kindIsWall = true
            if !kindIsWall { continue }
            for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
                let nx = col + dx
                let ny = row + dy
                guard nx >= 0, ny >= 0, nx < width, ny < height else { continue }
                let next = ny * width + nx
                guard cells[next].walkable else { continue }
                let faceX = dx == 0 ? Int32(col) * Tuning.cell : (dx > 0 ? Int32(col + 1) * Tuning.cell : Int32(col) * Tuning.cell)
                let faceY = dy == 0 ? Int32(row) * Tuning.cell : (dy > 0 ? Int32(row + 1) * Tuning.cell : Int32(row) * Tuning.cell)
                let depth = Tuning.pilasterDepth
                let minX = dx == 0 ? faceX + Tuning.cell / 4 : (dx > 0 ? faceX : faceX - depth)
                let minY = dy == 0 ? faceY + Tuning.cell / 4 : (dy > 0 ? faceY : faceY - depth)
                let maxX = dx == 0 ? minX + Tuning.pilasterWidth : (dx > 0 ? faceX + depth : faceX)
                let maxY = dy == 0 ? minY + Tuning.pilasterWidth : (dy > 0 ? faceY + depth : faceY)
                list.append(PropBox(
                    minX: minX, minY: minY, minZ: 0, maxX: maxX, maxY: maxY, maxZ: Tuning.lowHeight,
                    blocks: true, cover: true, role: .pilaster, palette: 2, doorCell: -1
                ))
            }
        }
        return list
    }

    private static func box(
        _ x: Int32, _ y: Int32, _ z: Int32, _ size: Int32, _ tall: Int32,
        _ blocks: Bool, _ cover: Bool, _ role: PropRole, _ palette: Int, _ door: Int
    ) -> PropBox {
        PropBox(
            minX: x, minY: y, minZ: z, maxX: x + size, maxY: y + size, maxZ: z + tall,
            blocks: blocks, cover: cover, role: role, palette: palette, doorCell: door
        )
    }
}
