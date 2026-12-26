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

import cn.blockforge.generated.modc6a83298.entity.LiquidOrbEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "液体操控"魔法（需 LiquidControl 标签）的服务端实现。原版附魔书外观，
 * 充能分两池：水充能（水蓝）与血充能（血红），上限同为一个"能量上限"
 * （初始 100，按 monvhua 分数 ≥10/≥25/≥45/≥60/≥70/≥80 升到 125/150/175/200/
 * 250/300，MonvhuaFull 500，见 chargeMax；落笔成画的活体画灵每只再占走 50，
 * 实际封顶见 effectiveChargeMax）。
 *
 * 能力一"储液"（开关）：开着时，2 格内出现"液体"就按每秒 10 点充能——
 *   水：附近有水（水源/流水/含水方块）就涨水充能；
 *   血：附近有血迹（monvhua forensics 联动）就涨血充能，优先吸最近的一处；
 *   血迹随吸收变小，一处被吸满 20 血充能即消失；充能到顶不再吸收。
 * 能力二"浸染"（点按）：耗 25 充能丢球。水充能→水球（命中爆喷溅粒子、
 *   范围内挂 30s 潮湿 I，paoku 联动，是 AOE）；血充能→血球（血红粒子、
 *   同样是类喷溅药水 AOE——落点半径内的生物一律挂 30s 染血，砸在方块上
 *   也照挂，并在落点投出血迹、之后数秒自然扩散）。消耗哪池：余量多的一池，持平用水。
 * 能力三"避水术"（开关，monvhua≥10）：开着免疫潮湿/染血的施加与减速、
 *   可在水面行走（走得出岸、踏得进水，下蹲可入水）；开启瞬间若自身带着潮湿
 *   或染血，向半径 3 格放出对应颜色的粒子冲击波（以自身为球心、水平密上方疏），
 *   把周围生物无伤害击退约 1 格，并净化自身。
 * 能力四"剥离"（开关，monvhua≥45）：开着时对目标造成的每笔伤害，让目标
 *   在 5 秒内流失此次伤害一定比例的等量生命（第 20 条削弱：按 monvhua 分数
 *   ≥45/≥60/≥70/≥80 分档为 20%/40%/60%/80%，带 MonvhuaFull 标签不削弱按
 *   100%；自定义伤害类型 liquid_drain，护甲/保护/抗性/减免全部绕开），
 *   施术者按流失生命 ×10 得血充能。
 * 能力五"落笔成画"（蓄力 1 秒，monvhua≥60）：按住释放魔法键蓄力、松手才画
 *   （不足 1 秒松手=取消，不消耗）；蓄满后耗 50 充能（血水皆可），并占用
 *   50 点"能量上限"（画灵活着期间从有效上限里扣，见 effectiveChargeMax）。
 *   从玩家在 \ 键配置面板里按权重配的召唤池抽一只画出（权重=份数，见
 *   WeightedEntry；池子为空退回兔子/狗各 50%）。画出来的生物：绝不攻击召唤者、
 *   被召唤者或带「魔女消亡之时」附魔的武器一击必杀；死亡释放它占用的 50 能量
 *   上限，被召唤者亲手杀死再额外 +50 充能；落笔时若有效上限已不足 50，先抹掉
 *   最早画出的生物（按"亲手杀死"结算，充能与能量上限双双返还）再画这一笔；
 *   召唤者本人陨落时，名下所有画灵当场殉主消散（不算亲手杀死，只还上限不还充能）；
 *   画出来的生物全程不断冒紫色"X"原版粒子（附魔暴击的 ENCHANTED_HIT）。
 *   其余 AI 正常（狗护主等）。
 *
 * 开关状态存命令标签（脱手持续、重登不丢），两池充能存记分板（重启不白给），
 * 剥离流失/冲击波/血迹扩散是运行态（停服即清）。被沉默：开关当场解除、
 * 点按技能只回一句提示——与其他魔法同一惯例。
 */
public final class LiquidControlSystem {
    public static final String LIQUID_TAG = "LiquidControl";
    public static final String SILENCED_TAG = GeneratedMod.SILENCED_TAG;
    /** 魔女化完全体标签（与其他系统同名同义）：带着它，剥离不吃削弱档。 */
    public static final String FULL_TAG = "MonvhuaFull";
    /** 开关型能力的持久标签（:1 储液 / :3 避水术 / :4 剥离）。 */
    public static final String ACTIVE = GeneratedMod.MOD_ID + ".liquid_active";
    /** 落笔成画生物的标记标签（+ 召唤者 UUID + 消耗池 + 落笔时刻）。 */
    public static final String PAINT_TAG = GeneratedMod.MOD_ID + ".painting";
    public static final String PAINT_OWNER = GeneratedMod.MOD_ID + ".painting_owner";
    public static final String PAINT_POOL = GeneratedMod.MOD_ID + ".painting_pool";
    /** 落笔时刻（世界 tick）：跨重启判断"谁是最早召唤的"就认这个。 */
    public static final String PAINT_TIME = GeneratedMod.MOD_ID + ".painting_time";
    /** 两池充能的记分板存档（掉线/重启不白给）。 */
    public static final String WATER_OBJECTIVE = "hiromagic_lc_w";
    public static final String BLOOD_OBJECTIVE = "hiromagic_lc_b";

    public static final int SOAK_DURATION_TICKS = 600;   // 30 秒
    public static final int SOAK_COST = 25;
    public static final int PAINT_COST = 50;
    public static final int PAINT_REFUND = 50;
    /** 每秒充能点数（能力一开着、2 格内有对应液体时）。 */
    public static final int CHARGE_PER_SECOND = 10;
    /** 血迹联动（反射桥）扫描间隔：每 10 tick 查一次，按间隔一次性补足 5 点，平均仍是 10 点/秒。 */
    private static final int BLOOD_SCAN_INTERVAL = 10;
    /** "靠近液体"的判定半径（格）。 */
    public static final double LIQUID_RANGE = 2.0;
    /** 避水术冲击波的半径（格）。 */
    public static final double SHOCK_RADIUS = 3.0;
    /** 剥离：每笔伤害的流失窗口（5 秒）与血充能倍率。 */
    public static final int DRAIN_TICKS = 100;
    public static final double DRAIN_CHARGE_MULT = 10.0;

    /** 落笔成画蓄力时长（20 tick = 1 秒），按住释放魔法键蓄满松手才画。 */
    public static final int PAINT_CHARGE_TICKS = 20;
    /** 血球砸出的血迹扩散：投完初始几片后，每秒再补一片，持续这么多秒。 */
    private static final int SPREAD_SECONDS = 10;

