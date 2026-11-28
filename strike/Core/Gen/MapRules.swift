import Foundation
// swiftlint:disable cyclomatic_complexity function_body_length

/// Spec 9. Grid checks for sight, cover, travel, spawns, and the six themes.
public enum MapRules {
    public static func problems(_ source: MapSource) -> [String] {
        var found: [String] = []
        let rows = source.rows
        guard let width = rows.first?.count, rows.allSatisfy({ $0.count == width }) else {
            return ["\(source.id.rawValue) ragged rows"]
        }
        let height = rows.count
        func at(_ point: GridPoint) -> Character? {
            guard point.row >= 0, point.row < height, point.col >= 0, point.col < width else { return nil }
            return Array(rows[point.row])[point.col]
        }
        func walkable(_ ch: Character) -> Bool { !" #cw".contains(ch) && ch != "#" && ch != "c" && ch != "w" }
        func solid(_ ch: Character) -> Bool { ch == "#" || ch == "c" || ch == "w" }
        func heightOf(_ ch: Character) -> Int {
            if let value = ch.wholeNumberValue { return value * 400 }
            if ch == "K" { return 2400 }
            return 0
        }
        if source.lanes.count != 3 { found.append("lanes") }
        if source.connectors.count != 2 { found.append("connectors") }
        if source.vertical.isEmpty { found.append("vertical") }
        let lines = source.lanes + source.connectors + [source.vertical]
        for line in lines {
            for pair in zip(line, line.dropFirst()) {
                let step = abs(pair.0.col - pair.1.col) + abs(pair.0.row - pair.1.row)
                if step != 1 { found.append("diagonal") }
            }
            for point in line {
                guard let ch = at(point), walkable(ch) else {
                    found.append("blocked-line")
                    break
                }
            }
        }
        var cells: [GridPoint] = []
        var nord: [GridPoint] = []
        var sued: [GridPoint] = []
        var center: GridPoint?
        var walkCount = 0
        var coverPieces = 0
        for row in 0..<height {
            let chars = Array(rows[row])
            for col in 0..<width {
                let ch = chars[col]
                if walkable(ch) {
                    walkCount += 1
                    cells.append(GridPoint(col, row))
                }
                if ch == "c" || ch == "w" { coverPieces += 1 }
                if ch == "n" { nord.append(GridPoint(col, row)) }
                if ch == "s" { sued.append(GridPoint(col, row)) }
                if ch == "+" { center = GridPoint(col, row) }
                if ch == "#" {
                    for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
                        let nx = col + dx
                        let ny = row + dy
                        if nx >= 0, ny >= 0, nx < width, ny < height, walkable(Array(rows[ny])[nx]) {
                            coverPieces += 1
                        }
                    }
                }
            }
        }
        if nord.count != 4 || sued.count != 4 { found.append("spawns") }
        guard let goal = center else {
            found.append("center")
            return found
        }
        if coverPieces * 2 < walkCount { found.append("cover") }
        func los(_ a: GridPoint, _ b: GridPoint) -> Bool {
            var x = a.col
            var y = a.row
            let dx = abs(b.col - a.col)
            let dy = abs(b.row - a.row)
            let sx = a.col < b.col ? 1 : -1
            let sy = a.row < b.row ? 1 : -1
            var err = dx - dy
            while x != b.col || y != b.row {
                if !(x == a.col && y == a.row) && solid(Array(rows[y])[x]) { return false }
                let doubled = 2 * err
                if doubled > -dy { err -= dy; x += sx }
                if doubled < dx { err += dx; y += sy }
            }
            return true
        }
        for i in cells.indices {
            for j in (i + 1)..<cells.count {
                let a = cells[i]
                let b = cells[j]
                let ddx = a.col - b.col
                let ddy = a.row - b.row
                let dist2 = ddx * ddx + ddy * ddy
                if dist2 * 4_000_000 > 28000 * 28000 && los(a, b) {
                    found.append("sight")
                    break
                }
            }
            if found.contains("sight") { break }
        }
        for a in nord where sued.contains(where: { los(a, $0) }) {
            found.append("spawn-sight")
            break
        }
        func travel(_ start: GridPoint) -> Int? {
            var queue = [start]
            var dist: [GridPoint: Int] = [start: 0]
            var cursor = 0
            while cursor < queue.count {
                let current = queue[cursor]
                cursor += 1
                if current == goal { return dist[current] }
                for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
                    let next = GridPoint(current.col + dx, current.row + dy)
                    guard let ch = at(next), walkable(ch), dist[next] == nil else { continue }
                    let here = at(current) ?? "."
                    if abs(heightOf(here) - heightOf(ch)) > 450 { continue }
                    dist[next] = dist[current, default: 0] + 1
                    queue.append(next)
                }
            }
            return nil
        }
        for spawn in nord + sued {
            guard let steps = travel(spawn), steps * 2000 <= 50400 else {
                found.append("travel")
                break
            }
        }
        found.append(contentsOf: theme(source, rows: rows, los: los))
        return found
    }

    private static func theme(
        _ source: MapSource,
        rows: [String],
        los: (GridPoint, GridPoint) -> Bool
    ) -> [String] {
        switch source.id {
        case .langhof:
            if source.lanes[0].count <= source.lanes[1].count { return ["long-short"] }
            return leaks(source.lanes[2], source) == 0 ? [] : ["tunnel"]
        case .ringgasse:
            return los(GridPoint(2, 7), GridPoint(14, 7)) ? ["diameter"] : []
        case .turmwerk:
            guard let top = source.vertical.last else { return ["tower"] }
            let near = abs(top.col - 11)
            let far = abs(top.col - 3)
            return near < far ? [] : ["tower"]
        case .kernhof:
            guard let center = find("+", rows) else { return ["room"] }
            let count = cells(rows).filter {
                max(abs($0.col - center.col), abs($0.row - center.row)) <= 1
            }.count
            return count <= 9 && count >= 4 ? [] : ["room"]
        case .bruchhalle:
            let raised = source.lanes.contains { lane in
                lane.contains { point in
                    Array(rows[point.row])[point.col] == "K"
                }
            }
            let ground = source.lanes.filter { lane in
                lane.allSatisfy { Array(rows[$0.row])[$0.col] != "K" && !"123456".contains(Array(rows[$0.row])[$0.col]) }
            }.count
            return raised && ground >= 2 ? [] : ["split"]
        case .firstgrat:
            let text = rows.joined()
            let short = source.lanes.allSatisfy { $0.count <= 8 }
            return text.contains("p") && text.contains("t") && short ? [] : ["bays"]
        }
    }

    private static func leaks(_ lane: [GridPoint], _ source: MapSource) -> Int {
        let laneSet = Set(lane)
        let connectors = Set(source.connectors.flatMap { $0 })
        var count = 0
        let rows = source.rows
        for point in lane where !connectors.contains(point) {
            for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
                let next = GridPoint(point.col + dx, point.row + dy)
                if laneSet.contains(next) { continue }
                guard next.row >= 0, next.row < rows.count else { continue }
                let chars = Array(rows[next.row])
                guard next.col >= 0, next.col < chars.count else { continue }
                let ch = chars[next.col]
                if ch != "#" && ch != "c" && ch != "w" { count += 1 }
            }
        }
        return count
    }

    private static func find(_ mark: Character, _ rows: [String]) -> GridPoint? {
        for (row, line) in rows.enumerated() {
            if let col = Array(line).firstIndex(of: mark) { return GridPoint(col, row) }
        }
        return nil
    }

    private static func cells(_ rows: [String]) -> [GridPoint] {
        var list: [GridPoint] = []
        for (row, line) in rows.enumerated() {
            for (col, ch) in Array(line).enumerated() where ch != "#" && ch != "c" && ch != "w" {
                list.append(GridPoint(col, row))
            }
        }
        return list
    }
}
