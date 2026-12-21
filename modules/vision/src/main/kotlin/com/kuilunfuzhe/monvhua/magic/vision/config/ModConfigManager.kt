package com.kuilunfuzhe.monvhua.magic.vision.config

import com.google.gson.JsonParser
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/** Persist a candidate before publishing it; a malformed original must never be overwritten. */
internal class VisionConfigStore(private val path: Path) {
    private var writable = false
    @Volatile var snapshot = ModConfig(enabled = false)
        private set

    @Synchronized fun load() {
        writable = false
        snapshot = ModConfig(enabled = false)
        val current = if (Files.notExists(path)) {
            ModConfig().also { replaceUtf8(path, ModConfig.toJson(it)) }
        } else {
            val text = Files.readString(path)
            val root = JsonParser.parseString(text).asJsonObject
            ModConfig.fromJson(text).also {
                if (!root.has("tagVisionEnabled")) it.tagVisionEnabled.addAll(it.accessTags)
            }
        }
        VisionSettings.requireUsable(current)
        snapshot = current
        writable = true
    }

    @Synchronized fun edit(applyChange: ModConfig.() -> Unit) {
        check(writable) { "配置文件不可写，请检查服务端日志" }
        val next = ModConfig.fromJson(ModConfig.toJson(snapshot))
        next.applyChange()
        VisionSettings.requireUsable(next)
        val encoded = ModConfig.toJson(next)
        require(encoded.length <= 32767) { "配置超出同步长度限制" }
        replaceUtf8(path, encoded)
        snapshot = next
    }
}

object ModConfigManager {
    private val log = LoggerFactory.getLogger("vision_optimize:config")
    val configDir: Path get() = FabricLoader.getInstance().configDir.resolve("vision_optimize")
    val configFile: Path get() = configDir.resolve("config.json")
    private val store by lazy { VisionConfigStore(configFile) }

    fun load() {
        try {
            store.load()
        } catch (failure: Exception) {
            log.error("Vision disabled. Repair {} and restart; the original file is intact.", configFile, failure)
        }
    }

    fun get(): ModConfig = store.snapshot
    fun isEnabled() = get().enabled
    fun isPlayerExcluded(playerName: String) = playerName in get().excludedPlayers

    fun update(change: ModConfig.() -> Unit): String? {
        return try {
            store.edit(change)
            null
        } catch (bad: IllegalArgumentException) {
            bad.message ?: "设置参数无效"
        } catch (failure: Exception) {
            log.error("Failed to save vision settings", failure)
            "幻视设置保存失败，原配置已保留"
        }
    }
}
