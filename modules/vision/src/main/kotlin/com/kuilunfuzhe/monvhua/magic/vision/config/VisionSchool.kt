package com.kuilunfuzhe.monvhua.magic.vision.config

import kotlin.reflect.KMutableProperty1

/** One binding per persisted tier. Keep legacy JSON field names without duplicating precedence rules. */
class ScoreBand(
    val level: VisionLevel,
    val objective: KMutableProperty1<ModConfig, String>,
    val minimum: KMutableProperty1<ModConfig, Double?>,
    val maximum: KMutableProperty1<ModConfig, Double?>
) {
    fun matches(config: ModConfig, value: Double): Boolean =
        value.isFinite() && value >= lower(config) && value < upper(config)

    fun lower(config: ModConfig) = minimum(config) ?: Double.NEGATIVE_INFINITY
    fun upper(config: ModConfig) = maximum(config) ?: Double.POSITIVE_INFINITY

    fun set(config: ModConfig, name: String, min: Double?, max: Double?) {
        objective.set(config, name)
        minimum.set(config, min)
        maximum.set(config, max)
    }
}

enum class VisionSchool(
    val overrides: (ModConfig) -> MutableMap<String, VisionLevel>,
    vararg val bands: ScoreBand
) {
    BLOCK(ModConfig::playerBlockLevels,
        ScoreBand(VisionLevel.BLOCK_LEVEL_1, ModConfig::blockL1Scoreboard,
            ModConfig::blockL1ScoreMin, ModConfig::blockL1ScoreMax),
        ScoreBand(VisionLevel.BLOCK_LEVEL_2, ModConfig::blockL2Scoreboard,
            ModConfig::blockL2ScoreMin, ModConfig::blockL2ScoreMax),
        ScoreBand(VisionLevel.BLOCK_LEVEL_3, ModConfig::blockL3Scoreboard,
            ModConfig::blockL3ScoreMin, ModConfig::blockL3ScoreMax)),
    ITEM(ModConfig::playerItemLevels,
        ScoreBand(VisionLevel.ITEM_LEVEL_1, ModConfig::itemL1Scoreboard,
            ModConfig::itemL1ScoreMin, ModConfig::itemL1ScoreMax),
        ScoreBand(VisionLevel.ITEM_LEVEL_2, ModConfig::itemL2Scoreboard,
            ModConfig::itemL2ScoreMin, ModConfig::itemL2ScoreMax)),
    PLAYER(ModConfig::playerPlayerLevels,
        ScoreBand(VisionLevel.PLAYER_VISION_LEVEL_1, ModConfig::playerVisionL1Scoreboard,
            ModConfig::playerVisionL1ScoreMin, ModConfig::playerVisionL1ScoreMax),
        ScoreBand(VisionLevel.PLAYER_VISION_LEVEL_2, ModConfig::playerVisionL2Scoreboard,
            ModConfig::playerVisionL2ScoreMin, ModConfig::playerVisionL2ScoreMax),
        ScoreBand(VisionLevel.PLAYER_VISION_LEVEL_3, ModConfig::playerVisionL3Scoreboard,
            ModConfig::playerVisionL3ScoreMin, ModConfig::playerVisionL3ScoreMax));

    val levels = bands.map { it.level }

    fun invalidRange(config: ModConfig): String? {
        val bad = bands.firstOrNull {
            it.minimum(config)?.isFinite() == false || it.maximum(config)?.isFinite() == false ||
                it.lower(config) >= it.upper(config)
        } ?: return null
        return "计分板范围错误，${bad.level} 下界必须小于上界"
    }

    fun overlap(config: ModConfig): String? {
        val ranges = bands.filter { it.minimum(config) != null || it.maximum(config) != null }
        for ((index, first) in ranges.withIndex()) {
            for (second in ranges.drop(index + 1)) {
                if (first.lower(config) < second.upper(config) && second.lower(config) < first.upper(config)) {
                    return "计分板范围重叠，${first.level} 与 ${second.level}"
                }
            }
        }
        return null
    }

    fun assigned(config: ModConfig, name: String, score: (String) -> Double?): VisionLevel? {
        // Legacy rule: all ranges use the first configured objective.
        val objective = bands.firstOrNull { it.objective(config).isNotEmpty() }?.objective?.invoke(config)
        val value = objective?.let(score)
        if (value != null) {
            bands.firstOrNull { it.objective(config).isNotEmpty() && it.matches(config, value) }?.let { return it.level }
        }
        return overrides(config)[name]?.takeIf { it in levels }
    }

    fun resolve(
        config: ModConfig, name: String, tags: Set<String>, score: (String) -> Double?
    ): VisionLevel {
        if (!config.enabled || name in config.excludedPlayers) return VisionLevel.NONE
        if (config.hasVisionMagicFullAccess(tags)) return levels.last()
        assigned(config, name, score)?.let { return it }
        return if (config.mode == AccessMode.ALL_MEMBERS || config.hasVisionAccess(name)) {
            levels.first()
        } else VisionLevel.NONE
    }
}
