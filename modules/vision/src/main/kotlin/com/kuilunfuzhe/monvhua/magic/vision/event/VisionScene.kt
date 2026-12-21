package com.kuilunfuzhe.monvhua.magic.vision.event

import com.kuilunfuzhe.monvhua.magic.vision.ability.VisionLevelTracker
import com.kuilunfuzhe.monvhua.magic.vision.ability.block.BlockVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.ability.item.ItemVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.ability.player.PlayerVisionHandler
import com.kuilunfuzhe.monvhua.magic.vision.config.ModConfigManager
import com.kuilunfuzhe.monvhua.magic.vision.network.ModPackets
import com.kuilunfuzhe.monvhua.magic.vision.tracking.ItemTracker
import com.kuilunfuzhe.monvhua.magic.vision.tracking.PlayerPathTracker
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** The stage controller owns the boundary. A join, death or datapack reload never starts a scene. */
object VisionScene {
    private val log = LoggerFactory.getLogger("monvhua/vision")
    @Volatile private var owner: Thread? = null

    // Client and server can share a JVM, including the ItemStack.copy hook.
    fun recording() = owner === Thread.currentThread() && ModConfigManager.isEnabled()

    fun startup(server: MinecraftServer) {
        owner = null
        clearState()
        try {
            if (removeLegacyHistory(server.getWorldPath(LevelResource.ROOT))) {
                log.info("Removed legacy vision history from this world")
            }
        } catch (failure: Exception) {
            log.error("Cannot remove legacy vision history. It will not be loaded.", failure)
        }
    }

    internal fun removeLegacyHistory(world: Path): Boolean {
        val root = world.toAbsolutePath().normalize()
        val data = root.resolve("data")
        val file = data.resolve("vision_optimize_items.json")
        if (Files.notExists(data, NOFOLLOW_LINKS)) return false
        check(Files.isDirectory(data, NOFOLLOW_LINKS) && data.toRealPath().parent == root.toRealPath())
        if (Files.notExists(file, NOFOLLOW_LINKS)) return false
        check(Files.isRegularFile(file, NOFOLLOW_LINKS))
        return Files.deleteIfExists(file)
    }

    fun shutdown(server: MinecraftServer) {
        owner = null
        clearState()
        PlayerPathTracker.clearAllPaths(server)
    }

    private fun clearState() {
        ItemTracker.clearAll()
        VisionLevelTracker.reset()
        PlayerVisionHandler.reset()
        BlockVisionHandler.reset()
        ItemVisionHandler.reset()
    }

    internal fun transition(start: Boolean, clearPaths: () -> Unit): Boolean {
        if (start == (owner != null) || start && !ModConfigManager.isEnabled()) return false
        owner = null
        clearState()
        clearPaths()
        if (start) owner = Thread.currentThread()
        return true
    }

    fun change(server: MinecraftServer, start: Boolean): Boolean {
        if (!transition(start) { PlayerPathTracker.clearAllPaths(server) }) return false
        ModPackets.syncConfigToAll(server)
        return true
    }
}
