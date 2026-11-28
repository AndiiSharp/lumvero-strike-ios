import Foundation
// swiftlint:disable line_length

/// Spec 9. Six original grids. Pilasters are compiled, not drawn.
public struct GridPoint: Sendable, Equatable, Hashable {
    public var col: Int
    public var row: Int
    public init(_ col: Int, _ row: Int) { self.col = col; self.row = row }
}

public struct MapSource: Sendable {
    public var id: MapId
    public var rows: [String]
    public var lanes: [[GridPoint]]
    public var connectors: [[GridPoint]]
    public var vertical: [GridPoint]
}

public enum MapLibrary {
    public static func source(_ id: MapId) -> MapSource {
        switch id {
        case .langhof: return langhof
        case .ringgasse: return ringgasse
        case .turmwerk: return turmwerk
        case .kernhof: return kernhof
        case .bruchhalle: return bruchhalle
        case .firstgrat: return firstgrat
        }
    }
    public static let all: [MapSource] = MapId.allCases.map(source)

    public static let langhof = MapSource(
        id: .langhof,
        rows: [
            "#################",
            "#nnn####.########",
            "#n.#c###.#c######",
            "##.#####.########",
            "##..a..........1#",
            "##.#####.#####.2#",
            "##.#w#c#.#w#c#m3#",
            "##+#####.#####.4#",
            "##.#c###.#c#w#.5#",
            "##.#####.#####.6#",
            "##..........b..K#",
            "##.#####.#####.##",
            "##.#c#w#.#c###s##",
            "##.#####.####sss#",
            "#################",
        ],
        lanes: [
            [GridPoint(2, 1), GridPoint(2, 2), GridPoint(2, 3), GridPoint(2, 4), GridPoint(2, 5), GridPoint(2, 6), GridPoint(2, 7), GridPoint(2, 8), GridPoint(2, 9), GridPoint(2, 10), GridPoint(2, 11), GridPoint(2, 12), GridPoint(2, 13)],
            [GridPoint(14, 5), GridPoint(14, 6), GridPoint(14, 7), GridPoint(14, 8), GridPoint(14, 9), GridPoint(14, 10), GridPoint(14, 11), GridPoint(14, 12), GridPoint(14, 13)],
            [GridPoint(8, 1), GridPoint(8, 2), GridPoint(8, 3), GridPoint(8, 4), GridPoint(8, 5), GridPoint(8, 6), GridPoint(8, 7), GridPoint(8, 8), GridPoint(8, 9), GridPoint(8, 10), GridPoint(8, 11), GridPoint(8, 12), GridPoint(8, 13)],
        ],
        connectors: [
            [GridPoint(2, 4), GridPoint(3, 4), GridPoint(4, 4), GridPoint(5, 4), GridPoint(6, 4), GridPoint(7, 4), GridPoint(8, 4), GridPoint(9, 4), GridPoint(10, 4), GridPoint(11, 4), GridPoint(12, 4), GridPoint(13, 4), GridPoint(14, 4)],
            [GridPoint(2, 10), GridPoint(3, 10), GridPoint(4, 10), GridPoint(5, 10), GridPoint(6, 10), GridPoint(7, 10), GridPoint(8, 10), GridPoint(9, 10), GridPoint(10, 10), GridPoint(11, 10), GridPoint(12, 10), GridPoint(13, 10), GridPoint(14, 10)],
        ],
        vertical: [GridPoint(15, 4), GridPoint(15, 5), GridPoint(15, 6), GridPoint(15, 7), GridPoint(15, 8), GridPoint(15, 9), GridPoint(15, 10)]
    )

