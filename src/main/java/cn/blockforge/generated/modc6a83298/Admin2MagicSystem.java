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

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "管理员魔法二"的服务端实现：蓝色系（与管理员魔法一同族），能力一"血色天"
 * （由"灭世魔女"整体迁入，天空表现完全不变）：
 *  开启后一道血色信标光柱从施法者头顶插入天空，血红色从插入点沿天穹向外扩散，
 *  10 秒污染整片天空；关闭后用 10 秒让血色原地消散变回正常天空；开、关共用 30 秒冷却。
 *
 * 管理员族的两条硬规矩（与 AdminMagicSystem 一致）：
 * 1) 仅限管理员：OP 等级 ≥2（创造模式视为管理员），不再需要 GrandWitch / MonvhuaFull 标签；
 * 2) 不会被沉默：全程不读 Silenced 标签，别人被沉默封技能时血色天照常运转。
 * 旁观者模式一律不能用（isAdministrator 已含这道闸）。
 *
 * 天空渲染是纯客户端的（mixin 在天空 pass 画血色天穹，读 BloodSkyState），
 * 服务端只维护每个维度的"相位机"：coverage=血色沿天穹扩散的角进度 0~1，
 * intensity=血色整体浓度 0~1，origin=信标插入天空的血色源点（施法者坐标）。
 * 相位变化时下发一条 BloodSkyPayload，客户端本地插值推进动画。
 */
public final class Admin2MagicSystem {
    /** 血色天开启标记（命令标签，随玩家实体存续；换名字与旧灭世版互不干扰）。 */
    public static final String ADMIN2_ACTIVE = GeneratedMod.MOD_ID + ".admin2_active";

    /** 相位：待机 / 扩散（coverage 0→1，10 秒）/ 全红 / 消退（intensity→0，10 秒）。 */
    public static final int PHASE_IDLE = 0;
    public static final int PHASE_CHARGING = 1;
    public static final int PHASE_ACTIVE = 2;
    public static final int PHASE_FADING = 3;

    private static final int TOGGLE_COOLDOWN = 600; // 开关共用的 30 秒冷却
    private static final int SKY_RAMP_TICKS = 200;  // 扩散/消散都花 10 秒

    private static final class SkyState {
        int phase = PHASE_IDLE;
        /** 血色沿天穹向外扩散的角进度 0~1（1 = 覆盖到脚下、污染整片天空）。 */
        float coverage;
        /** 血色整体浓度 0~1（关闭时原地消散的就是它）。 */
        float intensity;
        float startCoverage;
        float startIntensity;
        /** 相位切换瞬间冻结的推进目标：扩散期 coverage→1，消散期 coverage 停在原地、intensity→0。 */
        float coverageGoal;
        float intensityGoal;
        int ticksLeft;
        /** 血色信标的插入源点（施法者开技那一刻的坐标），供客户端定位扩散中心。 */
        double originX;
        double originY;
        double originZ;
        boolean hasOrigin;
        /** 每次相位切换 +1；客户端同步以它做"要不要补发扩散包"的判据。 */
        long version = 1;

        void begin(int newPhase, int ticks) {
            phase = newPhase;
            startCoverage = coverage;
            startIntensity = intensity;
            switch (newPhase) {
                case PHASE_CHARGING, PHASE_ACTIVE -> { coverageGoal = 1f; intensityGoal = 1f; }
                case PHASE_FADING -> { coverageGoal = coverage; intensityGoal = 0f; }
                default -> { coverageGoal = 0f; intensityGoal = 0f; }
            }
            ticksLeft = ticks;
            version++;
        }
    }

    private static final Map<ResourceKey<Level>, SkyState> SKIES = new HashMap<>();
    private static final Map<UUID, Integer> TOGGLE_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    private static final Map<UUID, String> LAST_SKY_SYNCED = new HashMap<>();

    private Admin2MagicSystem() {
    }

    // ---------------------------------------------------------------- 入口

