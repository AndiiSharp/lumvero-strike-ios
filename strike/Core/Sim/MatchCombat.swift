import Foundation

extension MatchSim {
    mutating func sustainChannels() {
        for index in actors.indices {
            if actors[index].hurt { actors[index].bandage = 0; actors[index].plant = 0 }
            if actors[index].bandage > 0 {
                actors[index].bandage -= 1
                if actors[index].bandage == 0 && !actors[index].bandageUsed {
                    actors[index].health = min(Tuning.healthStart, actors[index].health + Tuning.bandageHeal)
                    actors[index].bandageUsed = true
                }
            }
            if actors[index].reload > 0 {
                actors[index].reload -= 1
                if actors[index].reload == 0 { finishReload(index) }
            }
            actors[index].recoil.recover(WeaponTable.stats(actors[index].weapons[actors[index].slot]))
        }
    }

    mutating func finishReload(_ index: Int) {
        let slot = actors[index].slot
        let stats = WeaponTable.stats(actors[index].weapons[slot])
        let need = stats.mag - actors[index].mag[slot]
        let take = min(need, actors[index].reserve[slot])
        actors[index].mag[slot] += take
        actors[index].reserve[slot] -= take
        events.append(.reloadDone(index))
    }

    mutating func beginReload(_ index: Int) {
        let slot = actors[index].slot
        let stats = WeaponTable.stats(actors[index].weapons[slot])
        guard stats.mag > 0, actors[index].reload == 0 else { return }
        guard actors[index].mag[slot] < stats.mag, actors[index].reserve[slot] > 0 else { return }
        actors[index].reload = stats.shell > 0 ? stats.shell : stats.reload
    }

    mutating func fire(_ index: Int, botError: Int32) {
        guard actors[index].cooldown == 0, actors[index].reload == 0, actors[index].alive else { return }
        let slot = actors[index].slot
        let stats = WeaponTable.stats(actors[index].weapons[slot])
        if stats.projectile {
            throwGrenade(index, stats)
            return
        }
        if stats.mag > 0 && actors[index].mag[slot] <= 0 {
            beginReload(index)
            return
        }
        let pellets = max(stats.pellets, 1)
        for _ in 0..<pellets {
            var yaw = actors[index].yaw + actors[index].recoil.yaw + botError
            let pitch = actors[index].pitch + actors[index].recoil.pitch
            let cone = actors[index].ads > stats.adsTicks / 2 ? stats.adsSpread : stats.hipSpread
            if cone > 0 {
                yaw += Int32(rng.below(Int(cone) + 1)) - cone / 2
            }
            guard let hit = Hitscan.trace(
                map: map, actors: actors, from: index, yaw: yaw, pitch: pitch,
                range: max(stats.range, Tuning.knifeRange), openDoors: openDoors,
                hostile: { hostile(index, $0) }
            ) else { continue }
            guard let victim = hit.actor else { continue }
            var armor = actors[victim].armor
            let raw = DamageModel.falloff(stats.damage, distance: hit.distance, weapon: stats)
            let front = DamageModel.front(
                yaw: actors[victim].yaw,
                shotX: actors[victim].x - actors[index].x,
                shotY: actors[victim].y - actors[index].y
            )
            let amount = DamageModel.dealt(raw: raw, zone: hit.zone, front: front, armor: &armor)
            actors[victim].armor = armor
            actors[victim].health -= amount
            actors[victim].hurt = true
            events.append(.hit(index, victim, amount, hit.zone == .head))
            if actors[index].human && hit.zone != .torso {
                tutorial.note(yawDelta: 0, onPad: false, hit: true, lean: actors[index].lean)
            } else if actors[index].human {
                tutorial.note(yawDelta: 0, onPad: false, hit: true, lean: actors[index].lean)
            }
            if actors[victim].health <= 0 { kill(index, victim) }
        }
        actors[index].recoil.fired(stats)
        actors[index].cooldown = stats.interval
        if stats.mag > 0 { actors[index].mag[slot] -= 1 }
        nextNoises.append(Noise(x: actors[index].x, y: actors[index].y, radius: stats.noise))
        events.append(.fired(index))
    }

