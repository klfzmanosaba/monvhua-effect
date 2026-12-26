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

/*
 * hiromagic —— 本模组的创作者及拥有者仅属于：寒墨霜笙。
 * 保留所有权利（All Rights Reserved），未经许可不得分发、修改或商用。
 */
package cn.blockforge.generated.modc6a83298;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/**
 * 禁行方块的全部判定逻辑。
 *
 * ── 禁区怎么找 ──
 * 不做任何"登记表"：判断某一格是不是禁区时，直接在同一个 (x, z) 列上现扫——
 * 向下扫 70 格（上方禁区的来源）、向上一直扫到世界顶（下方禁区的来源），看到禁行方块就算命中。
 * 玩家所在的列永远在自己已加载的区块里，区块的竖直整列随区块一起驻留内存，
 * 所以区块卸载、服务器重启、跨维度传送都不会让状态不同步（这也是不用 BlockEntity
 * 维护静态注册表的原因——那种表重启/卸载后就是脏数据）。每格几十次内存读，代价可以忽略。
 *
 * ── 沉默标签（Silenced）的所有权 ──
 * 命令标签本身没有"谁给的"信息，直接进图挂、出图删会把别的系统给的 3 分钟沉默一起吞掉。
 * 这里用记分板目标 {@code hiromagic_sil} 记每人当前状态（写进存档，崩服重启也不丢）：
 *   0 = 与禁区无关；1 = 沉默是禁区挂的（我们负责回收）；2 = 进禁区时标签已经在了（旁观模式，
 *   绝不替别人删）。玩家每次在区域内时若标签被第三方删掉，下一 tick 会重新补上——
 *   只要还站在禁区内，沉默就一直有效。离开时只有状态 1 才执行回收。
 *
 * ── 方块改动拦截 ──
 * · 破坏：PlayerBlockBreakEvents.BEFORE 直接返回 false（{@link #allowBreak}），方块不碎、零掉落；
 * · 放置：BlockItemNoEntryMixin 拦在 BlockItem.place 落盘之前返回 false——事件"取消"而非
 *   "先放后拆"，背包里的方块原样保留，不吞方块也不刷掉落物；
 * · 桶装/倒液体：UseBlockCallback 同款思路（{@link #denyBucketUse}）；
 * · 活塞推入 / 方块掉落：见两个对应的 Mixin；
 * · 魔法类破坏（怪力·破门而入 / 暴力拆卸快速破拆 / 管理魔法·黑洞弹）：这些走的是
 *   服务端直接 removeBlock/breakBlock 的旁路，触发不到玩家破坏事件，所以由
 *   {@link #allowMagicBreak}（带反馈）和 {@link #magicSweepsPast}（弹体沿途静默跳过）
 *   在各自的破坏点前逐个把关。
 * 以上只针对带 "player" 命令标签的玩家；活塞与掉落方块属于"外部物理机制"，对所有人一律拦截。
 */
public final class NoEntrySystem {
    /** 竖直上方禁区高度：禁行方块正上方 70 格（含第 70 格）。 */
    public static final int RANGE = 70;
    /** 与"幻视"共用的受限玩家标签：只有带它的玩家才受禁行方块管制。 */
    public static final String PLAYER_TAG = VisionSystem.PLAYER_TAG;
    /** 沉默所有权记分板：1=禁区给的，2=别人给的（旁观）。随世界存档持久化。 */
    public static final String SILENCE_OBJECTIVE = "hiromagic_sil";
    private static final int SIL_NONE = 0;
    private static final int SIL_OWNER = 1;
    private static final int SIL_OBSERVER = 2;

    private NoEntrySystem() { }

    // ────────────────────────────── 禁区判定 ──────────────────────────────

    /**
     * 该格是否落在禁区内（方块改动一律管制）：
     * · 本身是禁行方块；
     * · 上方禁区——正下方 70 格以内有禁行方块；
     * · 下方禁区——正上方直到世界顶任意高度有禁行方块（它的下方禁区直达基岩层）。
     */
    public static boolean protects(Level world, BlockPos pos) {
        return isNoEntry(world.getBlockState(pos))
            || hasBaseBelow(world, pos)
            || hasBaseAbove(world, pos);
    }

