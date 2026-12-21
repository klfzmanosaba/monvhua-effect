package com.kuilunfuzhe.monvhua;

import com.kuilunfuzhe.monvhua.client.imitate.SilenceClientManager;
import com.kuilunfuzhe.monvhua.client.imitate.SilenceHudOverlay;
import com.kuilunfuzhe.monvhua.event.ClientTickHandler;
import com.kuilunfuzhe.monvhua.event.KeyBindingHandler;
import com.kuilunfuzhe.monvhua.event.WorldRenderHandler;
import com.kuilunfuzhe.monvhua.compat.DhCompat;
import com.kuilunfuzhe.monvhua.compat.EmfCompat;
import com.kuilunfuzhe.monvhua.features.carryentity.CarryTransformDebugCommand;
import com.kuilunfuzhe.monvhua.features.area_tip.AreaTipClient;
import com.kuilunfuzhe.monvhua.features.activity.UiActivityClient;
import com.kuilunfuzhe.monvhua.features.binding.PlayerBindingClient;
import com.kuilunfuzhe.monvhua.features.evil_eyes.ClairvoyanceEnergyClient;
import com.kuilunfuzhe.monvhua.features.dissolve.client.DissolveClientFeature;
import com.kuilunfuzhe.monvhua.features.glitch.client.GlitchPlaneClientFeature;
import com.kuilunfuzhe.monvhua.features.playerglitch.client.PlayerGlitchClientFeature;
import com.kuilunfuzhe.monvhua.features.evil_eyes.SignedEvilTooltipClient;
import com.kuilunfuzhe.monvhua.features.evil_eyes.watch.CameraWatchClientHandler;
import com.kuilunfuzhe.monvhua.features.evil_eyes.watch.ClientCameraWatchReceiver;
import com.kuilunfuzhe.monvhua.features.gazeguidance.GazeguidanceClient;
import com.kuilunfuzhe.monvhua.features.gravity.GravityClient;
import com.kuilunfuzhe.monvhua.features.hot_backpack_save.HotBackpackSaveClient;
import com.kuilunfuzhe.monvhua.features.injured_and_bleeding.InjuredBleedingClient;
import com.kuilunfuzhe.monvhua.features.imitate.ImitateHudOverlay;
import com.kuilunfuzhe.monvhua.features.mirror.MirrorHudOverlay;
import com.kuilunfuzhe.monvhua.features.paint.PaintOverlayClient;
import com.kuilunfuzhe.monvhua.features.paint.PlayerPaintCommand;
import com.kuilunfuzhe.monvhua.features.playerlist.PlayerListRestrictClient;
import com.kuilunfuzhe.monvhua.features.possession.PossessionClient;
import com.kuilunfuzhe.monvhua.network.commandpanel.CommandPanelPackets;
import com.kuilunfuzhe.monvhua.network.playerlist.PlayerListRestrictS2CPacket;
import com.kuilunfuzhe.monvhua.features.paint.drawingboard.DrawingBoardClient;
import com.kuilunfuzhe.monvhua.features.portal.client.PortalClient;
import com.kuilunfuzhe.monvhua.features.textarea.TextAreaHudClient;
import com.kuilunfuzhe.monvhua.gui.action.ActionEditorFragment;
import com.kuilunfuzhe.monvhua.gui.body.bodyback.BodyPartScreen;
import com.kuilunfuzhe.monvhua.gui.mirror.mirrorHUD;
import com.kuilunfuzhe.monvhua.gui.openback.OtherPlayerInventoryScreen;
import com.kuilunfuzhe.monvhua.features.block_hole.BlockHoleClient;
import com.kuilunfuzhe.monvhua.item.config.SecretConfig;
import com.kuilunfuzhe.monvhua.item.commandpanel.CommandPanelItems;
import com.kuilunfuzhe.monvhua.network.ModNetworking;
import com.kuilunfuzhe.monvhua.network.chestlink.ChestLinkStateS2CPacket;
import com.kuilunfuzhe.monvhua.network.chestlink.ChestLinkMappingsS2CPacket;
import com.kuilunfuzhe.monvhua.features.chestlink.ChestLinkClientState;
import com.kuilunfuzhe.monvhua.network.SafeClientNetworking;
import com.kuilunfuzhe.monvhua.network.evil_eyes.EvilEyesPackets.AnchorDestroyC2S;
// import com.kuilunfuzhe.monvhua.network.floating.FullWitchTagSyncS2CPacket;
// import com.kuilunfuzhe.monvhua.network.floating.FloatingPackets;
import com.kuilunfuzhe.monvhua.network.imitate.SilenceEffectS2CPacket;
import com.kuilunfuzhe.monvhua.gui.CombinedConfigScreen;
import com.kuilunfuzhe.monvhua.item.config.SecretConfig;
import com.kuilunfuzhe.monvhua.network.secret.SecretPackets;
import com.kuilunfuzhe.monvhua.network.openback.CarryEntityPayload;
import com.kuilunfuzhe.monvhua.network.openback.PlaceCarriedEntityPayload;
import com.kuilunfuzhe.monvhua.register.BodyBlockModelRegister;
import com.kuilunfuzhe.monvhua.register.ClientPacketHandler;
import com.kuilunfuzhe.monvhua.register.imitate.ImitateClientPacketHandler;
import com.kuilunfuzhe.monvhua.features.bodypose.render.skeletal.BodyPoseSkeletalPreviewRenderer;
import com.kuilunfuzhe.monvhua.renderer.commandpanel.CommandPanelItemRenderer;
import com.kuilunfuzhe.monvhua.client.commandpanel.CommandPanelItemUiState;
import com.kuilunfuzhe.monvhua.screen.ModScreenHandlers;
import com.kuilunfuzhe.monvhua.fantasy.FantasyClientHandler;
import com.kuilunfuzhe.monvhua.fantasy.FantasyRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
// import com.kuilunfuzhe.monvhua.gui.hud.EnergyHud;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * 模组客户端入口，负责所有客户端初始化逻辑。
 * <p>
 * 核心职责包括：注册S2C网络包接收器、初始化客户端模块（千里眼/凝视引导/镜面HUD等）、
 * 注册按键绑定、注册World渲染回调、注册交互事件（攻击锚点装甲架、搬运实体、放置搬运实体）、
 * 注册自定义屏幕处理。
 * </p>
 */
