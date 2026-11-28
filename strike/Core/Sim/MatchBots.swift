import Foundation

extension MatchSim {
    mutating func applyBot(_ index: Int) {
        let tier = DifficultyTable.tier(config.tier)
        let sense = buildSense(index, tier)
        if sense.visibleEnemy && actors[index].memory == 0 {
            actors[index].reaction = tier.reaction
        }
        actors[index].memory = sense.visibleEnemy ? Tuning.recoilIdle : max(0, actors[index].memory - 1)
        let decision = BotBrain.decide(sense, tier: tier, rng: &rng)
        let dx = decision.aimX - actors[index].x
        let dy = decision.aimY - actors[index].y
        var yaw = Trig.atan2(y: dy, x: dx)
        if decision.state == .engage || (tier.preaim && sense.corner) {
            yaw = Angle(wrapping: yaw + BotBrain.aimError(tier: tier, rng: &rng)).raw
        }
        let gap = Angle(wrapping: actors[index].yaw).delta(toward: Angle(wrapping: yaw))
        actors[index].yaw = Angle(wrapping: actors[index].yaw + clampInt(gap, -Tuning.botTurn, Tuning.botTurn)).raw
        if decision.move {
            let wish = Motion.wish(
                yaw: actors[index].yaw, stickX: 0, stickY: Tuning.stickFull, speed: Tuning.sprintPerTick
            )
            slide(index, wishX: wish.0, wishY: wish.1)
        }
        if decision.reload { beginReload(index) }
        if decision.fire {
            if actors[index].reaction > 0 {
                actors[index].reaction -= 1
            } else if actors[index].pause > 0 {
                actors[index].pause -= 1
            } else {
                fire(index, botError: 0)
                actors[index].burst += 1
                if actors[index].burst >= tier.burst {
                    actors[index].burst = 0
                    actors[index].pause = tier.burst * Tuning.burstPauseFactor
                }
            }
        }
        if decision.use { use(index) }
        refreshPath(index, goal: sense.visibleEnemy ? nearestWaypoint(toX: sense.enemyX, y: sense.enemyY) : map.center)
    }

