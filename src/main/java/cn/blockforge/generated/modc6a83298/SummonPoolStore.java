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
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 「落笔成画」的召唤池：**整个世界共用一份**。同一个存档里的所有玩家打开
 * \ 配置面板看到的、改的都是同一份池子——谁按了保存，全世界的池子就变了，
 * 并且当场下发给所有在线的人（开着面板的人会立刻看到新内容）。
 *
 * 真本存在游戏目录 config/hiromagic_summon_pools.json（纯 JSON 配置文件，
 * 不写进任何文档），按"存档文件夹名"分账：单开几个存档各记各的，互不串档。
 * 退出世界、退出游戏、重启服务器都不会丢——每次改动当场落盘。
 *
 * 旧版（r168 前）是按玩家 UUID 每人一份存在同一个文件里。那份旧数据不会被
 * 删掉：某个世界第一次用到池子时，先拿"这位玩家自己的旧配置"（有就优先），
 * 没有就拿旧配置里条目最多的那份，自动升级成整个世界的池子；之后该世界
 * 就以新账为准，旧账不再参与。
 *
 * 权重就是"份数"，抽取逻辑见 {@link WeightedEntry}。清单最多 32 条，单条权重
 * 限定在 1..10000。生物 ID 必须是当前服务端注册表里真实存在的实体（因此天然
 * 兼容别的模组加进来的生物——遍历注册表即可，不需要我们认识它）。
 */
public final class SummonPoolStore {
    public static final int MAX_ENTRIES = 32;
    public static final int MIN_WEIGHT = 1;
    public static final int MAX_WEIGHT = 10000;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** 存档文件夹名 → 这个世界的召唤池（保持加入顺序，抽取也按这个顺序做"减法"）。 */
    private static final Map<String, List<WeightedEntry>> WORLDS = new HashMap<>();
    /** 旧格式遗留：UUID 字符串 → 该玩家当年的个人召唤池（只用来升级迁移，见类注释）。 */
    private static final Map<String, List<WeightedEntry>> LEGACY = new HashMap<>();
    private static boolean loaded;