    /** 玩家脚底是否落在某块禁行方块的禁区内（上、下都算；用于沉默标签）。 */
    public static boolean inSilenceZone(Player player) {
        // 只有带 "player" 标签的受限玩家才受禁区沉默影响（与破坏/放置拦截同一口径）
        if (!player.getTags().contains(PLAYER_TAG)) return false;
        Level world = player.level();
        BlockPos feet = BlockPos.containing(player.getX(), player.getY(), player.getZ());
        return protects(world, feet);
    }

    private static boolean isNoEntry(BlockState state) {
        return state.getBlock() instanceof NoEntryBlock;
    }

    private static boolean hasBaseBelow(Level world, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(pos.getX(), pos.getY(), pos.getZ());
        int baseY = pos.getY();
        for (int dy = 1; dy <= RANGE; dy++) {
            cursor.setY(baseY - dy);
            if (isNoEntry(world.getBlockState(cursor))) return true;
        }
        return false;
    }

    /** 下方禁区：同一列从脚下往上一路扫到世界最高高度，中途见到禁行方块即命中。 */
    private static boolean hasBaseAbove(Level world, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(pos.getX(), pos.getY(), pos.getZ());
        int topY = world.getMaxY();
        for (int y = pos.getY() + 1; y <= topY; y++) {
            cursor.setY(y);
            if (isNoEntry(world.getBlockState(cursor))) return true;
        }
        return false;
    }

    // ────────────────────────────── 沉默标签管理 ──────────────────────────────

