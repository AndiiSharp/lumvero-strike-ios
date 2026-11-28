import Foundation

extension MatchSim {
    mutating func spawnRoster() {
        let nord = map.spawnsNord
        let sud = map.spawnsSud
        guard !nord.isEmpty else { return }
        switch config.mode {
        case .scharf:
            addFighter(team: .nordlicht, human: config.human, spawn: nord[0])
            for wp in map.dummies { addDummy(wp) }
        case .schwarm:
            addFighter(team: .nordlicht, human: config.human, spawn: nord[0])
            addFighter(team: .nordlicht, human: false, spawn: nord[min(1, nord.count - 1)])
        case .deathmatch:
            for index in 0..<Tuning.dmActors {
                let pool = index.isMultiple(of: 2) ? nord : (sud.isEmpty ? nord : sud)
                addFighter(team: index < 4 ? .nordlicht : .suedwall, human: config.human && index == 0, spawn: pool[index % pool.count])
            }
        case .gefecht, .objekt:
            for index in 0..<4 {
                addFighter(team: .nordlicht, human: config.human && index == 0, spawn: nord[index % nord.count])
            }
            let other = sud.isEmpty ? nord : sud
            for index in 0..<4 {
                addFighter(team: .suedwall, human: false, spawn: other[index % other.count])
            }
        }
    }

    mutating func addFighter(team: Team, human: Bool, spawn: Int) {
        let point = map.waypoints[spawn]
        var actor = blank(team: team, human: human, x: point.x, y: point.y, feet: point.z)
        actor.weapons = [config.primary, .zunder, .kante, .wurfkern, .blitzkapsel, .nebelmarke]
        for (slot, id) in actor.weapons.enumerated() {
            let stats = WeaponTable.stats(id)
            actor.mag[slot] = stats.mag == 0 ? 1 : stats.mag
            actor.reserve[slot] = stats.reserve
        }
        actors.append(actor)
    }

    mutating func addDummy(_ spawn: Int) {
        let point = map.waypoints[spawn]
        var actor = blank(team: .suedwall, human: false, x: point.x, y: point.y, feet: point.z)
        actor.dummy = true
        actors.append(actor)
    }

    func blank(team: Team, human: Bool, x: Int32, y: Int32, feet: Int32) -> Actor {
        Actor(
            team: team, human: human, dummy: false, horde: nil, alive: true,
            x: x, y: y, feet: feet, yaw: 0, pitch: 0, velX: 0, velY: 0, lean: 0,
            crouch: false, health: Tuning.healthStart, armor: Tuning.armorStart,
            slot: 0, mag: Array(repeating: 0, count: 6), reserve: Array(repeating: 0, count: 6),
            cooldown: 0, reload: 0, ads: 0, recoil: Recoil(), bandage: 0, bandageUsed: false,
            flash: 0, respawn: 0, plant: 0, reaction: 0, burst: 0, pause: 0, memory: 0,
            lastX: x, lastY: y, kills: 0, path: [], pathAge: 0, hurt: false, using: false,
            weapons: [.leiste, .zunder, .kante, .wurfkern, .blitzkapsel, .nebelmarke]
        )
    }

    mutating func revive(_ index: Int) {
        let pool = actors[index].team == .nordlicht ? map.spawnsNord : map.spawnsSud
        guard let spawn = pool.first else { return }
        let point = map.waypoints[spawn]
        actors[index].x = point.x
        actors[index].y = point.y
        actors[index].feet = point.z
        actors[index].alive = true
        actors[index].health = Tuning.healthStart
        actors[index].armor = Tuning.armorStart
        actors[index].bandageUsed = false
        actors[index].respawn = 0
        let stats = WeaponTable.stats(actors[index].weapons[actors[index].slot])
        if stats.mag > 0 { actors[index].mag[actors[index].slot] = stats.mag }
    }

    public func hostile(_ lhs: Int, _ rhs: Int) -> Bool {
        guard lhs != rhs, actors.indices.contains(rhs), actors[rhs].alive else { return false }
        let leftHorde = actors[lhs].horde != nil
        let rightHorde = actors[rhs].horde != nil
        if leftHorde || rightHorde { return leftHorde != rightHorde }
        if config.mode == .deathmatch { return true }
        if config.mode == .scharf { return actors[rhs].dummy }
        return actors[lhs].team != actors[rhs].team
    }