    private static final Map<UUID, int[]> CHARGES = new HashMap<>();          // [水, 血]
    /** 落笔成画蓄力中的玩家 → 已蓄 tick（0..PAINT_CHARGE_TICKS）。 */
    private static final Map<UUID, Integer> PAINT_CHARGES = new HashMap<>();
    private static final Map<UUID, Float> WATER_ACC = new HashMap<>();
    private static final Map<UUID, Float> BLOOD_ACC = new HashMap<>();
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, String> LAST_SYNCED = new HashMap<>();
    /**
     * 一处血迹的记账：累计被吸了多少血充能 + 最后一次看见它的 tick。
     * key = 血迹所在方块（稳定标识，见 ForensicsBridge.patchesNear）；
     * 吸满 20 后条目【不删】——删了就会在"清洗后补丁引用变化"的路径上重新从 0 记账，
     * 一处血迹被无限续吸、永不消失（本 bug 修复）。久未再见（≥10 分钟）才回收占位。
     */
    private static final Map<String, PatchDebit> PATCH_ABSORBED = new HashMap<>();
    /** 记账条目的回收时限（tick）：10 分钟没在任何玩家身边出现过就遗忘。 */
    private static final int PATCH_FORGET_TICKS = 12000;
    /** 按 (施术者, 目标) 分账：两个玩家同时剥离同一目标时，各自的血充能不会记到先手头上。 */
    private static final Map<DrainKey, Drain> DRAINS = new HashMap<>();
    private static final Map<UUID, Shock> SHOCKS = new HashMap<>();
    private static final List<Spread> SPREADS = new ArrayList<>();
    /** 服务端已加载的画灵台账：主人 → 画灵（按落笔时刻升序，队首=最早召唤）。
     *  重启/区块卸载由 rescanPets 定期从实体标签重建，停服即清。 */
    private static final Map<UUID, List<PetRef>> PETS = new HashMap<>();
    /** 正在被"上限不足"抹除的画灵：这笔的充能返还由 cullPet 亲手做，onDeath 不再重复播报。 */
    private static final Set<UUID> CULLING = new HashSet<>();
    /** 一击必杀走 kill() 时死因会变成通用伤害（丢攻击者）：先记"肇事者"，onDeath 结算用。 */
    private static final Map<UUID, UUID> LAST_KILL_BY = new HashMap<>();
    /** 画灵殉主（第 22 条）：主人（玩家）陨落时刻（其所在维度 tick）。该时刻之前落笔、
     *  此刻仍活着的画灵一律当场消散；死亡瞬间在 unload 区块里、当时杀不到的，
     *  由 rescanPets 全场重扫在它们重新载入后补刀。 */
    private static final Map<UUID, Long> OWNER_DEATH_AT = new HashMap<>();
    /** 全场扫描用的超大包围盒（只看已加载实体，100 tick 才跑一次）。 */
    private static final AABB WORLD_SCAN = new AABB(-3.0E7, -3.0E7, -3.0E7, 3.0E7, 3.0E7, 3.0E7);
    private static int spreadCounter;
    private static int tickCounter;

    private LiquidControlSystem() {
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(MinecraftServer server) {
        tickCounter++;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            charges(player); // 确保从记分板加载过
            if (!player.getTags().contains(LIQUID_TAG)) {
                deactivate(player);
                syncIfChanged(player);
                continue;
            }
            if (player.getTags().contains(SILENCED_TAG) || player.isSpectator()) {
                // 沉默/旁观（本 bug 修复）：开关当场解除、点按走 toggle 里的提示；已在途的剥离流失照走完
                deactivate(player);
                syncIfChanged(player);
                continue;
            }
            if (isActive(player, 1) && player.isAlive()) chargeTick(player);
            if (PAINT_CHARGES.containsKey(player.getUUID())) tickPaintCharge(player);
            syncIfChanged(player);
        }
        tickDrains();
        tickShocks();
        tickSpreads();
        tickPets(server);
        if (tickCounter % 600 == 0) prunePatchLedger();
        if (tickCounter % 16 == 0) protectOwners(server);
    }

    /** 血迹记账瘦身：10 分钟没在任何玩家身边出现过的条目遗忘（早就被吸净消失了）。 */
    private static void prunePatchLedger() {
        PATCH_ABSORBED.values().removeIf(debit -> tickCounter - debit.lastSeen > PATCH_FORGET_TICKS);
    }