    mutating func kill(_ killer: Int, _ victim: Int) {
        guard actors[victim].alive else { return }
        actors[victim].alive = false
        actors[victim].health = 0
        actors[killer].kills += 1
        if actors[killer].team == .nordlicht { roundNord += 1 } else { roundSud += 1 }
        events.append(.killed(killer, victim))
        let respawn = config.mode == .gefecht || config.mode == .deathmatch || actors[victim].dummy
        if respawn { actors[victim].respawn = Tuning.respawnTicks }
        if config.mode == .gefecht && (roundNord >= Tuning.tdmEarlyKills || roundSud >= Tuning.tdmEarlyKills) {
            finishRound(winner: roundWinner())
        }
    }

    mutating func use(_ index: Int) {
        actors[index].using = true
        if let door = adjacentDoor(index) {
            openDoors.insert(door)
            doorLeft[door] = Tuning.doorTicks
            return
        }
        if config.mode == .schwarm, let bar = nearestBarricade(index) {
            barricades[bar].hp = min(Tuning.barricadeHp, barricades[bar].hp + Tuning.barricadeRepair)
            return
        }
        guard !actors[index].bandageUsed, actors[index].health < Tuning.healthStart else { return }
        actors[index].bandage = Tuning.bandageTicks
    }

    func adjacentDoor(_ index: Int) -> Int? {
        guard let cell = map.cell(atX: actors[index].x, y: actors[index].y) else { return nil }
        let col = cell % map.width
        let row = cell / map.width
        for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1), (0, 0)] {
            let nx = col + dx
            let ny = row + dy
            guard nx >= 0, ny >= 0, nx < map.width, ny < map.height else { continue }
            let next = ny * map.width + nx
            if map.cells[next].door && !openDoors.contains(next) { return next }
        }
        return nil
    }

    mutating func throwGrenade(_ index: Int, _ stats: WeaponStats) {
        let slot = actors[index].slot
        guard actors[index].mag[slot] > 0 else { return }
        actors[index].mag[slot] -= 1
        let yaw = actors[index].yaw
        let speed = Tuning.mmPerTick(Tuning.throwMmPerSec)
        grenades.append(Flying(
            x: actors[index].x, y: actors[index].y,
            z: actors[index].feet + Tuning.standEye,
            vx: Trig.cos(yaw) * speed / Trig.scale,
            vy: Trig.sin(yaw) * speed / Trig.scale,
            vz: Tuning.mmPerTick(Tuning.throwUp),
            fuse: stats.fuse, kind: stats.klass, owner: index, grav: 0
        ))
        events.append(.threw(index))
    }

    mutating func flyGrenades() {
        var kept: [Flying] = []
        for var grenade in grenades {
            grenade.grav += Tuning.gravity
            grenade.vz -= grenade.grav / (Tuning.tickHz * Tuning.tickHz)
            grenade.x += grenade.vx
            grenade.y += grenade.vy
            grenade.z += grenade.vz
            grenade.fuse -= 1
            if grenade.fuse <= 0 {
                explode(grenade)
            } else {
                kept.append(grenade)
            }
        }
        grenades = kept
    }

    mutating func explode(_ grenade: Flying) {
        let stats = WeaponTable.all.first { $0.klass == grenade.kind } ?? WeaponTable.stats(.wurfkern)
        for index in actors.indices where actors[index].alive && hostile(grenade.owner, index) {
            let dx = actors[index].x - grenade.x
            let dy = actors[index].y - grenade.y
            let dist = isqrt(Int64(dx) * Int64(dx) + Int64(dy) * Int64(dy))
            guard dist <= stats.blast else { continue }
            if grenade.kind == .frag {
                let span = max(Int(stats.blast), 1)
                let drop = stats.damage - stats.edge
                let amount = stats.damage - drop * Int(dist) / span
                actors[index].health -= amount
                actors[index].hurt = true
                if actors[index].health <= 0 { kill(grenade.owner, index) }
            } else if grenade.kind == .flash {
                actors[index].flash = Tuning.flashMax * Int(stats.blast - dist) / max(Int(stats.blast), 1)
            }
        }
    }
}
