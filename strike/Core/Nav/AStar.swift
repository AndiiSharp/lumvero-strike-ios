import Foundation

/// Spec 10. Cardinal A* on the waypoint graph. No diagonal cuts.
public enum AStar {
    public static func path(
        waypoints: [Waypoint],
        from start: Int,
        to goal: Int,
        allows: (Int) -> Bool
    ) -> [Int] {
        guard waypoints.indices.contains(start), waypoints.indices.contains(goal) else { return [] }
        if start == goal { return [start] }
        var open = [start]
        var came: [Int: Int] = [:]
        var score = [start: 0]
        var estimate = [start: heuristic(waypoints, start, goal)]
        while let index = open.enumerated().min(by: { estimate[$0.element, default: 0] < estimate[$1.element, default: 0] })?.offset {
            let current = open.remove(at: index)
            if current == goal { return rebuild(came, current) }
            for next in waypoints[current].neighbors where allows(next) {
                let step = score[current, default: 0] + Int(Tuning.cell)
                if step < score[next, default: Int.max] {
                    came[next] = current
                    score[next] = step
                    estimate[next] = step + heuristic(waypoints, next, goal)
                    if !open.contains(next) { open.append(next) }
                }
            }
        }
        return []
    }

    private static func heuristic(_ waypoints: [Waypoint], _ a: Int, _ b: Int) -> Int {
        let dx = abs(waypoints[a].x - waypoints[b].x)
        let dy = abs(waypoints[a].y - waypoints[b].y)
        return Int(dx + dy)
    }

    private static func rebuild(_ came: [Int: Int], _ goal: Int) -> [Int] {
        var path = [goal]
        var cursor = goal
        while let previous = came[cursor] {
            path.append(previous)
            cursor = previous
        }
        return path.reversed()
    }
}

public struct Waypoint: Sendable, Equatable {
    public var x: Int32
    public var y: Int32
    public var z: Int32
    public var cell: Int
    public var neighbors: [Int]
    public var door: Bool

    public init(x: Int32, y: Int32, z: Int32, cell: Int, neighbors: [Int], door: Bool) {
        self.x = x
        self.y = y
        self.z = z
        self.cell = cell
        self.neighbors = neighbors
        self.door = door
    }
}
