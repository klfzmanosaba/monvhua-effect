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

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.GameType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "灭世魔女"魔法（GrandWitch 标签）的服务端实现。
 * 原能力一"血色天"已整体迁往"管理员魔法二"（见 Admin2MagicSystem），
 * 现在这本魔法书下有两档新能力，功能尚在设计中，先占好轮盘位与按键通道：
 *   能力一"魔女因子"（设计中）
 *   能力二"魔女杀手"（设计中）
 *
 * 使用前提与灭世魔女族一致：GrandWitch 标签 + 未被 Silenced 沉默 + 不是旁观者。
 * 轮盘选择会记住档位（服务端权威、随 ApocalypseStatePayload 下发）；
 * 释放魔法键按下只回一句"功能设计中"，不产生任何游戏效果。
 * 将来做具体功能时，把 toggle 里的占位回执换成真正的分支即可。
 *
 * 被动"创造飞行"（用户要求）：同时持有 GrandWitch + MonvhuaFull 两个标签
 * ——即"灭世魔女生效"——就自动获得创造同款飞行。不用拿书、不用开启、不耗能量；
 * 掉标签、被沉默、进旁观都当场收回（创造/旁观由原版自己管飞行，一概不碰）。
 * 与漂浮魔法的飞行互不打架：两边各自记"发放名册"，只要另一方还想要这趟飞行
 * 就不收回权限（见 applyFlight 与 FloatSystem.wantsFlightGrant）。
 */
public final class ApocalypseSystem {
    public static final String APOCALYPSE_TAG = "GrandWitch";
    public static final String FULL_TAG = "MonvhuaFull";
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    /** 能力一"魔女因子" / 能力二"魔女杀手"（均为设计中）。 */
    public static final int ABILITY_FACTOR = 1;
    public static final int ABILITY_KILLER = 2;

    private static final String[] ABILITY_NAMES = {"", "魔女因子", "魔女杀手"};

    /** 被动飞行用的创造基准速度（与 FloatSystem 同一惯例）。 */
    private static final float CREATIVE_FLY_SPEED = 0.05F;

    /** 每位玩家当前在灭世轮盘里选中的档位（1 魔女因子 / 2 魔女杀手，会话级）。 */
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    /** 被动"创造飞行"的发放名册：只收回我们自己给出去的，别人给的不动。 */
    private static final Set<UUID> FLIGHT_GRANTED = new HashSet<>();

    private ApocalypseSystem() {
    }

    // ---------------------------------------------------------------- 入口

