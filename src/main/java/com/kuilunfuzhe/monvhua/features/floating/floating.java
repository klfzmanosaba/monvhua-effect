/* 漂浮模块已停用。
package com.kuilunfuzhe.monvhua.features.floating;

import com.kuilunfuzhe.monvhua.config.GlobalConfigManager;
import com.kuilunfuzhe.monvhua.features.possession.PossessionManager;
import com.kuilunfuzhe.monvhua.item.config.FloatingConfig;
import com.kuilunfuzhe.monvhua.network.general_stage.GeneralStagePackets.GlobalConfigS2C;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import com.kuilunfuzhe.monvhua.MonvhuaMod;

public class floating {

    private static final String FULL_WITCH_TAG = "MonvhuaFull_disable";
    private static final String FLOATING_TAG = "Floating_disable";

    // 双击相关
    private static long lastJumpTime = 0;
    private static boolean isFloating = false;
    private static final long DOUBLE_JUMP_INTERVAL = 300;
    private static final int FULL_WITCH_SCORE = 90;

    // 缓降计时器（用于分数>=90时持续给缓降）
    private static java.util.Map<java.util.UUID, Integer> slowFallingTimer = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, AbilitySnapshot> fullWitchFlightSnapshots = new java.util.HashMap<>();

    // 能量系统
    private static final int MAX_ENERGY = 100;
    private static final float DEFAULT_FLY_SPEED = 0.05f;
    private static final float CREATIVE_FLY_SPEED = 0.1f;
    private static java.util.Map<java.util.UUID, Double> playerEnergy = new java.util.HashMap<>();
    private static boolean clientHasFullWitchTag = false;
    private static boolean clientHasFullWitchFlight = false;
    private static boolean clientHasFloatingTag = false;  // ← 新增
    private static GlobalConfigManager configManager;
    private static final int STAGES = 7;
    private static final int[] DEFAULT_STAGE_MIN = {0, 0, 6, 21, 41, 61, 71, 81};
    private static final int[] DEFAULT_STAGE_MAX = {0, 5, 20, 40, 60, 70, 80, 100};
    private static final int[] clientStageMin = DEFAULT_STAGE_MIN.clone();
    private static final int[] clientStageMax = DEFAULT_STAGE_MAX.clone();
    private static boolean clientServerFloating = false;
    private static boolean clientNeedsFloatingStopSync = false;

    private record AbilitySnapshot(boolean allowFlying, boolean flying, float flySpeed) {}

    // ==================== 计分板读取 ====================

    public static void initialize(GlobalConfigManager manager) {
        configManager = manager;
    }

    public static void syncStageRanges(GlobalConfigS2C.StageConfig[] configs) {
        if (configs == null) return;
        for (int i = 0; i < configs.length && i < STAGES; i++) {
            GlobalConfigS2C.StageConfig cfg = configs[i];
            if (cfg == null) continue;
            clientStageMin[i + 1] = cfg.minScore();
            clientStageMax[i + 1] = cfg.maxScore();
        }
    }

    public static void resetStageRanges() {
        System.arraycopy(DEFAULT_STAGE_MIN, 0, clientStageMin, 0, DEFAULT_STAGE_MIN.length);
        System.arraycopy(DEFAULT_STAGE_MAX, 0, clientStageMax, 0, DEFAULT_STAGE_MAX.length);
    }

    private static int getMonvhuaScore(Player player) {
        Scoreboard scoreboard = player.getScoreboard();
        Objective objective = scoreboard.getObjective("monvhua");
        if (objective == null) return 1;
        var score = scoreboard.getPlayerScoreInfo(player, objective);
        if (score == null) return 1;
        return Math.clamp(score.value(), 0, 100);
    }

    private static int getStageByScore(Player player, int score) {
        if (player instanceof ServerPlayer && configManager != null) {
            return Math.clamp(configManager.getStageByScore(score), 1, STAGES);
        }

        for (int stage = STAGES; stage >= 1; stage--) {
            if (score >= clientStageMin[stage] && score <= clientStageMax[stage]) {
                return stage;
            }
        }
        return 1;
    }

    private static boolean hasFullWitchTag(Player player) {
        if (player instanceof ServerPlayer) {
            return player.getTags().contains(FULL_WITCH_TAG);
        }
        return clientHasFullWitchTag;
    }

    // ===== 新增：Floating 标签检测方法 =====
    private static boolean hasFloatingTag(Player player) {
        if (player instanceof ServerPlayer) {
            return player.getTags().contains(FLOATING_TAG);
        }
        return clientHasFloatingTag;
    }

    public static void syncFullWitchTag(boolean hasTag) {
        syncFullWitchTag(hasTag, false);
    }

    public static void syncFullWitchTag(boolean hasTag, boolean hasFlight) {
        clientHasFullWitchTag = hasTag;
        clientHasFullWitchFlight = hasFlight;
    }

    // ===== 新增：Floating 标签同步方法 =====
    public static void syncFloatingTag(boolean hasTag) {
        clientHasFloatingTag = hasTag;
    }

    public static void syncFloatingActive(boolean active) {
        clientServerFloating = active;
    }

    public static boolean consumeFloatingStopSync() {
        boolean result = clientNeedsFloatingStopSync;
        clientNeedsFloatingStopSync = false;
        return result;
    }

    public static boolean hasFullWitchFlight(Player player) {
        if (player instanceof ServerPlayer) {
            return  getMonvhuaScore(player) >= FULL_WITCH_SCORE
                    && hasFullWitchTag(player)
                    && hasFloatingTag(player)
                    && getEnergy(player) > 0
                    && !player.isCreative()
                    && !player.isSpectator();
        }
        return clientHasFullWitchFlight && !player.isCreative() && !player.isSpectator();
    }

    private static void updateFullWitchFlight(Player player) {
        java.util.UUID uuid = player.getUUID();

        if (hasFullWitchFlight(player)) {
            fullWitchFlightSnapshots.computeIfAbsent(uuid, ignored -> new AbilitySnapshot(
                    player.getAbilities().mayfly,
                    player.getAbilities().flying,
                    player.getAbilities().getFlyingSpeed()
            ));

            isFloating = false;
            if (player instanceof ServerPlayer) {
                setServerFloating(uuid, false);
            }
            boolean changed = !player.getAbilities().mayfly
                    || player.getAbilities().getFlyingSpeed() != CREATIVE_FLY_SPEED;
            player.getAbilities().mayfly = true;
            player.getAbilities().setFlyingSpeed(CREATIVE_FLY_SPEED);
            player.fallDistance = 0;
            if (changed) {
                player.onUpdateAbilities();
            }
            return;
        }

        boolean hadFullWitchFlight = fullWitchFlightSnapshots.remove(uuid) != null;
        if (!hadFullWitchFlight || player.isCreative() || player.isSpectator()) return;

        if (isFloatingServer(uuid) || isFloating) {
            player.getAbilities().mayfly = true;
            player.getAbilities().setFlyingSpeed(getConfiguredFlySpeed(player));
        } else {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            player.getAbilities().setFlyingSpeed(DEFAULT_FLY_SPEED);
        }
        player.onUpdateAbilities();
    }

    public static boolean shouldPreventFallDamage(ServerPlayer player) {
        int score = getMonvhuaScore(player);
        if (score >= FULL_WITCH_SCORE) {
            return true;
        }
        return isFloatingServer(player.getUUID());
    }

    // ==================== 服务端漂浮状态管理 ====================

    public static boolean isFloatingServer(java.util.UUID uuid) {
        return MonvhuaMod.floatingPlayersServer.contains(uuid);
    }

    public static void setServerFloating(java.util.UUID uuid, boolean floating) {
        if (floating) {
            MonvhuaMod.floatingPlayersServer.add(uuid);
        } else {
            MonvhuaMod.floatingPlayersServer.remove(uuid);
        }
    }

    // ==================== 能量系统方法 ====================

    public static double getMaxEnergy() {
        return FloatingConfig.getInstance().maxEnergy;
    }

    public static double getEnergy(Player player) {
        return playerEnergy.getOrDefault(player.getUUID(), getMaxEnergy());
    }

    public static void setEnergy(Player player, double energy) {
        double maxEnergy = getMaxEnergy();
        if (energy > maxEnergy) energy = maxEnergy;
        if (energy < 0) energy = 0;
        playerEnergy.put(player.getUUID(), energy);
    }

    private static double getEnergyDrainRate(Player player) {
        int score = getMonvhuaScore(player);

        int stage = getStageByScore(player, score);
        return FloatingConfig.getInstance().getEnergyDrain(stage);
    }

    private static double getEnergyRegenRate(Player player) {
        int score = getMonvhuaScore(player);
        int stage = getStageByScore(player, score);
        return FloatingConfig.getInstance().getEnergyRegen(stage);
    }

    private static float getConfiguredFlySpeed(Player player) {
        int score = getMonvhuaScore(player);
        boolean hasTag = hasFullWitchTag(player);

        if (score >= FULL_WITCH_SCORE && hasTag) {
            return CREATIVE_FLY_SPEED;
        }

        int stage = getStageByScore(player, score);
        return FloatingConfig.getInstance().getFlightSpeed(stage);
    }

    public static void tickEnergy(net.minecraft.server.level.ServerPlayer player) {
        java.util.UUID uuid = player.getUUID();
        int score = getMonvhuaScore(player);
        boolean hasTag = hasFullWitchTag(player);
        if (PossessionManager.isTarget(player)) {
            PossessionManager.enforceGroundMovement(player);
        } else {
            updateFullWitchFlight(player);
        }

        // 分数 >= 90 的缓降处理
        if (score >= FULL_WITCH_SCORE) {
            if (hasTag) {
                // 有标签：移除缓降，停止计时器
                slowFallingTimer.remove(uuid);
                player.removeEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING);
            } else {
                // 无标签：每 20 tick 给一次缓降 II（1秒，等级1）
                int timer = slowFallingTimer.getOrDefault(uuid, 0);
                timer++;
                if (timer >= 20) {
                    timer = 0;
                    player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.SLOW_FALLING, 20, 1, false, false, true));
                }
                slowFallingTimer.put(uuid, timer);
            }
        }

        boolean isServerFloating = isFloatingServer(uuid);
        boolean fullWitchFlightActive = hasFullWitchFlight(player) && player.getAbilities().flying;
        double currentEnergy = getEnergy(player);

        if (isServerFloating || fullWitchFlightActive) {
            double drainPerSecond = getEnergyDrainRate(player);
            double drainPerTick = drainPerSecond / 20.0;
            currentEnergy -= drainPerTick;

            if (currentEnergy <= 0) {
                currentEnergy = 0;
                setEnergy(player, currentEnergy);
                applyServerFloating(player, false);
                player.displayClientMessage(Component.literal("§c[漂浮] §f能量耗尽，漂浮解除"), true);
            } else {
                setEnergy(player, currentEnergy);
            }
        } else {
            double regenPerTick = getEnergyRegenRate(player) / 20.0;
            currentEnergy += regenPerTick;
            setEnergy(player, currentEnergy);
        }
    }

    public static boolean canStartFloating(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return false;
        if (!hasFloatingTag(player)) return false;
        if (hasFullWitchFlight(player)) return false;

        return getEnergy(player) > 0;
    }

    public static void applyServerFloating(ServerPlayer player, boolean active) {
        // 漂浮功能入口已停用；仍允许清除现有漂浮状态。
        if (active) return;

        java.util.UUID uuid = player.getUUID();
        if (active && PossessionManager.isTarget(player)) {
            setServerFloating(uuid, true);
            player.getAbilities().flying = false;
            player.setNoGravity(false);
            player.onUpdateAbilities();
            return;
        }
        if (active && !canStartFloating(player)) {
            active = false;
        }

        setServerFloating(uuid, active);
        if (active) {
            player.fallDistance = 0;
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.getAbilities().setFlyingSpeed(getConfiguredFlySpeed(player));
        } else {
            boolean keepFullWitchFlight = hasFullWitchFlight(player);
            player.getAbilities().mayfly = keepFullWitchFlight;
            player.getAbilities().flying = false;
            player.getAbilities().setFlyingSpeed(keepFullWitchFlight ? CREATIVE_FLY_SPEED : DEFAULT_FLY_SPEED);
        }
        player.onUpdateAbilities();
    }

    // ==================== 核心逻辑（客户端）====================

    public static void tick(Player player) {
        int score = getMonvhuaScore(player);
        boolean hasTag = hasFullWitchTag(player);
        updateFullWitchFlight(player);

        // 分数 >= 90 且无标签时，强制关闭飞行
        if (score >= FULL_WITCH_SCORE && !hasTag) {
            if (isFloating) {
                deactivateFloating(player);
                clientServerFloating = false;
                player.displayClientMessage(Component.literal("§c[漂浮] §f无法使用（需要完全魔女化）"), true);
            }
            return;
        }

        // 检查服务端漂浮状态，如果不一致则同步关闭
        boolean serverFloating = player instanceof ServerPlayer
                ? isFloatingServer(player.getUUID())
                : clientServerFloating;
        if (isFloating && !serverFloating) {
            isFloating = false;
            player.setDeltaMovement(player.getDeltaMovement().x, 0, player.getDeltaMovement().z);
            player.fallDistance = 0;
            player.getAbilities().mayfly = hasFullWitchFlight(player);
            player.getAbilities().flying = false;
            player.getAbilities().setFlyingSpeed(hasFullWitchFlight(player) ? CREATIVE_FLY_SPEED : DEFAULT_FLY_SPEED);
            player.onUpdateAbilities();
            player.displayClientMessage(Component.literal("§c[漂浮] §f已关闭"), true);
            return;
        }

        // 手动飞行模式
        if (isFloating) {
            player.fallDistance = 0;

            if (player.onGround()) {
                player.setDeltaMovement(player.getDeltaMovement().x, 0, player.getDeltaMovement().z);
                player.fallDistance = 0;
                deactivateFloating(player);
                player.displayClientMessage(Component.literal("§c[漂浮] §f已落地解除"), true);
            }
        }
    }

    public static Boolean onPlayerJump(Player player) {
        // 双击跳跃的漂浮功能入口已停用。
        return null;

*/
        /*
//        System.out.println("§e[调试] onPlayerJump 被调用，玩家：" + player.getName().getString());

        if (player.isCreative() || player.isSpectator()) {
//            System.out.println("§e[调试] 创造或旁观模式，跳过");
            return null;
        }

        // ===== 新增：检查是否有 Floating 标签 =====
        if (!hasFloatingTag(player)) {
//            System.out.println("§e[调试] 没有 Floating 标签，无法激活漂浮");
            return null;
        }

        int score = getMonvhuaScore(player);
        boolean hasTag = hasFullWitchTag(player);

        // 分数 >= 90 且没有 MonvhuaFull 标签时，无法使用飞行
        if (score >= FULL_WITCH_SCORE && !hasTag) {
//            System.out.println("§e[调试] 分数 >= 90 且无 MonvhuaFull 标签，禁止飞行");
            if (isFloating) {
                deactivateFloating(player);
                clientServerFloating = false;
                return false;
            }
            return null;
        }

        if (hasFullWitchFlight(player)) {
            lastJumpTime = 0;
            return null;
        }

        long currentTime = System.currentTimeMillis();
//        System.out.println("§e[调试] 距离上次按空格：" + (currentTime - lastJumpTime) + "ms");

        if (currentTime - lastJumpTime < DOUBLE_JUMP_INTERVAL) {
//            System.out.println("§e[调试] 检测到双击！");
            if (isFloating) {
                deactivateFloating(player);
                clientServerFloating = false;
                lastJumpTime = 0;
                return false;
            } else {
                // 检查能量是否足够
                double currentEnergy = getEnergy(player);
                if (currentEnergy <= 0) {
                    player.displayClientMessage(Component.literal("§c[漂浮] §f能量不足，无法激活"), true);
//                    System.out.println("§e[调试] 能量不足，无法激活");
                    lastJumpTime = 0;
                    return null;
                }
                activateFloating(player);
                clientServerFloating = true;
                lastJumpTime = 0;
                return true;
            }
        } else {
//            System.out.println("§e[调试] 第一次按空格，记录时间");
            lastJumpTime = currentTime;
        }
        return null;
        */
