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

package cn.blockforge.generated.modc6a83298.client;

import cn.blockforge.generated.modc6a83298.FloatQuakePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * "寻空蜡翼 / 回归大地"的客户端表演核心（FloatQuakePayload 驱动，全在本地推进）：
 *
 * 震屏：shakeMode 给出目标强度曲线——2 = 强烈段（strongSeconds 秒）收敛到轻震平台；
 *   3 = 强烈段衰减归零（落场）；1 = 轻震持续；0 = 就地淡出。每帧用两个不可通约频率
 *   的正弦叠加生成平滑随机感位移（±16cm）与视角抖晃（±2.4°），
 *   由 CameraQuakeMixin 注入 Camera。
 * 粒子：强烈段走"全场快照"——扫一遍玩家四周（±22 水平、脚下一6格/头上一25格、
 *   球半径25格）内的全部实心方块，随机保留 70% 持续轮转爆"方块被破坏"同款碎块
 *   （材质取自现场方块本身）。扫描是"增量"的：每 tick 只读固定预算的方块（约 5000 格），
 *   一趟全量分摊到十几个 tick 读完，读完才换名单、期间照旧用上一份名单喷发，
 *   不会出现"每 2 秒卡一帧"；碎块预算同样封顶，且帧率低时自动减产。
 *   注意：这套扫描/喷发全在每台客户端本地跑，服务端不遍历任何方块；十几个玩家同时看
 *   地震时，各自的客户端只扫自己四周，互不叠加。
 *   轻震段维持小密度采样喷点（两段的粒子总量都已按用户要求整体翻倍）。点缀：黑火（SOUL）
 *   从块面飘起、一小蓬暗紫黑尘土，量比碎块小得多，不喧宾夺主。
 *   全部走 addParticleClient(force=true) 绕过数量上限；天花板碎块成雨下砸、
 *   地板碎屑从地里顶起两三格再抛散砸落、墙皮带横向抛射剥落。
 * 云层：cloudTargetY 绝对高度，本地以 ≤16 格/秒缓动逼近，由 CloudRendererQuakeMixin
 *   替换原版云高度参数。按用户要求：剧烈震动期间云不下沉，强震收尾转入轻震后才
 *   开始下（能力四开 → 云从头顶掠过、穿过地表继续沉到施法者脚下，造"上升"；
 *   能力五开 → 云最多只抬回初始云层高度就停，不会越抬越远；收场 → 回默认高度）。
 *   末地等无云维度服务端发 NaN，这里直接不动。
 * 音效：相位切换时本地播一次低频轰鸣/落雷，强烈段每 ~2.5 秒补一次洞穴低鸣，
 *   轻震段更稀疏更轻。按用户要求不配任何文字旁白。
 */
public final class FloatQuakeState {
    /** shakeMode：0 停、1 轻震持续、2 强转轻（上升起震）、3 强转零（落场冲击）。 */
    private static final float GENTLE = 0.20f;
    /** 满强度时的镜头位移幅度（格）与视角抖晃幅度（度）。 */
    private static final double POS_AMPLITUDE = 0.16;
    private static final double ROT_AMPLITUDE = 2.4;
    /** 云层本地缓动速度（格/tick）：约 16 格/秒（0.4 嫌慢、1.6 嫌快，取中间值）。 */
    private static final double CLOUD_STEP = 0.8;

