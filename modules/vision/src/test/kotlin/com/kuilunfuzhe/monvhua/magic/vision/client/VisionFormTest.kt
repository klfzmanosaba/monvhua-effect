package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSettings
import com.kuilunfuzhe.monvhua.magic.vision.gui.VisionForm
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VisionFormTest {
    @Test
    fun legacyPanelsCoverEachNumericSettingOnce() {
        val forms = VisionSchool.entries.map { VisionForm(it, ModConfig()) }
        val keys = forms.flatMap { form -> form.rows.flatMap { it.keys } }
        assertEquals(keys.toSet().size, keys.size)
        assertTrue(keys.containsAll(VisionSettings.numbers.keys))
        assertEquals(59, keys.size)
        assertTrue(forms.all { it.updates().isEmpty() })
        val item = VisionForm(VisionSchool.ITEM, ModConfig())
        assertEquals("30", item["item_death_false"])
        item["item_death_false"] = "60"
        assertEquals(listOf("item_death_false" to "60"), item.updates())
        val config = ModConfig()
        for ((key, value) in item.updates()) VisionSettings.change(config, key, value)
        assertEquals(3600, config.itemDeathFalseTime)
    }

    @Test
    fun scoreBoundsMayMeetButCannotOverlap() {
        val form = VisionForm(VisionSchool.PLAYER, ModConfig())
        form["pv_scoreboard"] = "magic"
        form["pv_l1_max"] = "5.5"
        form["pv_l2_min"] = "5.5"
        assertEquals("5.5", form.updates().toMap()["pv_l1_max"])
        form["pv_l2_min"] = "5"
        assertThrows(IllegalArgumentException::class.java) { form.updates() }
        form["pv_l2_min"] = "NaN"
        assertThrows(IllegalArgumentException::class.java) { form.updates() }
        assertTrue("pv_l2_min" in requireNotNull(form.invalidRow).keys)
    }

    @Test
    fun movingScoreIntervalNeverSendsAnInvertedIntermediateRange() {
        val original = ModConfig(itemL1ScoreMin = 1.0, itemL1ScoreMax = 3.0)
        val form = VisionForm(VisionSchool.ITEM, original)
        form["nbt_l1_min"] = "5"
        form["nbt_l1_max"] = "7"
        val remote = original.copy()
        for ((key, value) in form.updates()) {
            VisionSettings.change(remote, key, value)
            assertNull(VisionSchool.ITEM.invalidRange(remote))
        }
        assertEquals(5.0, remote.itemL1ScoreMin)
        assertEquals(7.0, remote.itemL1ScoreMax)
        assertEquals(1.0, original.itemL1ScoreMin)
    }

    @Test
    fun resetButtonsUseOriginalProtocolAndBlankFieldsStayOmitted() {
        val config = ModConfig(itemL1ScoreMin = 1.0, itemL2ScoreMin = 5.0)
        val form = VisionForm(VisionSchool.ITEM, config)
        val scores = form.rows.filter { it.resetKey != null }
        assertEquals(listOf("nbt_level_one_reset", "nbt_level_two_reset"), scores.map { it.resetKey })
        form.reset(scores.first())
        assertTrue(form.updates().isEmpty())
        assertEquals("", form["nbt_l1_min"])
        assertEquals("5", form["nbt_l2_min"])
        assertEquals(1.0, config.itemL1ScoreMin)
    }

    @Test
    fun sharedScoreboardIsAppliedEvenIfOnlyAnotherTierDiffers() {
        val config = ModConfig(itemL1Scoreboard = "magic", itemL2Scoreboard = "previous")
        val form = VisionForm(VisionSchool.ITEM, config)
        assertEquals(listOf("item_scoreboard" to "magic"), form.updates())
        assertEquals("previous", config.itemL2Scoreboard)
    }

    @Test
    fun blockTimeIntervalsAndNumericRangesAreCheckedBeforeSending() {
        val form = VisionForm(VisionSchool.BLOCK, ModConfig())
        form["l2_se3_min"] = "55"
        assertThrows(IllegalArgumentException::class.java) { form.updates() }
        form["l2_se3_min"] = "60"
        form["block_vision_percent"] = "101"
        assertThrows(IllegalArgumentException::class.java) { form.updates() }
        form["block_vision_percent"] = "100"
        assertEquals("100", form.updates().toMap()["block_vision_percent"])
    }
}
