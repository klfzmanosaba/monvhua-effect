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

import cn.blockforge.generated.modc6a83298.client.AdminClientState;
import cn.blockforge.generated.modc6a83298.client.BlackHoleOrbRenderer;
import cn.blockforge.generated.modc6a83298.client.BloodSkyState;
import cn.blockforge.generated.modc6a83298.client.ChiLensPostRenderer;
import cn.blockforge.generated.modc6a83298.client.FloatClientState;
import cn.blockforge.generated.modc6a83298.client.FloatMountClient;
import cn.blockforge.generated.modc6a83298.client.FloatQuakeState;
import cn.blockforge.generated.modc6a83298.client.GazeBlockEntityRenderer;
import cn.blockforge.generated.modc6a83298.client.GuardClientState;
import cn.blockforge.generated.modc6a83298.client.HiromagicRenderLayers;
import cn.blockforge.generated.modc6a83298.client.InvisibleEntityRenderer;
import cn.blockforge.generated.modc6a83298.client.LiquidClientState;
import cn.blockforge.generated.modc6a83298.client.LiquidOrbRenderer;
import cn.blockforge.generated.modc6a83298.client.OverloadAfterimageRenderer;
import cn.blockforge.generated.modc6a83298.client.PerceptionClientState;
import cn.blockforge.generated.modc6a83298.client.PourClientState;
import cn.blockforge.generated.modc6a83298.client.StackProjectileRenderer;
import cn.blockforge.generated.modc6a83298.client.VisionClientState;
import cn.blockforge.generated.modc6a83298.client.VisionGhostClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class GeneratedModClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("hiromagic-client");
    /** 客户端钩子故障只记录一次，绝不因为某个特效异常而永久切断魔法按键。 */
    private static boolean clientTickErrorLogged;
    private static boolean hudErrorLogged;
    private static boolean worldRenderErrorLogged;
    private static final String[] ABILITY_NAMES = {"", "自愈", "治疗", "修复", "不死魔女", "灵魂疗愈"};
    private static final String[] POWER_ABILITY_NAMES = {"", "怪力", "破门而入！", "投掷", "丟人"};
    private static final String[] APO_ABILITY_NAMES = {"", "魔女因子", "魔女杀手"};
    private static final String OVERLOAD_ABILITY_NAME = "超加速";
    private static final String[] PERCEPTION_ABILITY_NAMES = {"", "模糊感知", "魔女之息"};
    private static final String[] VISION_ABILITY_NAMES = {"", "遗痕", "寻迹", "过往之影"};
    private static final String[] GUARD_ABILITY_NAMES = {"", "残骸之力", "追猎", "极速追杀", "监管"};
    private static final String[] FLOAT_ABILITY_NAMES = {"", "漂浮", "未定", "未定", "寻空蜡翼", "回归大地"};
    private static final String[] LIQUID_ABILITY_NAMES = {"", "储液", "浸染", "避水术", "剥离", "落笔成画"};
    private static final String[] ADMIN_ABILITY_NAMES = {"", "茈", "物资透"};
    private static final String[] ADMIN2_ABILITY_NAMES = {"", "血色天"};
    private static final int ICON_SIZE = 34;
    public static final int REASON_NONE = 0;
    public static final int REASON_NO_TAG = 1;
    public static final int REASON_SILENCED = 2;
    /** 服务端 blockReason=3：旁观者模式，一切主动能力封死（怪力与管理员魔法上报）。 */
    public static final int REASON_SPECTATOR = 3;

    private static boolean wheelScreenOpen;
    private static boolean wheelCancelLatch;
    private static boolean wheelWasDown;
    /** 释放魔法键（默认鼠标侧键5）的上一次物理状态，用来找按下/松开沿。 */
    private static boolean castWasDown;
    /** 是否已经把施法通道 UseStatePayload(KEY_CAST) 的"按下"发给了服务端（保证松开一定补一发 false，不会卡施法）。 */
    private static boolean castPressSent;
    /** 是否已经把侧键通道 Button5Payload 的"按下"发给了服务端（蓄力投掷/茈/丟人，松开同样必须补发 false）。 */
    private static boolean button5PressSent;
    private static boolean backslashWasDown;
    private static int selected = 1;
    /** bit N 为 1 = 能力 N 正在持续运行（一、四可能同时亮） */
    private static int activeMask;
    private static boolean allowed;
    private static int blockReason;
    private static int unlockedMask;

    // ------- 怪力魔法状态（服务端 PowerStatePayload 同步） -------
    private static int powerSelected = 1;
    private static int powerActiveMask;
    private static boolean powerAllowed;
    private static int powerReason;
    private static int powerUnlockedMask;
    /** 丢人冷却剩余秒数（服务端同步）。 */
    private static int powerGrabCooldown;
    /** 快速破拆黑名单的服务端副本，用于客户端预判与界面显示。 */
    private static final List<String> BLACKLIST = new ArrayList<>();
    /** 「落笔成画」召唤池的服务端权威副本（ID 与权重一一对应），配置面板据此显示。 */
    private static final List<String> SUMMON_IDS = new ArrayList<>();
    private static final List<Integer> SUMMON_WEIGHTS = new ArrayList<>();
    /** 按 \ 请求打开召唤池面板后待服务端批准：管理员才会收到回发的池子，收到那一刻才开屏。 */
    private static boolean summonPanelPending;
    /** 黑名单界面底部状态条：最近一次操作回执（6 秒内有效）。 */
    private static Component blacklistStatus;
    private static int blacklistStatusColor;
    private static long blacklistStatusUntil;

    // ------- 灭世魔女魔法状态（服务端 ApocalypseStatePayload 同步；血色天已迁往管理员魔法二） -------
    private static boolean apoAllowed;
    private static int apoReason;
    /** 灭世轮盘当前选中的档位（1 魔女因子 / 2 魔女杀手，均为设计中）。 */
    private static int apoSelected = 1;

    // ------- 过载魔法状态（服务端 OverloadStatePayload 同步） -------
    private static boolean overloadAllowed;
    private static int overloadReason;
    /** 技能一"超加速"此刻是否开启。 */
    private static boolean overloadActive;
    /** 是否已进入超时反噬阶段（开始持续受伤）。 */
    private static boolean overloadBacklash;
    /** 关闭后 15 秒冷却剩余秒数：期间客户端直接掐掉疾跑输入。 */
    private static int overloadCooldown;
    private static final Set<String> BLACKLIST_SET = new HashSet<>();
    /** 上一次发给服务端的快速破拆目标坐标，null 表示没有在挖。 */
    private static BlockPos quickMineSent;

    // ------- 管理员魔法一状态（服务端 AdminStatePayload 同步；茈 = 原怪力"兹"，物资透 = 容器透视） -------
    /** 是不是管理员（OP ≥2 / 创造），服务端权威判定。 */
    private static boolean adminAllowed;
    private static int adminReason;
    /** 此刻是否正在蓄力茈（服务端权威：蓄力表里有本机玩家）。 */
    private static boolean adminCharging;
    /** 管理员轮盘当前选中的能力（1 茈 / 2 物资透）。 */
    private static int adminSelected = 1;
    /** 物资透是否开启中（服务端权威开关）。 */
    private static boolean adminEspOn;

    // ------- 管理员魔法二状态（服务端 Admin2StatePayload 同步；能力一"血色天"由灭世魔女迁入） -------
    /** 是不是管理员（OP ≥2 / 创造），服务端权威判定，与管理员魔法一同一条线。 */
    private static boolean admin2Allowed;
    private static int admin2Reason;
    /** 血色天此刻是否开启（含 10 秒扩散期）。 */
    private static boolean admin2Active;
    /** 开/关共用的 30 秒冷却剩余秒数。 */
    private static int admin2Cooldown;

    @Override
    public void onInitializeClient() {
        // 提前加载自定义管线：着色器编译只认 RenderPipelines.getAll() 里已经注册过的条目
        HiromagicRenderLayers.MARKER_QUAD.toString();
        // 按键绑定：HiromagicKeyBindings 首次被引用时（下面 tick / 轮盘界面）完成注册——
        // "打开魔法轮盘"（默认 V）与"释放魔法"（默认鼠标侧键5）都会出现在 设置→按键绑定 里，随存档保存。
        // 我们读取的是"当前绑定的物理键"的 GLFW 轮询状态，不消费按键事件；
        // 配套的 KeyBindingSharedDispatchMixin 会把按键事件补发给同键的其他模组绑定，
        // 所以既不存在"我们注册了 V 导致别人的 V 失灵"，也不存在"别人的 V 把我们挤掉"。
        // 真正动手前都先检测手中物品（见 tick 里的分流）：拿着别的模组的物品时我们什么都不拦。
        HiromagicKeyBindings.touch();
        ClientPlayNetworking.registerGlobalReceiver(HealStatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                selected = Mth.clamp(payload.selected(), 1, 5);
                activeMask = payload.activeMask();
                allowed = payload.allowed();
                blockReason = payload.reason();
                unlockedMask = payload.unlockedMask();
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(PowerStatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                powerSelected = Mth.clamp(payload.selected(), 1, 4);
                powerActiveMask = payload.activeMask();
                powerAllowed = payload.allowed();
                powerReason = payload.reason();
                powerUnlockedMask = payload.unlockedMask();
                powerGrabCooldown = Math.max(0, payload.grabCooldownSeconds());
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(ThrowPosePayload.ID, (payload, context) ->
            context.client().execute(() -> applyThrowPose(context.client(), payload.start()))
        );
        ClientPlayNetworking.registerGlobalReceiver(BlacklistListPayload.ID, (payload, context) ->
            context.client().execute(() -> {
                BLACKLIST.clear();
                BLACKLIST.addAll(payload.blockIds());
                BLACKLIST_SET.clear();
                BLACKLIST_SET.addAll(payload.blockIds());
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(BlacklistResultPayload.ID, (payload, context) ->
            context.client().execute(() -> applyBlacklistResult(payload))
        );
        ClientPlayNetworking.registerGlobalReceiver(ApocalypseStatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                apoAllowed = payload.allowed();
                apoReason = payload.reason();
                apoSelected = Mth.clamp(payload.selected(), 1, 2);
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(BloodSkyPayload.ID, (payload, context) ->
            context.client().execute(() -> BloodSkyState.set(
                payload.originX(), payload.originY(), payload.originZ(), payload.hasOrigin(),
                payload.startCoverage(), payload.targetCoverage(),
                payload.startIntensity(), payload.targetIntensity(),
                payload.transitionMillis()))
        );
        ClientPlayNetworking.registerGlobalReceiver(OverloadStatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                overloadAllowed = payload.allowed();
                overloadReason = payload.reason();
                overloadActive = payload.active();
                overloadBacklash = payload.backlash();
                overloadCooldown = Math.max(0, payload.cooldownSeconds());
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(PerceptionStatePayload.ID, (payload, context) ->
            context.client().execute(() -> PerceptionClientState.applyState(payload))
        );
        ClientPlayNetworking.registerGlobalReceiver(PerceptionTargetsPayload.ID, (payload, context) ->
            context.client().execute(() -> PerceptionClientState.applyTargets(payload))
        );
        ClientPlayNetworking.registerGlobalReceiver(VisionStatePayload.ID, (payload, context) ->
            context.client().execute(() -> VisionClientState.applyState(payload))
        );
        ClientPlayNetworking.registerGlobalReceiver(VisionFootprintsPayload.ID, (payload, context) ->
            context.client().execute(() -> VisionClientState.applyFootprints(payload))
        );
        // 幻视能力三"过往之影"：一段录像帧 + 皮肤档案，本地把全部虚影同时摆出来（假人不进世界）
        ClientPlayNetworking.registerGlobalReceiver(VisionGhostPayload.ID, (payload, context) ->
            context.client().execute(() -> VisionGhostClient.apply(payload))
        );
        // 看守：状态同步 + 监管目标清单（紫框标记与感知能力一共用同一条渲染管线）
        ClientPlayNetworking.registerGlobalReceiver(GuardStatePayload.ID, (payload, context) ->
            context.client().execute(() -> GuardClientState.applyState(payload))
        );
        ClientPlayNetworking.registerGlobalReceiver(GuardTargetsPayload.ID, (payload, context) ->
            context.client().execute(() -> GuardClientState.applyTargets(payload))
        );
        // 漂浮：状态同步（HUD 图标、左下角能量条都吃这一条）
        ClientPlayNetworking.registerGlobalReceiver(FloatStatePayload.ID, (payload, context) ->
            context.client().execute(() -> FloatClientState.applyState(payload))
        );
        // 漂浮·能力四/五：全场表演指令（震屏曲线、云层目标高度、音效旁白），同维度每人一条
        ClientPlayNetworking.registerGlobalReceiver(FloatQuakePayload.ID, (payload, context) ->
            context.client().execute(() -> FloatQuakeState.apply(payload))
        );
        // 漂浮·能力四/五：缓降力场标记（本地预测用，配 ClientPlayerQuakeGravityMixin）
        ClientPlayNetworking.registerGlobalReceiver(FloatQuakeForcePayload.ID, (payload, context) ->
            context.client().execute(() -> FloatQuakeState.setSlowFall(payload.slowFall()))
        );
        // 液体操控：状态同步（双充能条、轮盘档位、水面行走开关都吃这一条）
        ClientPlayNetworking.registerGlobalReceiver(LiquidStatePayload.ID, (payload, context) ->
            context.client().execute(() -> LiquidClientState.applyState(payload))
        );
        // 落笔成画的召唤池：服务端权威副本（登录后与每次保存后下发）
        ClientPlayNetworking.registerGlobalReceiver(SummonPoolPayload.ID, (payload, context) ->
            context.client().execute(() -> {
                SUMMON_IDS.clear();
                SUMMON_IDS.addAll(payload.entityIds());
                SUMMON_WEIGHTS.clear();
                SUMMON_WEIGHTS.addAll(payload.weights());
                if (summonPanelPending) {
                    // 走到这里说明服务端认了管理员身份并回发池子：此刻才开面板。
                    // 非管理员的请求服务端根本不应答，pending 悬着，界面永远不会弹出来。
                    summonPanelPending = false;
                    if (context.client().screen == null) context.client().setScreen(new SummonConfigScreen());
                }
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(AdminStatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                adminAllowed = payload.allowed();
                adminReason = payload.reason();
                adminCharging = payload.charging();
                adminSelected = Mth.clamp(payload.selected(), 1, 2);
                adminEspOn = payload.espActive();
                if (!adminEspOn) AdminClientState.reset();
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(Admin2StatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                admin2Allowed = payload.allowed();
                admin2Reason = payload.reason();
                admin2Active = payload.active();
                admin2Cooldown = Math.max(0, payload.cooldownSeconds());
            })
        );
        ClientPlayNetworking.registerGlobalReceiver(ContainerEspPayload.ID, (payload, context) ->
            context.client().execute(() -> AdminClientState.applyPositions(payload.positions()))
        );
        ClientPlayNetworking.registerGlobalReceiver(PotionPourStatePayload.ID, (payload, context) ->
            context.client().execute(() -> {
                if (payload.start()) PourClientState.start(payload.player());
                else PourClientState.stop(payload.player());
            })
        );
        // 退出世界/换档：血色天空动画归零，避免主菜单背景被上局的状态染色；
        // 感知这边顺手把本地挂上的发光轮廓摘干净
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            resetSyncedState();
            BloodSkyState.reset();
            PerceptionClientState.reset(client.level);
            VisionClientState.reset();
            VisionGhostClient.reset();
            GuardClientState.reset();
            FloatClientState.reset();
            FloatQuakeState.reset();
            LiquidClientState.reset();
            SUMMON_IDS.clear();
            SUMMON_WEIGHTS.clear();
            summonPanelPending = false;
            cn.blockforge.generated.modc6a83298.client.SummonPreviewCache.clear();
            AdminClientState.reset();
            PourClientState.clearAll();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tick(client);
            } catch (Throwable t) {
                // 按键轮询不能被某个客户端特效的一次异常永久掐掉；下一 tick 继续工作。
                if (!clientTickErrorLogged) {
                    clientTickErrorLogged = true;
                    LOGGER.error("hiromagic 客户端 tick 异常，已跳过本 tick，魔法按键仍会继续轮询。", t);
                }
            }
        });
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            try {
                renderHud(drawContext, client);
            } catch (Throwable t) {
                if (!hudErrorLogged) {
                    hudErrorLogged = true;
                    LOGGER.error("hiromagic HUD 异常，已跳过本次 HUD 绘制，魔法按键仍可使用。", t);
                }
            }
        });
        // 能力一头顶紫框：世界画完之后再盖，墙挡不住，只有本机看得到。
        // 三种世界特效分开兜底：其中一个坏了，不会连累能力三或按键。
        WorldRenderEvents.LAST.register(context -> {
            try {
                // 茈：在世界渲染完成后对真实背景做屏幕空间引力透镜，并绘制紫色黑洞本体。
                ChiLensPostRenderer.render(context);
            } catch (Throwable t) {
                reportWorldRenderError("茈的引力透镜", t);
            }
            try {
                PerceptionClientState.renderWorld(context);
            } catch (Throwable t) {
                reportWorldRenderError("感知", t);
            }
            try {
                // 物资透：周围容器的白色描边，同一条"不测深度"管线，墙也挡不住
                AdminClientState.renderWorld(context);
            } catch (Throwable t) {
                reportWorldRenderError("物资透", t);
            }
            try {
                // 过往之影：半透明虚影整段同时显现（服务端零实体，这里手绘）
                VisionGhostClient.renderWorld(context);
            } catch (Throwable t) {
                reportWorldRenderError("过往之影", t);
            }
            try {
                // 监管：附近玩家的紫色方块标记（与感知能力一同款管线、同一渲染层）
                GuardClientState.renderWorld(context);
            } catch (Throwable t) {
                reportWorldRenderError("监管", t);
            }
        });
        // 飞门与投掷物：正经弹射物，外观画成对应方块/物品的 3D 模型（不是掉落物图标）
        registerSafe(GeneratedMod.FLYING_DOOR, StackProjectileRenderer::new);
        registerSafe(GeneratedMod.THROWN_WEAPON, StackProjectileRenderer::new);
        // 茈（原怪力能力五"兹"，现属管理员魔法一）：蓝红融合在实体渲染器里画，黑洞与引力透镜在屏幕后处理里画
        registerSafe(GeneratedMod.ORB, BlackHoleOrbRenderer::new);
        // 过载·超加速：全身残影（复用主人玩家皮肤，单色混合染色）
        registerSafe(GeneratedMod.OVERLOAD_AFTERIMAGE, OverloadAfterimageRenderer::new);
        // 液体操控·浸染：水球/血球（同一渲染器按 KIND 换贴图）
        registerSafe(GeneratedMod.LIQUID_ORB, LiquidOrbRenderer::new);
        // "猩红凝视"/"目光"眼球：眼眶固定 + 瞳孔追踪/乱转，两种颜色共用同一个渲染器
        BlockEntityRendererRegistry.register(GeneratedMod.GAZE_BLOCK_ENTITY, GazeBlockEntityRenderer::new);
    }

    /**
     * 带保险丝的实体渲染器注册。
     *
     * 原版在加载资源包时创建所有实体渲染器，任何一个构造方法抛异常，
     * 整批资源包都会被丢掉——表现就是进游戏一片黑（声音正常、按钮点得到但看不见），
     * 接着闪退。这里兜住异常：创建失败就换成什么都不画的渲染器，
     * 最坏只是少个特效，游戏本体一定进得去。堆栈写进 logs/latest.log（搜 hiromagic-client）。
     */
    private static <T extends Entity> void registerSafe(EntityType<? extends T> type, EntityRendererProvider<T> factory) {
        EntityRendererRegistry.register(type, context -> {
            try {
                return factory.create(context);
            } catch (Throwable t) {
                LOGGER.error("hiromagic 实体渲染器创建失败（" + type + "），本次游戏不显示该特效，游戏继续运行。", t);
                return new InvisibleEntityRenderer<T>(context);
            }
        });
    }

    /** 世界特效各自记录故障；不会关闭其他特效，也不会影响客户端 tick 和魔法键。 */
    private static void reportWorldRenderError(String feature, Throwable t) {
        if (!worldRenderErrorLogged) {
            worldRenderErrorLogged = true;
            LOGGER.error("hiromagic 世界特效异常（" + feature + "），已跳过本次绘制，其他功能继续运行。", t);
        }
    }

    /**
     * 退出世界/切服时清掉所有由 S2C 包写入的静态状态。
     * 否则在带本模组的服务器里进入过载冷却后退出，再进一个没有本模组的服务器，
     * overloadCooldown 永远不再收到新包、疾跑会被 isSprintLocked() 永久锁死。
     */
    private static void resetSyncedState() {
        selected = 1;
        activeMask = 0;
        allowed = false;
        blockReason = 0;
        unlockedMask = 0;
        powerSelected = 1;
        powerActiveMask = 0;
        powerAllowed = false;
        powerReason = 0;
        powerUnlockedMask = 0;
        powerGrabCooldown = 0;
        apoAllowed = false;
        apoReason = 0;
        apoSelected = 1;
        overloadAllowed = false;
        overloadReason = 0;
        overloadActive = false;
        overloadBacklash = false;
        overloadCooldown = 0;
        adminAllowed = false;
        adminReason = 0;
        adminCharging = false;
        adminSelected = 1;
        adminEspOn = false;
        admin2Allowed = false;
        admin2Reason = 0;
        admin2Active = false;
        admin2Cooldown = 0;
        wheelScreenOpen = false;
        wheelCancelLatch = false;
        wheelWasDown = false;
        castWasDown = false;
        castPressSent = false;
        button5PressSent = false;
        backslashWasDown = false;
        throwPoseActive = false;
        throwPoseOwnUse = false;
        quickMineSent = null;
        BLACKLIST.clear();
        BLACKLIST_SET.clear();
        blacklistStatus = null;
    }

    private static void tick(Minecraft client) {
        // 感知：世界失效（退档/换服）时清空本地目标清单，别把上局的轮廓带过来
        PerceptionClientState.tick(client);
        // 幻视：只在本机维护已显现脚印的粒子，不向服务器持续发包
        VisionClientState.tick(client);
        // 过往之影：本地倒计时维持整段轨迹同时显现（假人只活在这台客户端里）
        VisionGhostClient.tick(client);
        // 看守：监管清单同样别把上局的带进别的存档
        GuardClientState.tick(client);
        // 漂浮·能力四/五：震屏强度收敛、云层缓动、方块碎屑粒子、循环低鸣（全本地，零网络）
        FloatQuakeState.tick(client);
        // 漂浮·能力一骑乘版：坐在载具上开漂浮后，空格让载具上升、松手缓慢下降（矿车归服务端算，这里只管马/骆驼/船）
        FloatMountClient.tick(client);
        // 物资透：同样别把上局的容器清单带进别的存档
        AdminClientState.tick(client);
        PourClientState.tick();
        if (client.player == null) {
            wheelScreenOpen = false;
            wheelCancelLatch = false;
            wheelWasDown = false;
            castWasDown = false;
            castPressSent = false;
            button5PressSent = false;
            backslashWasDown = false;
            throwPoseOwnUse = false;
            quickMineSent = null;
            return;
        }
        // 轮盘键：物理轮询玩家在控制界面绑定的当前键（出厂默认 V），不消费任何事件。
        // 按下沿只在手持我们自己的魔法书时才"拦截"（弹轮盘）；空手或拿着别的模组的物品什么都不做。
        boolean wheelDown = HiromagicKeyBindings.wheelHeld(client);

        if (wheelCancelLatch && !wheelDown) {
            wheelCancelLatch = false;
        }
        // 旁观者本地判断（本 bug 修复）：走 client.interactionManager 才可靠——玩家实体上的
        // isSpectator() 在客户端读的是玩家列表字段，从没人刷新（自查踩过的坑）。
        // 服务端各系统还有一道权威闸，这里让轮盘从切进旁观起就不开、并给一句准话。
        boolean spectatorLocal = client.gameMode != null
            && client.gameMode.getPlayerMode() == GameType.SPECTATOR;
        if (wheelDown && !wheelWasDown && !wheelCancelLatch && !wheelScreenOpen && client.screen == null) {
            if (spectatorLocal && (holdingHealingItem(client) || holdingPowerItem(client)
                || holdingApocalypseItem(client) || holdingOverloadItem(client)
                || holdingPerceptionItem(client) || holdingVisionItem(client) || holdingGuardItem(client)
                || holdingFloatItem(client) || holdingLiquidItem(client) || holdingAdminItem(client)
                || holdingAdmin2Item(client))) {
                client.player.displayClientMessage(Component.translatable("message.hiromagic.spectator"), true);
            } else if (holdingHealingItem(client)) {
                if (allowed) openWheel(client, AbilityWheelScreen.MODE_HEAL);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_HEAL);
            } else if (holdingPowerItem(client)) {
                if (powerAllowed) openWheel(client, AbilityWheelScreen.MODE_POWER);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_POWER);
            } else if (holdingApocalypseItem(client)) {
                if (apoAllowed) openWheel(client, AbilityWheelScreen.MODE_APOCALYPSE);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_APOCALYPSE);
            } else if (holdingOverloadItem(client)) {
                if (overloadAllowed) openWheel(client, AbilityWheelScreen.MODE_OVERLOAD);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_OVERLOAD);
            } else if (holdingPerceptionItem(client)) {
                if (PerceptionClientState.isAllowed()) openWheel(client, AbilityWheelScreen.MODE_PERCEPTION);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_PERCEPTION);
            } else if (holdingVisionItem(client)) {
                if (VisionClientState.isAllowed()) openWheel(client, AbilityWheelScreen.MODE_VISION);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_VISION);
            } else if (holdingGuardItem(client)) {
                // 看守：沉默不锁轮盘（主动技能照用），只有缺 guard 标签才拦
                if (GuardClientState.isAllowed()) openWheel(client, AbilityWheelScreen.MODE_GUARD);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_GUARD);
            } else if (holdingFloatItem(client)) {
                // 漂浮：缺 Floating 标签时轮盘不开并提示；被沉默时轮盘不开但保持静默
                if (FloatClientState.isAllowed()) openWheel(client, AbilityWheelScreen.MODE_FLOAT);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_FLOAT);
            } else if (holdingLiquidItem(client)) {
                // 液体操控：缺 LiquidControl 标签时轮盘不开并提示；被沉默时静默拦下
                if (LiquidClientState.isAllowed()) openWheel(client, AbilityWheelScreen.MODE_LIQUID);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_LIQUID);
            } else if (holdingAdminItem(client)) {
                // 管理员魔法一：不是管理员时轮盘不开，只提示一句（服务端权威判定）
                if (adminAllowed) openWheel(client, AbilityWheelScreen.MODE_ADMIN);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_ADMIN);
            } else if (holdingAdmin2Item(client)) {
                // 管理员魔法二（血色天）：同款管理员闸门
                if (admin2Allowed) openWheel(client, AbilityWheelScreen.MODE_ADMIN2);
                else showBlockedFeedback(client, AbilityWheelScreen.MODE_ADMIN2);
            }
        }
        wheelWasDown = wheelDown;

        // 释放魔法键（出厂默认鼠标侧键5，控制界面可改）：
        // 原先三条输入——H 按住施放、右键开关技能、侧键5 蓄力/破门/投掷——统一成这一个可绑定的键。
        // 右键的所有轮询与锁存（wheelRightLatch 那一套）已整体删除，原版右键完全交还给游戏本体。
        // 拦截顺序固定为"先看手里拿的是什么"（handleCastKeyPress 内分流）：
        // 拿着别的模组的物品时，除非该场景本来就需要主手物品（投掷/丟人/修复），否则一个包都不发。
        // 松开沿必须始终补发 false（哪怕中途打开了界面），服务端蓄力/施法才不会卡住。
        boolean castDown = HiromagicKeyBindings.castHeld(client);
        // takeCastPress 每 tick 消耗"按下事件"计数：极快点按（两次轮询之间按完松开）也漏不掉，
        // 界面里按下的会当场消耗掉，不会被攒到关界面之后才误触发。
        boolean castTap = HiromagicKeyBindings.takeCastPress();
        if (!castWasDown && (castDown || castTap) && client.screen == null) {
            handleCastKeyPress(client);
        }
        if (!castDown && (castPressSent || button5PressSent)) {
            if (castPressSent) {
                ClientPlayNetworking.send(new UseStatePayload(UseStatePayload.KEY_CAST, false));
                castPressSent = false;
            }
            if (button5PressSent) {
                ClientPlayNetworking.send(new Button5Payload(false));
                button5PressSent = false;
            }
        }
        castWasDown = castDown;
        tickThrowChargePose(client);

        // 过载冷却：15 秒内不能疾跑。源头封锁在 KeyboardInputSprintLockMixin（把输入里的
        // 疾跑标志摘掉，本地预测和发往服务端的都不会疾跑）；这里再兜底一次，
        // 万一疾跑是被别的途径点亮的（例如骑乘换乘），当 tick 收尾直接掐灭。
        if (overloadCooldown > 0 && client.player != null && client.player.isSprinting()) {
            client.player.setSprinting(false);
        }

        // \ 键：快速破拆方块黑名单界面。先检测手中物品再拦截——只有手持「怪力」魔法书时才打开，
        // 手里是别的物品/空手时这个键完全让给原版和别的模组，我们一个包都不发、一个界面都不开。
        // 服务端只回管理员列表（非管理员打开后会收到"仅管理员可修改"的提示）。
        // 同一按键再加一路：手持「液体操控」魔法书时，\ 打开「可召唤生物配置面板」（落笔成画的召唤池）。
        // 用户要求这个面板只有管理员能打开：客户端先只发请求，服务端验完身份（OP≥2 或创造）
        // 才回发池子，收到回包的那一刻才真正开屏；非管理员只会收到一句提示。
        boolean backslashDown = GLFW.glfwGetKey(client.getWindow().getWindow(), GLFW.GLFW_KEY_BACKSLASH) == GLFW.GLFW_PRESS;
        if (backslashDown && !backslashWasDown && client.screen == null) {
            if (holdingPowerItem(client)) {
                ClientPlayNetworking.send(new BlacklistEditPayload(BlacklistEditPayload.ACTION_REQUEST, ""));
                client.setScreen(new BlockBlacklistScreen());
            } else if (holdingLiquidItem(client)) {
                summonPanelPending = true;
                ClientPlayNetworking.send(new SummonEditPayload(SummonEditPayload.ACTION_REQUEST, List.of(), List.of()));
            }
        }
        backslashWasDown = backslashDown;

        tickQuickMine(client);
    }

    /**
     * 释放魔法键的按下沿：先检测手中物品，再决定拦不拦、发哪条通道。
     *  - 手持我们六本魔法书：按轮盘当前选中的技能走"开关包"或"按住通道"；
     *  - 空手：保留全部空手可用的玩法（治愈 2/5 空手施法、踹门、茈蓄力、投掷/丟人提示），
     *    每条通道只在对应魔法此刻可用时才发包，服务端再做权威分流；
     *  - 拿着别的模组的物品：只有本来就需要主手物品的两个技能会发包——
     *    怪力 投掷/丟人（把手里的东西丢出去/抱起附近生物）与治愈 修复（修手里的耐久），
     *    其余情况这个键完全让给别的模组，我们一个包都不发、一个事件都不消费。
     */
    private static void handleCastKeyPress(Minecraft client) {
        ItemStack mainHand = client.player.getMainHandItem();
        if (mainHand.is(GeneratedMod.HEALING_ITEM)) {
            // 开关型（能力一/四）一发按下翻一次；持续型（二/三五）始终进入"按住施法"通道。
            // 不再因为本地 allowed 还没同步回来就把持续施法包吞掉：按下一定上报，服务端给准确原因。
            if (selected == 1 || selected == 4) {
                ClientPlayNetworking.send(new ToggleAbilityPayload(selected));
            } else {
                ClientPlayNetworking.send(new UseStatePayload(UseStatePayload.KEY_CAST, true));
                castPressSent = true;
            }
        } else if (mainHand.is(GeneratedMod.POWER_ITEM)) {
            // 同治愈：不可用时让服务端解释原因；能力二"破门而入"必须空手，持书按下只回一句用法提示
            if (powerSelected == 1 || !powerAllowed || powerSelected == 2) {
                ClientPlayNetworking.send(new ToggleAbilityPayload(powerSelected));
            } else if (powerSelected == 3 || powerSelected == 4) {
                sendButton5Press();
            }
        } else if (mainHand.is(GeneratedMod.APOCALYPSE_ITEM)) {
            // 灭世魔女两档占位能力（魔女因子/魔女杀手）：魔法键操作轮盘当前选中的档位，
            // 服务端现阶段只回一句"功能设计中"
            ClientPlayNetworking.send(new ToggleAbilityPayload(apoSelected));
        } else if (mainHand.is(GeneratedMod.OVERLOAD_ITEM)) {
            ClientPlayNetworking.send(new ToggleAbilityPayload(1));
        } else if (mainHand.is(GeneratedMod.PERCEPTION_ITEM)) {
            // 感知的两个能力各自独立开关，操作的是轮盘里当前选中的那一个
            ClientPlayNetworking.send(new ToggleAbilityPayload(PerceptionClientState.selected()));
        } else if (mainHand.is(GeneratedMod.VISION_ITEM)) {
            // 幻视三个能力不是开关，而是"点按即施放"：服务端按当前选中项做扫描/寻迹/回放
            ClientPlayNetworking.send(new ToggleAbilityPayload(VisionClientState.selected()));
        } else if (mainHand.is(GeneratedMod.GUARD_ITEM)) {
            // 看守四个能力都走开关通道：服务端按选中项分流（一/二开关，三/四限时启动或主动结束）
            ClientPlayNetworking.send(new ToggleAbilityPayload(GuardClientState.selected()));
        } else if (mainHand.is(GeneratedMod.FLOAT_ITEM)) {
            // 漂浮：魔法键操作轮盘当前选中的档位（一=漂浮开关，四=寻空蜡翼，五=回归大地；
            // 二/三尚未构思，服务端会原样回一句提示）
            ClientPlayNetworking.send(new ToggleAbilityPayload(FloatClientState.selected()));
        } else if (mainHand.is(GeneratedMod.LIQUID_ITEM)) {
            // 液体操控：魔法键操作轮盘当前选中的档位。一/三/四是开关、二是点按丢球，
            // 都走"点按即生效"的开关包；能力五"落笔成画"改成了蓄力型——
            // 按下进 Button5 按住通道（服务端起蓄），松手沿由下面的统一收尾补发 false。
            int liquidSelected = LiquidClientState.selected();
            if (liquidSelected == 5) {
                sendButton5Press();
            } else {
                ClientPlayNetworking.send(new ToggleAbilityPayload(liquidSelected));
            }
        } else if (mainHand.is(GeneratedMod.ADMIN_ITEM)) {
            // 管理员魔法一两档：茈＝进入蓄力通道；物资透＝开关（服务端再校验管理员身份）
            if (adminSelected == 2) {
                ClientPlayNetworking.send(new ToggleAbilityPayload(2));
            } else {
                sendButton5Press();
            }
        } else if (mainHand.is(GeneratedMod.ADMIN2_ITEM)) {
            // 管理员魔法二只有一档"血色天"：开关（服务端再校验管理员身份）
            ClientPlayNetworking.send(new ToggleAbilityPayload(1));
        } else if (mainHand.isEmpty()) {
            tryKickDoor(client);
            if (powerAllowed || adminAllowed) {
                sendButton5Press();
            }
            if (allowed) {
                ClientPlayNetworking.send(new UseStatePayload(UseStatePayload.KEY_CAST, true));
                castPressSent = true;
            }
        } else {
            // 副手药水 + 主手物品时，释放魔法键优先触发浇灌；魔法书本身仍由上面的分支优先处理。
            if (client.player.getOffhandItem().is(GeneratedMod.LABEL13_POTION)) {
                ClientPlayNetworking.send(new PotionPourPayload());
                return;
            }
            // 他模组的物品在手里：只在"这个技能需要主手物品"的场景发我们的包，其余完全放行
            if (powerAllowed && (powerSelected == 3 || powerSelected == 4)) {
                sendButton5Press();
            }
            if (allowed && selected == 3) {
                ClientPlayNetworking.send(new UseStatePayload(UseStatePayload.KEY_CAST, true));
                castPressSent = true;
            }
        }
    }

    private static void sendButton5Press() {
        ClientPlayNetworking.send(new Button5Payload(true));
        button5PressSent = true;
    }

    /** 破门而入按下沿：空手且准星正对着门/活板门才发（服务端还要复查距离与冷却）。 */
    private static void tryKickDoor(Minecraft client) {
        if (!canKickDoors() || !(client.hitResult instanceof BlockHitResult blockHit)
            || blockHit.getType() != HitResult.Type.BLOCK || client.level == null) return;
        var state = client.level.getBlockState(blockHit.getBlockPos());
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock) {
            ClientPlayNetworking.send(new KickDoorPayload(blockHit.getBlockPos()));
        }
    }

    /** 快速破拆：按住左键盯着"黑名单之外"的方块时把坐标发给服务端计时。 */
    /** 本地记录的"我在蓄力投掷"状态（服务端 ThrowPosePayload 与主手标记双路兜底）。 */
    private static boolean throwPoseActive;
    /** 当前"使用物品"状态是不是我们自己为了蓄力姿态而开启的——只有是才允许收尾。 */
    private static boolean throwPoseOwnUse;

    /**
     * 蓄力的"原版三叉戟外观"（自己屏幕上）：
     * 1) 服务端受理蓄力后先发 ThrowPosePayload(start)——客户端收到即给主手物品
     *    本地挂上 hiromagic:throw_charge 标记（背包同步到达前的抢跑，零延迟起势）；
     * 2) 物品一旦带标记，本地就进入原版"使用物品"状态——拿出手、逐渐后拉、
     *    20 tick 拉满停住（和三叉戟/弓完全同一套 vanilla 变换）；
     * 3) 停势信号或标记消失时收尾——但只收尾"我们自己开启的那次使用"。
     *    旧版这里对任何 isUsingItem 都 clearActiveItem，等于把玩家吃东西、拉弓
     *    的使用状态每 tick 掐一下，"连吃东西都变得很奇怪"的根子就在这。
     * 别的玩家看你的架势走原版装备 + 使用状态数据流同步，不用这里管。
     */
    private static void tickThrowChargePose(Minecraft client) {
        if (client.player == null) {
            throwPoseActive = false;
            throwPoseOwnUse = false;
            return;
        }
        boolean marker = throwPoseActive
            || client.player.getMainHandItem().has(GeneratedMod.THROW_CHARGE);
        if (marker) {
            throwPoseOwnUse = true;
            // 自愈式重试：万一某一 tick 使用状态被原版逻辑（如切换副手）打断，下一 tick 立刻补上
            if (!client.player.isUsingItem() && !client.player.getMainHandItem().isEmpty()) {
                client.player.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
        } else if (throwPoseOwnUse) {
            if (client.player.isUsingItem()) {
                client.player.stopUsingItem();
            }
            throwPoseOwnUse = false;
        }
    }

    /** ThrowPosePayload 入口：服务端权威的"开始/结束蓄力姿态"信号。 */
    private static void applyThrowPose(Minecraft client, boolean start) {
        throwPoseActive = start;
        if (client.player == null) return;
        ItemStack stack = client.player.getMainHandItem();
        if (stack.isEmpty()) return;
        // 本地先挂/摘标记：标记在，ItemStack 的 use action 才会被 mixin 变成 SPEAR（拉长蓄力外观）
        if (start) stack.set(GeneratedMod.THROW_CHARGE, Boolean.TRUE);
        else stack.remove(GeneratedMod.THROW_CHARGE);
    }

    private static void tickQuickMine(Minecraft client) {
        BlockPos target = null;
        // 被动只认 Power 标签（powerAllowed 由服务端按"有标签且未被沉默"同步）：
        // 手里拿什么都一样触发——这是用户要求的"有 tag 就启动"。
        // 创造模式例外：原版本来就能秒破一切，这条通道再跑只会造成"黑名单没生效"的错觉。
        // 旁观模式例外（本条 bug 修复）：不发包，服务端 canUse 还有一道权威拦截。
        // 注意本地旁观判断必须走 client.interactionManager——玩家实体上的 isSpectator() 在客户端
        // 读的是玩家列表项，那个字段从没人刷新，永远为 false（自查时踩到的坑）。
        if (client.screen == null && powerAllowed && client.player != null
            && client.level != null && !client.player.getAbilities().instabuild
            && client.gameMode.getPlayerMode() != GameType.SPECTATOR) {
            boolean mining = client.getWindow() != null
                && GLFW.glfwGetMouseButton(client.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
            if (mining) {
                BlockPos hit = client.hitResult != null
                    && client.hitResult.getType() == HitResult.Type.BLOCK
                    && client.hitResult instanceof BlockHitResult blockHit
                    ? blockHit.getBlockPos() : null;
                if (hit != null) {
                    var state = client.level.getBlockState(hit);
                    String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                    // 黑名单语义：名单外的方块才是可拆目标；原版就拆不动的方块（硬度为负，
                    // 如基岩/屏障）自动排除，连包都不用发——服务端还有一道同样的复查。
                    if (!BLACKLIST_SET.contains(id) && state.getDestroySpeed(client.level, hit) >= 0) target = hit;
                } else if (quickMineSent != null) {
                    // 准星短暂飘到空中/生物身上：不许打断这次破拆，继续锁定原来的方块
                    target = quickMineSent;
                }
            }
        }
        if (target != null) {
            if (!target.equals(quickMineSent)) {
                quickMineSent = target.immutable();
                ClientPlayNetworking.send(new QuickMinePayload(true, quickMineSent));
            }
        } else if (quickMineSent != null) {
            quickMineSent = null;
            ClientPlayNetworking.send(new QuickMinePayload(false, BlockPos.ZERO));
        }
    }

    /** 混把关：过载冷却中，键盘输入里不许出现疾跑标志（见 KeyboardInputSprintLockMixin）。 */
    public static boolean isSprintLocked() {
        return overloadCooldown > 0;
    }

    /** 正在被快速破拆接管裂纹的方块（混把关）：此时自己屏幕上的裂纹只认服务端的档位。 */
    public static boolean isQuickMineOverlayTarget(BlockPos pos) {
        return quickMineSent != null && quickMineSent.equals(pos) && powerAllowed;
    }

    // ---------------------------------------------------------------- 轮盘与选择

    /** 轮盘此刻还能不能开（手持对应魔法书且该魔法可用），供 AbilityWheelScreen.tick 把关。 */
    static boolean canOpenWheel(int mode) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return false;
        // 旁观者中央闸（本 bug 修复）：已经开着的轮盘，切进旁观也当场合上
        if (client.gameMode != null
            && client.gameMode.getPlayerMode() == GameType.SPECTATOR) return false;
        return switch (mode) {
            case AbilityWheelScreen.MODE_POWER -> holdingPowerItem(client) && powerAllowed;
            case AbilityWheelScreen.MODE_APOCALYPSE -> holdingApocalypseItem(client) && apoAllowed;
            case AbilityWheelScreen.MODE_OVERLOAD -> holdingOverloadItem(client) && overloadAllowed;
            case AbilityWheelScreen.MODE_PERCEPTION -> holdingPerceptionItem(client) && PerceptionClientState.isAllowed();
            case AbilityWheelScreen.MODE_VISION -> holdingVisionItem(client) && VisionClientState.isAllowed();
            case AbilityWheelScreen.MODE_GUARD -> holdingGuardItem(client) && GuardClientState.isAllowed();
            case AbilityWheelScreen.MODE_FLOAT -> holdingFloatItem(client) && FloatClientState.isAllowed();
            case AbilityWheelScreen.MODE_LIQUID -> holdingLiquidItem(client) && LiquidClientState.isAllowed();
            case AbilityWheelScreen.MODE_ADMIN -> holdingAdminItem(client) && adminAllowed;
            case AbilityWheelScreen.MODE_ADMIN2 -> holdingAdmin2Item(client) && admin2Allowed;
            default -> holdingHealingItem(client) && allowed;
        };
    }

    /** 能力二可用：轮到怪力轮盘、选中破门而入、空手。 */
    private static boolean canKickDoors() {
        Minecraft client = Minecraft.getInstance();
        return client.player != null && powerAllowed && powerSelected == 2 && client.player.getMainHandItem().isEmpty();
    }

    /** 轮盘界面收尾用：轮盘键（玩家在控制界面可改，默认 V）此刻是否还按着。 */
    static boolean isWheelKeyPressed() {
        return HiromagicKeyBindings.wheelHeld(Minecraft.getInstance());
    }

    static void selectAbility(int ability) {
        if (ability < 1 || ability > 5) return;
        Minecraft client = Minecraft.getInstance();
        if (!isAbilityUnlocked(ability)) {
            showLockedFeedback(client);
            return;
        }
        selected = ability;
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected", Component.literal(ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.1F));
    }

    static void selectPowerAbility(int ability) {
        if (ability < 1 || ability > 4) return;
        Minecraft client = Minecraft.getInstance();
        if (!isPowerAbilityUnlocked(ability)) {
            showPowerLockedFeedback(client);
            return;
        }
        powerSelected = ability;
        // 服务端按手持物品路由到怪力选择
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected", Component.literal(POWER_ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 0.75F));
    }

    /** 灭世魔女现在有两档占位能力（魔女因子/魔女杀手），轮到就是它。 */
    static void selectApocalypseAbility(int ability) {
        if (ability < 1 || ability > 2) return;
        Minecraft client = Minecraft.getInstance();
        // 本地先认下这次选择：紧接着的开关包按它分流，不等服务端回包（回包会再校正）
        apoSelected = ability;
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(APO_ABILITY_NAMES[ability] + "（功能设计中）")), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F,
            ability == 2 ? 1.0F : 0.6F));
    }

    /** 管理员魔法二只有一个技能"血色天"，轮到就是它。 */
    static void selectAdmin2Ability(int ability) {
        if (ability != 1) return;
        Minecraft client = Minecraft.getInstance();
        ClientPlayNetworking.send(new HealPayload(1));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(ADMIN2_ABILITY_NAMES[1])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 0.5F));
    }

    /** 过载目前只有一个技能"超加速"，轮到就是它。 */
    static void selectOverloadAbility(int ability) {
        if (ability != 1) return;
        Minecraft client = Minecraft.getInstance();
        ClientPlayNetworking.send(new HealPayload(1));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected", Component.literal(OVERLOAD_ABILITY_NAME)), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.6F));
    }

    /** 感知的两个能力：轮到就是它（选择只改"开关键作用在哪个能力"，不直接开关）。 */
    static void selectPerceptionAbility(int ability) {
        if (ability < 1 || ability > 2) return;
        Minecraft client = Minecraft.getInstance();
        if (!PerceptionClientState.isUnlocked(ability)) {
            showLockedFeedback(client, AbilityWheelScreen.MODE_PERCEPTION);
            return;
        }
        // 本地先认下这次选择：紧接着的开关包用本地值，不等服务端回包（回包会再校正）
        PerceptionClientState.localSelect(ability);
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(PERCEPTION_ABILITY_NAMES[ability] + "（"
                    + PerceptionClientState.rangeLabel(ability) + " · "
                    + PerceptionClientState.costLabel(ability) + "）")), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.3F));
    }

    /** 幻视三档能力：轮盘选择只改变释放魔法键的目标，不直接施放。 */
    static void selectVisionAbility(int ability) {
        if (ability < 1 || ability > 3) return;
        Minecraft client = Minecraft.getInstance();
        VisionClientState.localSelect(ability);
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(VISION_ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.25F));
    }

    /** 看守四档能力：轮盘选择只改变释放魔法键的目标，不直接施放/开关。 */
    static void selectGuardAbility(int ability) {
        if (ability < 1 || ability > 4) return;
        Minecraft client = Minecraft.getInstance();
        GuardClientState.localSelect(ability);
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(GUARD_ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.05F));
    }

    /** 漂浮轮盘五档：一"漂浮"常开，二/三尚未构思，四"寻空蜡翼"与五"回归大地"仅限 MonvhuaFull。 */
    static boolean isFloatAbilityUnlocked(int ability) {
        return FloatClientState.isUnlocked(ability);
    }

    /** 漂轮到当前档位：选择只决定"魔法键作用在哪一档"，不直接开关。 */
    static void selectFloatAbility(int ability) {
        if (ability < 1 || ability > 5) return;
        Minecraft client = Minecraft.getInstance();
        if (!isFloatAbilityUnlocked(ability)) {
            showLockedFeedback(client, AbilityWheelScreen.MODE_FLOAT, ability);
            return;
        }
        // 本地先认下这次选择：紧接着的魔法键按它分流，不等服务端回包（回包会再校正）
        FloatClientState.localSelect(ability);
        ClientPlayNetworking.send(new HealPayload(ability));
        // 与其他魔法一致：只报一句"已选择：档位名"，括号里的消耗/表演说明按用户要求不再显示
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(FLOAT_ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.55F));
    }

    /** 液体操控轮盘五档：一/二常开，三 monvhua≥10、四 ≥45、五 ≥60（服务端算好下发）。 */
    static boolean isLiquidAbilityUnlocked(int ability) {
        return LiquidClientState.isUnlocked(ability);
    }

    /** 液轮到当前档位：选择只决定"魔法键作用在哪一档"，不直接施放。 */
    static void selectLiquidAbility(int ability) {
        if (ability < 1 || ability > 5) return;
        Minecraft client = Minecraft.getInstance();
        if (!isLiquidAbilityUnlocked(ability)) {
            showLockedFeedback(client, AbilityWheelScreen.MODE_LIQUID);
            return;
        }
        // 本地先认下这次选择：紧接着的魔法键按它分流，不等服务端回包（回包会再校正）
        LiquidClientState.localSelect(ability);
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(LIQUID_ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 1.35F));
    }

    /** 管理员魔法一的档位：1 茈 / 2 物资透，轮到就是它（茈同时把释放魔法键上下文交给服务端切过来）。 */
    static void selectAdminAbility(int ability) {
        if (ability < 1 || ability > 2) return;
        Minecraft client = Minecraft.getInstance();
        // 本地先认下这次选择：紧接着的开关包用本地值，不等服务端回包（回包会再校正）
        adminSelected = ability;
        ClientPlayNetworking.send(new HealPayload(ability));
        if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.hiromagic.selected",
                Component.literal(ADMIN_ABILITY_NAMES[ability])), true);
        }
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F,
            ability == 2 ? 1.2F : 0.9F));
    }

    /** 物资透对管理员默认解锁：管理员轮盘只在有权限时才打得开，槽位自然常亮。 */
    static boolean isAdminAbilityUnlocked(int ability) {
        return ability == 1 || ability == 2;
    }

    /** 轮盘/HUD 的"正在运行"光晕：茈=蓄力中；物资透=透视开启中。 */
    static boolean isAdminAbilityActive(int ability) {
        if (ability == 1) return adminCharging;
        return ability == 2 && adminEspOn;
    }

    static boolean isAdminCharging() {
        return adminCharging;
    }

    static boolean isAdminEspOn() {
        return adminEspOn;
    }

    static int adminSelected() {
        return adminSelected;
    }

    /** 灭世轮盘当前选中的档位（1 魔女因子 / 2 魔女杀手），轮盘中心提示用。 */
    static int apoSelected() {
        return apoSelected;
    }

    /** 分数够不够这一档（服务端算好后下发）。 */
    static boolean isPerceptionUnlocked(int ability) {
        return PerceptionClientState.isUnlocked(ability);
    }

    /** 过载的技能一默认解锁（有 Overload 标签就能用）。 */
    static boolean isOverloadUnlocked(int ability) {
        return ability == 1;
    }

    static boolean isOverloadActive(int ability) {
        return ability == 1 && overloadActive;
    }

    static boolean isAbilityUnlocked(int ability) {
        return ability >= 1 && ability <= 5 && (unlockedMask & (1 << ability)) != 0;
    }

    static boolean isPowerAbilityUnlocked(int ability) {
        return ability >= 1 && ability <= 5 && (powerUnlockedMask & (1 << ability)) != 0;
    }

    /** 能力一/四这类开关技能此刻是否处于开启状态。 */
    static boolean isAbilityActive(int ability) {
        return ability >= 1 && ability <= 5 && (activeMask & (1 << ability)) != 0;
    }

    static boolean isPowerAbilityActive(int ability) {
        return ability >= 1 && ability <= 5 && (powerActiveMask & (1 << ability)) != 0;
    }

    /** 灭世魔女的两档占位能力默认解锁（有 GrandWitch 标签就能选中）。 */
    static boolean isApocalypseUnlocked(int ability) {
        return ability == 1 || ability == 2;
    }

    /** 灭世两档都在设计中，没有"正在运行"的光晕。 */
    static boolean isApocalypseActive(int ability) {
        return false;
    }

    /** 管理员魔法二"血色天"此刻是否开启（轮盘光晕/HUD 亮色用）。 */
    static boolean isAdmin2Active(int ability) {
        return ability == 1 && admin2Active;
    }

    /** 血色天开/关共用冷却剩余秒数（轮盘中心提示用）。 */
    static int admin2CooldownSeconds() {
        return admin2Cooldown;
    }

    static void showLockedFeedback(Minecraft client) {
        if (client.player == null) return;
        client.player.displayClientMessage(Component.translatable("message.hiromagic.locked"), true);
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.45F, 0.6F));
    }

    /** AbilityWheelScreen 用的统一入口（灭世魔女轮盘没有锁定概念，走同一句提示也无妨）。 */
    static void showLockedFeedback(Minecraft client, int mode) {
        showLockedFeedback(client);
    }

    /** 带档位的锁定提示：漂浮轮盘要区分"二/三尚未构思"与"四/五缺 MonvhuaFull"。 */
    static void showLockedFeedback(Minecraft client, int mode, int ability) {
        if (mode == AbilityWheelScreen.MODE_FLOAT && client.player != null) {
            if (ability == 2 || ability == 3) {
                client.player.displayClientMessage(Component.literal("能力二、能力三尚未构思，敬请期待"), true);
            } else {
                client.player.displayClientMessage(Component.literal("这一档需要 MonvhuaFull 标签（创造视为拥有）"), true);
            }
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.45F, 0.6F));
            return;
        }
        showLockedFeedback(client, mode);
    }

    static void showPowerLockedFeedback(Minecraft client) {
        showLockedFeedback(client);
    }

    static List<String> blacklist() {
        return BLACKLIST;
    }

    /** 召唤池配置面板用：服务端下发的当前条目（ID 与权重按下标一一对应）。 */
    static List<String> summonIds() {
        return SUMMON_IDS;
    }

    static List<Integer> summonWeights() {
        return SUMMON_WEIGHTS;
    }

    /**
     * 整表保存召唤池：先就地更新本地副本让界面立刻跟上（概率条要实时动），
     * 服务端校验后会回发权威副本纠正非法值。
     */
    static void saveSummonPool(List<String> ids, List<Integer> weights) {
        int n = Math.min(ids.size(), weights.size());
        SUMMON_IDS.clear();
        SUMMON_WEIGHTS.clear();
        for (int i = 0; i < n; i++) {
            SUMMON_IDS.add(ids.get(i));
            SUMMON_WEIGHTS.add(weights.get(i));
        }
        ClientPlayNetworking.send(new SummonEditPayload(SummonEditPayload.ACTION_SAVE,
            new ArrayList<>(SUMMON_IDS), new ArrayList<>(SUMMON_WEIGHTS)));
    }

    /** 黑名单界面/搜索列表用：这个方块 ID 是否已在名单里。 */
    static boolean isBlacklisted(String blockId) {
        return BLACKLIST_SET.contains(blockId);
    }

    /** 状态条文本；超过 6 秒返回 null 表示不再显示。 */
    static Component blacklistStatus() {
        return System.currentTimeMillis() < blacklistStatusUntil ? blacklistStatus : null;
    }

    static int blacklistStatusColor() {
        return blacklistStatusColor;
    }

    /** 方块 ID → 客户端本地化的显示名（"橡木门"这种）；查不到就原样显示 ID。 */
    static String blockDisplayName(String blockId) {
        ResourceLocation id = ResourceLocation.tryParse(blockId);
        if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
            ItemStack stack = new ItemStack(BuiltInRegistries.BLOCK.getValue(id).asItem());
            if (!stack.isEmpty()) return stack.getHoverName().getString();
        }
        return blockId.isEmpty() ? "" : blockId;
    }

    private static void applyBlacklistResult(BlacklistResultPayload payload) {
        String name = blockDisplayName(payload.blockId());
        Component text;
        int color;
        switch (payload.kind()) {
            case BlacklistResultPayload.KIND_ADDED -> {
                text = Component.literal("已加入黑名单：" + name);
                color = 0xFF9BFFB8;
            }
            case BlacklistResultPayload.KIND_REMOVED -> {
                text = Component.literal("已移出黑名单：" + name);
                color = 0xFFFFE0A8;
            }
            case BlacklistResultPayload.KIND_ALREADY -> {
                text = Component.literal(name + " 已经在黑名单里");
                color = 0xFFFFD0D0;
            }
            case BlacklistResultPayload.KIND_FULL -> {
                text = Component.literal("黑名单已满（上限 64），先移除一些再加");
                color = 0xFFFFA3A3;
            }
            case BlacklistResultPayload.KIND_INVALID -> {
                text = Component.literal("方块不存在：" + payload.blockId() + "（检查 ID 拼写）");
                color = 0xFFFFA3A3;
            }
            case BlacklistResultPayload.KIND_NO_PERMISSION -> {
                text = Component.literal("只有管理员可以修改快速破拆黑名单");
                color = 0xFFFFA3A3;
            }
            default -> {
                return;
            }
        }
        blacklistStatus = text;
        blacklistStatusColor = color;
        blacklistStatusUntil = System.currentTimeMillis() + 6000;
    }

    static void requestBlacklistAdd(String blockId) {
        ClientPlayNetworking.send(new BlacklistEditPayload(BlacklistEditPayload.ACTION_ADD, blockId));
    }

    static void requestBlacklistRemove(String blockId) {
        ClientPlayNetworking.send(new BlacklistEditPayload(BlacklistEditPayload.ACTION_REMOVE, blockId));
    }

    static void onWheelClosed() {
        wheelScreenOpen = false;
    }

    /** ESC 取消时调用：等轮盘键松开之前不要重新打开轮盘。 */
    static void cancelWheel() {
        wheelScreenOpen = false;
        wheelCancelLatch = true;
    }

    private static void openWheel(Minecraft client, int mode) {
        if (wheelScreenOpen) return;
        wheelScreenOpen = true;
        client.setScreen(new AbilityWheelScreen(mode));
    }

    private static boolean holdingHealingItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.HEALING_ITEM);
    }

    private static boolean holdingPowerItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.POWER_ITEM);
    }

    private static boolean holdingApocalypseItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.APOCALYPSE_ITEM);
    }

    private static boolean holdingOverloadItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.OVERLOAD_ITEM);
    }

    private static boolean holdingPerceptionItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.PERCEPTION_ITEM);
    }

    private static boolean holdingVisionItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.VISION_ITEM);
    }

    private static boolean holdingGuardItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.GUARD_ITEM);
    }

    private static boolean holdingFloatItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.FLOAT_ITEM);
    }

    private static boolean holdingLiquidItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.LIQUID_ITEM);
    }

    private static boolean holdingAdminItem(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.ADMIN_ITEM);
    }

    private static boolean holdingAdmin2Item(Minecraft client) {
        return client.player != null && client.player.getMainHandItem().is(GeneratedMod.ADMIN2_ITEM);
    }

    private static void showBlockedFeedback(Minecraft client, int mode) {
        if (client.player == null) return;
        String key = switch (mode) {
            case AbilityWheelScreen.MODE_POWER -> switch (powerReason) {
                case REASON_SILENCED -> "message.hiromagic.power.silenced";
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.power.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_APOCALYPSE -> switch (apoReason) {
                case REASON_SILENCED -> "message.hiromagic.apo.silenced";
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.apo.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_OVERLOAD -> switch (overloadReason) {
                case REASON_SILENCED -> "message.hiromagic.overload.silenced";
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.overload.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_PERCEPTION -> switch (PerceptionClientState.reason()) {
                case REASON_SILENCED -> "message.hiromagic.perception.silenced";
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.perception.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_VISION -> switch (VisionClientState.reason()) {
                case REASON_SILENCED -> "message.hiromagic.vision.silenced";
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.vision.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_GUARD -> switch (GuardClientState.reason()) {
                // 看守不怕沉默：只有缺 guard 标签与旁观这一种拦法
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.guard.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_FLOAT -> switch (FloatClientState.reason()) {
                // 沉默要静默：不弹提示，只默默拦下；缺标签与旁观仍然正常提醒
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.float.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_LIQUID -> switch (LiquidClientState.reason()) {
                // 液体操控与漂浮一致：沉默静默拦下，缺标签与旁观才提示
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.liquid.need_tag";
                default -> "";
            };
            case AbilityWheelScreen.MODE_ADMIN -> switch (adminReason) {
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.admin.no_permission";
                default -> "";
            };
            case AbilityWheelScreen.MODE_ADMIN2 -> switch (admin2Reason) {
                // 管理员魔法二与魔法一同款闸门：不是管理员 / 旁观者
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.admin2.no_permission";
                default -> "";
            };
            default -> switch (blockReason) {
                case REASON_SILENCED -> "message.hiromagic.silenced";
                case REASON_SPECTATOR -> "message.hiromagic.spectator";
                case REASON_NO_TAG -> "message.hiromagic.need_tag";
                default -> "";
            };
        };
        if (key.isEmpty()) return;
        client.player.displayClientMessage(Component.translatable(key), true);
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.45F, 0.6F));
    }

    private static void renderHud(GuiGraphics drawContext, Minecraft client) {
        if (client.player == null) return;
        // 注意：左下角的能量条族（感知/漂浮/液体充能）不在这里画——
        // 它们已挪到聊天框图层之下，入口在 renderEnergyBarsBelowChat（由 InGameHudEnergyBarMixin 调用）。
        renderHealHud(drawContext, client);
        renderPowerHud(drawContext, client);
        renderApocalypseHud(drawContext, client);
        renderOverloadHud(drawContext, client);
        renderPerceptionHud(drawContext, client);
        renderVisionHud(drawContext, client);
        renderGuardHud(drawContext, client);
        renderFloatHud(drawContext, client);
        renderLiquidHud(drawContext, client);
        renderAdminHud(drawContext, client);
        renderAdmin2Hud(drawContext, client);
        renderQuickMineHud(drawContext, client);
    }

    /** 聊天下层能量条绘制故障只记录一次，不影响其他界面元素和魔法按键。 */
    private static boolean energyBarErrorLogged;

    /**
     * 能量条族的正式绘制入口（聊天框下层）：由 InGameHudEnergyBarMixin 注入在原版
     * renderChat 开头——原版画聊天前会 createNewRootLayer() 单开图层，后开的整层压在先开的上面，
     * 而旧的 HudRenderCallback 注入在 InGameHud.render 的 TAIL（聊天图层之后），能量条才会挡住聊天。
     * 显示条件与原先逐个 HUD 里的完全一致，只是提交的时机/图层变了。
     */
    public static void renderEnergyBarsBelowChat(GuiGraphics drawContext) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        try {
            renderPerceptionEnergyBar(drawContext, client);
            renderFloatEnergyBar(drawContext, client);
            renderLiquidChargeBars(drawContext, client);
        } catch (Throwable t) {
            if (!energyBarErrorLogged) {
                energyBarErrorLogged = true;
                LOGGER.error("hiromagic 能量条（聊天下层）绘制异常，已跳过本次绘制，其他界面功能不受影响。", t);
            }
        }
    }

    /** 感知能量条：手持魔法书或有能力开着才显示（与原感知 HUD 同一门槛）。 */
    private static void renderPerceptionEnergyBar(GuiGraphics drawContext, Minecraft client) {
        boolean running = PerceptionClientState.hasAnyActive();
        if (!holdingPerceptionItem(client) && !running) return;
        if (!PerceptionClientState.isAllowed() && !running) return;
        PerceptionClientState.renderEnergyBar(drawContext, client);
    }

    /** 漂浮能量条：手持魔法书或任一漂浮能力开着才显示（与原漂浮 HUD 同一门槛）。 */
    private static void renderFloatEnergyBar(GuiGraphics drawContext, Minecraft client) {
        boolean running = FloatClientState.isActive() || FloatClientState.isAscendActive()
            || FloatClientState.isDescendActive();
        if (!holdingFloatItem(client) && !running) return;
        if (!FloatClientState.isAllowed() && !running) return;
        FloatClientState.renderEnergyBar(drawContext, client);
    }

    /** 液体操控水/血双充能条：手持魔法书或有开关能力运行/蓄力中才显示（与原液体 HUD 同一门槛）。 */
    private static void renderLiquidChargeBars(GuiGraphics drawContext, Minecraft client) {
        boolean running = LiquidClientState.isActive(1) || LiquidClientState.isActive(3)
            || LiquidClientState.isActive(4) || LiquidClientState.isPaintCharging();
        if (!holdingLiquidItem(client) && !running) return;
        if (!LiquidClientState.isAllowed() && !running) return;
        LiquidClientState.renderChargeBars(drawContext, client);
    }

    /**
     * 被动快速破拆的 HUD 提示：正在拆计时器接管的方块时，准星下方显示"暴力拆卸中"。
     * 按用户要求只有文字提示，不放任何粒子特效。
     */
    private static void renderQuickMineHud(GuiGraphics drawContext, Minecraft client) {
        if (quickMineSent == null || !powerAllowed) return;
        int x = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() / 2 + 26;
        // 轻微呼吸感：在暗红与亮橙红之间缓慢往复调亮度（不动 alpha，各版本文本 alpha 处理不一），纯文字，没有任何粒子
        float pulse = 0.5F + 0.5F * Mth.sin(client.player.tickCount * 0.25F);
        int r = 0x8A + (int) (0x75 * pulse);
        int g = 0x24 + (int) (0x36 * pulse);
        int b = 0x16 + (int) (0x26 * pulse);
        int color = 0xFF000000 | (r << 16) | (g << 8) | b;
        drawContext.drawCenteredString(client.font, Component.literal("暴力拆卸中"), x, y, color);
    }

    private static void renderHealHud(GuiGraphics drawContext, Minecraft client) {
        if (!allowed && activeMask == 0) return;
        if (!holdingHealingItem(client) && activeMask == 0) return;
        int x = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = x - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        String name = selected >= 1 && selected <= ABILITY_NAMES.length - 1 ? ABILITY_NAMES[selected] : "";
        // 一/四看服务端同步回来的真实开关状态；二三五默认启用、按住释放魔法键就生效，常亮。
        boolean on = isAbilityActive(selected) || (allowed && (selected == 2 || selected == 3 || selected == 5));

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x881B3A25 : 0x88101914);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFF71E59B : 0xFF486B55);
        drawContext.drawCenteredString(client.font, Component.literal(name), x, top + 6, on ? 0xFFD8FFE1 : 0xFFE5F7E8);
        drawContext.drawCenteredString(client.font, Component.literal(String.valueOf(selected)), x, top + 19, on ? 0xFFA8FFC0 : 0xFF9BB8A4);
        // 按用户要求：不在图标上常驻显示"xx已开启"。开着哪些技能只靠图标本身的亮色和轮盘上的光晕体现。
    }

    private static void renderPowerHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingPowerItem(client);
        if (!holding && powerActiveMask == 0) return;
        if (!powerAllowed && powerActiveMask == 0) return;
        // 与治愈技能图标同一位置（屏幕中下方），不做横向移位
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        String name = powerSelected >= 1 && powerSelected <= POWER_ABILITY_NAMES.length - 1 ? POWER_ABILITY_NAMES[powerSelected] : "";
        // 能力一是开关；二三四选中即生效。被沉默时整体压暗。
        boolean on = powerAllowed && (isPowerAbilityActive(powerSelected) || powerSelected >= 2);

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x882A1B3A : 0x88171020);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFFC39BFF : 0xFF5C4877);
        drawContext.drawCenteredString(client.font, Component.literal(name), centerX, top + (name.length() > 3 ? 2 : 6), on ? 0xFFF0E5FF : 0xFFD8CCE8);
        drawContext.drawCenteredString(client.font, Component.literal(String.valueOf(powerSelected)), centerX, top + 19, on ? 0xFFD8B8FF : 0xFFA394BC);

        // 丢人（能力四）冷却倒计时：图标下方直接显示剩余秒数
        if (powerGrabCooldown > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("丟人冷却 " + powerGrabCooldown + "s"), centerX, top + ICON_SIZE + 3, 0xFFFFB3B3);
        }
    }

    /** 灭世魔女 HUD（血红系）：手持魔法书才显示；两档占位能力不会亮起，图标下方提示"功能设计中"。 */
    private static void renderApocalypseHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingApocalypseItem(client);
        if (!holding) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        boolean allowed = apoAllowed;
        String abilityName = apoSelected >= 1 && apoSelected <= 2 ? APO_ABILITY_NAMES[apoSelected] : "";

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, 0x881F1010);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, allowed ? 0xFF9B6A6A : 0xFF775C5C);
        drawContext.drawCenteredString(client.font, Component.literal("灭世魔女"), centerX, top + 6, 0xFFE8CCD0);
        drawContext.drawCenteredString(client.font, Component.literal(abilityName), centerX, top + 19, 0xFFCC9B9B);
        drawContext.drawCenteredString(client.font, Component.literal("功能设计中，敬请期待"),
            centerX, top + ICON_SIZE + 3, 0xFFD8A8A8);
    }

    /** 过载 HUD：手持魔法书或超加速开启中才显示，与其他魔法图标同位置。 */
    private static void renderOverloadHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingOverloadItem(client);
        if (!holding && !overloadActive) return;
        if (!overloadAllowed && !overloadActive) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        // 开启中亮、反噬阶段整块压红闪动，未开启暗
        boolean on = overloadAllowed && overloadActive;
        float pulse = 0.5F + 0.5F * Mth.sin(client.player.tickCount * 0.6F);
        int red = overloadBacklash ? 0x3A + (int) (0x20 * pulse) : 0x3A;
        int green = overloadBacklash ? 0x14 : 0x2A;
        int background = on ? (0x88 << 24) | (red << 16) | (green << 8) | 0x14 : 0x881F1710;
        int border = on ? (overloadBacklash ? 0xFFFF8A8A : 0xFFFFC39B) : 0xFF77665C;
        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, background);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, border);
        drawContext.drawCenteredString(client.font, Component.literal("过载"), centerX, top + 6,
            on ? 0xFFFFF0E0 : 0xFFE8D6CC);
        drawContext.drawCenteredString(client.font, Component.literal("超加速"), centerX, top + 19,
            on ? 0xFFFFD8B8 : 0xFFBCA494);

        // 冷却倒计时：其他魔法同风格，图标下方直接显示剩余秒数
        if (overloadCooldown > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("过载冷却 " + overloadCooldown + "s（无法疾跑）"), centerX, top + ICON_SIZE + 3, 0xFFFFB3B3);
        } else if (overloadBacklash) {
            drawContext.drawCenteredString(client.font,
                Component.literal("过载反噬中！"), centerX, top + ICON_SIZE + 3, 0xFFFF5A5A);
        }
    }

    /** 感知 HUD：手持魔法书或有能力开着才显示；左下角能量条改在聊天框下层绘制。 */
    private static void renderPerceptionHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingPerceptionItem(client);
        boolean running = PerceptionClientState.hasAnyActive();
        if (!holding && !running) return;
        if (!PerceptionClientState.isAllowed() && !running) return;

        // 技能图标：与其他魔法同一位置（屏幕中下方）
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        int selectedAbility = PerceptionClientState.selected();
        String name = selectedAbility >= 1 && selectedAbility <= 2 ? PERCEPTION_ABILITY_NAMES[selectedAbility] : "";
        boolean on = PerceptionClientState.isActive(selectedAbility);

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x8814303A : 0x88101A20);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFF5CC8FF : 0xFF487077);
        drawContext.drawCenteredString(client.font, Component.literal("感知"), centerX, top + 6,
            on ? 0xFFE0F5FF : 0xFFCCE4EA);
        drawContext.drawCenteredString(client.font, Component.literal(name), centerX, top + 19,
            on ? 0xFF9BE5FF : 0xFF94BCC4);
        // 耗尽警示文字按用户要求撤掉：能量条整条转灰就是耗尽，不用再写字
        // 能量条本体已挪到聊天框图层之下（见 renderPerceptionEnergyBar）
    }

    /** 幻视 HUD（黑灰系）：手持魔法书、冷却中或寻迹结果展示中才显示，与其他魔法图标同位置。 */
    private static void renderVisionHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingVisionItem(client);
        boolean pending = VisionClientState.hasPendingState();
        if (!holding && !pending) return;
        if (!VisionClientState.isAllowed() && !pending) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        int selectedAbility = VisionClientState.selected();
        String name = selectedAbility >= 1 && selectedAbility <= 3 ? VISION_ABILITY_NAMES[selectedAbility] : "";
        // 幻视正在显示时点亮；结束后才会出现冷却倒计时。
        boolean on = VisionClientState.isAllowed()
            && (VisionClientState.active1Seconds() > 0 || VisionClientState.active2Seconds() > 0
                || VisionClientState.active3Seconds() > 0
                || VisionClientState.cd1Seconds() > 0 || VisionClientState.cd2Seconds() > 0
                || VisionClientState.cd3Seconds() > 0
                || VisionClientState.trackLeftSeconds() > 0 || VisionClientState.hasPendingState());

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x88303030 : 0x88161616);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFFC8C8C8 : 0xFF5C5C5C);
        drawContext.drawCenteredString(client.font, Component.literal("幻视"), centerX, top + 6,
            on ? 0xFFF2F2F2 : 0xFFBFBFBF);
        drawContext.drawCenteredString(client.font, Component.literal(name), centerX, top + 19,
            on ? 0xFFDCDCDC : 0xFF9A9A9A);

        // 提示文字一律画在图标"上方"：图标本身已经贴着快捷栏，再往下就压进快捷栏里了
        if (selectedAbility == 1 && VisionClientState.active1Seconds() > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("遗痕显示中 " + VisionClientState.active1Seconds() + "s"), centerX, top - 12, 0xFFE8E8E8);
        } else if (selectedAbility == 2 && VisionClientState.active2Seconds() > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("寻迹显示中 " + VisionClientState.active2Seconds() + "s"), centerX, top - 12, 0xFFE8E8E8);
        } else if (selectedAbility == 3 && VisionClientState.active3Seconds() > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("过往之影显示中 " + VisionClientState.active3Seconds() + "s"), centerX, top - 12, 0xFFE8E8E8);
        } else if (selectedAbility == 1 && VisionClientState.cd1Seconds() > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("遗痕冷却 " + VisionClientState.cd1Seconds() + "s"), centerX, top - 12, 0xFFB8B8B8);
        } else if (selectedAbility == 2 && VisionClientState.cd2Seconds() > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("寻迹冷却 " + VisionClientState.cd2Seconds() + "s"), centerX, top - 12, 0xFFB8B8B8);
        } else if (selectedAbility == 3 && VisionClientState.cd3Seconds() > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("过往之影冷却 " + VisionClientState.cd3Seconds() + "s"), centerX, top - 12, 0xFFB8B8B8);
        }
        // 寻迹成功的答案：按用户要求持续显示一分钟（服务端同步剩余秒数），再抬高一行不挡冷却字
        if (VisionClientState.trackLeftSeconds() > 0 && !VisionClientState.trackText().getString().isEmpty()) {
            drawContext.drawCenteredString(client.font,
                VisionClientState.trackText(), centerX, top - 23, 0xFFEDEDED);
        }
    }

    /** 看守 HUD（黄铜色系）：手持魔法书、技能运行中或有冷却时显示，与其他魔法图标同位置。 */
    private static void renderGuardHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingGuardItem(client);
        boolean running = GuardClientState.hasAnyActive();
        if (!holding && !running) return;
        if (!GuardClientState.isAllowed() && !running) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        int selectedAbility = GuardClientState.selected();
        String name = selectedAbility >= 1 && selectedAbility <= GUARD_ABILITY_NAMES.length - 1
            ? GUARD_ABILITY_NAMES[selectedAbility] : "";
        boolean on = GuardClientState.isActive(selectedAbility);

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x883A3218 : 0x88201B10);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFFE5D2A8 : 0xFF776B48);
        drawContext.drawCenteredString(client.font, Component.literal("看守"), centerX, top + 6,
            on ? 0xFFF5EFDC : 0xFFE0D6BC);
        drawContext.drawCenteredString(client.font, Component.literal(name), centerX, top + 19,
            on ? 0xFFE5D2A8 : 0xFFA89B7A);

        // 提示文字一律画在图标"上方"（同幻视）：进行倒计时 → 冷却 → 沉默只停被动的小字提醒
        String hint = null;
        int hintColor = 0xFFE5D2A8;
        if (selectedAbility == 3 && GuardClientState.activeSeconds(3) > 0) {
            hint = "极速追杀进行中 " + GuardClientState.activeSeconds(3) + "s";
        } else if (selectedAbility == 4 && GuardClientState.activeSeconds(4) > 0) {
            hint = "监管扫描中 " + GuardClientState.activeSeconds(4) + "s";
        } else if (selectedAbility == 3 && GuardClientState.cooldownSeconds(3) > 0) {
            hint = "极速追杀冷却 " + GuardClientState.cooldownSeconds(3) + "s";
            hintColor = 0xFFBCA97A;
        } else if (selectedAbility == 4 && GuardClientState.cooldownSeconds(4) > 0) {
            hint = "监管冷却 " + GuardClientState.cooldownSeconds(4) + "s";
            hintColor = 0xFFBCA97A;
        } else if (GuardClientState.isSilenced()) {
            hint = "沉默中：生命恢复 3 暂停（主动技能不受影响）";
            hintColor = 0xFFFFD8A8;
        }
        if (hint != null) {
            drawContext.drawCenteredString(client.font, Component.literal(hint), centerX, top - 12, hintColor);
        }
    }

    /**
     * 漂浮 HUD（天蓝色系）：手持魔法书或有能力开着时显示图标；左下角能量槽改由聊天下层入口绘制。
     * 图标内保留与其他魔法一致的两行字：魔法名 + 当前档位能力名（选中即显示，不必等开启）。
     * 按用户要求撤掉的只有"无用的文字提示"：消耗/速度数值、表演说明、耗尽警示——
     * 耗尽看能量条转暗红，开启看图标亮蓝，都不再写字。
     */
    private static void renderFloatHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingFloatItem(client);
        boolean floatOn = FloatClientState.isActive();
        boolean ascend = FloatClientState.isAscendActive();
        boolean descend = FloatClientState.isDescendActive();
        boolean running = floatOn || ascend || descend;
        if (!holding && !running) return;
        if (!FloatClientState.isAllowed() && !running) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int left = centerX - ICON_SIZE / 2;
        int top = client.getWindow().getGuiScaledHeight() - 48 - ICON_SIZE / 2;
        boolean on = FloatClientState.isAllowed() && running;
        // 副行跟随当前档位：上升/下降表演中优先，其次按轮盘选中的档位显示（选了寻空蜡翼就该看到它）
        int sel = FloatClientState.selected();
        String name = ascend ? FLOAT_ABILITY_NAMES[4] : descend ? FLOAT_ABILITY_NAMES[5]
            : (sel == 4 || sel == 5) ? FLOAT_ABILITY_NAMES[sel] : FLOAT_ABILITY_NAMES[1];

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x88142A40 : 0x8810181F);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFF8AD8FF : 0xFF4D7088);
        drawContext.drawCenteredString(client.font, Component.literal("漂浮"), centerX, top + 6,
            on ? 0xFFE8F4FF : 0xFFC4D8E4);
        drawContext.drawCenteredString(client.font, Component.literal(name), centerX, top + 19,
            on ? 0xFFB0DCFF : 0xFF94AABC);
        // 能量槽本体已挪到聊天框图层之下（见 renderFloatEnergyBar）
    }

    /**
     * 液体操控 HUD（青碧色系）：手持魔法书或有开关能力开着/蓄力中时显示图标；
     * 左下角两条充能槽（上水蓝、下血红）改由聊天框下层入口绘制（见 renderLiquidChargeBars）。
     * 图标亮灭跟随"当前选中的那一档"：开关档（一/三/四）看它自己的开关；
     * 点按档（二浸染）与蓄力档（五落笔成画）在"此刻就能放"时亮（够充能、没沉默）。
     * 修复用户报的显示 bug：旧逻辑是"任一开关开着就亮"，储液开着时避水术
     * 无论开关图标都常亮，完全看不出状态。
     */
    private static void renderLiquidHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingLiquidItem(client);
        int sel = LiquidClientState.selected();
        boolean storing = LiquidClientState.isActive(1);
        boolean avoiding = LiquidClientState.isActive(3);
        boolean stripping = LiquidClientState.isActive(4);
        boolean charging = LiquidClientState.isPaintCharging();
        int charge = LiquidClientState.paintCharge();
        boolean running = storing || avoiding || stripping || charging;
        if (!holding && !running) return;
        if (!LiquidClientState.isAllowed() && !running) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int left = centerX - ICON_SIZE / 2;
        int top = client.getWindow().getGuiScaledHeight() - 48 - ICON_SIZE / 2;
        boolean allowed = LiquidClientState.isAllowed();
        int ready = Math.max(LiquidClientState.water(), LiquidClientState.blood());
        boolean on = allowed && switch (sel) {
            case 1 -> storing;
            case 3 -> avoiding;
            case 4 -> stripping;
            case 2 -> ready >= LiquidControlSystem.SOAK_COST;
            case 5 -> charging || ready >= LiquidControlSystem.PAINT_COST;
            default -> false;
        };
        boolean chargeFull = charging && charge >= LiquidControlSystem.PAINT_CHARGE_TICKS;
        int background = on ? 0x8812343A : 0x8810181F;
        int border = on ? 0xFF72DCE4 : 0xFF4D8088;
        if (charging) {
            // 蓄力中描边亮青；蓄满后呼吸闪白，提示"可以松手了"
            float pulse = 0.5F + 0.5F * Mth.sin(client.player.tickCount * 0.5F);
            border = chargeFull
                ? (0xFF << 24) | (0x9F + (int) (0x60 * pulse)) << 16 | 0xF0 << 8 | (0xFA + (int) (0x05 * pulse))
                : 0xFF9FF0FA;
        }

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, background);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, border);
        drawContext.drawCenteredString(client.font, Component.literal("液体操控"), centerX, top + 6,
            on ? 0xFFE6FAFB : 0xFFC4E4E8);
        drawContext.drawCenteredString(client.font, Component.literal(LIQUID_ABILITY_NAMES[sel]),
            centerX, top + 19, on ? 0xFFA8ECF2 : 0xFF94BCC4);

        // 档位五蓄力进度：图标内底缘一条水蓝进度条 + 图标下方一行小字（同"丟人冷却"的位置风格）
        if (sel == 5 && charging) {
            float ratio = Math.min(1.0F, charge / (float) LiquidControlSystem.PAINT_CHARGE_TICKS);
            int barWidth = Math.round((ICON_SIZE - 6) * ratio);
            drawContext.fill(left + 3, top + ICON_SIZE - 4, left + 3 + barWidth, top + ICON_SIZE - 2, 0xFF9FF0FA);
            String hint = chargeFull ? "蓄力完成：松手落笔成画"
                : "蓄力中 " + String.format("%.1f", charge / 20.0F) + "s／1s";
            drawContext.drawCenteredString(client.font, Component.literal(hint),
                centerX, top + ICON_SIZE + 3, chargeFull ? 0xFFE8FFFF : 0xFF9FF0FA);
        }
        // 左下角水/血双充能条本体已挪到聊天框图层之下（见 renderLiquidChargeBars）
    }

    /** 管理员魔法一 HUD（蓝色系）：手持魔法书、蓄力茈或物资透开启中才显示，与其他魔法图标同位置。 */
    private static void renderAdminHud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingAdminItem(client);
        if (!holding && !adminCharging && !adminEspOn) return;
        if (!adminAllowed && !adminCharging && !adminEspOn) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        // 蓄力茈/物资透开启中亮（带呼吸感），平时暗
        boolean on = adminAllowed && (adminCharging || adminEspOn);
        float pulse = 0.5F + 0.5F * Mth.sin(client.player.tickCount * 0.4F);
        int border = on ? (0xFF << 24) | (0x5C << 16) | ((0x9B + (int) (0x40 * pulse)) << 8) | 0xFF : 0xFF486A77;
        String abilityName = adminSelected >= 1 && adminSelected <= 2 ? ADMIN_ABILITY_NAMES[adminSelected] : "";

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x88142A3A : 0x88101A20);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, border);
        drawContext.drawCenteredString(client.font, Component.literal("管理员"),
            centerX, top + 6, on ? 0xFFE0F0FF : 0xFFCCE0EA);
        drawContext.drawCenteredString(client.font, Component.literal(abilityName),
            centerX, top + 19, on ? 0xFF9BE5FF : 0xFF94BCC4);
        String hint;
        if (adminCharging) {
            hint = "蓄力中……松手发射黑洞球";
        } else if (adminSelected == 2) {
            hint = adminEspOn ? "物资透开启中：容器白色描边" : "释放魔法键开关物资透（容器透视）";
        } else {
            hint = "空手长按释放魔法键 蓄力茈";
        }
        drawContext.drawCenteredString(client.font, Component.literal(hint),
            centerX, top + ICON_SIZE + 3,
            adminCharging || adminEspOn ? 0xFF9BC4FF : 0xFF9BC4D8);
    }

    /** 管理员魔法二 HUD（蓝色系，带血色红边点缀）：手持魔法书或血色天开启中才显示，与其他魔法图标同位置。 */
    private static void renderAdmin2Hud(GuiGraphics drawContext, Minecraft client) {
        boolean holding = holdingAdmin2Item(client);
        if (!holding && !admin2Active) return;
        if (!admin2Allowed && !admin2Active) return;
        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int y = client.getWindow().getGuiScaledHeight() - 48;
        int left = centerX - ICON_SIZE / 2;
        int top = y - ICON_SIZE / 2;
        // 开启中（含 10 秒扩散期）亮，未开启暗
        boolean on = admin2Allowed && admin2Active;

        drawContext.fill(left, top, left + ICON_SIZE, top + ICON_SIZE, on ? 0x882A1424 : 0x88171020);
        drawSlotBorder(drawContext, left, top, ICON_SIZE, on ? 0xFFFF8A8A : 0xFF6A5C77);
        drawContext.drawCenteredString(client.font, Component.literal("管理员二"),
            centerX, top + 6, on ? 0xFFFFE0E0 : 0xFFE0D8EA);
        drawContext.drawCenteredString(client.font, Component.literal("血色天"),
            centerX, top + 19, on ? 0xFFFFB8B8 : 0xFFB8A4CC);

        // 冷却倒计时：图标下方直接显示剩余秒数
        if (admin2Cooldown > 0) {
            drawContext.drawCenteredString(client.font,
                Component.literal("血色天冷却 " + admin2Cooldown + "s"), centerX, top + ICON_SIZE + 3, 0xFFFFB3B3);
        }
    }

    private static void drawSlotBorder(GuiGraphics context, int x, int y, int size, int color) {
        context.fill(x, y, x + size, y + 1, color);
        context.fill(x, y + size - 1, x + size, y + size, color);
        context.fill(x, y, x + 1, y + size, color);
        context.fill(x + size - 1, y, x + size, y + size, color);
    }
}
