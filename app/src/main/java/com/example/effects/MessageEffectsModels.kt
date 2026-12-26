package com.example.effects

import androidx.compose.ui.graphics.Color

enum class MessageEffectType(
    val id: String,
    val title: String,
    val emoji: String,
    val description: String,
    val defaultDurationMs: Int,
    val primaryColor: Color,
    val secondaryColor: Color,
    val accentColor: Color
) {
    ROCKET_LAUNCH(
        id = "rocket_launch",
        title = "Rocket Launch",
        emoji = "🚀",
        description = "Message launches upward with fiery exhaust and billowing smoke trail",
        defaultDurationMs = 1250,
        primaryColor = Color(0xFFFF6B2B),
        secondaryColor = Color(0xFFFFC107),
        accentColor = Color(0xFFE0E7FF)
    ),
    BOMB_EXPLOSION(
        id = "bomb_explosion",
        title = "Bomb Explosion",
        emoji = "💣",
        description = "Explosive shockwave blast with fireball and flying debris",
        defaultDurationMs = 1050,
        primaryColor = Color(0xFFFF3D00),
        secondaryColor = Color(0xFFFFAB00),
        accentColor = Color(0xFF424242)
    ),
    FIREWORKS(
        id = "fireworks",
        title = "Fireworks",
        emoji = "🎆",
        description = "Festive bursting fireworks with multicolored trailing sparks",
        defaultDurationMs = 1450,
        primaryColor = Color(0xFFFF4081),
        secondaryColor = Color(0xFF00E5FF),
        accentColor = Color(0xFFFFD740)
    ),
    FIRE_BLAST(
        id = "fire_blast",
        title = "Fire Blast",
        emoji = "🔥",
        description = "Roaring wave of glowing flames and rising embers",
        defaultDurationMs = 1150,
        primaryColor = Color(0xFFFF5722),
        secondaryColor = Color(0xFFFFC400),
        accentColor = Color(0xFFD50000)
    ),
    THUNDER_LIGHTNING(
        id = "thunder_lightning",
        title = "Thunder Lightning",
        emoji = "⚡",
        description = "Jagged electric lightning bolts flash with crackling sparks",
        defaultDurationMs = 850,
        primaryColor = Color(0xFF00E5FF),
        secondaryColor = Color(0xFFFFFF8D),
        accentColor = Color(0xFF536DFE)
    ),
    MAGIC_EFFECT(
        id = "magic_effect",
        title = "Magic Effect",
        emoji = "✨",
        description = "Shimmering starlight sparkles and glowing magical aura",
        defaultDurationMs = 1250,
        primaryColor = Color(0xFFA855F7),
        secondaryColor = Color(0xFFFFD54F),
        accentColor = Color(0xFFEC4899)
    ),
    HEART_EXPLOSION(
        id = "heart_explosion",
        title = "Heart Explosion",
        emoji = "❤️",
        description = "Burst of floating glowing hearts spreading across the screen",
        defaultDurationMs = 1350,
        primaryColor = Color(0xFFFF1744),
        secondaryColor = Color(0xFFFF80AB),
        accentColor = Color(0xFFE040FB)
    ),
    PARTY_BLAST(
        id = "party_blast",
        title = "Party Blast",
        emoji = "🎉",
        description = "Vibrant fluttering confetti and celebration streamers",
        defaultDurationMs = 1450,
        primaryColor = Color(0xFFFF4081),
        secondaryColor = Color(0xFF00E676),
        accentColor = Color(0xFFFFEA00)
    ),
    METEOR_EFFECT(
        id = "meteor_effect",
        title = "Meteor Effect",
        emoji = "☄️",
        description = "Blazing meteor streaks diagonally with a fiery comet tail",
        defaultDurationMs = 1100,
        primaryColor = Color(0xFFFF6D00),
        secondaryColor = Color(0xFFFFE57F),
        accentColor = Color(0xFFBF360C)
    ),
    LASER_EFFECT(
        id = "laser_effect",
        title = "Laser Effect",
        emoji = "💥",
        description = "High-energy sweeping laser beam with glowing impact sparks",
        defaultDurationMs = 850,
        primaryColor = Color(0xFFFF1744),
        secondaryColor = Color(0xFF00E5FF),
        accentColor = Color(0xFFFFFFFF)
    ),
    SMOKE_EFFECT(
        id = "smoke_effect",
        title = "Smoke Effect",
        emoji = "💨",
        description = "Soft billowing smoke clouds part smoothly to reveal the message",
        defaultDurationMs = 1200,
        primaryColor = Color(0xFF90A4AE),
        secondaryColor = Color(0xFFCFD8DC),
        accentColor = Color(0xFF546E7A)
    ),
    NINJA_EFFECT(
        id = "ninja_effect",
        title = "Ninja Effect",
        emoji = "🥷",
        description = "Swift blade slash arc with dark smoke vanish and gleam",
        defaultDurationMs = 850,
        primaryColor = Color(0xFF37474F),
        secondaryColor = Color(0xFF00E5FF),
        accentColor = Color(0xFFECEFF1)
    ),
    PORTAL_EFFECT(
        id = "portal_effect",
        title = "Portal Effect",
        emoji = "🌀",
        description = "Swirling dimensional vortex rings open and release the message",
        defaultDurationMs = 1250,
        primaryColor = Color(0xFF7C4DFF),
        secondaryColor = Color(0xFF00E5FF),
        accentColor = Color(0xFFFF4081)
    ),
    ICE_EFFECT(
        id = "ice_effect",
        title = "Ice Effect",
        emoji = "❄️",
        description = "Crystallizing frost shards and gently drifting snowflakes",
        defaultDurationMs = 1250,
        primaryColor = Color(0xFF40C4FF),
        secondaryColor = Color(0xFFE1F5FE),
        accentColor = Color(0xFF0288D1)
    ),
    WATER_SPLASH(
        id = "water_splash",
        title = "Water Splash",
        emoji = "💧",
        description = "Bursting water droplets with expanding ripple rings",
        defaultDurationMs = 1150,
        primaryColor = Color(0xFF00B0FF),
        secondaryColor = Color(0xFF80D8FF),
        accentColor = Color(0xFFE0F7FA)
    ),
    GHOST_EFFECT(
        id = "ghost_effect",
        title = "Ghost Effect",
        emoji = "👻",
        description = "Ethereal mist wisps and floating glowing spectral orbs",
        defaultDurationMs = 1350,
        primaryColor = Color(0xFFB388FF),
        secondaryColor = Color(0xFFE8EAF6),
        accentColor = Color(0xFF64FFDA)
    ),
    GALAXY_EFFECT(
        id = "galaxy_effect",
        title = "Galaxy Effect",
        emoji = "🌌",
        description = "Spinning spiral galaxy arms filled with twinkling stardust",
        defaultDurationMs = 1450,
        primaryColor = Color(0xFF651FFF),
        secondaryColor = Color(0xFF18FFFF),
        accentColor = Color(0xFFFF4081)
    ),
    SUPER_PUNCH(
        id = "super_punch",
        title = "Super Punch",
        emoji = "👊",
        description = "Comic-style kinetic punch shockwave with impact burst lines",
        defaultDurationMs = 800,
        primaryColor = Color(0xFFFFC400),
        secondaryColor = Color(0xFFFF3D00),
        accentColor = Color(0xFFFFFFFF)
    );

    companion object {
        fun fromId(id: String?): MessageEffectType? =
            entries.firstOrNull { it.id == id }

        fun fromIdOrDefault(id: String?): MessageEffectType =
            fromId(id) ?: ROCKET_LAUNCH
    }
}