    public static let ringgasse = MapSource(
        id: .ringgasse,
        rows: [
            "#################",
            "##nn#############",
            "##nna..........##",
            "##.#c#w#.#c#w#.##",
            "##.#####.#####.##",
            "##.#####.#####.##",
            "##.##c##.#####.1#",
            "##.#c###+###w#.2#",
            "##.##w##.##w##.3#",
            "##.#####.#####.4#",
            "##.#####.#####.5#",
            "##.#c#w#.#c###.6#",
            "##.........b..sK#",
            "############sss##",
            "#################",
        ],
        lanes: [
            [GridPoint(2, 2), GridPoint(2, 3), GridPoint(2, 4), GridPoint(2, 5), GridPoint(2, 6), GridPoint(2, 7), GridPoint(2, 8), GridPoint(2, 9), GridPoint(2, 10), GridPoint(2, 11), GridPoint(2, 12)],
            [GridPoint(14, 2), GridPoint(14, 3), GridPoint(14, 4), GridPoint(14, 5), GridPoint(14, 6), GridPoint(14, 7), GridPoint(14, 8), GridPoint(14, 9), GridPoint(14, 10), GridPoint(14, 11), GridPoint(14, 12)],
            [GridPoint(8, 2), GridPoint(8, 3), GridPoint(8, 4), GridPoint(8, 5), GridPoint(8, 6), GridPoint(8, 7), GridPoint(8, 8), GridPoint(8, 9), GridPoint(8, 10), GridPoint(8, 11), GridPoint(8, 12)],
        ],
        connectors: [
            [GridPoint(2, 2), GridPoint(3, 2), GridPoint(4, 2), GridPoint(5, 2), GridPoint(6, 2), GridPoint(7, 2), GridPoint(8, 2), GridPoint(9, 2), GridPoint(10, 2), GridPoint(11, 2), GridPoint(12, 2), GridPoint(13, 2), GridPoint(14, 2)],
            [GridPoint(2, 12), GridPoint(3, 12), GridPoint(4, 12), GridPoint(5, 12), GridPoint(6, 12), GridPoint(7, 12), GridPoint(8, 12), GridPoint(9, 12), GridPoint(10, 12), GridPoint(11, 12), GridPoint(12, 12), GridPoint(13, 12), GridPoint(14, 12)],
        ],
        vertical: [GridPoint(15, 6), GridPoint(15, 7), GridPoint(15, 8), GridPoint(15, 9), GridPoint(15, 10), GridPoint(15, 11), GridPoint(15, 12)]
    )

    public static let turmwerk = MapSource(
        id: .turmwerk,
        rows: [
            "#################",
            "###nn############",
            "##nn###.###.#####",
            "###.#c#.#w#..1###",
            "###..a......#2###",
            "###.###.###m#3###",
            "###.#w#+#c#.#4###",
            "###.###.###m#5###",
            "###.#c#.#w#.#6###",
            "###......b..#K###",
            "###.###.###.#####",
            "###.#w#.#c#.#####",
            "###########ss####",
            "##########ss#####",
            "#################",
        ],
        lanes: [
            [GridPoint(3, 2), GridPoint(3, 3), GridPoint(3, 4), GridPoint(3, 5), GridPoint(3, 6), GridPoint(3, 7), GridPoint(3, 8), GridPoint(3, 9), GridPoint(3, 10), GridPoint(3, 11)],
            [GridPoint(7, 2), GridPoint(7, 3), GridPoint(7, 4), GridPoint(7, 5), GridPoint(7, 6), GridPoint(7, 7), GridPoint(7, 8), GridPoint(7, 9), GridPoint(7, 10), GridPoint(7, 11)],
            [GridPoint(11, 2), GridPoint(11, 3), GridPoint(11, 4), GridPoint(11, 5), GridPoint(11, 6), GridPoint(11, 7), GridPoint(11, 8), GridPoint(11, 9), GridPoint(11, 10), GridPoint(11, 11)],
        ],
        connectors: [
            [GridPoint(3, 4), GridPoint(4, 4), GridPoint(5, 4), GridPoint(6, 4), GridPoint(7, 4), GridPoint(8, 4), GridPoint(9, 4), GridPoint(10, 4), GridPoint(11, 4)],
            [GridPoint(3, 9), GridPoint(4, 9), GridPoint(5, 9), GridPoint(6, 9), GridPoint(7, 9), GridPoint(8, 9), GridPoint(9, 9), GridPoint(10, 9), GridPoint(11, 9)],
        ],
        vertical: [GridPoint(13, 3), GridPoint(13, 4), GridPoint(13, 5), GridPoint(13, 6), GridPoint(13, 7), GridPoint(13, 8), GridPoint(13, 9)]
    )

    public static let kernhof = MapSource(
        id: .kernhof,
        rows: [
            "#################",
            "##nnn###.###.####",
            "###n####.###.####",
            "###.#c##.#w#.####",
            "###.####.###.####",
            "###.####.###.####",
            "###..a........1##",
            "######.+..####2##",
            "###.......b..#3##",
            "###.########.#4##",
            "###.#w######.#5##",
            "###.######c#.#6##",
            "###.########s#K##",
            "###.#######sss###",
            "#################",
        ],
        lanes: [
            [GridPoint(3, 1), GridPoint(3, 2), GridPoint(3, 3), GridPoint(3, 4), GridPoint(3, 5), GridPoint(3, 6), GridPoint(4, 6), GridPoint(5, 6), GridPoint(6, 6), GridPoint(6, 7), GridPoint(6, 8), GridPoint(5, 8), GridPoint(4, 8), GridPoint(3, 8), GridPoint(3, 9), GridPoint(3, 10), GridPoint(3, 11), GridPoint(3, 12), GridPoint(3, 13)],
            [GridPoint(8, 1), GridPoint(8, 2), GridPoint(8, 3), GridPoint(8, 4), GridPoint(8, 5), GridPoint(8, 6), GridPoint(8, 7), GridPoint(8, 8)],
            [GridPoint(12, 1), GridPoint(12, 2), GridPoint(12, 3), GridPoint(12, 4), GridPoint(12, 5), GridPoint(12, 6), GridPoint(11, 6), GridPoint(10, 6), GridPoint(9, 6), GridPoint(9, 7), GridPoint(9, 8), GridPoint(10, 8), GridPoint(11, 8), GridPoint(12, 8), GridPoint(12, 9), GridPoint(12, 10), GridPoint(12, 11), GridPoint(12, 12), GridPoint(12, 13)],
        ],
        connectors: [
            [GridPoint(3, 6), GridPoint(4, 6), GridPoint(5, 6), GridPoint(6, 6), GridPoint(7, 6), GridPoint(8, 6), GridPoint(9, 6), GridPoint(10, 6), GridPoint(11, 6), GridPoint(12, 6)],
            [GridPoint(3, 8), GridPoint(4, 8), GridPoint(5, 8), GridPoint(6, 8), GridPoint(7, 8), GridPoint(8, 8), GridPoint(9, 8), GridPoint(10, 8), GridPoint(11, 8), GridPoint(12, 8)],
        ],
        vertical: [GridPoint(14, 6), GridPoint(14, 7), GridPoint(14, 8), GridPoint(14, 9), GridPoint(14, 10), GridPoint(14, 11), GridPoint(14, 12)]
    )

