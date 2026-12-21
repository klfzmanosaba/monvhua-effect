package com.kuilunfuzhe.monvhua.magic.vision.config

import kotlin.reflect.KMutableProperty1

data class NumericSetting(
    val bounds: IntRange,
    val field: KMutableProperty1<ModConfig, Int>,
    val factor: Int = 1
) {
    fun apply(config: ModConfig, value: String) {
        val number = value.toIntOrNull()
        require(number != null && number in bounds) { "参数必须在 $bounds 以内" }
        field.set(config, number * factor)
    }
}

/** Shared input schema for the settings UI and Brigadier commands. */
object VisionSettings {
    val numbers = mapOf(
        "pv_distance" to NumericSetting(1..100, ModConfig::playerVisionDistance),
        "pv_range_x" to NumericSetting(1..100, ModConfig::playerVisionRangeX),
        "pv_range_y" to NumericSetting(1..100, ModConfig::playerVisionRangeY),
        "pv_range_z" to NumericSetting(1..100, ModConfig::playerVisionRangeZ),
        "pv_reaction_time" to NumericSetting(1..60, ModConfig::playerVisionReactionTime),
        "pv_fail_cooldown" to NumericSetting(1..1440, ModConfig::playerVisionFailCooldown),
        "pv_success_cooldown" to NumericSetting(1..1440, ModConfig::playerVisionSuccessCooldown),
        "pv_raid_time" to NumericSetting(1..1200, ModConfig::playerVisionRaidTime),
        "pv_sneak_time" to NumericSetting(1..1200, ModConfig::playerVisionSneakTime),
        "pv_discover_time" to NumericSetting(1..1200, ModConfig::playerVisionDiscoverTime),
        "pv_third_perspective" to NumericSetting(1..32, ModConfig::playerVisionThirdPerspectiveDistance),
        "search_time" to NumericSetting(1..60, ModConfig::blockSearchTime),
        "block_cooldown" to NumericSetting(1..3600, ModConfig::blockCooldownTime),
        "block_vision_percent" to NumericSetting(0..100, ModConfig::blockVisionPercent),
        "block_vision_fail_add" to NumericSetting(0..100, ModConfig::blockVisionFailAdd),
        "l1_after_time" to NumericSetting(1..3600, ModConfig::blockL1AfterTime),
        "l1_player_interval" to NumericSetting(1..60, ModConfig::blockL1PlayerInterval),
        "l2_se1" to NumericSetting(1..3600, ModConfig::blockL2SideEffect1),
        "l3_after_time" to NumericSetting(1..3600, ModConfig::blockL3AfterTime),
        "l1_scope_x" to NumericSetting(1..100, ModConfig::blockL1ScopeX),
        "l1_scope_y" to NumericSetting(1..100, ModConfig::blockL1ScopeY),
        "l1_scope_z" to NumericSetting(1..100, ModConfig::blockL1ScopeZ),
        "l2_scope_x" to NumericSetting(1..100, ModConfig::blockL2ScopeX),
        "l2_scope_y" to NumericSetting(1..100, ModConfig::blockL2ScopeY),
        "l2_scope_z" to NumericSetting(1..100, ModConfig::blockL2ScopeZ),
        "l3_scope_x" to NumericSetting(1..100, ModConfig::blockL3ScopeX),
        "l3_scope_y" to NumericSetting(1..100, ModConfig::blockL3ScopeY),
        "l3_scope_z" to NumericSetting(1..100, ModConfig::blockL3ScopeZ),
        "item_l1_display" to NumericSetting(1..100, ModConfig::itemL1MaxDisplay),
        "item_l2_time" to NumericSetting(1..3600, ModConfig::itemL2VisionTime),
        "item_death_false" to NumericSetting(1..1440, ModConfig::itemDeathFalseTime, 60),
        "item_cooldown" to NumericSetting(1..3600, ModConfig::itemCooldownTime),
        "nbt_vision_percent" to NumericSetting(0..100, ModConfig::itemVisionPercent),
        "nbt_vision_fail_add" to NumericSetting(0..100, ModConfig::itemVisionFailAdd)
    )

    private val byPrefix = mapOf(
        "block" to VisionSchool.BLOCK,
        "nbt" to VisionSchool.ITEM,
        "pv" to VisionSchool.PLAYER
    )
    private val scoreField = Regex("(block|nbt|pv)_l([123])_(min|max|reset)")
    private val sideField = Regex("l2_se([234])_(min|max)")

    fun requireUsable(config: ModConfig) {
        numbers.values.forEach {
            val value = it.field(config)
            require(value in (it.bounds.first * it.factor)..(it.bounds.last * it.factor)) {
                "无效的幻视配置 ${it.field.name}"
            }
        }
        require(ModConfig.toJson(config).length <= 32767) { "幻视配置超出同步长度限制" }
        require(config.validateScoreboardRanges() == null) { "计分板数值范围无效" }
    }

