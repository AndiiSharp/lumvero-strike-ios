import LumveroCore

enum InputBlank {
    static var idle: PlayerInput {
        PlayerInput(
            moveX: 0, moveY: 0, lookYaw: 0, lookPitch: 0,
            fire: false, ads: false, crouch: false, reload: false,
            use: false, lean: 0, slot: 0
        )
    }
}