    /** 释放魔法键开关能力一"血色天"。开与关都要过 30 秒冷却。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.ADMIN2_ITEM)) return;
        if (ability != 1) return;
        UUID uuid = player.getUUID();
        if (!AdminMagicSystem.isAdministrator(player)) {
            GeneratedMod.feedback(player,
                player.isSpectator() ? "旁观者模式无法使用魔法" : "管理员魔法二仅限管理员使用", false);
            sync(player);
            return;
        }
        Integer cooling = TOGGLE_COOLDOWNS.get(uuid);
        if (cooling != null) {
            GeneratedMod.feedback(player, "血色天冷却中：还要 " + Mth.ceil(cooling / 20.0f) + " 秒", false);
            return;
        }
        boolean enabled = player.getTags().contains(ADMIN2_ACTIVE);
        if (enabled) {
            player.removeTag(ADMIN2_ACTIVE);
            GeneratedMod.feedback(player, "已关闭：血色天", false);
        } else {
            player.addTag(ADMIN2_ACTIVE);
            GeneratedMod.feedback(player, "已启用：血色天", true);
        }
        TOGGLE_COOLDOWNS.put(uuid, TOGGLE_COOLDOWN);
        sync(player);
    }

    public static void select(ServerPlayer player, int ability) {
        if (!canUse(player) || ability != 1) return;
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 0.55f);
        sync(player);
    }

    public static boolean canUse(ServerPlayer player) {
        // 管理员资格（OP ≥2 / 创造，旁观者直接没资格）；不看任何标签、不怕沉默
        return AdminMagicSystem.isAdministrator(player);
    }

    public static void onJoin(ServerPlayer player) {
        LAST_SKY_SYNCED.remove(player.getUUID());
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        LAST_SYNCED.remove(uuid);
        LAST_SKY_SYNCED.remove(uuid);
    }

    /** 停服清场：全是瞬态运行状态。 */
    public static void resetTransient() {
        SKIES.clear();
        TOGGLE_COOLDOWNS.clear();
        LAST_SYNCED.clear();
        LAST_SKY_SYNCED.clear();
    }

    // ---------------------------------------------------------------- tick

    public static void tick(MinecraftServer server) {
        TOGGLE_COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
        TOGGLE_COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);