    // ---- 强震"全场碎块"参数（用户要求：范围内随机 70% 的方块持续爆粒子） ----
    /** 水平采样跨距（格，±FIELD_H）与垂直跨距（脚下 FIELD_DOWN 到头顶 FIELD_UP）。 */
    private static final int FIELD_H = 22;
    private static final int FIELD_DOWN = 6;
    private static final int FIELD_UP = 25;
    /** 球半径 25 格（距离平方判定，跟旧版 reachSq 一致）。 */
    private static final double FIELD_REACH_SQ = 625.0;
    /** 快照保留比例：范围内实心方块的 70% 参与持续喷发。 */
    private static final float FIELD_KEEP = 0.7f;
    /** 同时跟踪的方块上限（实心块多到夸张的矿洞场景按此比例摊薄，防把帧率打崩）。 */
    private static final int FIELD_CAP = 12000;
    /** 全场轮转一圈的 tick 数：每个入选方块至少每 6 tick（0.3 秒）爆一次。 */
    private static final int FIELD_SLICES = 6;
    /** 强震每 tick 新增碎块预算（爆发窗口 ×1.5），决定密集时每块分到几颗。按用户要求整体翻倍。 */
    private static final int FIELD_BUDGET = 1200;
    private static final int FIELD_BURST_BUDGET = 1800;
    /** 快照保鲜期（tick），过期或玩家跑远（|Δx|+|Δz|>40）重扫。 */
    private static final int FIELD_TTL = 40;
    /** 增量扫描每 tick 最多读多少个方块（一趟全量分摊到十几个 tick，避免单 tick 卡顿）。 */
    private static final int FIELD_SCAN_BUDGET = 5000;
    /** 点缀色：暗紫黑尘土。 */
    private static final ParticleOptions DARK_DUST = new DustParticleOptions(0x2A1745, 1.4f);

    private static int shakeMode;
    private static long strongStartNano;
    private static long strongDurationNano;
    private static float smoothed;          // 渲染实际使用的平滑强度
    private static int rumbleCounter;
    private static int burstTicks;          // 起震/落场头零点几秒的粒子"喷发窗口"（加倍密度）
    /** 上一次 tick/包归属的客户端世界：换维度或退档时清掉旧的震屏/云层状态。 */
    private static ClientLevel activeWorld;

    private static double cloudTarget = Double.NaN;
    private static double cloudCurrent = Double.NaN;

    // ---- 强震全场快照状态 ----
    private static ClientLevel fieldWorld;  // 快照属于哪个世界实例（换维度立即作废）
    private static long[] fieldPos;         // 入选方块坐标（BlockPos.asLong 打包），当前生效名单
    private static int fieldCount;          // 生效名单长度
    private static int fieldCursor;         // 轮转游标：每 tick 从上次位置继续
    private static int fieldAge;            // 快照剩余保鲜 tick（<=0 触发重扫）
    private static int fieldCx, fieldCz;    // 生效名单的中心（跑远了重扫）
    private static int soulCounter;         // 黑火点缀节流
    private static int dustCounter;         // 暗紫黑尘土点缀节流

    // ---- 增量扫描状态（名单 B 缓冲：扫完才与生效名单 A 互换，期间照常喷发） ----
    private static long[] fieldBuf;         // 本轮扫描的候选名单缓冲
    private static int bufCount;            // 缓冲已填数（<= FIELD_CAP）
    private static int bufSeen;             // 本轮已通过筛选的候选总数（蓄水池抽样用）
    private static boolean scanning;        // 是否有一趟扫描正在进行
    private static int scanDx, scanDy, scanDz;   // 扫描游标（相对中心）
    private static int scanCx, scanCy, scanCz;    // 本轮扫描窗口中心

    /** 本地玩家当前是否在"缓降力场"里（FloatQuakeForcePayload 同步，ClientPlayerQuakeGravityMixin 消费）。 */
    private static boolean slowFall;

    private FloatQuakeState() {
    }

    // ---------------------------------------------------------------- 服务端指令入口

    public static void apply(FloatQuakePayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != activeWorld) {
            reset();
            activeWorld = client.level;
        }
        int prev = shakeMode;
        shakeMode = Mth.clamp(payload.shakeMode(), 0, 3);
        if (payload.strongSeconds() > 0) {
            strongStartNano = System.nanoTime();
            strongDurationNano = (long) (payload.strongSeconds() * 1_000_000_000.0);
        } else {
            strongDurationNano = 0;
        }
        if (!Double.isNaN(payload.cloudTargetY())) cloudTarget = payload.cloudTargetY();

        LocalPlayer player = client.player;
        if (player == null) return;
        // 按用户要求：相位切换只配音效，"【寻空蜡翼】大地开始剧烈震颤……"这类 action bar 旁白全部撤掉
        switch (shakeMode) {
            case 2 -> {
                burstTicks = 12;   // 起震瞬间来一次密集喷发，"大地裂开"的第一眼
                fieldAge = 0;      // 强震开场：重扫脚下的环境（进行中的扫描作废，按新位置从头扫）
                scanning = false;
                player.playSound(SoundEvents.ELDER_GUARDIAN_CURSE, 1.3f, 0.42f);
            }
            case 3 -> {
                burstTicks = 12;   // 落场冲击同样开场爆发
                fieldAge = 0;
                scanning = false;
                player.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.7f, 0.58f);
            }
            case 1 -> {
                if (prev != 1 && prev != 2) {
                    player.playSound(SoundEvents.ENDER_DRAGON_GROWL, 0.55f, 1.25f);
                }
            }
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- 每 tick