    /** 轮盘选中魔女因子/魔女杀手（客户端只在手持灭世魔法书时才发这个包）。 */
    public static void select(ServerPlayer player, int ability) {
        if (ability != ABILITY_FACTOR && ability != ABILITY_KILLER) return;
        if (!canUse(player)) {
            sync(player);
            return;
        }
        SELECTED.put(player.getUUID(), ability);
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS,
            0.45f, ability == ABILITY_KILLER ? 1.15f : 0.62f);
        sync(player);
    }

    /** 释放魔法键按下：两档都还在设计中，只回一句提示（占位回执，无冷却无效果）。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.APOCALYPSE_ITEM)) return;
        if (ability != ABILITY_FACTOR && ability != ABILITY_KILLER) return;
        if (!player.getTags().contains(APOCALYPSE_TAG)) {
            GeneratedMod.feedback(player, "灭世魔女需要 GrandWitch 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            GeneratedMod.feedback(player, "灭世魔女已被沉默", false);
            return;
        }
        if (player.isSpectator()) {
            GeneratedMod.feedback(player, "旁观者模式无法使用魔法", false);
            return;
        }
        GeneratedMod.feedback(player, ABILITY_NAMES[ability] + "：功能设计中，敬请期待", false);
        sync(player);
    }

    public static boolean canUse(ServerPlayer player) {
        // GrandWitch 标签 + 没被沉默 + 不是旁观者（血色天迁走后不再要求 MonvhuaFull）
        return player.getTags().contains(APOCALYPSE_TAG)
            && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    public static void onJoin(ServerPlayer player) {
        LAST_SYNCED.remove(player.getUUID());
        sync(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        LAST_SYNCED.remove(uuid);
        SELECTED.remove(uuid);
        FLIGHT_GRANTED.remove(uuid);
    }

    /** 停服清场：全是瞬态运行状态。 */
    public static void resetTransient() {
        SELECTED.clear();
        LAST_SYNCED.clear();
        FLIGHT_GRANTED.clear();
    }

    // ---------------------------------------------------------------- 被动"创造飞行"

    /**
     * 灭世魔女是否生效（被动"创造飞行"的判定，服务端唯一口径）：
     * GrandWitch + MonvhuaFull 两个标签同时持有、没被沉默、活着，
     * 且不在创造/旁观（那两种模式原版自带飞行，改了反而会把人钉在半空）。
     * FloatSystem 收回飞行前也读它，避免把灭世魔女的被动一脚踢掉。
     */
    public static boolean passiveFlightWants(ServerPlayer player) {
        return !isVanillaFlyMode(player)
            && player.isAlive()
            && player.getTags().contains(APOCALYPSE_TAG)
            && player.getTags().contains(FULL_TAG)
            && !player.getTags().contains(SILENCED_TAG);
    }

    /**
     * 每 tick 对一次被动飞行账（只认 FLIGHT_GRANTED 名册，不碰别人发放的飞行权限）：
     * 生效就补发/保持创造同款 allowFlying；失效就收回——但若漂浮能力还指着这趟
     * 飞行（FloatSystem.wantsFlightGrant）只摘名册不收回，免得互相抢着关对方的开关。
     */
    private static void applyFlight(ServerPlayer player) {
        if (isVanillaFlyMode(player)) return;
        UUID uuid = player.getUUID();
        boolean want = passiveFlightWants(player);
        boolean granted = FLIGHT_GRANTED.contains(uuid);
        if (!want && !granted) return; // 我们既没给过、也不该给：别人的权限原样不动
        Abilities abilities = player.getAbilities();
        if (want) {
            if (!granted || !abilities.mayfly || abilities.getFlyingSpeed() != CREATIVE_FLY_SPEED) {
                abilities.mayfly = true;
                abilities.setFlyingSpeed(CREATIVE_FLY_SPEED);
                player.onUpdateAbilities();
            }
            FLIGHT_GRANTED.add(uuid);
        } else {
            if (!FloatSystem.wantsFlightGrant(player)) {
                abilities.mayfly = false;
                abilities.setFlyingSpeed(CREATIVE_FLY_SPEED);
                if (abilities.flying) abilities.flying = false;
                player.onUpdateAbilities();
            }
            FLIGHT_GRANTED.remove(uuid);
        }
    }

    /** 创造/旁观：原版自己管飞行权限，我们一个字都不改（旁观者魔法一律无效）。 */
    private static boolean isVanillaFlyMode(ServerPlayer player) {
        GameType mode = player.gameMode();
        return mode == GameType.CREATIVE || mode == GameType.SPECTATOR;
    }

    // ---------------------------------------------------------------- tick

    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            applyFlight(player);
            syncIfChanged(player);
        }
    }

    // ---------------------------------------------------------------- 同步

    private static int selected(ServerPlayer player) {
        return SELECTED.getOrDefault(player.getUUID(), ABILITY_FACTOR);
    }

    private static void syncIfChanged(ServerPlayer player) {
        String key = stateKey(player);
        if (!key.equals(LAST_SYNCED.get(player.getUUID()))) {
            LAST_SYNCED.put(player.getUUID(), key);
            sync(player);
        }
    }

    private static void sync(ServerPlayer player) {
        LAST_SYNCED.put(player.getUUID(), stateKey(player));
        ServerPlayNetworking.send(player, new ApocalypseStatePayload(
            canUse(player), blockReason(player), selected(player)));
    }

    private static String stateKey(ServerPlayer player) {
        return (canUse(player) ? 1 : 0) + ":" + blockReason(player) + ":" + selected(player);
    }

    private static int blockReason(ServerPlayer player) {
        // 1=缺 GrandWitch 标签 2=被沉默 3=旁观者（与客户端 REASON_* 常量对应）
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(APOCALYPSE_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }
}