public class MonvhuaModClient implements ClientModInitializer {
    /** 客户端当前玩家的千里眼阶段（默认1），由服务端同步更新 */
    public static int currentPlayerStage = 1;

    /**
     * 客户端初始化入口。
     * <p>初始化顺序：
     * <ol>
     *   <li>注册S2C网络包接收器</li>
     *   <li>初始化各功能客户端模块</li>
     *   <li>注册按键、Tick、网络包、World渲染等处理器</li>
     *   <li>注册交互事件回调（攻击锚点、搬运实体等）</li>
     *   <li>注册自定义GUI屏幕</li>
     * </ol>
     * </p>
     */
    @Override
    public void onInitializeClient() {
        if (FabricLoader.getInstance().isModLoaded("manosaba")) {
            com.kuilunfuzhe.monvhua.features.vowfx.VowFxClient.initialize();
        }
        com.kuilunfuzhe.monvhua.features.forensics.ForensicClient.initialize();
        com.kuilunfuzhe.monvhua.features.forensics.cards.ClueCardClient.initialize();
        com.kuilunfuzhe.monvhua.features.daynight.DayNightClient.initialize();
        com.kuilunfuzhe.monvhua.features.magicrefill.RefillClient.initialize();
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClientSide() && player.getItemInHand(hand).is(CommandPanelItems.COMMAND_PANEL)) {
                if (hand == InteractionHand.MAIN_HAND && player.isShiftKeyDown()) {
                    CommandPanelItemUiState.toggle();
                    CommandPanelItemUiState.trigger(player, "press");
                    return InteractionResult.CONSUME;
                }
                net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
                if (com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelSyncManager.pending() != null) client.setScreen(new com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelSyncConfirmScreen());
                else client.setScreen(new com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelScreen());
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        });

        BlockHoleClient.register();
        PortalClient.initialize();
        registerSkeletalModelResourceReload();

        // ===== 1. 网络包接收器注册 =====
        ModNetworking.registerS2CPackets();
        ClientPlayNetworking.registerGlobalReceiver(ChestLinkStateS2CPacket.ID, (packet, context) -> context.client().execute(() -> ChestLinkClientState.update(packet.active(), packet.dimension(), packet.x(), packet.y(), packet.z())));
        ClientPlayNetworking.registerGlobalReceiver(ChestLinkMappingsS2CPacket.ID, (packet, context) -> context.client().execute(() -> ChestLinkClientState.applyMappings(packet.replace(), packet.entries())));
        CommandPanelPackets.PanelRosterS2C.register();
        CommandPanelPackets.PanelViewResultS2C.register();
        ClientPlayNetworking.registerGlobalReceiver(com.kuilunfuzhe.monvhua.network.commandpanel.CommandPanelPackets.PermissionS2C.ID,
                (packet, context) -> context.client().execute(() -> com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelScreen.receivePermission(packet.editable())));
        ClientPlayNetworking.registerGlobalReceiver(CommandPanelPackets.SyncRequestS2C.ID, (packet, context) -> context.client().execute(() -> {
            com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelSyncManager.uploadLocal();
        }));
        ClientPlayNetworking.registerGlobalReceiver(CommandPanelPackets.SharedPanelS2C.ID, (packet, context) -> context.client().execute(() -> com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelSyncManager.receive(packet.sourceName(), packet.revision(), packet.json())));
        ClientPlayNetworking.registerGlobalReceiver(CommandPanelPackets.SharedPanelChunkS2C.ID, (packet, context) -> context.client().execute(() ->
                com.kuilunfuzhe.monvhua.gui.commandpanel.CommandPanelSyncManager.receiveChunk(
                        packet.sourceName(), packet.revision(), packet.transferId(), packet.index(), packet.count(), packet.chunk())));
        ClientPlayNetworking.registerGlobalReceiver(CommandPanelPackets.ReloadS2C.ID, (packet, context) -> context.client().execute(() ->
                com.kuilunfuzhe.monvhua.renderer.commandpanel.PanelUiTexture.reloadForCommand()));
        ClientPlayNetworking.registerGlobalReceiver(CommandPanelPackets.PanelViewResultS2C.ID, (packet, context) -> context.client().execute(() ->
                {
                    CommandPanelItemUiState.receiveViewResult(packet.sessionId(), packet.requestSeq(), packet.accepted(), packet.roleTag(), packet.playerUuid());
                    com.kuilunfuzhe.monvhua.renderer.commandpanel.PanelUiTexture.acceptSelection(
                            packet.sessionId(), packet.requestSeq(), packet.accepted(), packet.roleTag(), packet.playerUuid());
                }));
        ClientPlayNetworking.registerGlobalReceiver(CommandPanelPackets.PanelRosterS2C.ID, (packet, context) -> context.client().execute(() ->
                CommandPanelItemUiState.receiveRoster(packet.sessionId(), packet.revision(), packet.entries())));
        ModNetworking.registerC2SPackets();

        // ===== 2. 功能模块客户端初始化 =====
        GazeguidanceClient.initialize();
        ClairvoyanceEnergyClient.initialize();
        com.kuilunfuzhe.monvhua.features.evil_eyes.ClairvoyanceHologram.initialize();
        SignedEvilTooltipClient.initialize();
        GravityClient.initialize();
        AreaTipClient.initialize();
        TextAreaHudClient.initialize();
        HotBackpackSaveClient.initialize();
        InjuredBleedingClient.initialize();
        com.kuilunfuzhe.monvhua.features.forensics.butterfly.BloodButterflyClient.initialize();
        PlayerBindingClient.initialize();
        UiActivityClient.initialize();
        PossessionClient.initialize();
        initializeOptionalAxiomAreaTip();
        PaintOverlayClient.initialize();
        DissolveClientFeature.initializeClient();
        GlitchPlaneClientFeature.initializeClient();
        PlayerGlitchClientFeature.initializeClient();
        DrawingBoardClient.initialize();
        DhCompat.init(); // 远处地平线兼容初始化
        EmfCompat.init(); // Entity Model Features 兼容初始化

        // ===== 3. 客户端处理器注册 =====
        KeyBindingHandler.register();
        ClientTickHandler.register();
        ClientPacketHandler.register();
        WorldRenderHandler.register();
        mirrorHUD.register();
        BodyBlockModelRegister.register();
        CommandPanelItemRenderer.register();
        CarryTransformDebugCommand.register();
        PlayerPaintCommand.register();

        // ===== 4. 摄像机追踪与镜面HUD =====
        ClientCameraWatchReceiver.register();
        CameraWatchClientHandler.initialize();
        com.kuilunfuzhe.monvhua.features.evil_eyes.WallEyeClient.initialize();
        MirrorHudOverlay.register();

        // ===== 5. 模仿魔法客户端 =====
        ImitateClientPacketHandler.register();
        ImitateHudOverlay.register();
        SilenceHudOverlay.register();
        ClientPlayNetworking.registerGlobalReceiver(SilenceEffectS2CPacket.ID, (packet, context) -> {
            context.client().execute(() -> {
                SilenceClientManager.setSilenced(packet.targetUUID(), packet.durationSeconds());
            });
        });

        // ===== 玩家列表限制同步 =====
        ClientPlayNetworking.registerGlobalReceiver(PlayerListRestrictS2CPacket.ID, (packet, context) -> {
            context.client().execute(() -> PlayerListRestrictClient.setRestricted(packet.restricted()));
        });

        // ===== 6. 攻击锚点装甲架 =====
        // 当玩家攻击名为 "clairvoyance_evil_eyes" 的盔甲架时，发送锚点破坏包
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (entity instanceof ArmorStand armorStand) {
                Component name = armorStand.getCustomName();
                if (name != null && name.getString().equals("clairvoyance_evil_eyes")) {
                    SafeClientNetworking.send(new AnchorDestroyC2S(armorStand.getUUID()));
                    player.swing(hand); // 客户端侧挥手动效
                    player.displayClientMessage(Component.literal("§a锚点已破坏"), true);
                    return InteractionResult.FAIL; // 取消原攻击逻辑
                }
            }
            return InteractionResult.PASS;
        });

        // ===== 6. 注册自定义屏幕 =====
        // 他人背包屏幕
        MenuScreens.register(MonvhuaMod.OTHER_INVENTORY_HANDLER, OtherPlayerInventoryScreen::new);

        // ===== 7. 搬运实体交互事件 =====
        // 潜行 + 空手右键方块：放置搬运中的实体
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (player instanceof LocalPlayer clientPlayer && clientPlayer.isShiftKeyDown() &&
                    clientPlayer.getMainHandItem().isEmpty() && clientPlayer.getOffhandItem().isEmpty()) {
                SafeClientNetworking.send(new PlaceCarriedEntityPayload());
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        // 主手空手使用物品：放置搬运中的实体
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (player instanceof LocalPlayer clientPlayer && hand == InteractionHand.MAIN_HAND) {
                if (clientPlayer.getMainHandItem().isEmpty() && clientPlayer.getOffhandItem().isEmpty()) {
                    SafeClientNetworking.send(new PlaceCarriedEntityPayload());
                }
            }
            return InteractionResult.PASS;
        });

        // 空手右键生物：抓取实体开始搬运
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (player instanceof LocalPlayer clientPlayer &&
                    clientPlayer.isShiftKeyDown() &&
                    clientPlayer.getMainHandItem().isEmpty() && clientPlayer.getOffhandItem().isEmpty()) {
                if (entity instanceof LivingEntity) {
                    SafeClientNetworking.send(new CarryEntityPayload(entity.getId()));
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        });

        // 打开物品栏屏幕时：尝试放置搬运中的实体
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
                SafeClientNetworking.send(new PlaceCarriedEntityPayload());
            }
            ScreenEvents.afterRender(screen).register(ActionEditorFragment::renderVanillaPreview);
        });

        // 肢体部件屏幕
        MenuScreens.register(ModScreenHandlers.BODY_PART_SCREEN_HANDLER, BodyPartScreen::new);

        // 漂浮魔法按键检测
        // new java.util.Timer(true).scheduleAtFixedRate(new java.util.TimerTask() {
            // private boolean lastJumpPressed = false;

            // @Override
            // public void run() {
                // net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
                // if (client.player != null) {
                    // com.kuilunfuzhe.monvhua.features.floating.floating.tick(client.player);
                    // if (com.kuilunfuzhe.monvhua.features.floating.floating.consumeFloatingStopSync()) {
                        // SafeClientNetworking.send(new FloatingPackets.ToggleC2S(false));
                    // }

                    // boolean jumpPressed = client.options.keyJump.isDown();
                    // if (jumpPressed && !lastJumpPressed) {
                        // Boolean active = com.kuilunfuzhe.monvhua.features.floating.floating.onPlayerJump(client.player);
                        // if (active != null) {
                            // SafeClientNetworking.send(new FloatingPackets.ToggleC2S(active));
                        // }
                    // }
                    // lastJumpPressed = jumpPressed;
                // }
            // }
        // }, 0, 50);

        // 注册漂浮魔法能量条 HUD
        // EnergyHud.register();

        // ===== 接收窃密配置同步包 =====
        ClientPlayNetworking.registerGlobalReceiver(SecretPackets.ConfigS2C.ID, (packet, context) -> {
            context.client().execute(() -> {
                SecretConfig config = SecretConfig.fromJson(packet.json());
                if (config != null) {
                    CombinedConfigScreen.cachedSecretConfig = config;
                    CombinedConfigScreen.receiveSecretConfig(config);
                }
            });
        });

        // ===== 接收标签同步包（完全魔女化 + Floating）=====
        // ClientPlayNetworking.registerGlobalReceiver(FullWitchTagSyncS2CPacket.ID, (packet, context) -> {
            // com.kuilunfuzhe.monvhua.features.floating.floating.syncFullWitchTag(packet.hasFullWitchTag(), packet.hasFullWitchFlight());
            // com.kuilunfuzhe.monvhua.features.floating.floating.syncFloatingTag(packet.hasFloatingTag());
