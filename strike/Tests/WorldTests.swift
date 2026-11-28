import XCTest
@testable import LumveroCore

final class WorldTests: XCTestCase {
    func testMaps() {
        for id in MapId.allCases {
            let problems = MapRules.problems(MapLibrary.source(id))
            XCTAssertEqual(problems, [], id.rawValue)
        }
    }

    func testPathAroundWall() {
        let map = MapCompile.build(MapLibrary.source(.langhof))
        let start = map.spawnsNord[0]
        let goal = map.center
        let path = AStar.path(waypoints: map.waypoints, from: start, to: goal, allows: { _ in true })
        XCTAssertFalse(path.isEmpty)
        XCTAssertEqual(path.first, start)
        XCTAssertEqual(path.last, goal)
    }

    func testNoPathWhenBlocked() {
        var points = [
            Waypoint(x: 0, y: 0, z: 0, cell: 0, neighbors: [], door: false),
            Waypoint(x: 10, y: 0, z: 0, cell: 1, neighbors: [], door: false)
        ]
        points[0].neighbors = [1]
        points[1].neighbors = [0]
        let path = AStar.path(waypoints: points, from: 0, to: 1, allows: { _ in false })
        XCTAssertTrue(path.isEmpty)
    }

    func testWallStopsAndRampClimbs() {
        let map = MapCompile.build(MapLibrary.source(.bruchhalle))
        var x = map.waypoints[map.spawnsNord[0]].x
        var y = map.waypoints[map.spawnsNord[0]].y
        var feet = map.waypoints[map.spawnsNord[0]].z
        var vx: Int32 = 0
        var vy: Int32 = 0
        let before = x
        for _ in 0..<10 {
            Motion.move(
                map: map, x: &x, y: &y, feet: &feet, velX: &vx, velY: &vy,
                wishX: -Tuning.sprintPerTick, wishY: 0, openDoors: []
            )
        }
        XCTAssertGreaterThanOrEqual(x, before - Tuning.cell)
        let ramp = map.vertical[0]
        let cell = ramp.row * map.width + ramp.col
        let wp = map.cellWaypoint[cell]
        XCTAssertGreaterThanOrEqual(wp, 0)
        var rx = map.waypoints[wp].x
        var ry = map.waypoints[wp].y
        var rf = map.waypoints[wp].z
        var rvx: Int32 = 0
        var rvy: Int32 = 0
        let startFeet = rf
        Motion.move(
            map: map, x: &rx, y: &ry, feet: &rf, velX: &rvx, velY: &rvy,
            wishX: 0, wishY: Tuning.walkPerTick, openDoors: []
        )
        XCTAssertGreaterThanOrEqual(rf, startFeet)
    }

    func testHitscanWallAndBody() {
        let map = MapCompile.build(MapLibrary.source(.firstgrat))
        var sim = MatchSim(MatchConfig(mode: .scharf, map: .firstgrat, human: true, primary: .kante))
        XCTAssertGreaterThanOrEqual(sim.actors.count, 2)
        sim.actors[0].x = sim.actors[1].x - 1000
        sim.actors[0].y = sim.actors[1].y
        sim.actors[0].feet = sim.actors[1].feet
        sim.actors[0].yaw = 0
        let hit = Hitscan.trace(
            map: map, actors: sim.actors, from: 0, yaw: 0, pitch: 0,
            range: 4000, openDoors: [], hostile: { $0 == 1 }
        )
        XCTAssertEqual(hit?.actor, 1)
        sim.actors[0].x = 1000
        sim.actors[0].y = 1000
        sim.actors[0].feet = 0
        let blocked = Hitscan.trace(
            map: map, actors: sim.actors, from: 0, yaw: 0, pitch: 0,
            range: 6000, openDoors: [], hostile: { $0 == 1 }
        )
        XCTAssertNil(blocked?.actor)
    }
}