    public static void tick(Minecraft client) {
        ClientLevel world = client.level;
        if (world == null) {
            reset();
            return;
        }
        if (world != activeWorld) {
            // 换维度/切世界时服务端不会给已经离开旧维度的施法者补发 mode=0，
            // 必须在客户端自己清掉震屏与云层目标，否则旧的表演会永久残留。
            reset();
            activeWorld = world;
        }
        float raw = targetIntensity();
        float rate = raw < smoothed ? 0.015f : 0.10f;   // 升得快、落得缓：强震收尾"趋于平缓"
        smoothed += (raw - smoothed) * rate;
        if (smoothed < 0.004f) smoothed = 0.0f;

        // 云层缓动：≤CLOUD_STEP 格/tick（约 16 格/秒），到点即停。
        // 按用户要求：剧烈震动期间云"钉在原处"不下沉，强震收尾转入轻震后才开始下——
        // 先定后坠的节奏才像"地震完了世界才开始沉"；上升方向（能力五、切档、收场）不受影响。
        // 上升表演的目标在施法者脚下 40 格（穿过地表继续沉），云掠过头顶往下走才有"上升感"
        if (!Double.isNaN(cloudTarget) && !Double.isNaN(cloudCurrent)
            && !(raw > 0.9f && cloudTarget < cloudCurrent)) {
            double delta = cloudTarget - cloudCurrent;
            double step = Mth.clamp(delta, -CLOUD_STEP, CLOUD_STEP);
            if (Math.abs(delta) <= CLOUD_STEP) cloudCurrent = cloudTarget;
            else cloudCurrent += step;
        }

        LocalPlayer player = client.player;
        if (player == null) return;
        if (smoothed > 0.02) {
            // 强烈段：全场 70% 方块持续轮转爆碎块；轻震段：维持小密度采样喷点
            if (smoothed > 0.5) spawnFieldParticles(world, player);
            else spawnShakeParticles(world, player);
        }
        if (burstTicks > 0) burstTicks--;
        // 循环低鸣：强烈段每 ~2.5 秒一声，轻震段每 ~4 秒半声
        if (smoothed > 0.05 && ++rumbleCounter >= (smoothed > 0.5 ? 50 : 80)) {
            rumbleCounter = 0;
            player.playSound(SoundEvents.AMBIENT_CAVE.value(), smoothed > 0.5 ? 0.6f : 0.28f, 0.45f + world.random.nextFloat() * 0.15f);
        }
    }

    private static float targetIntensity() {
        long elapsed = System.nanoTime() - strongStartNano;
        return switch (shakeMode) {
            case 2 -> elapsed < strongDurationNano ? 1.0f : GENTLE;
            case 1 -> GENTLE;
            case 3 -> elapsed < strongDurationNano ? 1.0f : 0.0f;
            default -> 0.0f;
        };
    }

    // ---------------------------------------------------------------- 强震全场碎块