//            System.out.println("§e[调试] 收到标签同步 - 完全魔女化: " + packet.hasFullWitchTag() + ", 飞行: " + packet.hasFullWitchFlight() + ", Floating: " + packet.hasFloatingTag());
        // });
        // 幻想系统客户端注册
        FantasyClientHandler.register();
        FantasyRenderer.register();
    }  // ← onInitializeClient 方法结束

    private static void registerSkeletalModelResourceReload() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ResourceLocation.fromNamespaceAndPath(MonvhuaMod.MOD_ID, "skeletal_model_cache");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                BodyPoseSkeletalPreviewRenderer.clearCache();
            }
        });
    }

    private static void initializeOptionalAxiomAreaTip() {
        if (!FabricLoader.getInstance().isModLoaded("axiom")) {
            MonvhuaMod.LOGGER.info("[Monvhua] Axiom not found; area tip stick will run without Axiom tools");
            return;
        }
        try {
            Class<?> integration = Class.forName("com.kuilunfuzhe.monvhua.features.area_tip.AreaTipAxiomIntegration");
            integration.getMethod("initialize").invoke(null);
        } catch (ReflectiveOperationException | LinkageError throwable) {
            MonvhuaMod.LOGGER.warn("[Monvhua] Failed to initialize optional Axiom area tip integration", throwable);
        }
    }
}  // ← 类结束
