/*
 * hiromagic - a Minecraft Fabric witch-magic mod.
 * Copyright (C) 2026 HanMoShuangSheng (寒墨霜笙)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.blockforge.generated.modc6a83298;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 暴力破拆（怪力被动）的方块黑名单：名单内的方块【拆不动】，名单外的方块统统能被快速破拆。
 * 管理员在界面里添加/移除，存到游戏目录 config/hiromagic_block_blacklist.json，服务器重启不丢。
 * 只有服务端持有真本，客户端拿到的是同步过来用于显示与预判的副本。
 * 注：旧版白名单文件 hiromagic_block_whitelist.json 不再读取——语义已整体反转，
 * 老名单直接搬过来会把"以前能拆的"全变成"拆不动"，反而误导，干脆从空名单开始。
 */
public final class BlockBlacklistStore {
    private static final int MAX_ENTRIES = 64;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> BLACKLIST = new LinkedHashSet<>();
    private static boolean loaded;

    private BlockBlacklistStore() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("config").resolve("hiromagic_block_blacklist.json");
    }

    public static synchronized List<String> ids() {
        loadIfNeeded();
        return new ArrayList<>(BLACKLIST);
    }

    public static synchronized boolean contains(String blockId) {
        loadIfNeeded();
        return BLACKLIST.contains(blockId);
    }

    /** 返回 true 表示发生了修改。 */
    public static synchronized boolean add(String blockId) {
        loadIfNeeded();
        if (BLACKLIST.contains(blockId) || BLACKLIST.size() >= MAX_ENTRIES) return false;
        return BLACKLIST.add(blockId) && save();
    }

    public static synchronized boolean isFull() {
        loadIfNeeded();
        return BLACKLIST.size() >= MAX_ENTRIES;
    }

    public static synchronized boolean remove(String blockId) {
        loadIfNeeded();
        return BLACKLIST.remove(blockId) && save();
    }

    /** 校验并规整："minecraft:oak_door" 这种完整 ID；方块必须真实存在。 */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim().toLowerCase();
        if (trimmed.isEmpty() || trimmed.length() > 128) return null;
        ResourceLocation id = ResourceLocation.tryParse(trimmed);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return null;
        return id.toString();
    }

    private static void loadIfNeeded() {
        if (loaded) return;
        loaded = true;
        Path path = file();
        if (!Files.exists(path)) return;
        try {
            String[] stored = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), String[].class);
            if (stored != null) {
                for (String entry : stored) {
                    String id = normalize(entry);
                    if (id != null && BLACKLIST.size() < MAX_ENTRIES) BLACKLIST.add(id);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // 坏文件就当空表处理，下一次保存会覆盖掉
        }
    }

    private static boolean save() {
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(BLACKLIST.toArray(String[]::new)), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public static synchronized List<String> snapshot() {
        return Collections.unmodifiableList(ids());
    }
}
