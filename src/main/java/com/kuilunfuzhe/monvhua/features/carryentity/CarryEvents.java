package com.kuilunfuzhe.monvhua.features.carryentity;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.kuilunfuzhe.monvhua.event.tag_pitch;
import com.kuilunfuzhe.monvhua.features.hold_hands.HoldHandsManager;
import com.kuilunfuzhe.monvhua.network.carryentity.CarryTransformPackets;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets;
import com.kuilunfuzhe.monvhua.network.openback.CarryEntityPayload;
import com.kuilunfuzhe.monvhua.network.openback.PlaceCarriedEntityPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import com.kuilunfuzhe.monvhua.features.block.body.BodyPartManager;

import java.util.Map;

/**
 * 搬运事件注册中心。
 * 注册服务端刻搬运更新、摔落伤害共享、断线清理、网络包接收
 * （搬运请求/放下请求）、以及 /carry-xp-rate 命令。
 */
public class CarryEvents {
	/**
	 * 注册所有搬运相关的事件监听器和网络包处理器。
	 * 包括：摔落伤害分摊、服务端刻搬运更新（位置/挣扎/经验消耗/沉重感缓慢效果）、
	 * 断线清理、搬运/放下网络包、/carry-xp-rate 命令。
	 */
	public static void register() {
        CarryEffort.initialize();
		// 搬运者和被搬运者之间的摔落伤害共享
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			if (source.is(DamageTypes.FALL) && entity instanceof ServerPlayer carrier) {
				CarryManager.CarriedEntityData data = CarryManager.CARRIED_ENTITIES.get(carrier);
				if (data != null) {
					CarryManager.handleFallDamage(carrier, data.entity, damageTaken);
				}
			}
		});

		// 服务端刻：搬运位置更新、挣扎、经验消耗
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Map.Entry<ServerPlayer, CarryManager.CarriedEntityData> entry : CarryManager.CARRIED_ENTITIES.entrySet()) {
				CarryManager.tickCarried(entry.getKey(), entry.getValue());
			}
			CarryManager.cleanupCooldowns();

			// 沉重感：持有肢体物品的 kebao 玩家获得缓慢效果
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				if (p.getTags().contains("kebao") && !p.isCreative()) {
					ItemStack held = p.getMainHandItem();
					if (!held.isEmpty() && (
						BodyPartManager.isCombinedBodyItem(held) ||
						BodyPartManager.BODY_PART_DISPLAY_ITEMS.contains(held.getItem())
					)) {
						if (!p.getTags().contains("qiangzhiai") && !p.getTags().contains("strong_power")) {
							p.addEffect(new MobEffectInstance(
								MobEffects.SLOWNESS, 40, 0, false, false, true
							));
						}
					}
				}
			}
		});

		// 断开连接清理
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			HoldHandsManager.cleanupForDisconnect(player);
			CarryManager.cleanupForDisconnect(player);
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			CarryTransformConfig.syncTo(handler.getPlayer());
			CarryManager.syncAllCarryPosesTo(handler.getPlayer());
			HoldHandsManager.syncAllTo(handler.getPlayer());
		});

		EntityTrackingEvents.START_TRACKING.register(CarryManager::syncTrackedPrincessHeadView);
		ServerPlayNetworking.registerGlobalReceiver(PrincessHeadViewPackets.InputC2S.ID, (packet, context) -> {
			CarryManager.receivePrincessHeadView(context.player(), packet);
		});

		// 搬运实体请求
		ServerPlayNetworking.registerGlobalReceiver(CarryTransformPackets.RequestConfigC2S.ID, (packet, context) -> {
			CarryTransformConfig.syncTo(context.player());
		});

		ServerPlayNetworking.registerGlobalReceiver(CarryTransformPackets.UpdateC2S.ID, (packet, context) -> {
			context.server().execute(() -> updateCarryTransform(context.player(), packet));
		});

		ServerPlayNetworking.registerGlobalReceiver(CarryEntityPayload.ID, (payload, context) -> {
			ServerPlayer carrier = context.player();
			if (com.kuilunfuzhe.monvhua.features.forensics.CorpseCarryService.isCarrying(carrier.getUUID())) return;
			if (!carrier.isShiftKeyDown()) return;
			if (!carrier.getMainHandItem().isEmpty() || !carrier.getOffhandItem().isEmpty()) return;
			if (!carrier.isCreative() && !carrier.getTags().contains("kebao")) {
				carrier.displayClientMessage(Component.literal("§c还无法抱起§k12§r"), false);
				return;
			}
			ServerLevel world = (ServerLevel) carrier.level();
			Entity target = world.getEntity(payload.entityId());
			if (target == null) return;
			if (com.kuilunfuzhe.monvhua.features.forensics.CorpseCarryService.isCarrying(target.getUUID())) return;

			// 检查冷却
			Long cooldownEnd = CarryManager.CARRIED_COOLDOWN.get(target);
			if (cooldownEnd != null && cooldownEnd > System.currentTimeMillis()) {
				carrier.displayClientMessage(Component.literal("§c哈..哈~...待会再抱吧，剩余" + ((cooldownEnd - System.currentTimeMillis()) / 1000 + 1) + "秒"), false);
				return;
			}

			CarryManager.CarriedEntityData currentData = CarryManager.CARRIED_ENTITIES.get(carrier);
			if (currentData != null && currentData.entity == target) {
				CarryManager.releaseCarried(carrier, target, true);
				carrier.displayClientMessage(Component.literal("§a放下了" + tag_pitch.entityDisplayName(target)), false);
				return;
			}

			if (CarryManager.CARRIED_ENTITIES.containsKey(carrier)) {
				carrier.displayClientMessage(Component.literal("§c已经抱了一个，先放下她"), false);
				return;
			}
			if (CarryManager.isCarried(target)) {
				carrier.displayClientMessage(Component.literal("§c§k1234§r已经被别人抱起了"), false);
				return;
			}

			if (!(target instanceof LivingEntity)) {
				carrier.displayClientMessage(Component.literal("§c只能抱起活物"), false);
				return;
			}
			/* 内置起抱体力检查已停用，查询接口仍可由外部调用。
			if (!CarryManager.hasCarryExperience(carrier)) {
				carrier.displayClientMessage(Component.literal("§c体力不足，无法抱起"), false);
				return;
			}
			*/

			if (target instanceof ServerPlayer carriedPlayer) {
				if (CarryManager.CARRIED_ENTITIES.containsKey(carriedPlayer)) {
					carrier.displayClientMessage(Component.literal("§c§k1§r正在抱起其他存在，无法抱起"), false);
					return;
				}
			}

			CarryManager.CarriedEntityData carriedData = CarryManager.CarriedEntityData.capture(target);
			if (target instanceof ServerPlayer carriedPlayer) {
				carriedPlayer.setNoGravity(true);
				carriedPlayer.getAbilities().flying = true;
				carriedPlayer.getAbilities().mayfly = true;
				carriedPlayer.getAbilities().invulnerable = true;
				carriedPlayer.onUpdateAbilities();
				Vec3 initialPos = CarryManager.findSafeCarryPosition(carrier, carriedPlayer);
				carriedPlayer.teleportTo(initialPos.x, initialPos.y, initialPos.z);

				carriedPlayer.displayClientMessage(Component.literal("§e你被 " + tag_pitch.entityDisplayName(carrier) + " 抱起来了，按潜行键挣脱"), false);
			}

			if (target instanceof Mob mob) {
				mob.setNoAi(true);
				mob.getNavigation().stop();
			}
			target.stopRiding();
			target.setNoGravity(true);
			target.setSilent(true);

			CarryManager.CARRIED_ENTITIES.put(carrier, carriedData);
			CarryManager.CARRIED_BY.put(target, carrier);
			CarryManager.syncCarryPose(carrier, target, true);
			carrier.displayClientMessage(Component.literal("§a你抱起了 " + tag_pitch.entityDisplayName(target)), false);
		});

		// 放下被搬运实体请求
		ServerPlayNetworking.registerGlobalReceiver(PlaceCarriedEntityPayload.ID, (payload, context) -> {
			ServerPlayer carrier = context.player();
            if(com.kuilunfuzhe.monvhua.features.forensics.CorpseCarryService.isCarrying(carrier.getUUID())){com.kuilunfuzhe.monvhua.features.forensics.CorpseCarryService.handle(carrier,-1,true);return;}
			CarryManager.CarriedEntityData data = CarryManager.CARRIED_ENTITIES.get(carrier);
			if (data == null) return;
			Entity carried = data.entity;
			CarryManager.releaseCarried(carrier, carried, true);
			if (carried.isAlive()) {
				carrier.displayClientMessage(Component.literal("§a放下了抱起的实体"), false);
			} else {
				carrier.displayClientMessage(Component.literal("§c实体已经死亡，无法放下"), false);
			}
		});

		// Keep the stamina setting and its XP alias available to external integrations.
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			registerCarryTransformCommands(dispatcher);
			dispatcher.register(Commands.literal("carry-stamina-rate_搬运耐力倍率")
					.requires(source -> source.hasPermission(2))
					.then(Commands.argument("amount", IntegerArgumentType.integer(0, 100))
							.executes(ctx -> setCarryStaminaDrainRate(ctx, IntegerArgumentType.getInteger(ctx, "amount"))))
					.executes(ctx -> showCarryStaminaDrainRate(ctx)));
			dispatcher.register(Commands.literal("carry-xp-rate_搬运经验倍率")
					.requires(source -> source.hasPermission(2))
					.then(Commands.argument("amount", IntegerArgumentType.integer(0, 100))
							.executes(ctx -> setCarryStaminaDrainRate(ctx, IntegerArgumentType.getInteger(ctx, "amount"))))
					.executes(ctx -> showCarryStaminaDrainRate(ctx)));
			dispatcher.register(Commands.literal("carry-pose_搬运姿势")
					.requires(source -> source.getEntity() instanceof ServerPlayer)
					.then(Commands.literal("princess_公主抱")
							.executes(ctx -> setCarryPoseMode(ctx, CarryManager.CarryPoseMode.PRINCESS)))
					.then(Commands.literal("drag_拖拽")
							.executes(ctx -> setCarryPoseMode(ctx, CarryManager.CarryPoseMode.DRAG)))
					.then(Commands.literal("toggle_切换")
							.executes(ctx -> toggleCarryPoseMode(ctx)))
					.executes(ctx -> showCarryPoseMode(ctx)));
		});
	}

	private static void registerCarryTransformCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(buildCarryTransformCommand("monvhua-carry-pose-transform_搬运姿势变换", CarryTransformPackets.TARGET_POSE));
		dispatcher.register(buildCarryTransformCommand("monvhua-carry-view-transform_搬运视角变换", CarryTransformPackets.TARGET_VIEW));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> buildCarryTransformCommand(String name, int target) {
		LiteralArgumentBuilder<CommandSourceStack> root = addCarryTransformActions(
				Commands.literal(name),
				CarryTransformPackets.POSE_PRINCESS,
				target
		);
		root.then(addCarryTransformActions(Commands.literal("princess_公主抱"), CarryTransformPackets.POSE_PRINCESS, target));
		root.then(addCarryTransformActions(Commands.literal("drag_拖拽"), CarryTransformPackets.POSE_DRAG, target));
		return root;
	}

	private static LiteralArgumentBuilder<CommandSourceStack> addCarryTransformActions(
			LiteralArgumentBuilder<CommandSourceStack> root,
			int poseMode,
			int target
	) {
		return root
				.then(buildCarryTransformAction("set_设置", poseMode, target, CarryTransformPackets.ACTION_SET))
				.then(buildCarryTransformAction("add_追加", poseMode, target, CarryTransformPackets.ACTION_ADD))
				.then(Commands.literal("reset_重置")
						.executes(ctx -> resetCarryTransform(ctx, poseMode, target)))
				.executes(ctx -> showCarryTransform(ctx, poseMode, target));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> buildCarryTransformAction(String name, int poseMode, int target, int action) {
		return Commands.literal(name)
				.then(Commands.argument("x", FloatArgumentType.floatArg())
						.then(Commands.argument("y", FloatArgumentType.floatArg())
								.then(Commands.argument("z", FloatArgumentType.floatArg())
										.then(Commands.argument("pitch", FloatArgumentType.floatArg())
												.then(Commands.argument("yaw", FloatArgumentType.floatArg())
														.then(Commands.argument("roll", FloatArgumentType.floatArg())
																.executes(ctx -> applyCarryTransformCommand(
																		ctx,
																		poseMode,
																		target,
																		action,
																		FloatArgumentType.getFloat(ctx, "x"),
																		FloatArgumentType.getFloat(ctx, "y"),
																		FloatArgumentType.getFloat(ctx, "z"),
																		FloatArgumentType.getFloat(ctx, "pitch"),
																		FloatArgumentType.getFloat(ctx, "yaw"),
																		FloatArgumentType.getFloat(ctx, "roll")
																))))))));
	}

	private static void updateCarryTransform(ServerPlayer player, CarryTransformPackets.UpdateC2S packet) {
		if (player == null || (packet.target() != CarryTransformPackets.TARGET_POSE && packet.target() != CarryTransformPackets.TARGET_VIEW)) {
			return;
		}
		int poseMode = CarryTransformConfig.sanitizePoseMode(packet.poseMode());
		CarryTransformConfig config = CarryTransformConfig.applyRequest(packet);
		CarryTransformConfig.syncToAll(player.getServer());
		player.displayClientMessage(Component.literal("Carry " + CarryTransformConfig.poseModeName(poseMode) + " " + carryTransformTargetName(packet.target()) + " transform synced: " + carryTransformFormat(config, poseMode, packet.target())), true);
	}

	private static int applyCarryTransformCommand(CommandContext<CommandSourceStack> ctx, int poseMode, int target, int action, float x, float y, float z, float pitch, float yaw, float roll) {
		CarryTransformConfig config;
		if (target == CarryTransformPackets.TARGET_VIEW) {
			config = action == CarryTransformPackets.ACTION_ADD
					? CarryTransformConfig.addViewTransform(poseMode, x, y, z, pitch, yaw, roll)
					: CarryTransformConfig.setViewTransform(poseMode, x, y, z, pitch, yaw, roll);
		} else {
			config = action == CarryTransformPackets.ACTION_ADD
					? CarryTransformConfig.addPoseTransform(poseMode, x, y, z, pitch, yaw, roll)
					: CarryTransformConfig.setPoseTransform(poseMode, x, y, z, pitch, yaw, roll);
		}
		return finishCarryTransformCommand(ctx, poseMode, target, config);
	}

	private static int resetCarryTransform(CommandContext<CommandSourceStack> ctx, int poseMode, int target) {
		CarryTransformConfig config = target == CarryTransformPackets.TARGET_VIEW
				? CarryTransformConfig.resetViewTransform(poseMode)
				: CarryTransformConfig.resetPoseTransform(poseMode);
		return finishCarryTransformCommand(ctx, poseMode, target, config);
	}

	private static int showCarryTransform(CommandContext<CommandSourceStack> ctx, int poseMode, int target) {
		ctx.getSource().sendSystemMessage(Component.literal("Carry " + CarryTransformConfig.poseModeName(poseMode) + " " + carryTransformTargetName(target) + " transform: " + carryTransformFormat(CarryTransformConfig.getInstance(), poseMode, target)));
		return 1;
	}

	private static int finishCarryTransformCommand(CommandContext<CommandSourceStack> ctx, int poseMode, int target, CarryTransformConfig config) {
		CarryTransformConfig.syncToAll(ctx.getSource().getServer());
		ctx.getSource().sendSystemMessage(Component.literal("Carry " + CarryTransformConfig.poseModeName(poseMode) + " " + carryTransformTargetName(target) + " transform synced: " + carryTransformFormat(config, poseMode, target)));
		return 1;
	}

	private static String carryTransformTargetName(int target) {
		return target == CarryTransformPackets.TARGET_VIEW ? "view" : "pose";
	}

	private static String carryTransformFormat(CarryTransformConfig config, int poseMode, int target) {
		return target == CarryTransformPackets.TARGET_VIEW ? config.formatView(poseMode) : config.formatPose(poseMode);
	}

	private static int setCarryPoseMode(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx, CarryManager.CarryPoseMode mode) {
		if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
			return 0;
		}
		CarryManager.setCarryPoseMode(player, mode);
		ctx.getSource().sendSystemMessage(Component.literal("Carry pose: " + mode.displayName()));
		return 1;
	}

	private static int toggleCarryPoseMode(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx) {
		if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
			return 0;
		}
		CarryManager.CarryPoseMode mode = CarryManager.toggleCarryPoseMode(player);
		ctx.getSource().sendSystemMessage(Component.literal("Carry pose: " + mode.displayName()));
		return 1;
	}

	private static int showCarryPoseMode(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx) {
		if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
			return 0;
		}
		CarryManager.CarryPoseMode mode = CarryManager.getCarryPoseMode(player);
		ctx.getSource().sendSystemMessage(Component.literal("Carry pose: " + mode.displayName() + " (/carry-pose_搬运姿势 princess_公主抱|drag_拖拽|toggle_切换)"));
		return 1;
	}

	private static int setCarryStaminaDrainRate(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx, int amount) {
		CarryManager.CARRY_STAMINA_DRAIN_RATE = amount;
		ctx.getSource().sendSystemMessage(Component.literal("§a外部抱人体力阈值已设置为 " + amount + " 分，内置扣除已停用"));
		return 1;
	}

	private static int showCarryStaminaDrainRate(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx) {
		ctx.getSource().sendSystemMessage(Component.literal("§e当前外部抱人体力阈值为 " + CarryManager.CARRY_STAMINA_DRAIN_RATE + " 分，内置扣除已停用"));
		return 1;
	}
}