        // 掉管理员身份（撤 OP / 切旁观）：开启中的血色天直接收回（管理员族同款规矩）
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getTags().contains(ADMIN2_ACTIVE) && !canUse(player)) {
                player.removeTag(ADMIN2_ACTIVE);
                GeneratedMod.feedback(player, "管理员魔法二已失效", false);
            }
        }

        // 按维度统计"正在施法"的人（死亡等 respawn 期间不算，天空会自然退色）
        Map<ResourceKey<Level>, List<ServerPlayer>> castersByDim = new HashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getTags().contains(ADMIN2_ACTIVE) && canUse(player) && player.isAlive()) {
                castersByDim.computeIfAbsent(player.level().dimension(), k -> new ArrayList<>()).add(player);
            }
        }
        for (ResourceKey<Level> key : castersByDim.keySet()) {
            SKIES.computeIfAbsent(key, k -> new SkyState());
        }

        Iterator<Map.Entry<ResourceKey<Level>, SkyState>> skies = SKIES.entrySet().iterator();
        while (skies.hasNext()) {
            Map.Entry<ResourceKey<Level>, SkyState> entry = skies.next();
            SkyState st = entry.getValue();
            List<ServerPlayer> casters = castersByDim.getOrDefault(entry.getKey(), List.of());
            boolean casting = !casters.isEmpty();

            boolean freshCast = casting && (st.phase == PHASE_IDLE || st.phase == PHASE_FADING);
            if (freshCast) st.begin(PHASE_CHARGING, SKY_RAMP_TICKS);
            else if (!casting && (st.phase == PHASE_CHARGING || st.phase == PHASE_ACTIVE)) st.begin(PHASE_FADING, SKY_RAMP_TICKS);
            if (freshCast && !casters.isEmpty()) {
                // 信标源点 = 主施法者开技那一刻的位置，整片天穹都从它头顶那一点开始污染
                ServerPlayer caster = casters.get(0);
                st.originX = caster.getX();
                st.originY = caster.getY();
                st.originZ = caster.getZ();
                st.hasOrigin = true;
            }

            ServerLevel world = server.getLevel(entry.getKey());
            if (st.phase == PHASE_CHARGING || st.phase == PHASE_FADING) {
                st.ticksLeft = Math.max(0, st.ticksLeft - 1);
                float t = 1f - st.ticksLeft / (float) SKY_RAMP_TICKS;
                st.coverage = st.startCoverage + (st.coverageGoal - st.startCoverage) * t;
                st.intensity = st.startIntensity + (st.intensityGoal - st.startIntensity) * t;
                if (world != null && st.phase == PHASE_CHARGING) spawnRipple(world, casters, st);
                if (st.ticksLeft == 0) {
                    boolean toActive = st.phase == PHASE_CHARGING;
                    st.coverage = st.coverageGoal;
                    st.intensity = st.intensityGoal;
                    st.begin(toActive ? PHASE_ACTIVE : PHASE_IDLE, 0);
                    if (toActive && world != null) apocalypseArrives(world, casters);
                }
            } else if (st.phase == PHASE_ACTIVE) {
                st.coverage = 1f;
                st.intensity = 1f;
            } else {
                st.coverage = 0f;
                st.intensity = 0f;
                st.hasOrigin = false;
            }
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            syncIfChanged(player);
            syncSky(player);
        }
    }

    /** 蓄力相位：血色涟漪从每位施法者脚下不断向外扩散，10 秒扫到 46 格外。 */
    private static void spawnRipple(ServerLevel world, List<ServerPlayer> casters, SkyState st) {
        int elapsed = SKY_RAMP_TICKS - st.ticksLeft;
        if (elapsed % 3 != 0) return; // 每 3 tick 一道环，观感连贯又不炸性能
        double radius = 4.0 + 42.0 * elapsed / SKY_RAMP_TICKS;
        net.minecraft.core.particles.DustParticleOptions blood = new net.minecraft.core.particles.DustParticleOptions(0xB31122, 1.6f);
        for (ServerPlayer caster : casters) {
            int points = 28;
            for (int i = 0; i < points; i++) {
                double angle = i * Math.PI * 2.0 / points + elapsed * 0.05;
                double x = caster.getX() + Math.cos(angle) * radius;
                double z = caster.getZ() + Math.sin(angle) * radius;
                double y = caster.getY() + 0.05 + Math.sin(elapsed * 0.3 + i) * 0.25;
                world.sendParticles(blood, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
            }
            // 涟漪经过之处飘起点灵魂火，暗示"这不是正常的天象"
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                caster.getX(), caster.getY() + 1.2, caster.getZ(),
                2, radius * 0.5, 0.6, radius * 0.5, 0.01);
        }
    }

    /** 染色完成的瞬间：只有施法者本人听得见这声低鸣（音效私有化），施法者头顶炸开血色烟团。 */
    private static void apocalypseArrives(ServerLevel world, List<ServerPlayer> casters) {
        for (ServerPlayer caster : casters) {
            caster.playNotifySound(SoundEvents.ENDER_DRAGON_GROWL,
                net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.65f);
        }
        net.minecraft.core.particles.DustParticleOptions blood = new net.minecraft.core.particles.DustParticleOptions(0xCC1A1A, 2.2f);
        for (ServerPlayer caster : casters) {
            world.sendParticles(blood, caster.getX(), caster.getY() + 1.4, caster.getZ(), 40, 1.2, 1.0, 1.2, 0.06);
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, caster.getX(), caster.getY() + 1.2, caster.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    // ---------------------------------------------------------------- 同步

    private static void syncIfChanged(ServerPlayer player) {
        String key = stateKey(player);
        if (!key.equals(LAST_SYNCED.get(player.getUUID()))) {
            LAST_SYNCED.put(player.getUUID(), key);
            sync(player, key);
        }
    }

    private static void sync(ServerPlayer player) {
        String key = stateKey(player);
        LAST_SYNCED.put(player.getUUID(), key);
        sync(player, key);
    }

    private static void sync(ServerPlayer player, String key) {
        ServerPlayNetworking.send(player, new Admin2StatePayload(
            canUse(player), blockReason(player),
            player.getTags().contains(ADMIN2_ACTIVE),
            cooldownSeconds(player)));
    }

    private static String stateKey(ServerPlayer player) {
        return (canUse(player) ? 1 : 0) + ":" + blockReason(player) + ":"
            + (player.getTags().contains(ADMIN2_ACTIVE) ? 1 : 0) + ":" + cooldownSeconds(player);
    }

    private static int blockReason(ServerPlayer player) {
        // 与管理员魔法一同款约定：1=不是管理员 3=旁观者
        if (player.isSpectator()) return 3;
        if (!AdminMagicSystem.isAdministrator(player)) return 1;
        return 0;
    }

    private static int cooldownSeconds(ServerPlayer player) {
        Integer ticks = TOGGLE_COOLDOWNS.get(player.getUUID());
        return ticks == null || ticks <= 0 ? 0 : (int) Math.ceil(ticks / 20.0);
    }

    /** 玩家所在维度的相位版本一变（或换了维度）就补发一条扩散包，客户端本地推进动画。 */
    private static void syncSky(ServerPlayer player) {
        ResourceKey<Level> dim = player.level().dimension();
        SkyState st = SKIES.get(dim);
        String key = dim.location().toString() + "|" + (st == null ? 0L : st.version);
        if (key.equals(LAST_SKY_SYNCED.get(player.getUUID()))) return;
        LAST_SKY_SYNCED.put(player.getUUID(), key);
        if (st == null) {
            ServerPlayNetworking.send(player, new BloodSkyPayload(
                player.getX(), player.getY(), player.getZ(), false,
                0f, 0f, 0f, 0f, 0L));
            return;
        }
        long millis = st.phase == PHASE_ACTIVE || st.phase == PHASE_IDLE ? 0L : st.ticksLeft * 50L;
        ServerPlayNetworking.send(player, new BloodSkyPayload(
            st.originX, st.originY, st.originZ, st.hasOrigin,
            st.coverage, st.coverageGoal, st.intensity, st.intensityGoal, millis));
    }
}