enum class MessageEffectSpeed(
    val raw: String,
    val title: String,
    val factor: Float
) {
    SLOW("slow", "Slow", 1.38f),
    NORMAL("normal", "Normal", 1.0f),
    FAST("fast", "Fast", 0.68f);

    companion object {
        fun fromRaw(raw: String?): MessageEffectSpeed =
            entries.firstOrNull { it.raw == raw } ?: NORMAL
    }
}

data class MessageEffectConfig(
    val enabled: Boolean = true,
    val sentEffect: MessageEffectType = MessageEffectType.ROCKET_LAUNCH,
    val receivedEffect: MessageEffectType = MessageEffectType.ROCKET_LAUNCH,
    val speed: MessageEffectSpeed = MessageEffectSpeed.NORMAL,
    /** 0 = automatic per-effect duration; otherwise clamped to 100..2000ms. */
    val durationOverrideMs: Int = 0,
    val soundEnabled: Boolean = true,
    val soundVolume: Float = 0.75f,
    val reduceMotion: Boolean = false
) {
    fun resolveDurationMs(effect: MessageEffectType): Int {
        val base = if (durationOverrideMs in 100..2000) {
            durationOverrideMs
        } else {
            effect.defaultDurationMs
        }
        val scaled = (base * speed.factor).toInt()
        return scaled.coerceIn(100, 2000)
    }
}

/**
 * Compact, backward-compatible prefix codec stored inside `ChatMessage.text`
 * so Sender & Receiver both see the exact same Message Effect in real time
 * with ZERO Firestore schema or security rule changes.
 *
 * Format: `MFX1:<effect_id>|<actual_text>`
 * If text is malformed or decoding fails, returns the original text untouched.
 */
object MessageEffectCodec {
    const val PREFIX = "MFX1:"
    private const val MAX_ENCODED_LEN = 1995

    fun encode(effect: MessageEffectType, plainOrEncodedText: String): String {
        val clean = plainOrEncodedText
        if (clean.isBlank()) return clean
        // Don't double-wrap if already prefixed
        if (clean.startsWith(PREFIX)) return clean
        val wrapped = "$PREFIX${effect.id}|$clean"
        return if (wrapped.length <= MAX_ENCODED_LEN) wrapped else clean
    }

    fun decode(raw: String): Pair<MessageEffectType?, String> {
        if (!raw.startsWith(PREFIX)) return null to raw
        val body = raw.removePrefix(PREFIX)
        val sep = body.indexOf('|')
        if (sep <= 0 || sep >= body.length - 1) return null to raw
        val id = body.substring(0, sep).trim()
        val inner = body.substring(sep + 1)
        val effect = MessageEffectType.fromId(id)
        return effect to inner
    }

    fun stripPrefix(raw: String): String = decode(raw).second
}