    func buildSense(_ index: Int, _ tier: Tier) -> Sense {
        var sense = Sense()
        sense.health = actors[index].health
        sense.ammo = actors[index].mag[actors[index].slot]
        sense.mag = max(WeaponTable.stats(actors[index].weapons[actors[index].slot]).mag, 1)
        sense.recent = actors[index].memory > 0
        sense.attacker = attackersNord == (actors[index].team == .nordlicht)
        sense.bombDown = bombPlanted
        sense.homeX = map.waypoints[map.spawnsNord.first ?? 0].x
        sense.homeY = map.waypoints[map.spawnsNord.first ?? 0].y
        if let enemy = nearestHostile(index) {
            sense.enemyX = actors[enemy].x
            sense.enemyY = actors[enemy].y
            sense.enemyZ = actors[enemy].feet + Tuning.standEye / 2
            let dx = sense.enemyX - actors[index].x
            let dy = sense.enemyY - actors[index].y
            sense.enemyDist = isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy))
            sense.enemyClose = sense.enemyDist < Tuning.closeEnemy
            let yaw = Trig.atan2(y: dy, x: dx)
            let gap = abs(Angle(wrapping: actors[index].yaw).delta(toward: Angle(wrapping: yaw)))
            let seen = actors[index].flash == 0 && gap <= Tuning.visionHalf && lineOpen(index, enemy)
            sense.visibleEnemy = seen
            if seen { actorsNote(index, x: sense.enemyX, y: sense.enemyY) }
        }
        sense.lastSeen(actors[index].lastX, actors[index].lastY)
        if !sense.visibleEnemy {
            for noise in noises {
                let dx = noise.x - actors[index].x
                let dy = noise.y - actors[index].y
                let dist = isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy))
                if dist <= tier.hearing {
                    sense.heard = true
                    sense.goalX = noise.x
                    sense.goalY = noise.y
                }
            }
        }
        sense.atSite = atSite(index)
        if let next = actors[index].path.first, map.waypoints.indices.contains(next) {
            sense.goalX = map.waypoints[next].x
            sense.goalY = map.waypoints[next].y
            sense.nextX = sense.goalX
            sense.nextY = sense.goalY
            sense.corner = map.waypoints[next].neighbors.count != 2
        } else if map.waypoints.indices.contains(map.center) {
            sense.goalX = map.waypoints[map.center].x
            sense.goalY = map.waypoints[map.center].y
        }
        if let flank = flankPoint(index) {
            sense.flankReady = true
            sense.flankX = flank.0
            sense.flankY = flank.1
        }
        return sense
    }

    func nearestHostile(_ index: Int) -> Int? {
        var best: Int?
        var bestD = Int.max
        for other in actors.indices where hostile(index, other) {
            let dx = Int(actors[index].x - actors[other].x)
            let dy = Int(actors[index].y - actors[other].y)
            let dist = dx * dx + dy * dy
            if dist < bestD { bestD = dist; best = other }
        }
        return best
    }

    func lineOpen(_ from: Int, _ to: Int) -> Bool {
        let yaw = Trig.atan2(y: actors[to].y - actors[from].y, x: actors[to].x - actors[from].x)
        let hit = Hitscan.trace(
            map: map, actors: actors, from: from, yaw: yaw, pitch: 0,
            range: 80000, openDoors: openDoors, hostile: { $0 == to }
        )
        return hit?.actor == to
    }

    func actorsNote(_ index: Int, x: Int32, y: Int32) {
        // Sense is a value. The caller copies last seen after return via this unused hook.
        _ = (index, x, y)
    }

    func atSite(_ index: Int) -> Bool {
        for site in map.sites where map.waypoints.indices.contains(site) {
            let point = map.waypoints[site]
            let dx = actors[index].x - point.x
            let dy = actors[index].y - point.y
            if isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy)) <= Tuning.siteRadius { return true }
        }
        if bombPlanted {
            let dx = actors[index].x - bombX
            let dy = actors[index].y - bombY
            if isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy)) <= Tuning.siteRadius { return true }
        }
        return false
    }

    mutating func refreshPath(_ index: Int, goal: Int) {
        actors[index].pathAge += 1
        guard actors[index].path.isEmpty || actors[index].pathAge > 15 else { return }
        let start = nearestWaypoint(index)
        actors[index].path = AStar.path(waypoints: map.waypoints, from: start, to: goal, allows: { _ in true })
        actors[index].pathAge = 0
    }

    func nearestWaypoint(_ index: Int) -> Int {
        nearestWaypoint(toX: actors[index].x, y: actors[index].y)
    }

    func nearestWaypoint(toX x: Int32, y: Int32) -> Int {
        var best = 0
        var bestD = Int.max
        for wp in map.waypoints.indices {
            let dx = Int(x - map.waypoints[wp].x)
            let dy = Int(y - map.waypoints[wp].y)
            let dist = dx * dx + dy * dy
            if dist < bestD { bestD = dist; best = wp }
        }
        return best
    }

    func flankPoint(_ index: Int) -> (Int32, Int32)? {
        let here = nearestWaypoint(index)
        guard map.waypoints.indices.contains(here) else { return nil }
        let skip = actors[index].path.first
        for next in map.waypoints[here].neighbors where next != skip {
            return (map.waypoints[next].x, map.waypoints[next].y)
        }
        return nil
    }

    mutating func stepHorde(_ index: Int) {
        guard let kind = actors[index].horde else { return }
        guard let target = nearestHostile(index) else { return }
        let goal = nearestWaypoint(target)
        refreshPath(index, goal: goal)
        if let next = actors[index].path.first, let bar = barricades.firstIndex(where: { $0.waypoint == next && $0.hp > 0 }) {
            barricades[bar].hp -= Tuning.hordeMelee
            return
        }
        let dx = actors[target].x - actors[index].x
        let dy = actors[target].y - actors[index].y
        let dist = isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy))
        if dist <= Tuning.hordeReach {
            actors[target].health -= Tuning.hordeMelee
            actors[target].hurt = true
            if actors[target].health <= 0 { kill(index, target) }
            return
        }
        let yaw = Trig.atan2(y: dy, x: dx)
        actors[index].yaw = yaw
        let wish = Motion.wish(yaw: yaw, stickX: 0, stickY: Tuning.stickFull, speed: HordeTable.speed(kind))
        slide(index, wishX: wish.0, wishY: wish.1)
    }

    mutating func pumpHorde() {
        let alive = actors.filter { $0.alive && $0.horde != nil }.count
        guard alive < Tuning.hordeCap, !queue.isEmpty else { return }
        let kind = queue.removeFirst()
        let defenders = actors.indices.filter { actors[$0].alive && actors[$0].horde == nil }.map { nearestWaypoint($0) }
        let occupied = Set(actors.filter(\.alive).compactMap { map.cell(atX: $0.x, y: $0.y) })
        let spots = HordeSpawn.choose(
            map: map, defenderWaypoints: defenders, occupied: occupied, count: 1, rng: &rng
        )
        guard let spot = spots.first else { return }
        let point = map.waypoints[spot]
        var actor = blank(team: .suedwall, human: false, x: point.x, y: point.y, feet: point.z)
        actor.horde = kind
        actor.health = HordeTable.scaledHp(kind, wave: wave)
        actor.armor = 0
        actors.append(actor)
    }

    func connectorBarricades() -> [Barricade] {
        map.connectors.compactMap { line in
            guard let mid = line.dropFirst().first ?? line.first else { return nil }
            let cell = mid.row * map.width + mid.col
            let wp = map.cellWaypoint[cell]
            guard wp >= 0 else { return nil }
            return Barricade(cell: cell, waypoint: wp, hp: Tuning.barricadeHp)
        }
    }

    func nearestBarricade(_ index: Int) -> Int? {
        var best: Int?
        var bestD = Int.max
        for (offset, bar) in barricades.enumerated() where map.waypoints.indices.contains(bar.waypoint) {
            let point = map.waypoints[bar.waypoint]
            let dx = Int(actors[index].x - point.x)
            let dy = Int(actors[index].y - point.y)
            let dist = dx * dx + dy * dy
            if dist < bestD && dist < 2_000 * 2_000 { bestD = dist; best = offset }
        }
        return best
    }

    mutating func resolveObjective() {
        if config.mode == .objekt { tickBomb() }
        if config.mode == .schwarm { tickSchwarm() }
    }

    mutating func tickBomb() {
        for index in actors.indices {
            let attacking = attackersNord == (actors[index].team == .nordlicht)
            let on = atSite(index) && actors[index].alive && !actors[index].hurt
            if actors[index].using && on {
                actors[index].plant += 1
            } else {
                actors[index].plant = 0
            }
            if !bombPlanted && attacking && actors[index].plant >= Tuning.plantTicks {
                bombPlanted = true
                bombFuse = Tuning.fuseTicks
                bombX = actors[index].x
                bombY = actors[index].y
                actors[index].plant = 0
                events.append(.callout(index, .planted))
            }
            if bombPlanted && !attacking && actors[index].plant >= Tuning.defuseTicks {
                bombPlanted = false
                bombFuse = 0
                events.append(.callout(index, .defusing))
                finishRound(winner: actors[index].team)
            }
        }
        if bombPlanted {
            bombFuse -= 1
            if bombFuse <= 0 {
                finishRound(winner: attackersNord ? .nordlicht : .suedwall)
            }
        }
        let nordAlive = actors.contains { $0.alive && $0.team == .nordlicht && $0.horde == nil }
        let sudAlive = actors.contains { $0.alive && $0.team == .suedwall && $0.horde == nil }
        if !nordAlive { finishRound(winner: .suedwall) }
        if !sudAlive { finishRound(winner: .nordlicht) }
    }

    mutating func tickSchwarm() {
        let defenders = actors.contains { $0.alive && $0.horde == nil }
        if !defenders {
            hordeWin = true
            events.append(.hordeWon)
            phase = .resolve
            phaseTick = 0
            ended = true
            return
        }
        let hordeAlive = actors.contains { $0.alive && $0.horde != nil }
        if queue.isEmpty && !hordeAlive {
            events.append(.waveCleared(wave))
            if wave >= Tuning.schwarmWaves {
                defendersWin = true
                phase = .resolve
                phaseTick = 0
                ended = true
            } else {
                phase = .intermission
                phaseTick = 0
            }
        }
    }

    mutating func beginWave(_ number: Int) {
        wave = number
        queue = HordeTable.kinds(wave: number)
        phase = .live
        phaseTick = 0
        for index in barricades.indices { barricades[index].hp = Tuning.barricadeHp }
    }
}

private extension Sense {
    mutating func lastSeen(_ x: Int32, _ y: Int32) {
        if !visibleEnemy && !heard {
            goalX = x
            goalY = y
        }
    }
}