    /** 每个 tick 跑一次：进入挂标签、离开按所有权回收、在区域内被抢删则补挂。 */
    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean inside = inSilenceZone(player);
            int record = GeneratedMod.score(player, SILENCE_OBJECTIVE);
            boolean tagged = player.getTags().contains(GeneratedMod.SILENCED_TAG);
            if (inside) {
                if (!tagged) {
                    player.addTag(GeneratedMod.SILENCED_TAG);
                    GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SIL_OWNER);
                } else if (record == SIL_NONE) {
                    // 进图前就沉默了（别的系统给的）：只旁观，不抢回收权。
                    GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SIL_OBSERVER);
                }
            } else if (record != SIL_NONE) {
                if (record == SIL_OWNER && tagged) {
                    if (player.hasEffect(GeneratedMod.TREDGIM)) {
                        // 特雷德基姆仍然生效：把沉默所有权交给 WitchBrewSystem，
                        // 不能在这里删掉标签，否则玩家离开禁区后就会带着效果却不再沉默。
                        clearScore(player);
                        WitchBrewSystem.claimSilenceOwnership(player);
                        continue;
                    }
                    player.removeTag(GeneratedMod.SILENCED_TAG);
                }
                clearScore(player);
            }
        }
    }

    /**
     * 由另一个沉默来源转交所有权时调用：玩家仍在禁区内、带 player 标签且标签还在，
     * 就把禁区记录升级为"自己拥有"。之后离开禁区时由本系统负责回收。
     */
    public static void claimSilenceOwnership(ServerPlayer player) {
        if (!inSilenceZone(player)) return;
        if (!player.getTags().contains(GeneratedMod.SILENCED_TAG)) return;
        GeneratedMod.setScore(player, SILENCE_OBJECTIVE, SIL_OWNER);
    }

    /** 下线/停服：是禁区给的沉默就回收，不给离线玩家留脏标签。 */
    public static void cleanupPlayer(ServerPlayer player) {
        int record = GeneratedMod.score(player, SILENCE_OBJECTIVE);
        if (record == SIL_NONE) return;
        if (record == SIL_OWNER && player.getTags().contains(GeneratedMod.SILENCED_TAG)) {
            if (player.hasEffect(GeneratedMod.TREDGIM)) {
                // 离线/停服时特雷德基姆仍在生效：转移给 WitchBrewSystem，别留下永久沉默
                clearScore(player);
                WitchBrewSystem.claimSilenceOwnership(player);
                return;
            }
            player.removeTag(GeneratedMod.SILENCED_TAG);
        }
        clearScore(player);
    }

    public static void onServerStopping(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            cleanupPlayer(player);
        }
    }

    private static void clearScore(Player player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = scoreboard.getObjective(SILENCE_OBJECTIVE);
        if (objective == null) return;
        try {
            scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(player.getName().getString()), objective)
                .reset();
        } catch (RuntimeException ignored) { }
    }

    // ────────────────────────────── 破坏 / 放置拦截 ──────────────────────────────

    /** 破坏事件（BEFORE）：受限玩家在禁区内 → false 取消事件（不破坏、零掉落）。 */
    public static boolean allowBreak(Level world, Player player, BlockPos pos) {
        if (!player.getTags().contains(PLAYER_TAG)) return true;
        if (!protects(world, pos)) return true;
        denyFeedback(player);
        return false;
    }

    /** Mixin 用：放置即将写进禁区的这一格，该玩家是否被禁止。 */
    public static boolean deniesPlace(Level world, Player player, BlockPos pos) {
        if (!player.getTags().contains(PLAYER_TAG)) return false;
        if (!protects(world, pos)) return false;
        if (!world.isClientSide) denyFeedback(player);
        return true;
    }

    /** 桶（打水/倒水/拾 lava）走 UseBlockCallback：目标格或侧面相邻格在禁区里 → 拦。 */
    public static boolean denyBucketUse(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (!(player.getItemInHand(hand).getItem() instanceof BucketItem)) return false;
        if (!player.getTags().contains(PLAYER_TAG)) return false;
        BlockPos target = hit.getBlockPos();
        boolean fluidHere = !world.getBlockState(target).getFluidState().isEmpty();
        boolean hitsZone = (fluidHere && protects(world, target)) || protects(world, target.relative(hit.getDirection()));
        if (!hitsZone) return false;
        if (!world.isClientSide) denyFeedback(player);
        return true;
    }

    /**
     * 会改写方块的工具性使用（打火石/火焰弹、骨粉、锄、锹、斧、剪刀、末地水晶）同样走
     * UseBlockCallback：它们不经过 BlockItem.place，旧版只拦桶会让受限玩家在禁区里
     * 点火、催熟、锄地、去皮、放末地水晶。只拦会改方块的物品，开箱/开门等交互不受影响。
     */
    public static boolean denyZoneToolUse(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (!player.getTags().contains(PLAYER_TAG)) return false;
        ItemStack stack = player.getItemInHand(hand);
        boolean mutates = stack.getItem() instanceof FlintAndSteelItem
            || stack.getItem() instanceof FireChargeItem
            || stack.getItem() instanceof BoneMealItem
            || stack.getItem() instanceof HoeItem
            || stack.getItem() instanceof ShovelItem
            || stack.getItem() instanceof AxeItem
            || stack.getItem() instanceof ShearsItem
            || stack.getItem() instanceof EndCrystalItem;
        if (!mutates) return false;
        BlockPos target = hit.getBlockPos();
        if (!protects(world, target) && !protects(world, target.relative(hit.getDirection()))) return false;
        if (!world.isClientSide) denyFeedback(player);
        return true;
    }

    /**
     * 魔法类破坏的统一闸门：破门而入、暴力拆卸这类"服务端直接拆方块"的旁路
     * 触发不到 PlayerBlockBreakEvents，必须在各自落手前调用一次。
     * 施法者不受管制（无 player 标签）或目标不在禁区 → true 放行；
     * 被拦 → 附带动作栏红字 + 否决音，返回 false。
     */
    public static boolean allowMagicBreak(Level world, Player caster, BlockPos pos) {
        return allowBreak(world, caster, pos);
    }

    /** 弹体沿途吞噬用（黑洞弹）：先问施法者是否受管制，管制中且这格在禁区 → 该格跳过不吞（无逐格反馈，防刷屏）。 */
    public static boolean magicSweepsPast(Level world, ServerPlayer caster, BlockPos pos) {
        // 主人已离线时查不到标签，保守按“受管制”处理：宁可跳过禁区里的方块，
        // 也不让飞行中的黑洞球靠主人下线绕过禁区保护。
        boolean restricted = caster == null || caster.getTags().contains(PLAYER_TAG);
        return restricted && protects(world, pos);
    }

    /** 统一的"改不动"反馈：动作栏红字 + 村民否决音（服务端发，客户端零预测穿帮）。 */
    private static void denyFeedback(Player player) {
        player.displayClientMessage(Component.literal("⛔ 禁行方块封锁了这片区域，你无法改动这里的方块"), true);
        player.playNotifySound(SoundEvents.VILLAGER_NO, net.minecraft.sounds.SoundSource.PLAYERS, 0.55f, 0.85f);
    }
}