    /**
     * 强烈段主表演：范围内随机 70% 的实心方块持续爆"方块被破坏"碎块。
     *
     * 名单（快照）每 2 秒重建一次，但重建是**增量**的：spawnFieldParticles 每 tick
     * 只推进 FIELD_SCAN_BUDGET 格的读取（一趟全量分摊到十几个 tick），扫完才把新名单
     * 换上——期间照常按旧名单喷发，观感不断档，也不会出现"每 2 秒冻结一帧"。
     * 名单换上后按游标轮转，把入选方块分 FIELD_SLICES 份轮流引爆——每个入选方块
     * 至少每 6 tick 爆一次，观感就是"脚下头顶四面八方整片场地都在往外蹦碎块"。
     * 碎块总量有每 tick 预算封顶，且帧率低于 ~55 时自动减产（低配机/多人同屏自保）：
     * 方块特别多（矿洞/山体内部）时名单用蓄水池抽样均匀摊到 FIELD_CAP，保证
     * 整片场地始终有碎块在飞而帧率不崩。
     * 另按用户要求点缀黑火（SOUL）和暗紫黑尘土：每 2/3 tick 冒一颗（蓬），已加密一倍。
     */
    private static void spawnFieldParticles(ClientLevel world, LocalPlayer player) {
        RandomSource rand = world.random;
        BlockPos origin = player.blockPosition();
        if (fieldWorld != world) {
            // 换世界/重进：旧名单立即作废（坐标可能落在别的维度），重新增量扫
            fieldWorld = world;
            fieldCount = 0;
            startScan(world, origin);
        } else if (scanning) {
            // 扫描途中跑离扫描窗口太远：就地以新位置重来（旧名单不受影响）
            if (Math.abs(origin.getX() - scanCx) + Math.abs(origin.getZ() - scanCz) > 2 * FIELD_H + 8) {
                startScan(world, origin);
            }
        } else if (fieldAge <= 0
            || Math.abs(origin.getX() - fieldCx) + Math.abs(origin.getZ() - fieldCz) > 40) {
            startScan(world, origin);
        }
        if (scanning) advanceScan(world);
        if (fieldAge > 0) fieldAge--;
        if (fieldCount == 0) {   // 四周实心块太少（纯天空）或首轮名单还没扫出来：退回采样式，别冷场
            spawnShakeParticles(world, player);
            return;
        }

        int budget = fieldBudgetScale(burstTicks > 0 ? FIELD_BURST_BUDGET : FIELD_BUDGET);
        int perTick = Math.min((fieldCount + FIELD_SLICES - 1) / FIELD_SLICES, budget);
        // 单块碎块数上限同步翻倍（8→16）：方块少的场合（室内/小空间）也能翻倍
        int chips = Math.max(1, Math.min(16, budget / perTick));
        for (int i = 0; i < perTick; i++) {
            int idx = fieldCursor;
            if (++fieldCursor >= fieldCount) fieldCursor = 0;
            BlockPos pos = BlockPos.of(fieldPos[idx]);
            BlockState state = world.getBlockState(pos);   // 现取现用：方块被拆了就跳过
            if (state.isAir() || !state.isSolid() || !state.getFluidState().isEmpty()) continue;
            burstAt(world, rand, pos, new BlockParticleOption(ParticleTypes.BLOCK, state),
                origin.getY(), chips, true);
        }

        // 点缀（用户要"有一点"，量已按要求翻倍）：黑火从块面飘起，每 2 tick 一颗
        if (++soulCounter >= 2) {
            soulCounter = 0;
            BlockPos pos = BlockPos.of(fieldPos[rand.nextInt(fieldCount)]);
            world.addParticle(ParticleTypes.SOUL, true, false,
                pos.getX() + rand.nextDouble(), pos.getY() + 0.2 + rand.nextDouble() * 0.6, pos.getZ() + rand.nextDouble(),
                (rand.nextDouble() - 0.5) * 0.05, 0.08 + rand.nextDouble() * 0.12, (rand.nextDouble() - 0.5) * 0.05);
        }
        // 点缀：一小蓬暗紫黑尘土（一次 3 颗；间隔翻倍加密，每 3 tick 一蓬）
        if (++dustCounter >= 3) {
            dustCounter = 0;
            BlockPos pos = BlockPos.of(fieldPos[rand.nextInt(fieldCount)]);
            for (int k = 0; k < 3; k++) {
                world.addParticle(DARK_DUST, true, false,
                    pos.getX() + rand.nextDouble(), pos.getY() + rand.nextDouble(), pos.getZ() + rand.nextDouble(),
                    (rand.nextDouble() - 0.5) * 0.07, 0.02 + rand.nextDouble() * 0.06, (rand.nextDouble() - 0.5) * 0.07);
            }
        }
    }