    private SummonPoolStore() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getGameDir().resolve("config").resolve("hiromagic_summon_pools.json");
    }

    /** 这个玩家当前所在世界（存档）的账本 key：存档文件夹名。 */
    private static String worldKey(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return "world";
        // 用存档目录名，而不是世界显示名：两个存档都叫"新的世界"时不能共用池子。
        try {
            Path root = server.getWorldPath(LevelResource.ROOT);
            Path fileName = root == null ? null : root.getFileName();
            if (fileName != null && !fileName.toString().isBlank()) return fileName.toString();
        } catch (RuntimeException ignored) {
        }
        String name = server.getWorldData().getLevelName();
        return name == null || name.isBlank() ? "world" : name.trim();
    }

    /** 服务端取当前世界的召唤池（只读用途；条目对象不要往外改）。 */
    public static synchronized List<WeightedEntry> get(ServerPlayer player) {
        loadIfNeeded();
        return poolOf(worldKey(player), player.getUUID());
    }

    /**
     * 服务端整表覆盖（配置面板"保存"时调用）：改的就是整个世界的池子。
     * rawIds/rawWeights 来自客户端，逐条校验：ID 必须能解析且真实存在于实体
     * 注册表，权重夹到合法区间；非法条目直接丢弃。返回规整后的清单，
     * 调用方据此广播权威副本给全世界。
     */
    public static synchronized List<WeightedEntry> replace(ServerPlayer player,
                                                            List<String> rawIds, List<Integer> rawWeights) {
        loadIfNeeded();
        List<WeightedEntry> cleaned = new ArrayList<>();
        int n = Math.min(rawIds.size(), rawWeights.size());
        for (int i = 0; i < n && cleaned.size() < MAX_ENTRIES; i++) {
            ResourceLocation id = ResourceLocation.tryParse(trim(rawIds.get(i)));
            if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) continue;
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
            int weight = rawWeights.get(i) == null ? MIN_WEIGHT : rawWeights.get(i);
            weight = Math.max(MIN_WEIGHT, Math.min(MAX_WEIGHT, weight));
            cleaned.add(new WeightedEntry(type, weight));
        }
        WORLDS.put(worldKey(player), cleaned);
        save();
        return cleaned;
    }

    /** 把当前世界的召唤池全量同步给某个玩家（登录后、以及面板按"读取"时）。 */
    public static void syncTo(ServerPlayer player) {
        List<String> ids = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        synchronized (SummonPoolStore.class) {
            loadIfNeeded();
            for (WeightedEntry entry : poolOf(worldKey(player), player.getUUID())) {
                ids.add(BuiltInRegistries.ENTITY_TYPE.getKey(entry.getType()).toString());
                weights.add(entry.weight);
            }
        }
        ServerPlayNetworking.send(player, new SummonPoolPayload(ids, weights));
    }

    /** 保存之后调用：把新池子推给这个服务器上所有在线玩家，大家的界面当场同步。 */
    public static void broadcastToServer(MinecraftServer server) {
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) syncTo(player);
    }

    /** 调用方需持有类锁。世界第一次用到池子时，从旧版个人账迁移出初始池子。 */
    private static List<WeightedEntry> poolOf(String world, UUID player) {
        List<WeightedEntry> pool = WORLDS.get(world);
        if (pool == null) {
            List<WeightedEntry> mine = LEGACY.get(player.toString());
            pool = mine != null && !mine.isEmpty() ? mine : biggestLegacy();
            WORLDS.put(world, pool == null ? new ArrayList<>() : new ArrayList<>(pool));
            save(); // 迁移结果当场落盘，避免"只在内存里"再丢一次
        }
        return WORLDS.get(world);
    }

    private static List<WeightedEntry> biggestLegacy() {
        List<WeightedEntry> best = null;
        for (List<WeightedEntry> pool : LEGACY.values()) {
            if (pool.isEmpty()) continue;
            if (best == null || pool.size() > best.size()) best = pool;
        }
        return best;
    }

    private static String trim(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase();
    }

    private static void loadIfNeeded() {
        if (loaded) return;
        loaded = true;
        Path path = file();
        if (!Files.exists(path)) return;
        try {
            JsonObject root = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null) return;
            if (root.has("worlds")) {
                readInto(root.getAsJsonObject("worlds"), WORLDS);
                if (root.get("players") instanceof JsonObject players) readInto(players, LEGACY);
            } else {
                // r168 及更早的格式：顶层直接就是 UUID → 列表，整表当旧账收进来
                readInto(root, LEGACY);
            }
        } catch (IOException | RuntimeException ignored) {
            // 坏文件就当空表处理，下一次保存会覆盖掉
        }
    }

    /** JSON 对象（key → 条目数组）→ 账本。非法条目逐条丢弃，坏 key 整个跳过。 */
    private static void readInto(JsonObject obj, Map<String, List<WeightedEntry>> target) {
        for (Map.Entry<String, JsonElement> owner : obj.entrySet()) {
            if (!(owner.getValue() instanceof JsonArray arr)) continue;
            List<WeightedEntry> pool = new ArrayList<>();
            for (JsonElement element : arr) {
                if (pool.size() >= MAX_ENTRIES) break;
                if (!(element instanceof JsonObject entryObj)) continue;
                ResourceLocation id = ResourceLocation.tryParse(
                    trim(entryObj.has("id") ? entryObj.get("id").getAsString() : null));
                if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) continue; // 装模组的存档换回来时自动跳过
                int weight = entryObj.has("weight") ? entryObj.get("weight").getAsInt() : MIN_WEIGHT;
                pool.add(new WeightedEntry(BuiltInRegistries.ENTITY_TYPE.getValue(id),
                    Math.max(MIN_WEIGHT, Math.min(MAX_WEIGHT, weight))));
            }
            target.put(owner.getKey(), pool);
        }
    }

    private static void save() {
        try {
            JsonObject root = new JsonObject();
            root.add("worlds", writeInto(WORLDS));
            if (!LEGACY.isEmpty()) root.add("players", writeInto(LEGACY)); // 旧账留着，没迁移到的世界以后还能用
            Path path = file();
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // 存盘失败只影响重启后的记忆，本次会话内仍然可用
        }
    }

    private static JsonObject writeInto(Map<String, List<WeightedEntry>> map) {
        JsonObject obj = new JsonObject();
        for (Map.Entry<String, List<WeightedEntry>> owner : map.entrySet()) {
            JsonArray arr = new JsonArray();
            for (WeightedEntry entry : owner.getValue()) {
                JsonObject entryObj = new JsonObject();
                entryObj.addProperty("id", BuiltInRegistries.ENTITY_TYPE.getKey(entry.getType()).toString());
                entryObj.addProperty("weight", entry.weight);
                arr.add(entryObj);
            }
            obj.add(owner.getKey(), arr);
        }
        return obj;
    }
}
