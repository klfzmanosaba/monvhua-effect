package com.kuilunfuzhe.monvhua.features.possession;

import com.kuilunfuzhe.monvhua.util.RaycastHelper;
import com.kuilunfuzhe.monvhua.features.portal.network.PortalPackets;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PossessionManager {
    private static final long INPUT_TIMEOUT_TICKS = 100L;
    private static final long INPUT_STALE_TICKS = 5L;
    private static final long USE_INTERVAL_TICKS = 4L;
    private static final Map<UUID, Session> BY_CONTROLLER = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> CONTROLLER_BY_TARGET = new ConcurrentHashMap<>();
    private static final Map<UUID, BreakingState> BREAKING_BY_CONTROLLER = new ConcurrentHashMap<>();
    private static final Map<UUID, ChunkPos> REMOTE_CHUNK_CENTERS = new ConcurrentHashMap<>();
    private static final int REMOTE_CHUNK_RADIUS = 2;

    private PossessionManager() {
    }

    public static boolean isController(ServerPlayer player) {
        return player != null && BY_CONTROLLER.containsKey(player.getUUID());
    }

    public static boolean isTarget(ServerPlayer player) {
        return player != null && CONTROLLER_BY_TARGET.containsKey(player.getUUID());
    }

    public static ServerPlayer getTarget(ServerPlayer controller) {
        if (controller == null || controller.getServer() == null) {
            return null;
        }
        Session session = BY_CONTROLLER.get(controller.getUUID());
        return session == null ? null : controller.getServer().getPlayerList().getPlayer(session.targetUuid());
    }

    public static ServerPlayer getController(ServerPlayer target) {
        if (target == null || target.getServer() == null) {
            return null;
        }
        UUID controllerUuid = CONTROLLER_BY_TARGET.get(target.getUUID());
        return controllerUuid == null
                ? null
                : target.getServer().getPlayerList().getPlayer(controllerUuid);
    }

    public static void refreshControllerView(ServerPlayer target) {
        ServerPlayer controller = getController(target);
        if (controller != null) {
            sendHotbar(controller, target);
            sendInventory(controller, target);
        }
    }

    public static void syncObservedBlock(ServerLevel world, BlockPos pos) {
        if (world == null || pos == null) {
            return;
        }
        for (Session session : BY_CONTROLLER.values()) {
            ServerPlayer controller = world.getServer().getPlayerList().getPlayer(session.controllerUuid());
            ServerPlayer target = world.getServer().getPlayerList().getPlayer(session.targetUuid());
            if (controller == null || target == null || target.level() != world || !isObservedChunk(target, pos)) {
                continue;
            }
            sendBlockFeedback(controller, world, pos);
        }
    }

    public static void syncObservedEntityPacket(ServerLevel world, Entity entity, Packet<?> packet) {
        if (world == null || entity == null || packet == null) {
            return;
        }
        for (Session session : BY_CONTROLLER.values()) {
            ServerPlayer controller = world.getServer().getPlayerList().getPlayer(session.controllerUuid());
            ServerPlayer target = world.getServer().getPlayerList().getPlayer(session.targetUuid());
            if (controller == null || target == null || target.level() != world
                    || target.distanceToSqr(entity) > (REMOTE_CHUNK_RADIUS * 16.0D + 16.0D) * (REMOTE_CHUNK_RADIUS * 16.0D + 16.0D)) {
                continue;
            }
            controller.connection.send(packet);
        }
    }

    public static void prepareTargetMovement(ServerPlayer target) {
        UUID controllerUuid = target == null ? null : CONTROLLER_BY_TARGET.get(target.getUUID());
        Session session = controllerUuid == null ? null : BY_CONTROLLER.get(controllerUuid);
        if (session != null) {
            applySessionInput(target, session);
        }
    }

    public static void start(ServerPlayer controller, ServerPlayer target, InteractionHand hand) {
        if (controller == null || target == null || controller == target) {
            return;
        }
        MinecraftServer server = controller.getServer();
        if (server == null) {
            return;
        }
        if (!controller.isAlive() || !target.isAlive()) {
            controller.displayClientMessage(Component.literal("Target is not available."), true);
            return;
        }
        if (controller.level() != target.level()) {
            controller.displayClientMessage(Component.literal("Possession currently requires the same dimension."), true);
            return;
        }

        UUID existingController = CONTROLLER_BY_TARGET.get(target.getUUID());
        if (existingController != null && !existingController.equals(controller.getUUID())) {
            controller.displayClientMessage(Component.literal("Target is already possessed."), true);
            return;
        }

        int wandSlot = hand == InteractionHand.MAIN_HAND ? controller.getInventory().getSelectedSlot() : -1;
        if (wandSlot >= 0 && !controller.getInventory().getItem(wandSlot).is(PossessionFeature.POSSESSION_ITEM)) {
            return;
        }

        stopByController(controller, server);
        boolean targetWasFlying = target.getAbilities().flying;
        boolean targetWasNoGravity = target.isNoGravity();
        BY_CONTROLLER.put(controller.getUUID(), new Session(
                controller.getUUID(), target.getUUID(), wandSlot, targetWasFlying, targetWasNoGravity,
                Input.EMPTY, target.getYRot(), target.getXRot(), -1, target.level().getGameTime(),
                target.level().getGameTime() - USE_INTERVAL_TICKS));
        CONTROLLER_BY_TARGET.put(target.getUUID(), controller.getUUID());
        enforceGroundMovement(target);
        ServerPlayNetworking.send(controller, new PossessionPackets.StateS2C(true, target.getId(), target.getUUID(), wandSlot));
        sendVisualState(controller, target);
        sendHotbar(controller, target);
        sendInventory(controller, target);
        syncRemoteChunks(controller, target, true);
        controller.displayClientMessage(Component.literal("Possessing " + target.getName().getString()), true);
        target.displayClientMessage(Component.literal("You are being possessed by " + controller.getName().getString()), true);
    }

    public static void applyInput(ServerPlayer controller, int sequence, Input input, float yaw, float pitch) {
        if (controller == null || input == null || controller.getServer() == null) {
            return;
        }
        Session session = BY_CONTROLLER.get(controller.getUUID());
        if (session == null) {
            return;
        }
        ServerPlayer target = controller.getServer().getPlayerList().getPlayer(session.targetUuid());
        if (!canContinue(controller, target)) {
            stopByController(controller, controller.getServer());
            return;
        }
        if (sequence <= session.lastInputSequence()) {
            return;
        }

        BY_CONTROLLER.put(controller.getUUID(), session.withInput(
                sequence,
                input,
                yaw,
                Math.clamp(pitch, -90.0F, 90.0F),
                target.level().getGameTime()
        ));
    }

    public static void selectTargetSlot(ServerPlayer controller, int slot) {
        if (slot < 0 || slot >= 9) {
            return;
        }
        ServerPlayer target = getTarget(controller);
        if (!canContinue(controller, target)) {
            if (controller != null && controller.getServer() != null) {
                stopByController(controller, controller.getServer());
            }
            return;
        }
        target.getInventory().setSelectedSlot(slot);
        sendHotbar(controller, target);
        sendInventory(controller, target);
    }

    public static void handleAction(ServerPlayer controller, int action) {
        ServerPlayer target = getTarget(controller);
        if (!canContinue(controller, target)) {
            if (controller != null) {
                stopByController(controller, controller.getServer());
            }
            return;
        }
        Session session = BY_CONTROLLER.get(controller.getUUID());
        if (session == null) {
            return;
        }
        long now = target.level().getGameTime();
        if (action == PossessionPackets.ActionC2S.USE) {
            if (now - session.lastUseTick() < USE_INTERVAL_TICKS) {
                return;
            }
            BY_CONTROLLER.put(controller.getUUID(), session.withUseTick(now));
        }

        if (action == PossessionPackets.ActionC2S.ATTACK) {
            attackFromTarget(target);
        } else if (action == PossessionPackets.ActionC2S.USE) {
            useFromTarget(target);
        } else if (action == PossessionPackets.ActionC2S.RELEASE_USE) {
            target.releaseUsingItem();
        } else if (action == PossessionPackets.ActionC2S.BREAKING) {
            breakFromTarget(controller, target);
        } else if (action == PossessionPackets.ActionC2S.BREAK_ABORT) {
            abortBreaking(controller.getUUID(), target);
        } else if (action == PossessionPackets.ActionC2S.SWAP_OFFHAND) {
            swapOffhandFromTarget(target);
            sendHotbar(controller, target);
            sendInventory(controller, target);
        } else if (action == PossessionPackets.ActionC2S.DROP_ITEM) {
            dropFromTarget(target, false);
            sendHotbar(controller, target);
            sendInventory(controller, target);
        } else if (action == PossessionPackets.ActionC2S.DROP_STACK) {
            dropFromTarget(target, true);
            sendHotbar(controller, target);
            sendInventory(controller, target);
        }
        refreshControllerView(target);
        sendVisualState(controller, target);
    }

    public static void stopByController(ServerPlayer controller, MinecraftServer server) {
        if (controller == null) {
            return;
        }
        stopByController(controller.getUUID(), server, true);
    }

    public static void cleanupForDisconnect(ServerPlayer player, MinecraftServer server) {
        if (player == null) {
            return;
        }
        stopByController(player.getUUID(), server, false);
        UUID controllerUuid = CONTROLLER_BY_TARGET.get(player.getUUID());
        if (controllerUuid != null) {
            stopByController(controllerUuid, server, true);
        }
    }

    public static void tick(MinecraftServer server) {
        for (Session session : BY_CONTROLLER.values()) {
            ServerPlayer controller = server.getPlayerList().getPlayer(session.controllerUuid());
            ServerPlayer target = server.getPlayerList().getPlayer(session.targetUuid());
            if (!canContinue(controller, target)) {
                stopByController(session.controllerUuid(), server, true);
                continue;
            }
            if (target.level().getGameTime() - session.lastInputTick() > INPUT_TIMEOUT_TICKS) {
                stopByController(session.controllerUuid(), server, true);
                continue;
            }
            controller.setLastClientInput(Input.EMPTY);
            controller.setSprinting(false);
            controller.setShiftKeyDown(false);
            controller.setDeltaMovement(Vec3.ZERO);
            controller.hurtMarked = true;
            if (!keepControllerWandLocked(controller, session)) {
                stopByController(session.controllerUuid(), server, true);
                continue;
            }
            enforceGroundMovement(target);
            syncRemoteChunks(controller, target, false);
            if (target.level().getGameTime() % 2L == 0L) {
                sendVisualState(controller, target);
            }
            if (target.level().getGameTime() % 5L == 0L) {
                sendHotbar(controller, target);
            }
            if (target.level().getGameTime() % 10L == 0L) {
                sendInventory(controller, target);
            }
        }
    }

    private static void stopByController(UUID controllerUuid, MinecraftServer server, boolean notifyController) {
        Session session = BY_CONTROLLER.remove(controllerUuid);
        if (session == null) {
            return;
        }
        CONTROLLER_BY_TARGET.remove(session.targetUuid(), controllerUuid);
        REMOTE_CHUNK_CENTERS.remove(controllerUuid);
        if (server == null) {
            BREAKING_BY_CONTROLLER.remove(controllerUuid);
            return;
        }
        ServerPlayer controller = server.getPlayerList().getPlayer(controllerUuid);
        ServerPlayer target = server.getPlayerList().getPlayer(session.targetUuid());
        abortBreaking(controllerUuid, target);
        if (controller != null) {
            ServerPlayNetworking.send(controller, PossessionPackets.StateS2C.inactive());
            if (notifyController) {
                controller.displayClientMessage(Component.literal("Possession ended."), true);
            }
        }
        if (target != null) {
            target.setLastClientInput(Input.EMPTY);
            applyMovementInput(target, Input.EMPTY);
            target.getAbilities().flying = session.targetWasFlying();
            target.setNoGravity(session.targetWasNoGravity());
            target.onUpdateAbilities();
            target.displayClientMessage(Component.literal("Possession ended."), true);
        }
    }

    private static void applyMovementInput(ServerPlayer target, Input input) {
        float sideways = input.left() == input.right() ? 0.0F : input.left() ? 1.0F : -1.0F;
        float forward = input.forward() == input.backward() ? 0.0F : input.forward() ? 1.0F : -1.0F;
        Vec2 movement = new Vec2(sideways, forward).normalized();
        float movementScale = input.shift() ? 0.3F : 1.0F;
        target.xxa = movement.x * movementScale;
        target.zza = movement.y * movementScale;
        target.yya = 0.0F;
        target.setJumping(input.jump());
        target.setSprinting(input.sprint() && input.forward() && !input.backward() && !input.shift());
        target.setShiftKeyDown(input.shift());
    }

    private static void applySessionInput(ServerPlayer target, Session session) {
        long age = target.level().getGameTime() - session.lastInputTick();
        Input input = age > INPUT_STALE_TICKS ? Input.EMPTY : session.input();
        enforceGroundMovement(target);
        target.setLastClientInput(input);
        applyMovementInput(target, input);
        target.setYRot(session.yaw());
        target.setXRot(session.pitch());
        target.setYHeadRot(session.yaw());
        target.setYBodyRot(session.yaw());
    }

    public static void enforceGroundMovement(ServerPlayer target) {
        boolean changed = target.getAbilities().flying || target.isNoGravity();
        target.getAbilities().flying = false;
        target.setNoGravity(false);
        if (changed) {
            target.onUpdateAbilities();
        }
    }

    private static void breakFromTarget(ServerPlayer controller, ServerPlayer target) {
        UUID controllerUuid = controller.getUUID();
        if (raycastEntityRespectingBlocks(target) != null) {
            abortBreaking(controllerUuid, target);
            return;
        }

        HitResult hitResult = target.pick(target.blockInteractionRange(), 0.0F, false);
        if (!(hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            abortBreaking(controllerUuid, target);
            return;
        }

        BlockPos pos = hit.getBlockPos();
        Direction direction = hit.getDirection();
        BreakingState current = BREAKING_BY_CONTROLLER.get(controllerUuid);
        if (current == null || !current.matches(pos, direction)) {
            abortBreaking(controllerUuid, target);
            startBreaking(controllerUuid, target, pos, direction);
            return;
        }

        continueBreaking(controllerUuid, target, current);
    }

    private static void startBreaking(UUID controllerUuid, ServerPlayer target, BlockPos pos, Direction direction) {
        processBreakingAction(target, pos, direction, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        if (!target.level().getBlockState(pos).isAir()) {
            BREAKING_BY_CONTROLLER.put(controllerUuid, new BreakingState(pos.immutable(), direction, target.level().getGameTime()));
        }
    }

    private static void continueBreaking(UUID controllerUuid, ServerPlayer target, BreakingState current) {
        BlockState state = target.level().getBlockState(current.pos());
        if (state.isAir()) {
            BREAKING_BY_CONTROLLER.remove(controllerUuid);
            return;
        }

        long elapsedTicks = target.level().getGameTime() - current.startTick();
        float progress = state.getDestroyProgress(target, target.level(), current.pos()) * (float) (elapsedTicks + 1L);
        if (progress >= 1.0F) {
            processBreakingAction(target, current.pos(), current.direction(), ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK);
            syncBlockFeedback(target, current.pos(), current.direction());
            BREAKING_BY_CONTROLLER.remove(controllerUuid);
        }
    }

    private static void abortBreaking(UUID controllerUuid, ServerPlayer target) {
        BreakingState current = BREAKING_BY_CONTROLLER.remove(controllerUuid);
        if (current != null && target != null) {
            processBreakingAction(target, current.pos(), current.direction(), ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK);
        }
    }

    private static void processBreakingAction(ServerPlayer target, BlockPos pos, Direction direction, ServerboundPlayerActionPacket.Action action) {
        target.gameMode.handleBlockBreakAction(
                pos,
                action,
                direction,
                target.level().getMaxY(),
                0
        );
    }

    private static void sendHotbar(ServerPlayer controller, ServerPlayer target) {
        List<ItemStack> hotbar = new ArrayList<>(9);
        for (int i = 0; i < 9; i++) {
            hotbar.add(target.getInventory().getItem(i).copy());
        }
        ServerPlayNetworking.send(controller, new PossessionPackets.HotbarS2C(
                target.getInventory().getSelectedSlot(),
                hotbar
        ));
    }

    private static void sendInventory(ServerPlayer controller, ServerPlayer target) {
        List<ItemStack> stacks = new ArrayList<>(PossessionPackets.InventoryS2C.MAX_SLOTS);
        int size = Math.min(PossessionPackets.InventoryS2C.MAX_SLOTS, target.getInventory().getContainerSize());
        for (int i = 0; i < size; i++) {
            stacks.add(target.getInventory().getItem(i).copy());
        }
        while (stacks.size() < PossessionPackets.InventoryS2C.MAX_SLOTS) {
            stacks.add(ItemStack.EMPTY);
        }
        ServerPlayNetworking.send(controller, new PossessionPackets.InventoryS2C(
                target.getInventory().getSelectedSlot(),
                stacks
        ));
    }

    private static void sendVisualState(ServerPlayer controller, ServerPlayer target) {
        if (controller == null || target == null) {
            return;
        }
        ServerPlayNetworking.send(controller, new PossessionPackets.VisualStateS2C(
                target.isSprinting(),
                target.isShiftKeyDown(),
                target.isUsingItem(),
                target.isUsingItem() ? target.getUsedItemHand() : InteractionHand.MAIN_HAND
        ));
    }

    private static void syncRemoteChunks(ServerPlayer controller, ServerPlayer target, boolean force) {
        if (!(target.level() instanceof ServerLevel world)) {
            return;
        }
        ChunkPos center = new ChunkPos(target.blockPosition());
        ChunkPos previous = REMOTE_CHUNK_CENTERS.get(controller.getUUID());
        if (!force && center.equals(previous)) {
            return;
        }
        REMOTE_CHUNK_CENTERS.put(controller.getUUID(), center);

        for (int dx = -REMOTE_CHUNK_RADIUS; dx <= REMOTE_CHUNK_RADIUS; dx++) {
            for (int dz = -REMOTE_CHUNK_RADIUS; dz <= REMOTE_CHUNK_RADIUS; dz++) {
                LevelChunk chunk = world.getChunkSource().getChunkNow(center.x + dx, center.z + dz);
                if (chunk == null) {
                    continue;
                }
                ServerPlayNetworking.send(controller, new PortalPackets.RemoteChunkS2C(
                        target.blockPosition(),
                        world.getGameTime(),
                        chunk
                ));
            }
        }
    }

    private static boolean canContinue(ServerPlayer controller, ServerPlayer target) {
        return controller != null
                && target != null
                && controller.isAlive()
                && target.isAlive()
                && controller.level() == target.level();
    }

    private static void attackFromTarget(ServerPlayer target) {
        EntityHitResult entityHit = raycastEntityRespectingBlocks(target);
        if (entityHit != null) {
            target.attack(entityHit.getEntity());
            target.swing(InteractionHand.MAIN_HAND, true);
        }
    }

    private static void useFromTarget(ServerPlayer target) {
        EntityHitResult entityHit = raycastEntityRespectingBlocks(target);
        if (entityHit != null && tryUseEntity(target, entityHit)) {
            return;
        }

        HitResult blockHit = target.pick(target.blockInteractionRange(), 0.0F, false);
        if (blockHit instanceof BlockHitResult hit && blockHit.getType() == HitResult.Type.BLOCK && tryUseBlock(target, hit)) {
            return;
        }

        tryUseItem(target);
    }

    private static boolean tryUseEntity(ServerPlayer target, EntityHitResult hit) {
        Entity entity = hit.getEntity();
        Vec3 localHit = hit.getLocation().subtract(entity.position());
        for (InteractionHand hand : InteractionHand.values()) {
            InteractionResult atLocation = entity.interactAt(target, localHit, hand);
            if (atLocation.consumesAction()) {
                swingForInteractionResult(target, hand, atLocation);
                return true;
            }
            InteractionResult result = target.interactOn(entity, hand);
            if (result.consumesAction()) {
                swingForInteractionResult(target, hand, result);
                return true;
            }
        }
        return false;
    }

    private static boolean tryUseBlock(ServerPlayer target, BlockHitResult hit) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = target.getItemInHand(hand);
            InteractionResult result = target.gameMode.useItemOn(target, target.level(), stack, hand, hit);
            if (result.consumesAction()) {
                swingForInteractionResult(target, hand, result);
                syncBlockFeedback(target, hit);
                return true;
            }
        }
        return false;
    }

    private static void syncBlockFeedback(ServerPlayer target, BlockHitResult hit) {
        syncBlockFeedback(target, hit.getBlockPos(), hit.getDirection());
    }

    private static void syncBlockFeedback(ServerPlayer target, BlockPos clicked, Direction side) {
        ServerPlayer controller = getController(target);
        if (controller == null || !(target.level() instanceof ServerLevel world)) {
            return;
        }

        sendBlockFeedback(controller, world, clicked);
        sendBlockFeedback(controller, world, clicked.relative(side));
        sendBlockFeedback(controller, world, clicked.above());
        sendBlockFeedback(controller, world, clicked.below());
    }

    private static void sendBlockFeedback(ServerPlayer controller, ServerLevel world, BlockPos pos) {
        controller.connection.send(new ClientboundBlockUpdatePacket(pos, world.getBlockState(pos)));
        BlockEntity blockEntity = world.getBlockEntity(pos);
        if (blockEntity == null) {
            return;
        }
        var packet = blockEntity.getUpdatePacket();
        if (packet != null) {
            controller.connection.send(packet);
        }
    }

    private static boolean isObservedChunk(ServerPlayer target, BlockPos pos) {
        ChunkPos center = new ChunkPos(target.blockPosition());
        ChunkPos changed = new ChunkPos(pos);
        return Math.abs(center.x - changed.x) <= REMOTE_CHUNK_RADIUS
                && Math.abs(center.z - changed.z) <= REMOTE_CHUNK_RADIUS;
    }

    private static boolean tryUseItem(ServerPlayer target) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = target.getItemInHand(hand);
            InteractionResult result = target.gameMode.useItem(target, target.level(), stack, hand);
            if (result.consumesAction()) {
                swingForInteractionResult(target, hand, result);
                return true;
            }
        }
        return false;
    }

    private static void swingForInteractionResult(ServerPlayer target, InteractionHand hand, InteractionResult result) {
        if (result instanceof InteractionResult.Success success
                && success.swingSource() != InteractionResult.SwingSource.NONE) {
            target.swing(hand, true);
        }
    }

    private static void swapOffhandFromTarget(ServerPlayer target) {
        if (target.isSpectator()) {
            return;
        }
        ItemStack offhand = target.getItemInHand(InteractionHand.OFF_HAND);
        target.setItemInHand(InteractionHand.OFF_HAND, target.getItemInHand(InteractionHand.MAIN_HAND));
        target.setItemInHand(InteractionHand.MAIN_HAND, offhand);
        target.stopUsingItem();
    }

    private static void dropFromTarget(ServerPlayer target, boolean entireStack) {
        if (!target.isSpectator()) {
            target.drop(entireStack);
        }
    }

    private static EntityHitResult raycastEntityRespectingBlocks(ServerPlayer target) {
        EntityHitResult entityHit = RaycastHelper.raycastEntity(target, target.entityInteractionRange());
        if (entityHit == null) {
            return null;
        }
        HitResult blockHit = target.pick(target.blockInteractionRange(), 0.0F, false);
        double entityDistanceSq = entityHit.getLocation().distanceToSqr(target.getEyePosition());
        double blockDistanceSq = blockHit.getType() == HitResult.Type.BLOCK
                ? blockHit.getLocation().distanceToSqr(target.getEyePosition())
                : Double.MAX_VALUE;
        return entityDistanceSq <= blockDistanceSq ? entityHit : null;
    }

    private static boolean keepControllerWandLocked(ServerPlayer controller, Session session) {
        if (session.wandSlot() < 0) {
            return true;
        }
        if (!controller.getInventory().getItem(session.wandSlot()).is(PossessionFeature.POSSESSION_ITEM)) {
            return false;
        }
        controller.getInventory().setSelectedSlot(session.wandSlot());
        return true;
    }

    private record Session(UUID controllerUuid, UUID targetUuid, int wandSlot, boolean targetWasFlying,
                           boolean targetWasNoGravity, Input input, float yaw, float pitch,
                           int lastInputSequence, long lastInputTick, long lastUseTick) {
        private Session withInput(int sequence, Input input, float yaw, float pitch, long tick) {
            return new Session(
                    controllerUuid,
                    targetUuid,
                    wandSlot,
                    targetWasFlying,
                    targetWasNoGravity,
                    input,
                    yaw,
                    pitch,
                    sequence,
                    tick,
                    lastUseTick
            );
        }

        private Session withUseTick(long tick) {
            return new Session(
                    controllerUuid,
                    targetUuid,
                    wandSlot,
                    targetWasFlying,
                    targetWasNoGravity,
                    input,
                    yaw,
                    pitch,
                    lastInputSequence,
                    lastInputTick,
                    tick
            );
        }
    }

    private record BreakingState(BlockPos pos, Direction direction, long startTick) {
        private boolean matches(BlockPos otherPos, Direction otherDirection) {
            return pos.equals(otherPos) && direction == otherDirection;
        }
    }
}