/*
    }

    private static float getFlySpeedMultiplier(Player player) {
        int score = getMonvhuaScore(player);
        boolean hasTag = hasFullWitchTag(player);

        // 拥有 MonvhuaFull 标签且分数 >= 90 时，创造级飞行速度（2倍原版）
        if (score >= FULL_WITCH_SCORE && hasTag) {
            return 1.0f;
        }

        return getConfiguredFlySpeed(player) / DEFAULT_FLY_SPEED;
    }

    public static void activateFloating(Player player) {
        // 漂浮激活入口已停用。
        return;

*/
        /*
        if (isFloating) return;

        isFloating = true;
        player.fallDistance = 0;
        player.setDeltaMovement(player.getDeltaMovement().x, 0, player.getDeltaMovement().z);

        float flySpeed = getConfiguredFlySpeed(player);

        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        player.getAbilities().setFlyingSpeed(flySpeed);
        player.onUpdateAbilities();

        player.displayClientMessage(Component.literal("§a[漂浮] §f已激活"), true);
        */
/*
    }

    public static void deactivateFloating(Player player) {
        if (!isFloating) return;

        isFloating = false;
        player.setDeltaMovement(player.getDeltaMovement().x, 0, player.getDeltaMovement().z);
        player.fallDistance = 0;

        boolean keepFullWitchFlight = hasFullWitchFlight(player);
        player.getAbilities().mayfly = keepFullWitchFlight;
        player.getAbilities().flying = false;
        player.getAbilities().setFlyingSpeed(keepFullWitchFlight ? CREATIVE_FLY_SPEED : DEFAULT_FLY_SPEED);
        player.onUpdateAbilities();

        clientServerFloating = false;
        clientNeedsFloatingStopSync = true;

        player.displayClientMessage(Component.literal("§c[漂浮] §f已关闭"), true);
    }

    public static boolean isFloating() {
        return isFloating;
    }
}
*/