    public static let bruchhalle = MapSource(
        id: .bruchhalle,
        rows: [
            "#################",
            "##nnn#.##########",
            "###n##.##########",
            "###.##.##########",
            "###.##.....1#####",
            "###mcw.####2#####",
            "##w.##b#c##3#####",
            "###.##.####4#####",
            "###a..+####5#####",
            "###.##m##c#6#####",
            "###.w#.####K#####",
            "###.##.#c##K#####",
            "###.##s####K#####",
            "###.#sss###K#####",
            "#################",
        ],
        lanes: [
            [GridPoint(3, 1), GridPoint(3, 2), GridPoint(3, 3), GridPoint(3, 4), GridPoint(3, 5), GridPoint(3, 6), GridPoint(3, 7), GridPoint(3, 8), GridPoint(3, 9), GridPoint(3, 10), GridPoint(3, 11), GridPoint(3, 12), GridPoint(3, 13)],
            [GridPoint(6, 1), GridPoint(6, 2), GridPoint(6, 3), GridPoint(6, 4), GridPoint(6, 5), GridPoint(6, 6), GridPoint(6, 7), GridPoint(6, 8), GridPoint(6, 9), GridPoint(6, 10), GridPoint(6, 11), GridPoint(6, 12), GridPoint(6, 13)],
            [GridPoint(11, 4), GridPoint(11, 5), GridPoint(11, 6), GridPoint(11, 7), GridPoint(11, 8), GridPoint(11, 9), GridPoint(11, 10), GridPoint(11, 11), GridPoint(11, 12), GridPoint(11, 13)],
        ],
        connectors: [
            [GridPoint(3, 8), GridPoint(4, 8), GridPoint(5, 8), GridPoint(6, 8)],
            [GridPoint(6, 4), GridPoint(7, 4), GridPoint(8, 4), GridPoint(9, 4), GridPoint(10, 4), GridPoint(11, 4)],
        ],
        vertical: [GridPoint(11, 4), GridPoint(11, 5), GridPoint(11, 6), GridPoint(11, 7), GridPoint(11, 8), GridPoint(11, 9), GridPoint(11, 10)]
    )

    public static let firstgrat = MapSource(
        id: .firstgrat,
        rows: [
            "#################",
            "#######nnn#######",
            "########n########",
            "########.########",
            "##1.pat..########",
            "##2#####.########",
            "##3#cw##m#cw#####",
            "##4#####.########",
            "##5#####+.tb.####",
            "##6#####.########",
            "##K#c###.###w####",
            "########t########",
            "######s..########",
            "#####sss#########",
            "#################",
        ],
        lanes: [
            [GridPoint(4, 4), GridPoint(5, 4), GridPoint(6, 4), GridPoint(7, 4), GridPoint(8, 4)],
            [GridPoint(8, 8), GridPoint(9, 8), GridPoint(10, 8), GridPoint(11, 8), GridPoint(12, 8)],
            [GridPoint(8, 11), GridPoint(8, 12), GridPoint(7, 12), GridPoint(6, 12)],
        ],
        connectors: [
            [GridPoint(4, 4), GridPoint(5, 4), GridPoint(6, 4), GridPoint(7, 4), GridPoint(8, 4)],
            [GridPoint(8, 8), GridPoint(9, 8), GridPoint(10, 8), GridPoint(11, 8), GridPoint(12, 8)],
        ],
        vertical: [GridPoint(2, 4), GridPoint(2, 5), GridPoint(2, 6), GridPoint(2, 7), GridPoint(2, 8), GridPoint(2, 9), GridPoint(2, 10)]
    )

}
