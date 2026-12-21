package com.kuilunfuzhe.monvhua.magic.vision.client

import com.kuilunfuzhe.monvhua.magic.vision.config.VisionSchool
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfig
import com.kuilunfuzhe.monvhua.magic.vision.config.VisionLevel
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.player.Player

/** All mutable state here belongs to one server connection. */
object ClientVisionState {
    var cachedConfig: ModConfig? = null
    var isOp = false
    private var syncedLevel: VisionLevel? = null
    private var suppressUntilNanos = 0L

    internal val blockCharge = Charge<BlockPos>()
    internal val playerCharge = Charge<PlayerTarget>()
    internal val blockCooldown = Cooldown()
    internal val itemCooldown = Cooldown()
    internal val playerCooldown = Cooldown()
    internal val silenceNotice = Cooldown()

    private var running = false

    fun scene(active: Boolean) {
        if (running == active) return
        running = active
        clearScene()
    }

    fun disconnect() {
        running = false
        cachedConfig = null
        isOp = false
        clearScene()
    }

    private fun clearScene() {
        syncedLevel = null
        suppressUntilNanos = 0L
        blockCharge.release()
        playerCharge.release()
        blockCooldown.clear()
        itemCooldown.clear()
        playerCooldown.clear()
        silenceNotice.clear()
    }

    fun isTellrawSuppressed(): Boolean =
        suppressUntilNanos != 0L && suppressUntilNanos - System.nanoTime() > 0

    fun suppressTellraw(seconds: Int) {
        suppressUntilNanos = System.nanoTime() + seconds.coerceIn(0, 60) * 1_000_000_000L
    }

    fun syncLevel(level: Int) {
        syncedLevel = when (level) {
            1 -> VisionLevel.PLAYER_VISION_LEVEL_1
            2 -> VisionLevel.PLAYER_VISION_LEVEL_2
            3 -> VisionLevel.PLAYER_VISION_LEVEL_3
            else -> VisionLevel.NONE
        }
    }

    private fun resolve(school: VisionSchool, player: Player): VisionLevel {
        val config = cachedConfig ?: return VisionLevel.NONE
        if (!running || !config.enabled) return VisionLevel.NONE
        if (school == VisionSchool.PLAYER) syncedLevel?.let { return it }
        // The server owns the scoreboard. Use the same rules on data visible to this client.
        return school.resolve(config, player.gameProfile.name, player.tags) { null }
    }

    fun canInspectBlock(player: Player) = resolve(VisionSchool.BLOCK, player) != VisionLevel.NONE
    fun canInspectItem(player: Player) = resolve(VisionSchool.ITEM, player) != VisionLevel.NONE
    fun playerLevel(player: Player) = resolve(VisionSchool.PLAYER, player)
}

internal data class PlayerTarget(
    val profile: String,
    val label: String,
    val inView: Boolean
)