    /** 能力一：靠近液体按每秒 10 点充能（水/血各自结算、各自封顶；封顶认"有效能量上限"）。 */
    private static void chargeTick(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel world)) return;
        int[] pool = charges(player);
        int cap = effectiveChargeMax(player);
        Vec3 center = player.position().add(0, player.getEyeHeight() * 0.5, 0);

        // —— 水：2 格内有水（含含水方块）就涨水充能
        if (pool[0] < cap && hasWaterNear(world, player, center)) {
            float acc = WATER_ACC.merge(player.getUUID(), 0.5F, Float::sum);
            if (acc >= 1.0F) {
                int gained = (int) acc;
                WATER_ACC.put(player.getUUID(), acc - gained);
                pool[0] = Math.min(cap, pool[0] + gained);
                persist(player);
            }
        } else {
            WATER_ACC.put(player.getUUID(), 0.0F);
        }

        // —— 血：2 格内有血迹就涨血充能，优先吸最近的一处
        if (ForensicsBridge.isAvailable() && tickCounter % BLOOD_SCAN_INTERVAL == 0) {
            List<ForensicsBridge.Ref> patches = ForensicsBridge.patchesNear(world, center, LIQUID_RANGE + 0.4);
            ForensicsBridge.Ref nearest = null;
            for (ForensicsBridge.Ref ref : patches) {
                PatchDebit debit = PATCH_ABSORBED.computeIfAbsent(ref.key(), k -> new PatchDebit());
                debit.lastSeen = tickCounter;
                if (nearest == null && debit.absorbed < ForensicsBridge.ABSORB_LIMIT) nearest = ref;
            }
            if (nearest != null && pool[1] < cap) {
                float acc = BLOOD_ACC.merge(player.getUUID(), BLOOD_SCAN_INTERVAL * 0.5F, Float::sum);
                if (acc >= 1.0F) {
                    int gained = Math.min((int) acc, cap - pool[1]);
                    BLOOD_ACC.put(player.getUUID(), acc - (int) acc);
                    if (gained > 0) {
                        pool[1] += gained;
                        absorbPatch(world, nearest, gained);
                        persist(player);
                    }
                }
            } else {
                BLOOD_ACC.put(player.getUUID(), 0.0F);
            }
            // 已吸满 20 的血迹每次扫描补发一次"整片清洗"，直到它真从对方账本里消失——
            // 只洗一次就撒手的话，清洗没生效的血迹会被重新记账、被无限续吸（本 bug 修复）。
            for (ForensicsBridge.Ref ref : patches) {
                PatchDebit debit = PATCH_ABSORBED.get(ref.key());
                if (debit != null && debit.absorbed >= ForensicsBridge.ABSORB_LIMIT) {
                    ForensicsBridge.removePatch(world, ref);
                }
            }
        }
    }

    private static void absorbPatch(ServerLevel world, ForensicsBridge.Ref ref, int points) {
        PatchDebit debit = PATCH_ABSORBED.computeIfAbsent(ref.key(), k -> new PatchDebit());
        debit.absorbed += points;
        debit.lastSeen = tickCounter;
        if (debit.absorbed >= ForensicsBridge.ABSORB_LIMIT) {
            // 钉死在"已吸满"上并发起整片清洗；账本条目保留（见 PATCH_ABSORBED 注释），
            // 由 chargeTick 每 5 tick 补刀，直到这处血迹真的从对方账本消失。
            debit.absorbed = ForensicsBridge.ABSORB_LIMIT;
            ForensicsBridge.removePatch(world, ref);
        } else {
            ForensicsBridge.absorb(world, ref, points);
        }
    }

    /** 一处血迹的记账条目：累计吸走的血充能（封顶 20）+ 最后一次看见它的 tick。 */
    private static final class PatchDebit {
        float absorbed;
        long lastSeen;
    }

    private static boolean hasWaterNear(ServerLevel world, Player player, Vec3 center) {
        BlockPos origin = player.blockPosition();
        int span = (int) Math.ceil(LIQUID_RANGE);
        for (int dx = -span; dx <= span; dx++) {
            for (int dy = -span; dy <= span; dy++) {
                for (int dz = -span; dz <= span; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    if (!world.getFluidState(pos).is(FluidTags.WATER)) continue;
                    if (pos.getCenter().distanceTo(center) <= LIQUID_RANGE + 0.9) return true;
                }
            }
        }
        return false;
    }

    /**
     * 画出来的生物绝不攻击召唤者（本 bug 修复，三道闸）：
     *   ① MobEntityPaintOwnerMixin 在 setTarget 源头拦下"把主人设为目标"；
     *   ② ALLOW_DAMAGE（{@link #allowDamage}）把画灵落到主人身上的任何伤害归零，
     *      连已经挂上目标的旧账、投掷物与爆炸一并兜住；
     *   ③ 这里每 tick（16 格扫描）把已经瞄上主人的画灵当场摘掉目标——
     *      兜更新前就已画出的生物与不经 setTarget 的模组 AI。
     */
    private static void protectOwners(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player.level() instanceof ServerLevel world) || !player.isAlive()) continue;
            AABB area = player.getBoundingBox().inflate(12.0);
            for (Entity entity : world.getEntities(player, area,
                e -> e instanceof Mob && e.getTags().contains(PAINT_TAG))) {
                Mob mob = (Mob) entity;
                if (mob.getTarget() == player) mob.setTarget(null);
            }
        }
    }

    /** 该实体是否是我们画出来的画灵、player 是否正是它的召唤者（三道保护闸共同认这个）。 */
    public static boolean isPaintOf(Entity mob, ServerPlayer player) {
        if (!mob.getTags().contains(PAINT_TAG)) return false;
        UUID owner = paintOwner(mob);
        return owner != null && owner.equals(player.getUUID());
    }

    /** ALLOW_DAMAGE：画灵造成的任何伤害，只要落在自己召唤者身上就整体无效（兜底闸②）。 */
    public static boolean allowDamage(LivingEntity victim, DamageSource source, float amount) {
        if (!(victim instanceof ServerPlayer player)) return true;
        Entity attacker = source.getEntity();
        if (attacker == null) attacker = source.getDirectEntity();
        return attacker == null || !isPaintOf(attacker, player);
    }

    // ---------------------------------------------------------------- 剥离（能力四）

    /**
     * 剥离的流失比例（第 20 条削弱档，按 monvhua 分数分档）：
     *   分数 ≥80 → 80%；≥70 → 60%；≥60 → 40%；≥45 → 20%；
     *   带 MonvhuaFull 标签（创造视为拥有，与怪力/血色天同一惯例）→ 100%，
     *   即未削弱前的"流失等同于这次伤害"。
     * 分数不足 45 开着开关也打不出流失（正常走不到：开关解锁本身就卡 ≥45，
     * 这里是防"开着眼分数掉下去了"的兜底）。
     */
    public static double drainFraction(Player player) {
        if (player.getAbilities().instabuild || player.getTags().contains(FULL_TAG)) return 1.0;
        int score = GeneratedMod.score(player, "monvhua");
        if (score >= 80) return 0.8;
        if (score >= 70) return 0.6;
        if (score >= 60) return 0.4;
        if (score >= 45) return 0.2;
        return 0.0;
    }

    private static final class Drain {
        UUID owner;
        LivingEntity victim;
        ServerLevel world;
        float amount;
        int ticksLeft;

        Drain(UUID owner, LivingEntity victim) {
            this.owner = owner;
            this.victim = victim;
            this.world = (ServerLevel) victim.level();
        }
    }

    private record DrainKey(UUID owner, UUID target) {
    }

    private static void tickDrains() {
        if (DRAINS.isEmpty()) return;
        Iterator<Map.Entry<DrainKey, Drain>> it = DRAINS.entrySet().iterator();
        while (it.hasNext()) {
            Drain drain = it.next().getValue();
            if (drain.victim.isRemoved() || !drain.victim.isAlive() || drain.amount <= 0.0F
                || drain.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            // 每 5 tick 结算一笔（伤害冷却会吞掉连 tick 的小额伤害），5 秒正好走完
            if (drain.ticksLeft % 5 != 0) {
                drain.ticksLeft--;
                continue;
            }
            float chunk = Math.min(drain.amount, drain.amount * 5.0F / drain.ticksLeft);
            drain.amount -= chunk;
            drain.ticksLeft -= 5;
            applyDrain(drain, chunk);
            if (drain.amount <= 0.001F || drain.ticksLeft <= 0) it.remove();
        }
    }

    private static void applyDrain(Drain drain, float chunk) {
        Holder<DamageType> type = drainType(drain.world);
        if (type == null) return;
        LivingEntity victim = drain.victim;
        // 归属留空（不挂攻击者）：剥离的流失不会触发"魔女消亡之时"等按攻击者结算的效果
        DamageSource source = new DamageSource(type, victim.position());
        float before = victim.getHealth();
        victim.hurtServer(drain.world, source, chunk);
        float lost = Math.max(0.0F, before - victim.getHealth());
        if (lost <= 0.0F) return;
        MinecraftServer server = victim.getServer();
        ServerPlayer owner = server == null ? null : server.getPlayerList().getPlayer(drain.owner);
        if (owner == null) return;
        int[] pool = charges(owner);
        int cap = effectiveChargeMax(owner);
        if (pool[1] >= cap) return;
        pool[1] = Math.min(cap, pool[1] + (int) Math.ceil(lost * DRAIN_CHARGE_MULT));
        persist(owner);
    }

    private static Holder<DamageType> drainType(ServerLevel world) {
        try {
            return world.getServer().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                .get(GeneratedMod.LIQUID_DRAIN_KEY.location()).orElse(null);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    // ---------------------------------------------------------------- 冲击波（能力三）

    private static final class Shock {
        ServerLevel world;
        Vec3 center;
        int ticksLeft;
        boolean water;
        boolean blood;
    }

    private static void tickShocks() {
        Iterator<Map.Entry<UUID, Shock>> it = SHOCKS.entrySet().iterator();
        while (it.hasNext()) {
            Shock shock = it.next().getValue();
            if (shock.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            // 从内向外快速扩散：10 tick 内半径 0.4 → 3 格。
            // 形状按用户要求"以自身为球心球状向外扩散，越上方越少、越接近水平越多"：
            // 按仰角分四条带采样、仰角越高射线越少，竖直半径再压一档（0.72×），
            // 观感就是一颗贴着水平面鼓开的扁球，正上方只剩稀稀几缕。
            double progress = 1.0 - shock.ticksLeft / 10.0;
            double radius = 0.4 + (SHOCK_RADIUS - 0.4) * progress;
            double[] bandDeg = {8, 28, 52, 78};  // 各带中心仰角（水平面向上）
            int[] bandCount = {16, 9, 5, 2};      // 带内射线数：越往头顶越稀疏
            final double golden = 2.399963;       // 黄金角，方位铺开不聚堆
            int k = 0;
            for (int band = 0; band < bandDeg.length; band++) {
                double slope = Math.sin(Math.toRadians(bandDeg[band]));
                double spread = Math.cos(Math.toRadians(bandDeg[band]));
                for (int m = 0; m < bandCount[band]; m++, k++) {
                    emitShockRay(shock, k * golden, spread, slope, radius);
                }
                // 水平面以下镜像、密度减半（贴近水面/地面，不用太厚）
                for (int m = 0; m < (bandCount[band] + 1) / 2; m++, k++) {
                    emitShockRay(shock, k * golden, spread, -slope, radius);
                }
            }
            shock.ticksLeft--;
        }
    }

    /** 冲击波的一条"球面射线"：在 半径×方向 处撒一粒对应颜色的尘粒。 */
    private static void emitShockRay(Shock shock, double azimuth,
                                     double horizontal, double vertical, double radius) {
        Vec3 at = shock.center.add(
            Math.cos(azimuth) * horizontal * radius,
            vertical * radius * 0.72,
            Math.sin(azimuth) * horizontal * radius);
        if (shock.water) {
            shock.world.sendParticles(new DustParticleOptions(LiquidOrbEntity.WATER_COLOR, 1.4F),
                at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
        if (shock.blood) {
            shock.world.sendParticles(new DustParticleOptions(LiquidOrbEntity.BLOOD_COLOR, 1.4F),
                at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    // ---------------------------------------------------------------- 血迹扩散

    private static final class Spread {
        ServerLevel world;
        Vec3 center;
        String eventId;
        int ticksLeft;
    }

    private static void tickSpreads() {
        if (SPREADS.isEmpty()) return;
        Iterator<Spread> it = SPREADS.iterator();
        while (it.hasNext()) {
            Spread spread = it.next();
            spread.ticksLeft--;
            if (spread.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            if (spread.ticksLeft % 20 == 0) {
                ForensicsBridge.spawnBloodSpread(spread.world, spread.center, null, spread.eventId);
            }
        }
    }

    /** 血球命中回调：投初始血迹 + 登记一段"自然扩散"。 */
    public static void onBloodOrbImpact(ServerLevel world, Vec3 impact, Entity source) {
        if (!ForensicsBridge.isAvailable()) return;
        String eventId = "hiromagic_orb_" + (++spreadCounter);
        ForensicsBridge.spawnBloodSplash(world, impact, source, eventId, 6);
        Spread spread = new Spread();
        spread.world = world;
        spread.center = impact;
        spread.eventId = eventId;
        spread.ticksLeft = SPREAD_SECONDS * 20;
        SPREADS.add(spread);
    }

    // ---------------------------------------------------------------- 伤害钩子

    /** AFTER_DAMAGE：落笔成画生物的一击必杀 + 剥离记账。 */
    public static void onDamage(LivingEntity target, DamageSource source,
                                float unusedAmount, float damageAfterBlock, boolean blocked) {
        Entity attacker = source.getEntity();

        // —— 落笔成画：被召唤者或「魔女消亡之时」附魔武器命中 → 一击必杀
        if (target.getTags().contains(PAINT_TAG) && target.isAlive()) {
            UUID owner = paintOwner(target);
            boolean ownerHit = attacker != null && attacker.getUUID().equals(owner);
            boolean demiseHit = !ownerHit && attacker instanceof ServerPlayer sp
                && WitchBrewSystem.hasDemise(sp.getServer(), source.getWeaponItem());
            if (ownerHit || demiseHit) {
                // kill() 会换掉死亡源（丢攻击者）：先记肇事者，onDeath 据此结算"召唤者亲手杀"
                if (attacker != null) LAST_KILL_BY.put(target.getUUID(), attacker.getUUID());
                target.kill((ServerLevel) target.level());
                LAST_KILL_BY.remove(target.getUUID());
                return;
            }
        }

        // —— 剥离：开着能力四的玩家打出的每笔伤害，按削弱档挂 5 秒比例流失
        if (damageAfterBlock <= 0.0F || Float.isNaN(damageAfterBlock)) return;
        if (source.is(GeneratedMod.LIQUID_DRAIN_KEY)) return; // 流失本身不再产生流失
        if (!(attacker instanceof ServerPlayer player) || player == target) return;
        if (!isActive(player, 4) || !canUse(player)) return;
        double fraction = drainFraction(player);   // 第 20 条削弱：≥45/60/70/80 → 20/40/60/80%，MonvhuaFull 100%
        if (fraction <= 0.0) return;
        DrainKey drainKey = new DrainKey(player.getUUID(), target.getUUID());
        Drain drain = DRAINS.get(drainKey);
        if (drain == null || drain.victim != target) {
            drain = new Drain(player.getUUID(), target);
            DRAINS.put(drainKey, drain);
        }
        drain.amount += (float) (damageAfterBlock * fraction);
        drain.ticksLeft = Math.max(drain.ticksLeft, DRAIN_TICKS);
    }

    /**
     * AFTER_DEATH：画灵死亡结算（第 21 条经济模型）＋ 画灵殉主（第 22 条）。
     *   活着时每只占用 50 点能量上限，死亡即释放（台账移除，上限自动回来）；
     *   被召唤者亲手杀死再 +50 充能（普通死亡不再返还充能——想白拿充能
     *   只能自己动手，且"召唤-自杀"循环在占用模型下是净零，刷不出资源）。
     *   死的若是玩家：不再往下走画灵结算，改走 onOwnerDeath——名下画灵全部殉主。
     */
    public static void onDeath(LivingEntity entity, DamageSource source) {
        if (entity instanceof ServerPlayer player) {
            onOwnerDeath(player);
            return;
        }
        if (!entity.getTags().contains(PAINT_TAG)) return;
        UUID petId = entity.getUUID();
        removePetRef(petId);
        UUID ownerUuid = paintOwner(entity);
        if (ownerUuid == null) return;
        MinecraftServer server = entity.getServer();
        if (server == null) return;
        // ensurePaintRoom 抹掉的那笔：充能返还照走本方法，但提示由那边统一发
        boolean culled = CULLING.remove(petId);
        UUID causer = LAST_KILL_BY.remove(petId);
        ServerPlayer owner = server.getPlayerList().getPlayer(ownerUuid);
        if (owner == null) return;
        // "召唤者亲手杀死"判定：一击必杀走 kill() 时死亡源不带攻击者，认 LAST_KILL_BY 记的肇事者
        boolean ownerKill = ownerUuid.equals(causer)
            || (source.getEntity() != null && source.getEntity().getUUID().equals(ownerUuid));
        if (ownerKill) {
            int[] charges = charges(owner);
            int cap = effectiveChargeMax(owner);
            int index = paintPool(entity) == 1 ? 1 : 0;
            charges[index] = Math.min(cap, charges[index] + PAINT_REFUND);
            persist(owner);
        }
        if (!culled) {
            GeneratedMod.feedback(owner,
                ownerKill ? "画中之灵消散，能量上限 +50，充能 +50" : "画中之灵消散，能量上限 +50",
                true);
        }
        syncIfChanged(owner);
    }

    /**
     * 画灵殉主（第 22 条）：液体操控使用者陨落的那一刻，名下所有活体画灵随之消散。
     *   走 CULLING 静默通道：不逐只播"画中之灵消散"（只统一报一句），
     *   且不记 LAST_KILL_BY——殉主不算"召唤者亲手杀死"，50 点充能不返还
     *   （否则"故意送死"就能白嫖充能），它们占用的 50 能量上限照常释放。
     *   死亡瞬间落在 unload 区块、杀不到的画灵记在 OWNER_DEATH_AT，由 rescanPets 补刀。
     */
    private static void onOwnerDeath(ServerPlayer owner) {
        UUID uuid = owner.getUUID();
        List<PetRef> pets = PETS.remove(uuid);
        PAINT_CHARGES.remove(uuid); // 死亡瞬间还在蓄力的那一笔，台账也一并掐掉
        // 只有"液体操控使用者"的陨落才记录殉主时刻（没标签也没有在册画灵的普通玩家
        // 死亡不必留档，免得全场重扫被无谓地一直挂着跑）
        if (pets != null || owner.getTags().contains(LIQUID_TAG)) {
            OWNER_DEATH_AT.put(uuid, owner.level().getGameTime());
        }
        if (pets == null || pets.isEmpty()) return;
        int faded = 0;
        for (PetRef ref : pets) {
            Entity raw = ref.pet();
            if (!(raw instanceof LivingEntity pet) || !pet.isAlive()) continue;
            faded++;
            CULLING.add(pet.getUUID());
            pet.kill(ref.world);
            CULLING.remove(pet.getUUID());
        }
        if (faded > 0) {
            GeneratedMod.feedback(owner, "你倒下了，" + faded
                + " 只画灵随之殉主消散（占用的能量上限已归还，充能不返还）", false);
            syncIfChanged(owner);
        }
    }

    /** 补刀"主人已死、死亡瞬间没被杀到"的画灵（重扫时遇到即静默消散，结算同 onOwnerDeath）。 */
    private static void fadeAfterOwnerDeath(Entity raw, ServerLevel world) {
        if (!(raw instanceof LivingEntity pet) || !pet.isAlive()) return;
        CULLING.add(pet.getUUID());
        pet.kill(world);
        CULLING.remove(pet.getUUID());
    }

    private static UUID paintOwner(Entity entity) {
        String prefix = PAINT_OWNER + ":";
        for (String tag : entity.getTags()) {
            if (tag.startsWith(prefix)) {
                try {
                    return UUID.fromString(tag.substring(prefix.length()));
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static int paintPool(Entity entity) {
        for (String tag : entity.getTags()) {
            if (tag.equals(PAINT_POOL + ":blood")) return 1;
            if (tag.equals(PAINT_POOL + ":water")) return 0;
        }
        return 0;
    }

    private static long paintTime(Entity entity) {
        String prefix = PAINT_TIME + ":";
        for (String tag : entity.getTags()) {
            if (tag.startsWith(prefix)) {
                try {
                    return Long.parseLong(tag.substring(prefix.length()));
                } catch (NumberFormatException ignored) {
                    return 0L;
                }
            }
        }
        return 0L;   // 旧存档画出的生物按"最早"算，上限不足时先抹它
    }

    // ---------------------------------------------------------------- 画灵台账（第 21 条）

    /** 一笔在册的画灵：实体 id + 所在维度 + 落笔时刻（跨维度时刻不可比，只影响并列次序，无所谓）。 */
    private static final class PetRef {
        final UUID id;
        final ServerLevel world;
        final long bornAt;

        PetRef(UUID id, ServerLevel world, long bornAt) {
            this.id = id;
            this.world = world;
            this.bornAt = bornAt;
        }

        /** 还活着的实体本体；死了/被卸载了返回 null。 */
        Entity pet() {
            Entity entity = world.getEntity(id);
            return entity == null || !entity.isAlive() ? null : entity;
        }
    }

    /** 此刻在册的活体画灵数（每只占用 50 点能量上限）。 */
    public static int activePets(ServerPlayer player) {
        List<PetRef> pets = PETS.get(player.getUUID());
        return pets == null ? 0 : pets.size();
    }

    /**
     * 有效能量上限（第 21 条）：分档上限 − 50 × 活体画灵数，最低按 0 收。
     * 充能增长、返还、HUD 显示全部改走这里——画得越多，两池越容易"顶到天花板"。
     */
    public static int effectiveChargeMax(Player player) {
        int cap = chargeMax(player);
        if (player instanceof ServerPlayer serverPlayer) {
            cap -= PAINT_COST * activePets(serverPlayer);
        }
        return Math.max(0, cap);
    }

    /**
     * 落笔前的能量上限腾位（第 21 条）：有效上限不足 50 → 抹掉最早召唤的画灵
     * （充能与能量上限双双返还），一只不够接着抹第二早，直到腾出位置或再无画灵可抹。
     */
    private static boolean ensurePaintRoom(ServerPlayer player) {
        if (effectiveChargeMax(player) >= PAINT_COST) return true;
        int culled = 0;
        while (effectiveChargeMax(player) < PAINT_COST) {
            PetRef oldest = oldestPet(player);
            if (oldest == null) break;
            cullPet(player, oldest);
            culled++;
        }
        if (culled > 0) {
            GeneratedMod.feedback(player, "能量上限不足，已抹去最早落笔的画灵 "
                + culled + " 只（返还充能与能量上限）", true);
        }
        if (effectiveChargeMax(player) < PAINT_COST) {
            // 理论到不了这里（最低分档上限 100 ≥ 50）：留给"以后上限改小"时兜底
            GeneratedMod.feedback(player,
                "能量上限不足（落笔成画需要空闲上限至少 " + PAINT_COST + "）", false);
            return false;
        }
        return true;
    }

    /** 最早落笔的在册画灵（顺手把死了/卸载的条目从台账摘掉）。 */
    private static PetRef oldestPet(ServerPlayer player) {
        List<PetRef> pets = PETS.get(player.getUUID());
        if (pets == null) return null;
        Iterator<PetRef> it = pets.iterator();
        while (it.hasNext()) {
            PetRef ref = it.next();
            if (ref.pet() == null) {
                it.remove();
                continue;
            }
            return ref;
        }
        return null;
    }

    /** 替主人抹掉一笔：kill 后由 onDeath 按"召唤者亲手杀"结算——充能 +50、占用的 50 上限释放。 */
    private static void cullPet(ServerPlayer owner, PetRef ref) {
        Entity raw = ref.pet();
        removePetRef(ref.id);
        if (raw instanceof LivingEntity pet && pet.isAlive()) {
            CULLING.add(ref.id);                        // 播报由 ensurePaintRoom 统一发
            LAST_KILL_BY.put(ref.id, owner.getUUID());  // 算"亲手杀死"：返还 50 充能
            pet.kill(ref.world);
            LAST_KILL_BY.remove(ref.id);
            CULLING.remove(ref.id);
        }
        syncIfChanged(owner);
    }

    /** 从所有人的台账里摘掉一笔画灵（死亡/卸载/被抹通用）。 */
    private static void removePetRef(UUID petId) {
        for (Iterator<Map.Entry<UUID, List<PetRef>>> it = PETS.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, List<PetRef>> entry = it.next();
            entry.getValue().removeIf(ref -> ref.id.equals(petId));
            if (entry.getValue().isEmpty()) it.remove();
        }
    }

    /**
     * 画灵的每 tick 维护（第 21 条）：
     *   每 100 tick 全场重扫一次——重启、区块装卸、主人重登后台账自动对齐；
     *   每 4 tick 给每只活体画灵撒两粒紫色"X"原版粒子（ENCHANTED_HIT，
     *   就是附魔武器暴击那种紫色四角星，形状正是 X）。
     */
    private static void tickPets(MinecraftServer server) {
        if (tickCounter % 100 == 0 && needsRescan(server)) rescanPets(server);
        if (tickCounter % 4 != 0) return;
        for (Iterator<Map.Entry<UUID, List<PetRef>>> it = PETS.entrySet().iterator(); it.hasNext();) {
            Map.Entry<UUID, List<PetRef>> entry = it.next();
            entry.getValue().removeIf(ref -> {
                Entity pet = ref.pet();
                if (pet == null) return true;
                emitPaintParticles(ref.world, pet);
                return false;
            });
            if (entry.getValue().isEmpty()) it.remove();
        }
    }

    private static boolean needsRescan(MinecraftServer server) {
        if (!PETS.isEmpty() || !OWNER_DEATH_AT.isEmpty()) return true;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getTags().contains(LIQUID_TAG)) return true;
        }
        return false;
    }

    /** 全场重扫：按实体标签重建"谁画了什么"，按落笔时刻升序排（队首=最早召唤）。 */
    private static void rescanPets(MinecraftServer server) {
        Map<UUID, List<PetRef>> fresh = new HashMap<>();
        for (ServerLevel world : server.getAllLevels()) {
            for (Entity entity : world.getEntities((Entity) null, WORLD_SCAN,
                e -> e.getTags().contains(PAINT_TAG) && e.isAlive())) {
                UUID owner = paintOwner(entity);
                if (owner == null) continue;
                Long deathAt = OWNER_DEATH_AT.get(owner);
                if (deathAt != null && paintTime(entity) < deathAt) {
                    // 主人已陨落、这只是在死亡瞬间躲进未加载区块的漏网之鱼——补刀殉主
                    fadeAfterOwnerDeath(entity, world);
                    continue;
                }
                fresh.computeIfAbsent(owner, k -> new ArrayList<>())
                    .add(new PetRef(entity.getUUID(), world, paintTime(entity)));
            }
        }
        for (List<PetRef> pets : fresh.values()) {
            pets.sort(Comparator.comparingLong(ref -> ref.bornAt));
        }
        PETS.clear();
        PETS.putAll(fresh);
    }

    /** 紫色"X"粒子：在画灵碰撞盒里随机取点，一小簇一小簇地往上飘。 */
    private static void emitPaintParticles(ServerLevel world, Entity pet) {
        AABB box = pet.getBoundingBox();
        RandomSource random = world.getRandom();
        for (int i = 0; i < 2; i++) {
            world.sendParticles(ParticleTypes.ENCHANTED_HIT,
                box.minX + random.nextDouble() * box.getXsize(),
                box.minY + random.nextDouble() * box.getYsize(),
                box.minZ + random.nextDouble() * box.getZsize(),
                1, 0.05, 0.08, 0.05, 0.01);
        }
    }

    // ---------------------------------------------------------------- 召唤池（能力五的配置面板）

    /**
     * 可召唤生物配置面板的请求/保存。面板只在手持魔法书时按 \ 打开，
     * 这里再校验一次：必须拿着魔法书、有 LiquidControl 标签；标签之外一律拒绝并同步空表。
     * 用户要求：配置面板（打开与保存）只有管理员能碰——非管理员只回一句提示，
     * 既不下发召唤池内容，也不允许改动全世界的池子。
     */
    public static void handleSummonEdit(ServerPlayer player, SummonEditPayload payload) {
        if (!player.getMainHandItem().is(GeneratedMod.LIQUID_ITEM)) return;
        if (!player.getTags().contains(LIQUID_TAG)) {
            GeneratedMod.feedback(player, "液体操控需要 LiquidControl 标签", false);
            return;
        }
        if (!AdminMagicSystem.isAdministrator(player)) {
            GeneratedMod.feedback(player, "生物配置面板只有管理员能打开", false);
            return;
        }
        if (payload.action() == SummonEditPayload.ACTION_REQUEST) {
            SummonPoolStore.syncTo(player);
            return;
        }
        if (payload.action() != SummonEditPayload.ACTION_SAVE) return;
        // 改配置不算施法：沉默状态照常允许编辑（沉默拦的是"落笔"那一下）
        if (payload.ids().size() > SummonPoolStore.MAX_ENTRIES) {
            GeneratedMod.feedback(player, "召唤池最多 " + SummonPoolStore.MAX_ENTRIES + " 条，多余的已丢弃", false);
        }
        List<WeightedEntry> saved = SummonPoolStore.replace(
            player, payload.ids(), payload.weights());
        SummonPoolStore.broadcastToServer(player.getServer()); // 全世界共用一份，当场推给所有在线玩家
        GeneratedMod.feedback(player, "召唤池已保存，整个世界共用（" + saved.size() + " 条，总权重 "
            + WeightedEntry.totalWeight(saved) + "）", true);
    }

    /** 召唤池条目的显示名：优先生物本名（含其他模组的翻译），拿不到就退回注册名。 */
    private static String entityLabel(EntityType<?> type) {
        String name = type.getDescription().getString();
        if (name.isEmpty() || name.startsWith("entity.") || name.startsWith("filler.")) {
            name = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        }
        return name;
    }

    // ---------------------------------------------------------------- 能力路由

    /** 释放魔法键（客户端只在手持液体操控魔法书时发这个包）。 */
    public static void toggle(ServerPlayer player, int ability) {
        if (!player.getMainHandItem().is(GeneratedMod.LIQUID_ITEM)) return;
        if (ability < 1 || ability > 5) return;
        if (!player.getTags().contains(LIQUID_TAG)) {
            GeneratedMod.feedback(player, "液体操控需要 LiquidControl 标签", false);
            return;
        }
        if (player.getTags().contains(SILENCED_TAG)) {
            GeneratedMod.feedback(player, "液体操控已被沉默", false);
            sync(player);
            return;
        }
        if (!isUnlocked(player, ability)) {
            GeneratedMod.feedback(player, lockedHint(player, ability), false);
            return;
        }
        switch (ability) {
            case 1 -> {
                if (isActive(player, 1)) {
                    player.getTags().remove(ACTIVE + ":1");
                    GeneratedMod.feedback(player, "已关闭：储液", false);
                } else {
                    player.addTag(ACTIVE + ":1");
                    GeneratedMod.feedback(player, "已启用：储液（靠近水与血迹按每秒 10 点充能）", true);
                }
            }
            case 2 -> castSoak(player);
            case 3 -> {
                if (isActive(player, 3)) {
                    player.getTags().remove(ACTIVE + ":3");
                    GeneratedMod.feedback(player, "已关闭：避水术", false);
                } else {
                    player.addTag(ACTIVE + ":3");
                    GeneratedMod.feedback(player, "已启用：避水术", true);
                    purgeWithShock(player);
                }
            }
            case 4 -> {
                if (isActive(player, 4)) {
                    player.getTags().remove(ACTIVE + ":4");
                    GeneratedMod.feedback(player, "已关闭：剥离", false);
                } else {
                    player.addTag(ACTIVE + ":4");
                    GeneratedMod.feedback(player, "已启用：剥离（造成的伤害的 "
                        + (int) Math.round(drainFraction(player) * 100) + "% 会让目标 5 秒内流失，魔女化越深流失越多）", true);
                }
            }
            // 落笔成画改为蓄力型：正常路径走 Button5 按住通道（onPaintCharge）。
            // 万一还有旧"点按包"进来（例如按住瞬间切档的竞态），只回一句用法提示。
            case 5 -> GeneratedMod.feedback(player, "落笔成画：按住释放魔法键 1 秒蓄力，松手落笔", true);
            default -> {
            }
        }
        sync(player);
    }

    public static void select(ServerPlayer player, int ability) {
        if (ability >= 1 && ability <= 5) SELECTED.put(player.getUUID(), ability);
        sync(player);
    }

    // ---------------------------------------------------------------- 能力二：浸染

    private static void castSoak(ServerPlayer player) {
        // 旁观者中央闸（纵深防御）：包入口已拦一道，这里再兜一层
        if (!canUse(player)) return;
        int[] pool = charges(player);
        boolean useBlood = pool[1] >= SOAK_COST && pool[1] > pool[0];
        int index = useBlood ? 1 : 0;
        if (pool[index] < SOAK_COST) {
            if (pool[1] >= SOAK_COST) {
                index = 1;
                useBlood = true;
            } else {
                GeneratedMod.feedback(player, "充能不足（浸染需要 " + SOAK_COST + " 点）", false);
                return;
            }
        }
        pool[index] -= SOAK_COST;
        persist(player);

        Vec3 look = player.getViewVector(1.0F);
        Vec3 spawn = player.getEyePosition().add(look.x * 0.5, 0.0, look.z * 0.5);
        LiquidOrbEntity orb = new LiquidOrbEntity((ServerLevel) player.level(), spawn.x, spawn.y, spawn.z,
            useBlood ? LiquidOrbEntity.KIND_BLOOD : LiquidOrbEntity.KIND_WATER, player);
        orb.launch(look, 1.35);
        player.level().addFreshEntity(orb);
        player.swing(InteractionHand.MAIN_HAND);
        player.playNotifySound(SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS,
            0.9F, useBlood ? 0.8F : 1.15F);
    }

    // ---------------------------------------------------------------- 能力五：蓄力（按住 1 秒）

    /** 是否正在蓄力落笔成画（GeneratedMod 的 Button5 路由先看这个，保证松手一定回到这里）。 */
    public static boolean isPaintCharging(Player player) {
        return PAINT_CHARGES.containsKey(player.getUUID());
    }

    /** 蓄力进度 0..PAINT_CHARGE_TICKS（同步给 HUD 画进度条）。 */
    public static int paintCharge(Player player) {
        Integer ticks = PAINT_CHARGES.get(player.getUUID());
        return ticks == null ? 0 : Math.min(ticks, PAINT_CHARGE_TICKS);
    }

    /**
     * 释放魔法键（Button5 通道）边沿：按下=起蓄（先过标签/沉默/解锁/充能四关），
     * 松手=结算（蓄满 1 秒落笔，不足 1 秒取消、一分不耗）。
     */
    public static void onPaintCharge(ServerPlayer player, boolean pressed) {
        UUID uuid = player.getUUID();
        if (pressed) {
            if (!player.getMainHandItem().is(GeneratedMod.LIQUID_ITEM)) return;
            if (PAINT_CHARGES.containsKey(uuid)) return; // 按住连发的事件：只认第一个沿
            if (player.isSpectator()) {
                GeneratedMod.feedback(player, "旁观者模式下无法使用魔法", false);
                return;
            }
            if (!player.getTags().contains(LIQUID_TAG)) {
                GeneratedMod.feedback(player, "液体操控需要 LiquidControl 标签", false);
                return;
            }
            if (player.getTags().contains(SILENCED_TAG)) {
                GeneratedMod.feedback(player, "液体操控已被沉默", false);
                return;
            }
            if (!isUnlocked(player, 5)) {
                GeneratedMod.feedback(player, lockedHint(player, 5), false);
                return;
            }
            int[] pool = charges(player);
            if (Math.max(pool[0], pool[1]) < PAINT_COST) {
                GeneratedMod.feedback(player, "充能不足（落笔成画需要 " + PAINT_COST + " 点）", false);
                return;
            }
            PAINT_CHARGES.put(uuid, 0);
            player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.6F);
            GeneratedMod.feedback(player, "落笔蓄力……按住 1 秒后松手（消耗 " + PAINT_COST
                + " 充能，画灵存活期间占用 " + PAINT_COST + " 能量上限）", true);
            sync(player);
            return;
        }
        Integer ticks = PAINT_CHARGES.remove(uuid);
        if (ticks == null) {
            syncIfChanged(player);
            return;
        }
        if (ticks < PAINT_CHARGE_TICKS) {
            GeneratedMod.feedback(player, "松手太早，蓄力不足 1 秒（已取消，不耗充能）", false);
        } else {
            castPaint(player);
        }
        sync(player);
    }

    /** 每 tick 推进蓄力；书离手/死亡/被沉默/没标签/切旁观都当场掐掉（不耗充能）。 */
    private static void tickPaintCharge(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!player.isAlive() || !canUse(player) || !isUnlocked(player, 5)
            || !player.getMainHandItem().is(GeneratedMod.LIQUID_ITEM)) {
            PAINT_CHARGES.remove(uuid);
            GeneratedMod.feedback(player, "落笔蓄力被打断", false);
            return;
        }
        int ticks = PAINT_CHARGES.merge(uuid, 1, Integer::sum);
        if (ticks == PAINT_CHARGE_TICKS) {
            // 蓄满的一声轻提示：HUD 上还会亮"就绪"，听感上不用一直盯着屏幕
            player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 1.6F);
        }
    }

    // ---------------------------------------------------------------- 能力五：落笔成画

    private static void castPaint(ServerPlayer player) {
        // 最后一道权威闸：蓄力期间切了旁观（包序赶在 tick 前）也不许落笔召唤（本 bug 修复）
        if (player.isSpectator()) {
            GeneratedMod.feedback(player, "旁观者模式下无法使用魔法", false);
            return;
        }
        // 松手时再复核一次：蓄力 1 秒期间可能被沉默/摘标签/掉到解锁分数以下/换走魔法书
        if (!canUse(player) || !isUnlocked(player, 5)
            || !player.getMainHandItem().is(GeneratedMod.LIQUID_ITEM)) {
            GeneratedMod.feedback(player, "落笔成画被打断（资格或手持物已变化）", false);
            sync(player);
            return;
        }
        // 第 21 条：能量上限被已有画灵占得不足 50 → 先抹掉最早召唤的腾位（返还充能与上限）
        if (!ensurePaintRoom(player)) {
            sync(player);
            return;
        }
        int[] pool = charges(player);
        boolean useBlood = pool[1] >= PAINT_COST && pool[1] > pool[0];
        int index = useBlood ? 1 : 0;
        if (pool[index] < PAINT_COST) {
            if (pool[1] >= PAINT_COST) {
                index = 1;
                useBlood = true;
            } else {
                GeneratedMod.feedback(player, "充能不足（落笔成画需要 " + PAINT_COST + " 点）", false);
                return;
            }
        }
        pool[index] -= PAINT_COST;
        persist(player);

        ServerLevel world = player.level();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 at = player.position().add(look.x * 1.5, 0.0, look.z * 1.5);
        // 召唤池（可召唤生物配置面板里按权重配的，整个存档共用一份）抽一只；池子为空退回老规矩随机兔子/狗
        List<WeightedEntry> summonPool = SummonPoolStore.get(player);
        WeightedEntry picked = WeightedEntry.pick(summonPool, world.getRandom());
        boolean legacy = picked == null;
        EntityType<?> chosen = legacy
            ? (world.getRandom().nextBoolean() ? EntityType.WOLF : EntityType.RABBIT)
            : picked.type;
        Entity raw = chosen.create(world, EntitySpawnReason.MOB_SUMMONED);
        if (!(raw instanceof LivingEntity pet)) {
            // 生物创建失败：把充能原样退回
            pool[index] += PAINT_COST;
            persist(player);
            GeneratedMod.feedback(player, "这一笔画不下去了（召唤失败，充能已退回）", false);
            return;
        }
        pet.snapTo(at.x, at.y, at.z, player.getYRot() + 180.0F, 0.0F);
        // 狗画成"已被驯服、认召唤者为主"的狼：天然绝不攻击主人，还会护主反打；
        // 兔子本来就无害。1.21.8 起原版没有"永不消失"开关了，远处的画偶尔会像
        // 普通动物一样自然消失——等后续生物清单出来再统一处理。
        if (pet instanceof TamableAnimal tameable) tameable.tame(player);
        pet.addTag(PAINT_TAG);
        pet.addTag(PAINT_OWNER + ":" + player.getUUID());
        pet.addTag(PAINT_POOL + ":" + (useBlood ? "blood" : "water"));
        pet.addTag(PAINT_TIME + ":" + world.getGameTime());
        world.addFreshEntity(pet);
        // 记入画灵台账（第 21 条）：占 50 能量上限、按落笔时刻排队"谁最早"
        PETS.computeIfAbsent(player.getUUID(), k -> new ArrayList<>())
            .add(new PetRef(pet.getUUID(), world, world.getGameTime()));

        int color = useBlood ? LiquidOrbEntity.BLOOD_COLOR : LiquidOrbEntity.WATER_COLOR;
        for (int i = 0; i < 40; i++) {
            double angle = i * Math.PI * 2.0 / 40.0;
            world.sendParticles(new DustParticleOptions(color, 1.2F),
                at.x + Math.cos(angle) * 0.6, at.y + 0.6, at.z + Math.sin(angle) * 0.6,
                1, 0.08, 0.3, 0.08, 0.02);
        }
        GeneratedMod.playPrivateSound(player, SoundEvents.AMETHYST_BLOCK_CHIME,
            SoundSource.PLAYERS, at.x, at.y, at.z, 1.0F, chosen == EntityType.RABBIT ? 1.4F : 1.0F);
        GeneratedMod.feedback(player, "落笔成画：" + entityLabel(chosen)
            + (legacy ? "（召唤池是空的，先按 \\ 打开面板配几只）" : ""), true);
    }

    // ---------------------------------------------------------------- 能力三：避水术

    /** 开启瞬间：身上有潮湿/染血 → 净化 + 对应颜色冲击波 + 范围无伤害击退。 */
    private static void purgeWithShock(ServerPlayer player) {
        boolean water = MoistBridge.has(player);
        boolean blood = player.hasEffect(GeneratedMod.BLOOD_STAINED);
        if (!water && !blood) return;
        if (water) MoistBridge.remove(player);
        if (blood) player.removeEffect(GeneratedMod.BLOOD_STAINED);

        ServerLevel world = player.level();
        Shock shock = new Shock();
        shock.world = world;
        shock.center = player.position().add(0, 0.6, 0);
        shock.ticksLeft = 10;
        shock.water = water;
        shock.blood = blood;
        SHOCKS.put(player.getUUID(), shock);

        AABB area = player.getBoundingBox().inflate(SHOCK_RADIUS);
        for (LivingEntity victim : world.getEntitiesOfClass(LivingEntity.class, area,
            e -> e != player && e.isAlive() && e.distanceToSqr(player) <= SHOCK_RADIUS * SHOCK_RADIUS)) {
            Vec3 away = victim.position().subtract(player.position());
            away = new Vec3(away.x, 0.0, away.z);
            if (away.lengthSqr() < 0.01) {
                away = new Vec3(world.getRandom().nextDouble() - 0.5, 0, world.getRandom().nextDouble() - 0.5);
            }
            Vec3 push = away.normalize().scale(0.55).add(0.0, 0.22, 0.0);
            victim.setDeltaMovement(victim.getDeltaMovement().scale(0.4).add(push));
            victim.hurtMarked = true;
        }
        player.playNotifySound(SoundEvents.POWDER_SNOW_STEP, SoundSource.PLAYERS, 1.0F, 1.3F);
    }

    // ---------------------------------------------------------------- 状态与工具

    public static boolean canUse(Player player) {
        // 旁观者模式一律不能用（与怪力同款 bug 修复：旁观者不该吸液体/召唤/开配置面板）
        return player.getTags().contains(LIQUID_TAG)
            && !player.getTags().contains(SILENCED_TAG)
            && !player.isSpectator();
    }

    public static boolean isActive(Player player, int ability) {
        return player.getTags().contains(ACTIVE + ":" + ability);
    }

    /** 避水术此刻是否真正生效（有标签、没沉默、开着）——染血减速抑制与施加拦截都认这个。 */
    public static boolean isAvoidWaterActive(Entity entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        return isActive(player, 3) && canUse(player) && player.isAlive();
    }

    /** 避水术开着时，潮湿/染血一律拒绝施加（LivingEntityStatusEffectMixin 调用）。 */
    public static boolean blocksEffect(LivingEntity entity, Holder<MobEffect> effect) {
        if (!isAvoidWaterActive(entity)) return false;
        return MoistBridge.isMoist(effect) || effect == GeneratedMod.BLOOD_STAINED;
    }

    /** 解锁表：一/二有标签即可；三 monvhua≥10、四 ≥45、五 ≥60（创造视为全解锁）。 */
    public static boolean isUnlocked(Player player, int ability) {
        if (player.getAbilities().instabuild) return true;
        int score = GeneratedMod.score(player, "monvhua");
        return switch (ability) {
            case 3 -> score >= 10;
            case 4 -> score >= 45;
            case 5 -> score >= 60;
            default -> true;
        };
    }

    private static String lockedHint(ServerPlayer player, int ability) {
        int score = GeneratedMod.score(player, "monvhua");
        return switch (ability) {
            case 3 -> "能力三「避水术」需要 monvhua 分数 ≥ 10（当前 " + score + "）";
            case 4 -> "能力四「剥离」需要 monvhua 分数 ≥ 45（当前 " + score + "）";
            case 5 -> "能力五「落笔成画」需要 monvhua 分数 ≥ 60（当前 " + score + "）";
            default -> "这个技能尚未解锁";
        };
    }

    /**
     * 分档能量上限（水/血两池共用，"有效上限"再往下减画灵占用，见 effectiveChargeMax）：
     * 初始 100，按 monvhua 分数分档——
     *   ≥10 → 125；≥25 → 150；≥45 → 175；≥60 → 200；≥70 → 250；≥80 → 300；
     *   带 MonvhuaFull 标签 → 500（创造视为拥有，与剥离削弱档同一惯例，方便测试）。
     * 分数回落时不没收已存的充能（超出上限的部分花得到，只是不再涨）。
     */
    public static int chargeMax(Player player) {
        if (player.getAbilities().instabuild || player.getTags().contains(FULL_TAG)) return 500;
        int score = GeneratedMod.score(player, "monvhua");
        if (score >= 80) return 300;
        if (score >= 70) return 250;
        if (score >= 60) return 200;
        if (score >= 45) return 175;
        if (score >= 25) return 150;
        if (score >= 10) return 125;
        return 100;
    }

    private static int[] charges(ServerPlayer player) {
        int[] pool = CHARGES.get(player.getUUID());
        if (pool == null) {
            pool = new int[] {
                Math.max(0, GeneratedMod.score(player, WATER_OBJECTIVE)),
                Math.max(0, GeneratedMod.score(player, BLOOD_OBJECTIVE)),
            };
            CHARGES.put(player.getUUID(), pool);
        }
        return pool;
    }

    private static void persist(ServerPlayer player) {
        int[] pool = CHARGES.get(player.getUUID());
        if (pool == null) return;
        GeneratedMod.setScore(player, WATER_OBJECTIVE, pool[0]);
        GeneratedMod.setScore(player, BLOOD_OBJECTIVE, pool[1]);
    }

    private static void deactivate(ServerPlayer player) {
        player.getTags().remove(ACTIVE + ":1");
        player.getTags().remove(ACTIVE + ":3");
        player.getTags().remove(ACTIVE + ":4");
        WATER_ACC.remove(player.getUUID());
        BLOOD_ACC.remove(player.getUUID());
        PAINT_CHARGES.remove(player.getUUID()); // 没标签/被沉默：蓄力当场作废
    }

    // ---------------------------------------------------------------- 生命周期

    public static void onJoin(ServerPlayer player) {
        charges(player);
        SELECTED.putIfAbsent(player.getUUID(), 1);
        sync(player);
        if (player.getTags().contains(LIQUID_TAG)) SummonPoolStore.syncTo(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        UUID uuid = player.getUUID();
        CHARGES.remove(uuid);
        WATER_ACC.remove(uuid);
        BLOOD_ACC.remove(uuid);
        SELECTED.remove(uuid);
        LAST_SYNCED.remove(uuid);
        SHOCKS.remove(uuid);
        PAINT_CHARGES.remove(uuid);
        DRAINS.values().removeIf(drain -> uuid.equals(drain.owner));
        // 召唤池（生物面板配置）是整个世界共用的一份，真本按存档名存在
        // config/hiromagic_summon_pools.json，跟任何玩家在线/离线都无关，自然不清。
    }

    public static void resetTransient() {
        CHARGES.clear();
        PAINT_CHARGES.clear();
        WATER_ACC.clear();
        BLOOD_ACC.clear();
        SELECTED.clear();
        LAST_SYNCED.clear();
        PATCH_ABSORBED.clear();
        DRAINS.clear();
        SHOCKS.clear();
        SPREADS.clear();
        PETS.clear();
        CULLING.clear();
        LAST_KILL_BY.clear();
        OWNER_DEATH_AT.clear();
        spreadCounter = 0;
        tickCounter = 0;
    }

    // ---------------------------------------------------------------- 同步

    private static int blockReason(Player player) {
        // 0 = 正常；1 = 缺 LiquidControl 标签；2 = 被沉默；3 = 旁观者
        if (player.isSpectator()) return 3;
        if (!player.getTags().contains(LIQUID_TAG)) return 1;
        if (player.getTags().contains(SILENCED_TAG)) return 2;
        return 0;
    }

    private static int selected(Player player) {
        Integer value = SELECTED.get(player.getUUID());
        return value == null || value < 1 || value > 5 ? 1 : value;
    }

    private static int activeMask(Player player) {
        int mask = 0;
        if (isActive(player, 1)) mask |= 1 << 1;
        if (isActive(player, 3)) mask |= 1 << 3;
        if (isActive(player, 4)) mask |= 1 << 4;
        return mask;
    }

    private static int unlockedMask(Player player) {
        int mask = 0;
        for (int ability = 1; ability <= 5; ability++) {
            if (isUnlocked(player, ability)) mask |= 1 << ability;
        }
        return mask;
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
        int[] pool = charges(player);
        ServerPlayNetworking.send(player, new LiquidStatePayload(
            canUse(player), blockReason(player), selected(player),
            pool[0], pool[1], effectiveChargeMax(player), activeMask(player),
            unlockedMask(player), isAvoidWaterActive(player), paintCharge(player)));
    }

    private static String stateKey(ServerPlayer player) {
        int[] pool = charges(player);
        return canUse(player) + ":" + blockReason(player) + ":" + selected(player)
            + ":" + pool[0] + ":" + pool[1] + ":" + effectiveChargeMax(player)
            + ":" + activeMask(player) + ":" + unlockedMask(player)
            + ":" + paintCharge(player);
    }
}