    fun change(config: ModConfig, key: String, value: String) = with(config) {
        val number = numbers[key]
        val score = scoreField.matchEntire(key)
        val side = sideField.matchEntire(key)
        when {
            number != null -> number.apply(this, value)
            score != null -> {
                val (prefix, index, part) = score.destructured
                val band = requireNotNull(byPrefix.getValue(prefix).bands.getOrNull(index.toInt() - 1))
                when (part) {
                    "reset" -> band.set(this, "", null, null)
                    "min" -> band.minimum.set(this, decimal(value))
                    "max" -> band.maximum.set(this, decimal(value))
                }
            }
            side != null -> {
                val (index, part) = side.destructured
                val valueInSeconds = decimal(value)
                when (index + part) {
                    "2min" -> blockL2SideEffect2Min = valueInSeconds
                    "2max" -> blockL2SideEffect2Max = valueInSeconds
                    "3min" -> blockL2SideEffect3Min = valueInSeconds
                    "3max" -> blockL2SideEffect3Max = valueInSeconds
                    "4min" -> blockL2SideEffect4Min = valueInSeconds
                    "4max" -> blockL2SideEffect4Max = valueInSeconds
                }
            }
            else -> when (key) {
                "enable", "disable" -> enabled = key == "enable"
                "manosaba_enable", "manosaba_disable" -> manosabaEnabled = key == "manosaba_enable"
                "AllMember" -> mode = AccessMode.ALL_MEMBERS
                "TagMember" -> mode = AccessMode.TAG_MEMBER
                "item_cooldown_reset" -> itemCooldownTime = 5
                "block_cooldown_reset" -> blockCooldownTime = 3
                "nbt_level_one_reset" -> VisionSchool.ITEM.bands[0].set(this, "", null, null)
                "nbt_level_two_reset" -> VisionSchool.ITEM.bands[1].set(this, "", null, null)
                "item_scoreboard", "block_scoreboard", "pv_scoreboard", "pv_l1_scoreboard" -> {
                    val school = if (key == "item_scoreboard") VisionSchool.ITEM
                        else byPrefix.getValue(key.substringBefore('_'))
                    val objective = checked(value)
                    school.bands.forEach { it.objective.set(this, objective) }
                }
                "player_set_block_level" -> setLevel(this, VisionSchool.BLOCK, value)
                "player_set_item_level" -> setLevel(this, VisionSchool.ITEM, value)
                "player_set_player_vision_level" -> setLevel(this, VisionSchool.PLAYER, value)
                else -> changeTag(this, key, value)
            }
        }
        Unit
    }

    private fun setLevel(config: ModConfig, school: VisionSchool, raw: String) {
        val (player, name) = pair(raw)
        val level = VisionLevel.valueOf(name)
        require(level == VisionLevel.NONE || level in school.levels) { "幻视等级不匹配" }
        if (level == VisionLevel.NONE) school.overrides(config).remove(player)
        else school.overrides(config)[player] = level
    }

    private fun changeTag(config: ModConfig, key: String, value: String) = with(config) {
        when (key) {
            "open_tag_add" -> {
                accessTags.add(checked(value))
                tagVisionEnabled.add(value)
            }
            "open_tag_remove" -> {
                accessTags.remove(checked(value))
                tagVisionEnabled.remove(value)
                playerTags.values.forEach { it.remove(value) }
                playerTags.entries.removeIf { it.value.isEmpty() }
            }
            "tag_vision_enable", "tag_vision_disable" -> {
                require(value in accessTags) { "未注册该标签" }
                if (key == "tag_vision_enable") tagVisionEnabled.add(value) else tagVisionEnabled.remove(value)
            }
            "player_tag_add", "player_tag_remove" -> {
                val (name, tag) = pair(value)
                if (key == "player_tag_add") {
                    playerTags.getOrPut(name) { mutableSetOf() }.add(tag)
                } else {
                    playerTags[name]?.remove(tag)
                    if (playerTags[name].isNullOrEmpty()) playerTags.remove(name)
                }
            }
            "pv_tag_add" -> {
                val (tag, color) = pair(value)
                playerVisionTags[tag] = color.toInt()
            }
            "pv_tag_remove" -> {
                playerVisionTags.remove(checked(value))
                playerVisionPlayerTags.entries.removeIf { it.value == value }
            }
            "pv_player_tag_add" -> {
                val (name, tag) = pair(value)
                require(tag in playerVisionTags) { "人物幻视标签不存在" }
                playerVisionPlayerTags[name] = tag
            }
            "pv_player_tag_clear" -> playerVisionPlayerTags.remove(checked(value))
            "pv_tag_clear_all" -> {
                playerVisionTags.clear()
                playerVisionPlayerTags.clear()
            }
            "pv_player_clear_all" -> playerVisionPlayerTags.clear()
            else -> throw IllegalArgumentException("未知的幻视设置")
        }
        Unit
    }

    private fun checked(raw: String): String {
        require(raw.isNotBlank() && raw.length <= 128 && raw.none { it.isISOControl() || it == '|' }) {
            "名称或标签无效"
        }
        return raw
    }

    private fun pair(raw: String): Pair<String, String> {
        require('|' in raw) { "设置参数格式错误" }
        return checked(raw.substringBefore('|')) to checked(raw.substringAfter('|'))
    }

    fun decimal(text: String): Double? {
        if (text == "infinity") return null
        return requireNotNull(text.toDoubleOrNull()?.takeIf { it.isFinite() }) { "请输入有效数值" }
    }
}
