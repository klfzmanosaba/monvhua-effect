package com.kuilunfuzhe.monvhua.magic.vision

import com.kuilunfuzhe.monvhua.magic.vision.ability.ScanAttempts
import com.kuilunfuzhe.monvhua.magic.vision.ability.ScanAttempts.Result
import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionCharge
import com.kuilunfuzhe.monvhua.magic.vision.ability.player.VisionCharge.Decision
import com.kuilunfuzhe.monvhua.magic.vision.config.AccessMode
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.UUID

class VisionRulesTest {
    private val id = UUID.randomUUID()

    @Test
    fun exclusionAndMasterSwitchPrecedeMagicTags() {
        val config = ModConfig(mode = AccessMode.TAG_MEMBER, manosabaEnabled = true)
        for (school in VisionSchool.entries) {
            fun rank() = school.resolve(config, "s", setOf("vIsiOn")) { null }
            assertEquals(school.levels.last(), rank())
            config.excludedPlayers.add("s")
            assertEquals(VisionLevel.NONE, rank())
            config.excludedPlayers.clear()
            config.enabled = false
            assertEquals(VisionLevel.NONE, rank())
            config.enabled = true
        }
    }

    @Test
    fun scoreIntervalsUseOneLegacyObjectiveAndHalfOpenBounds() {
        val config = ModConfig(mode = AccessMode.TAG_MEMBER)
        val school = VisionSchool.ITEM
        school.bands[0].set(config, "rank", null, 3.0)
        school.bands[1].set(config, "second", 3.0, 5.0)
        fun level(score: Double) = school.resolve(config, "s", emptySet()) {
            assertEquals("rank", it)
            score
        }
        assertEquals(VisionLevel.ITEM_LEVEL_1, level(2.0))
        assertEquals(VisionLevel.ITEM_LEVEL_2, level(3.0))
        assertEquals(VisionLevel.NONE, level(5.0))
        config.playerItemLevels["s"] = VisionLevel.ITEM_LEVEL_1
        assertEquals(VisionLevel.ITEM_LEVEL_1, level(5.0))
    }

    @Test
    fun tagAccessAndPrivateSnapshots() {
        val config = ModConfig(mode = AccessMode.TAG_MEMBER)
        VisionSettings.change(config, "open_tag_add", "privileged")
        VisionSettings.change(config, "player_tag_add", "first|privileged")
        VisionSettings.change(config, "pv_tag_add", "secret|3")
        VisionSettings.change(config, "pv_player_tag_add", "second|secret")
        VisionSettings.change(config, "player_set_block_level", "second|BLOCK_LEVEL_3")
        val own = VisionSchool.entries.associateWith { it.resolve(config, "first", emptySet()) { null } }
        assertEquals(VisionLevel.BLOCK_LEVEL_1, own[VisionSchool.BLOCK])
        val playerConfig = config.forPlayer("first", own)
        val json = ModConfig.toJson(playerConfig)
        assertFalse("secret" in json)
        assertFalse("privileged" in json)
        assertFalse("second" in json)
        assertEquals(own, VisionSchool.entries.associateWith { it.resolve(playerConfig, "first", emptySet()) { null } })
        VisionSettings.change(config, "tag_vision_disable", "privileged")
        assertEquals(VisionLevel.NONE, VisionSchool.BLOCK.resolve(config, "first", emptySet()) { null })
    }

    @Test
    fun invalidUpdatesAreRejected() {
        val config = ModConfig()
        for ((key, value) in listOf("pv_distance" to "0", "block_l1_min" to "NaN", "block_l2_max" to "Infinity",
            "oops" to "", "player_set_item_level" to "p|BLOCK_LEVEL_3", "player_tag_add" to "p||x")) {
            assertThrows(IllegalArgumentException::class.java) { VisionSettings.change(config, key, value) }
        }
        VisionSettings.change(config, "item_death_false", "19")
        assertEquals(19 * 60, config.itemDeathFalseTime)
    }

    @Test
    fun chargesRespectTargetPermissionTimingAndExposure() {
        val config = ModConfig()
        val level = VisionLevel.PLAYER_VISION_LEVEL_1
        val charge = VisionCharge(id, level, false, 10, config)
        assertEquals(Decision.REJECT, charge.decide(UUID.randomUUID(), level, true, 10))
        assertEquals(Decision.REJECT, charge.decide(id, VisionLevel.NONE, true, 10))
        assertEquals(Decision.DISCOVERED, charge.decide(id, level, true, 11))
        assertEquals(Decision.REJECT, charge.decide(id, level, true, 5000))
        for (enhanced in VisionSchool.PLAYER.levels.drop(1)) {
            val quick = VisionCharge(id, enhanced, false, 10, config)
            assertEquals(Decision.COMPLETE, quick.decide(id, enhanced, true, 12))
            repeat(10) { quick.advance(10, false) }
            assertEquals(Decision.REJECT, quick.decide(id, enhanced, false, 10))
            for (tick in 11..17) quick.advance(tick, false)
            assertEquals(Decision.REJECT, quick.decide(id, enhanced, false, 17))
            quick.advance(18, false)
            assertEquals(Decision.COMPLETE, quick.decide(id, enhanced, false, 18))
            quick.advance(19, false)
            assertEquals(Decision.COMPLETE, quick.decide(id, enhanced, false, 19))
        }
    }

    @Test
    fun cooldownsAndFailureBonusAreIndependentPerCasterAndTarget() {
        val attempts = ScanAttempts<String>()
        fun attempt(at: Long, target: String, value: Int = 80) = attempts.attempt(id, target, 3, 70, 15, at) { value }
        assertEquals(Result.FAILURE, attempt(0, "x"))
        assertEquals(Result.WAIT, attempt(100, "y"))
        assertEquals(Result.WAIT, attempt(3000, "x"))
        assertEquals(Result.SUCCESS, attempt(3000, "y"))
        assertEquals(Result.FAILURE, attempt(6000, "z"))
        assertEquals(Result.WAIT, attempt(119999, "x"))
        assertEquals(Result.SUCCESS, attempt(120000, "x"))
        assertEquals(Result.FAILURE, attempts.attempt(UUID.randomUUID(), "x", 3, 70, 15, 0) { 80 })
    }
}