    /**
     * 启动一趟"全场名单"增量扫描：从窗口一角开始，由 advanceScan 每 tick 推进。
     * 单趟扫描 + 蓄水池抽样（不再"先数总量、再按保留率抽点"扫两遍）：
     * 每个实心块先以 70% 概率入围；名单超过 FIELD_CAP 后新候选按 CAP/已见数
     * 的概率随机替换旧项——名单大时结果与"按比例摊薄保留率"分布一致，
     * 且天然打散（轮转喷发不会扎堆在某一侧）。
     */
    private static void startScan(ClientLevel world, BlockPos origin) {
        if (fieldPos == null) fieldPos = new long[FIELD_CAP];
        if (fieldBuf == null) fieldBuf = new long[FIELD_CAP];
        scanning = true;
        bufCount = 0;
        bufSeen = 0;
        scanCx = origin.getX();
        scanCy = origin.getY();
        scanCz = origin.getZ();
        scanDx = -FIELD_H;
        scanDy = -FIELD_DOWN;
        scanDz = -FIELD_H;
    }

    /** 推进扫描：每 tick 最多读 FIELD_SCAN_BUDGET 格，读完一整趟才换名单。 */
    private static void advanceScan(ClientLevel world) {
        RandomSource rand = world.random;
        int reads = FIELD_SCAN_BUDGET;
        while (scanDx <= FIELD_H && reads > 0) {
            if (scanDy > FIELD_UP) {
                scanDx++;
                scanDy = -FIELD_DOWN;
                scanDz = -FIELD_H;
                continue;
            }
            double dxdx = (double) scanDx * scanDx;
            double dyy = dxdx + (double) (scanDy + 3) * (scanDy + 3);
            if (dyy > FIELD_REACH_SQ) {   // 整行都在球外：直接跳行（不占读取预算）
                scanDy++;
                scanDz = -FIELD_H;
                continue;
            }
            if (scanDz > FIELD_H) {
                scanDy++;
                scanDz = -FIELD_H;
                continue;
            }
            double dzdz = (double) scanDz * scanDz;
            if (dzdz > FIELD_REACH_SQ - dyy) {   // 本格在球外：跳过（不占预算）
                scanDz++;
                continue;
            }
            reads--;
            int x = scanCx + scanDx;
            int y = scanCy + scanDy;
            int z = scanCz + scanDz;
            BlockState state = world.getBlockState(new BlockPos(x, y, z));
            if (isSolid(state) && rand.nextFloat() < FIELD_KEEP) {
                long packed = BlockPos.asLong(x, y, z);
                if (bufCount < FIELD_CAP) {
                    fieldBuf[bufCount++] = packed;
                } else {
                    int r = rand.nextInt(bufSeen + 1);   // 蓄水池：以 CAP/(seen+1) 概率替换
                    if (r < FIELD_CAP) fieldBuf[r] = packed;
                }
                bufSeen++;
            }
            scanDz++;
        }
        if (scanDx > FIELD_H) finishScan();   // 三游标全部走完 = 这一趟扫完
    }

    /** 扫描收尾：B 缓冲与生效名单互换（旧名单的数组留作下一轮的 B，不重复申请）。 */
    private static void finishScan() {
        scanning = false;
        long[] swap = fieldPos;
        fieldPos = fieldBuf;
        fieldBuf = swap;
        fieldCount = bufCount;
        fieldCursor = 0;
        fieldAge = FIELD_TTL;
        fieldCx = scanCx;
        fieldCz = scanCz;
    }

    /**
     * 帧率自保：读当前 FPS，按档位给强震每 tick 的碎块预算打折。
     * 55 帧以上足额；之后依次 70% / 45% / 25%——机器越弱（或同屏实体越多）喷得越收敛，
     * 但名单轮转照跑，不会出现"整片安静下来再突然爆发"的观感断层。
     */
    private static int fieldBudgetScale(int budget) {
        int fps = Minecraft.getInstance().getFps();
        if (fps <= 0 || fps >= 55) return budget;
        if (fps >= 40) return (budget * 7) / 10;
        if (fps >= 28) return (budget * 45) / 100;
        return budget / 4;
    }