    mutating func ageTimers() {
        var next: [Int: Int] = [:]
        for (cell, left) in doorLeft {
            if left > 1 { next[cell] = left - 1 } else { openDoors.remove(cell) }
        }
        doorLeft = next
        for index in actors.indices {
            if actors[index].flash > 0 { actors[index].flash -= 1 }
            if actors[index].cooldown > 0 { actors[index].cooldown -= 1 }
            if !actors[index].alive && actors[index].respawn > 0 {
                actors[index].respawn -= 1
                if actors[index].respawn == 0 { revive(index) }
            }
        }
    }

    mutating func applyHuman(_ index: Int, _ input: PlayerInput, fighting: Bool) {
        let actor = actors[index]
        actors[index].using = false
        actors[index].yaw = Angle(wrapping: actor.yaw + input.lookYaw).raw
        actors[index].pitch = clampInt(actor.pitch + input.lookPitch, -Tuning.pitchLimit, Tuning.pitchLimit)
        applyPose(index, input)
        tutorial.note(yawDelta: input.lookYaw, onPad: onPad(index), hit: false, lean: input.lean)
        guard phase != .freeze else { return }
        let speed = input.crouch ? Tuning.crouchPerTick : speedFor(index, stick: input.moveY, ads: input.ads)
        let wish = phase == .live || phase == .intermission
            ? Motion.wish(yaw: actors[index].yaw, stickX: input.moveX, stickY: input.moveY, speed: speed)
            : (Int32(0), Int32(0))
        slide(index, wishX: wish.0, wishY: wish.1)
        if input.slot >= 0 && input.slot < actors[index].weapons.count { actors[index].slot = input.slot }
        if fighting {
            if input.reload { beginReload(index) }
            if input.fire { fire(index, botError: 0) }
            if input.use { use(index) }
        }
    }

    /// [ASSUMPTION] Crouch and ADS are toggles on a two-thumb phone. Lean eases toward the commanded offset.
    mutating func applyPose(_ index: Int, _ input: PlayerInput) {
        actors[index].crouch = input.crouch
        let stats = WeaponTable.stats(actors[index].weapons[actors[index].slot])
        if input.ads {
            actors[index].ads = min(actors[index].ads + 1, max(stats.adsTicks, 1))
        } else if actors[index].ads > 0 {
            actors[index].ads -= 1
        }
        let command = clampInt(input.lean, -Tuning.stickFull, Tuning.stickFull)
        let vx = Int64(actors[index].velX)
        let vy = Int64(actors[index].velY)
        let moving = isqrt(vx * vx + vy * vy) >= Tuning.leanSpeedTick
        let target = moving ? Int32(0) : command * Tuning.leanMaxMm / Tuning.stickFull
        let step = max(Int32(1), Tuning.leanMaxMm / Int32(Tuning.leanBlendTicks))
        let next = actors[index].lean + clampInt(target - actors[index].lean, -step, step)
        guard next != actors[index].lean else { return }
        let yaw = actors[index].yaw
        let offsetX = Int32(Int64(-Trig.sin(yaw)) * Int64(next) / Int64(Trig.scale))
        let offsetY = Int32(Int64(Trig.cos(yaw)) * Int64(next) / Int64(Trig.scale))
        let shiftedX = actors[index].x + offsetX
        let shiftedY = actors[index].y + offsetY
        if Motion.blocked(map: map, x: shiftedX, y: shiftedY, openDoors: openDoors) { return }
        actors[index].lean = next
    }

    func speedFor(_ index: Int, stick: Int32, ads: Bool) -> Int32 {
        if actors[index].crouch { return Tuning.crouchPerTick }
        if abs(stick) >= Tuning.sprintStick && !ads { return Tuning.sprintPerTick }
        return Tuning.walkPerTick
    }

    mutating func slide(_ index: Int, wishX: Int32, wishY: Int32) {
        var x = actors[index].x
        var y = actors[index].y
        var feet = actors[index].feet
        var velX = actors[index].velX
        var velY = actors[index].velY
        Motion.move(
            map: map, x: &x, y: &y, feet: &feet, velX: &velX, velY: &velY,
            wishX: wishX, wishY: wishY, openDoors: openDoors
        )
        actors[index].x = x
        actors[index].y = y
        actors[index].feet = feet
        actors[index].velX = velX
        actors[index].velY = velY
    }

    func onPad(_ index: Int) -> Bool {
        guard let cell = map.cell(atX: actors[index].x, y: actors[index].y) else { return false }
        return map.pads.contains(map.cellWaypoint[cell])
    }
}
