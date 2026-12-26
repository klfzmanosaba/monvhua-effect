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

import cn.blockforge.generated.modc6a83298.entity.OverloadAfterimageEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 过载魔法（需 Sandevistan 标签）的能力一：超加速。
 * 开启后给玩家极高移动速度、近战伤害 +50% 与攻击速度 +50%，并每两 tick 留下一具单色全身残影（红→橙→黄→绿→青→蓝→紫→红循环）；
 * 安全时间按 monvhua 分数为 3/4/5/7/10 秒，之后开始反噬，生命降到两颗半心前自动停止；
 * 任何停止都会进入 15 秒冷却（不能疾跑），但 MonvhuaFull（创造视为拥有）开关无冷却也无疾跑惩罚。
 */
public final class OverloadSystem {
    public static final String SANDEVISTAN_TAG = "Sandevistan";
    public static final String FULL_TAG = "MonvhuaFull";
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    public static final String OVERLOAD_ACTIVE = GeneratedMod.MOD_ID + ".overload_active";

    private static final ResourceLocation SPEED_MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "overload_speed");
    private static final ResourceLocation MELEE_DAMAGE_MODIFIER_ID =
        ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "overload_melee_damage");
    private static final ResourceLocation ATTACK_SPEED_MODIFIER_ID =
        ResourceLocation.fromNamespaceAndPath(GeneratedMod.MOD_ID, "overload_attack_speed");
    private static final int COOLDOWN_TICKS = 300;
    private static final int DAMAGE_INTERVAL = 10;
    private static final float DAMAGE_AMOUNT = 1.0f;
    private static final float MIN_HEALTH = 5.0f;
    private static final int AFTERIMAGE_INTERVAL = 2;

    private static final Map<UUID, Integer> ACTIVE_TICKS = new HashMap<>();
    /** 开启那一刻锁定的安全时长（按 monvhua 分数分段），避免开着开着分数变化导致掉血节点跳动。 */
    private static final Map<UUID, Integer> SAFE_LIMITS = new HashMap<>();
    private static final Map<UUID, Integer> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();

    private OverloadSystem() {
    }

    /** 受伤起始时间（tick）：默认 3 秒；分数 45/60/70/80 档依次为 4/5/7/10 秒。 */
    private static int safeTicks(Player player) {
        int score = player.getAbilities().instabuild ? 100 : GeneratedMod.score(player, "monvhua");
        if (score >= 80) return 200;
        if (score >= 70) return 140;
        if (score >= 60) return 100;
        if (score >= 45) return 80;
        return 60;
    }

    /** 创造模式视为拥有 MonvhuaFull：开关无冷却、没有不能疾跑的惩罚，方便单人测试。 */
    private static boolean hasFull(Player player) {
        return player.getAbilities().instabuild || player.getTags().contains(FULL_TAG);
    }

    public static void tick(MinecraftServer server) {
        COOLDOWNS.replaceAll((uuid, ticks) -> Math.max(0, ticks - 1));
        COOLDOWNS.entrySet().removeIf(entry -> entry.getValue() == 0);

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            if (cooldownTicks(player) > 0 && player.isSprinting()) player.setSprinting(false);

            boolean active = player.getTags().contains(OVERLOAD_ACTIVE + ":1");
            if (active && (!canUse(player) || !player.isAlive())) {
                stop(player, "过载已停止", true);
                continue;
            }
            if (!active) {
                removeBuffs(player);
                syncIfChanged(player);
                continue;
            }

            int elapsed = ACTIVE_TICKS.getOrDefault(uuid, 0) + 1;
            ACTIVE_TICKS.put(uuid, elapsed);
            int safe = SAFE_LIMITS.getOrDefault(uuid, 60);
            applyBuffs(player);

            if (elapsed % AFTERIMAGE_INTERVAL == 0 && player.level() instanceof ServerLevel world) {
                spawnAfterimage(player, world, elapsed);
            }

            if (elapsed > safe) {
                if (elapsed == safe + 1) GeneratedMod.feedback(player, "过载开始反噬！", false);
                if (elapsed % DAMAGE_INTERVAL == 0) {
                    if (player.getHealth() <= MIN_HEALTH) {
                        stop(player, "生命只剩两颗半心，超加速自动停止", false);
                    } else {
                        // damage 返回"是否真的掉血了"：创造等无敌状态下不掉血，
                        // 反噬节奏照常走但不会把人磨死，测试期不会被自动停打断。
                        boolean hurt = player.hurtServer(player.level(), player.damageSources().magic(), DAMAGE_AMOUNT);
                        if (hurt && player.getHealth() <= MIN_HEALTH) {
                            if (player.getHealth() < MIN_HEALTH) player.setHealth(MIN_HEALTH);
                            stop(player, "生命只剩两颗半心，超加速自动停止", false);
                        }
                    }
                }
            }
            syncIfChanged(player);
        }
    }

    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.OVERLOAD_ITEM) || ability != 1) return;
        if (!player.getTags().contains(SANDEVISTAN_TAG)) {
            GeneratedMod.feedback(player, "过载魔法需要 Sandevistan 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            if (player.getTags().contains(OVERLOAD_ACTIVE + ":1")) stop(player, "过载魔法已被沉默", true);
            else GeneratedMod.feedback(player, "过载魔法已被沉默", false);
            sync(player);
            return;
        }
        Integer cooldown = COOLDOWNS.get(player.getUUID());
        if (cooldown != null && cooldown > 0) {
            GeneratedMod.feedback(player, "超加速冷却中：还要 " + Mth.ceil(cooldown / 20.0f) + " 秒", false);
            return;
        }
        String activeTag = OVERLOAD_ACTIVE + ":1";
        if (player.getTags().contains(activeTag)) {
            stop(player, "已关闭：超加速", true);
        } else {
            player.addTag(activeTag);
            ACTIVE_TICKS.put(player.getUUID(), 0);
            SAFE_LIMITS.put(player.getUUID(), safeTicks(player));
            applyBuffs(player);
            player.playNotifySound(SoundEvents.PHANTOM_FLAP, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.8f);
            GeneratedMod.feedback(player, "已启用：超加速", true);
        }
        sync(player);
    }

    public static void select(ServerPlayer player, int ability) {
        if (ability != 1 || !canUse(player)) return;
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 1.6f);
        sync(player);
    }

    public static boolean canUse(Player player) {
        // 旁观者模式一律不能用（与怪力同款 bug 修复）
        return player.getTags().contains(SANDEVISTAN_TAG)
            && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    public static void onJoin(ServerPlayer player) {
        // 反噬计时/安全时长只存在内存，重登后无法可靠续算：若标签还写着"开启"，
        // 统一按正常结束处理并进入冷却，避免反复重登刷新 3 秒安全期。
        if (player.getTags().contains(OVERLOAD_ACTIVE + ":1")) {
            stop(player, "", false);
        } else {
            ACTIVE_TICKS.remove(player.getUUID());
            SAFE_LIMITS.remove(player.getUUID());
            removeBuffs(player);
        }
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ACTIVE_TICKS.remove(uuid);
        SAFE_LIMITS.remove(uuid);
        LAST_SYNCED.remove(uuid);
        removeBuffs(player);
    }

    public static void resetTransient() {
        ACTIVE_TICKS.clear();
        SAFE_LIMITS.clear();
        COOLDOWNS.clear();
        LAST_SYNCED.clear();
    }

    public static boolean isActive(Player player) {
        return player.getTags().contains(OVERLOAD_ACTIVE + ":1");
    }

    public static int cooldownSeconds(Player player) {
        int ticks = cooldownTicks(player);
        return ticks <= 0 ? 0 : (int) Math.ceil(ticks / 20.0f);
    }

    public static boolean isBacklash(Player player) {
        return isActive(player) && ACTIVE_TICKS.getOrDefault(player.getUUID(), 0)
            > SAFE_LIMITS.getOrDefault(player.getUUID(), 60);
    }

    private static int cooldownTicks(Player player) {
        return COOLDOWNS.getOrDefault(player.getUUID(), 0);
    }

    private static void stop(ServerPlayer player, String message, boolean announce) {
        String tag = OVERLOAD_ACTIVE + ":1";
        boolean wasActive = player.getTags().remove(tag);
        ACTIVE_TICKS.remove(player.getUUID());
        SAFE_LIMITS.remove(player.getUUID());
        removeBuffs(player);
        // MonvhuaFull（创造视为拥有）：开关能力不进冷却，也没有 15 秒不能疾跑的惩罚
        if (wasActive && !hasFull(player)) COOLDOWNS.put(player.getUUID(), COOLDOWN_TICKS);
        if (announce && !message.isEmpty()) GeneratedMod.feedback(player, message, false);
        sync(player);
    }

    private static void applyBuffs(ServerPlayer player) {
        addMultiplier(player, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID, 4.0,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        // 超加速期间：近战伤害 +50%、攻击速度 +50%（关闭能力即摘除）
        addMultiplier(player, Attributes.ATTACK_DAMAGE, MELEE_DAMAGE_MODIFIER_ID, 0.5,
            AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        addMultiplier(player, Attributes.ATTACK_SPEED, ATTACK_SPEED_MODIFIER_ID, 0.5,
            AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void addMultiplier(ServerPlayer player,
                                      Holder<Attribute> attribute,
                                      ResourceLocation id, double value, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null || instance.getModifier(id) != null) return;
        instance.addTransientModifier(new AttributeModifier(id, value, operation));
    }

    private static void removeBuffs(ServerPlayer player) {
        removeMultiplier(player, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER_ID);
        removeMultiplier(player, Attributes.ATTACK_DAMAGE, MELEE_DAMAGE_MODIFIER_ID);
        removeMultiplier(player, Attributes.ATTACK_SPEED, ATTACK_SPEED_MODIFIER_ID);
    }

    private static void removeMultiplier(ServerPlayer player,
                                         Holder<Attribute> attribute,
                                         ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.getModifier(id) != null) {
            instance.removeModifier(id);
        }
    }

    private static void spawnAfterimage(ServerPlayer owner, ServerLevel world, int elapsed) {
        OverloadAfterimageEntity ghost = new OverloadAfterimageEntity(GeneratedMod.OVERLOAD_AFTERIMAGE, world);
        ghost.snapTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot());
        ghost.setAfterimageData(owner, colorForTick(elapsed));
        world.addFreshEntity(ghost);
    }

    /** HSV 色相（饱和度/明度拉满）从红色出发扫过彩虹到紫色再回到红色；每具残影只取一个纯色。 */
    private static int colorForTick(int elapsed) {
        float hue = (elapsed % 72) / 72.0f;
        float r = channel(hue, 0.0f);
        float g = channel(hue, 4.0f);
        float b = channel(hue, 2.0f);
        return 0xFF000000 | ((int) (r * 255.0f) << 16) | ((int) (g * 255.0f) << 8) | (int) (b * 255.0f);
    }

    /** 标准 HSV→RGB 单通道：abs((hue*6 + offset) mod 6 - 3) - 1，再夹到 0..1。 */
    private static float channel(float hue, float offset) {
        float six = hue * 6.0f + offset;
        six -= 6.0f * (float) Math.floor(six / 6.0f); // mod 6, keeps positive
        float value = Math.abs(six - 3.0f) - 1.0f;
        return Mth.clamp(value, 0.0f, 1.0f);
    }

    private static void syncIfChanged(ServerPlayer player) {
        String key = stateKey(player);
        if (!key.equals(LAST_SYNCED.get(player.getUUID()))) sync(player, key);
    }

    private static void sync(ServerPlayer player) {
        sync(player, stateKey(player));
    }

    private static void sync(ServerPlayer player, String key) {
        LAST_SYNCED.put(player.getUUID(), key);
        ServerPlayNetworking.send(player, new OverloadStatePayload(
            canUse(player), blockReason(player), isActive(player), isBacklash(player), cooldownSeconds(player)));
    }

    private static String stateKey(ServerPlayer player) {
        return (canUse(player) ? 1 : 0) + ":" + blockReason(player) + ":" + (isActive(player) ? 1 : 0)
            + ":" + (isBacklash(player) ? 1 : 0) + ":" + cooldownSeconds(player);
    }

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 Sandevistan 标签；2 = 被沉默；3 = 旁观者
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(SANDEVISTAN_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }
}