    /**
     * 对单个方块按其所处位置爆一簇"方块被破坏"碎块（材质取自方块本身）：
     * 头顶悬空块 = 天花板碎块成雨下砸；地板暴露面 = 碎屑从地里顶起两三格再抛散砸落；
     * 墙 = 找一个露空侧面，墙皮成片剥落横向飞出去。返回 false 表示没有可用的喷发位。
     */
    private static boolean burstAt(ClientLevel world, RandomSource rand, BlockPos pos, ParticleOptions effect,
                                   int feetBlockY, int chips, boolean strong) {
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        boolean aboveSolid = isSolidAt(world, pos.above());
        boolean belowSolid = isSolidAt(world, pos.below());
        if (!belowSolid && pos.getY() >= feetBlockY) {
            // 头顶/身侧的悬空块（天花板、檐口）：碎块整片从块体上撕下来，密集成雨往下砸
            for (int k = 0; k < chips; k++) {
                world.addParticle(effect, true, false,
                    cx - 0.5 + rand.nextDouble(),
                    pos.getY() + rand.nextDouble() * 0.9,
                    cz - 0.5 + rand.nextDouble(),
                    (rand.nextDouble() - 0.5) * (strong ? 0.18 : 0.08),
                    -(0.08 + rand.nextDouble() * (strong ? 0.34 : 0.1)),
                    (rand.nextDouble() - 0.5) * (strong ? 0.18 : 0.08));
            }
            return true;
        } else if (!aboveSolid && pos.getY() < feetBlockY + 2) {
            // 地板 / 台面：轻震是碎屑贴地蹦；强震碎块被顶起两三格高抛向四周再砸落
            for (int k = 0; k < chips; k++) {
                world.addParticle(effect, true, false,
                    cx - 0.45 + rand.nextDouble() * 0.9,
                    pos.getY() + 1.02,
                    cz - 0.45 + rand.nextDouble() * 0.9,
                    (rand.nextDouble() - 0.5) * (strong ? 0.26 : 0.1),
                    strong ? 0.18 + rand.nextDouble() * 0.55 : 0.08 + rand.nextDouble() * 0.16,
                    (rand.nextDouble() - 0.5) * (strong ? 0.26 : 0.1));
            }
            return true;
        } else {
            // 墙体（上面还有块）：找一个露空的侧面，墙皮成片剥落斜着飞出去
            Direction first = null;
            int openSides = 0;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (isSolidAt(world, pos.relative(dir))) continue;
                openSides++;
                if (first == null || rand.nextFloat() < 1.0F / openSides) first = dir;
            }
            if (first == null) return false;   // 六面全埋实：没有可喷的面，跳过
            for (int k = 0; k < Math.max(1, chips - 1); k++) {
                world.addParticle(effect, true, false,
                    cx + first.getStepX() * 0.5,
                    pos.getY() + 0.1 + rand.nextDouble() * 0.8,
                    cz + first.getStepZ() * 0.5,
                    first.getStepX() * (0.08 + rand.nextDouble() * (strong ? 0.3 : 0.1)) + (rand.nextDouble() - 0.5) * 0.04,
                    -0.04 + rand.nextDouble() * (strong ? 0.2 : 0.08),
                    first.getStepZ() * (0.08 + rand.nextDouble() * (strong ? 0.3 : 0.1)) + (rand.nextDouble() - 0.5) * 0.04);
            }
            return true;
        }
    }

    // ---------------------------------------------------------------- 轻震方块碎屑采样

    /**
     * 轻震段（以及四周几乎没有实心块时的强震兜底）：在玩家四周随机撒喷点，
     * 喷出来的仍是现场方块本身的破坏碎块。
     */
    private static void spawnShakeParticles(ClientLevel world, LocalPlayer player) {
        RandomSource rand = world.random;
        boolean strong = smoothed > 0.5;
        int burstMul = burstTicks > 0 ? 2 : 1;
        // 喷点数量按用户要求翻倍（强震 14~20→28~41，轻震 3~4→6~7）；单次尝试上限随 wanted 自动放大
        int wanted = (strong ? 28 + rand.nextInt(14) : 6 + rand.nextInt(4)) * burstMul;
        int chips = strong ? 12 + rand.nextInt(7) : 4 + rand.nextInt(3);
        int spanH = strong ? 45 : 27;      // 水平采样跨距（格）
        int spanV = strong ? 32 : 22;     // 垂直采样跨距（格，起点 -6）
        double reachSq = strong ? 625.0 : 360.0;
        double feetY = player.getY();
        BlockPos origin = player.blockPosition();
        for (int attempt = 0; attempt < wanted * 10 && wanted > 0; attempt++) {
            BlockPos pos = origin.offset(
                rand.nextInt(spanH) - spanH / 2, rand.nextInt(spanV) - 6, rand.nextInt(spanH) - spanH / 2);
            BlockState state = world.getBlockState(pos);
            if (state.isAir() || !state.isSolid() || !state.getFluidState().isEmpty()) continue;
            double dx = pos.getX() + 0.5 - player.getX();
            double dy = pos.getY() + 0.5 - feetY;
            double dz = pos.getZ() + 0.5 - player.getZ();
            if (dx * dx + dy * dy + dz * dz > reachSq) continue;
            if (burstAt(world, rand, pos, new BlockParticleOption(ParticleTypes.BLOCK, state),
                origin.getY(), chips, strong)) {
                wanted--;
            }
        }
    }

    private static boolean isSolidAt(ClientLevel world, BlockPos pos) {
        return isSolid(world.getBlockState(pos));
    }

    private static boolean isSolid(BlockState state) {
        return !state.isAir() && state.isSolid() && state.getFluidState().isEmpty();
    }

    // ---------------------------------------------------------------- 震屏输出（CameraQuakeMixin 用）

    public static boolean isShaking() {
        return smoothed > 0.005;
    }

    public static double shakeOffsetX() {
        double t = System.nanoTime() * 1.0E-9;
        return smoothed * POS_AMPLITUDE * (Math.sin(t * 13.7) + 0.62 * Math.sin(t * 29.3 + 1.7)) / 1.62;
    }

    public static double shakeOffsetY() {
        double t = System.nanoTime() * 1.0E-9;
        return smoothed * POS_AMPLITUDE * 0.9 * (Math.sin(t * 17.1 + 4.2) + 0.55 * Math.sin(t * 33.7 + 0.9)) / 1.55;
    }

    public static double shakeOffsetZ() {
        double t = System.nanoTime() * 1.0E-9;
        return smoothed * POS_AMPLITUDE * 1.1 * (Math.sin(t * 11.3 + 2.9) + 0.6 * Math.sin(t * 26.9 + 0.8)) / 1.6;
    }

    public static float shakeYaw() {
        double t = System.nanoTime() * 1.0E-9;
        return (float) (smoothed * ROT_AMPLITUDE * (Math.sin(t * 15.7 + 0.4) + 0.6 * Math.sin(t * 31.1 + 2.1)) / 1.6);
    }

    public static float shakePitch() {
        double t = System.nanoTime() * 1.0E-9;
        return (float) (smoothed * ROT_AMPLITUDE * (Math.sin(t * 12.9 + 2.3) + 0.6 * Math.sin(t * 27.7 + 4.4)) / 1.6);
    }

    // ---------------------------------------------------------------- 云层输出（CloudRendererQuakeMixin 用）

    /**
     * 返回本帧云层的绝对渲染高度：没有表演时原样返回 defaultCloudY 并把本地基准对上它
     * （默认云高在 mixin 参数里才知道，这里"顺手记录"）；有目标时返回缓动中的高度。
     */
    public static float cloudY(float defaultCloudY) {
        if (Double.isNaN(cloudTarget)) {
            cloudCurrent = defaultCloudY;
            return defaultCloudY;
        }
        if (Double.isNaN(cloudCurrent)) cloudCurrent = defaultCloudY;
        return (float) cloudCurrent;
    }

    public static void setSlowFall(boolean on) {
        slowFall = on;
    }

    public static boolean isSlowFall() {
        return slowFall;
    }

    // ---------------------------------------------------------------- 生命周期

    public static void reset() {
        activeWorld = null;
        shakeMode = 0;
        strongStartNano = 0;
        strongDurationNano = 0;
        smoothed = 0;
        rumbleCounter = 0;
        burstTicks = 0;
        cloudTarget = Double.NaN;
        cloudCurrent = Double.NaN;
        slowFall = false;
        fieldWorld = null;
        fieldCount = 0;
        fieldCursor = 0;
        fieldAge = 0;
        scanning = false;
        bufCount = 0;
        bufSeen = 0;
        soulCounter = 0;
        dustCounter = 0;
    }
}
