package com.kuilunfuzhe.monvhua.features.carryentity;

import com.kuilunfuzhe.monvhua.event.tag_pitch;
// import com.kuilunfuzhe.monvhua.features.floating.floating;
import com.kuilunfuzhe.monvhua.features.swing.SwingEntity;
import com.kuilunfuzhe.monvhua.network.carryentity.CarryPoseSyncS2CPacket;
import com.kuilunfuzhe.monvhua.network.carryentity.PrincessHeadViewPackets;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CarryManager {
	private static final double CARRIED_ENTITY_FORWARD_DISTANCE = 1.2D;
	private static final double CARRIED_PLAYER_FORWARD_DISTANCE = 1.5D;
	private static final double CARRY_Y_OFFSET = 0.8D;
	private static final double CARRY_BOX_EPSILON = 1.0E-7D;
	private static final String STAMINA_OBJECTIVE = "stamina";
	private static final float DRAG_CARRIED_PITCH = 90.0F;

	public enum CarryPoseMode {
		PRINCESS(CarryPoseSyncS2CPacket.POSE_CARRIED, "princess"),
		DRAG(CarryPoseSyncS2CPacket.POSE_CARRIED_DRAG, "drag");

		private final int carriedPacketPose;
		private final String displayName;

		CarryPoseMode(int carriedPacketPose, String displayName) {
			this.carriedPacketPose = carriedPacketPose;
			this.displayName = displayName;
		}

		public int carriedPacketPose() {
			return carriedPacketPose;
		}

		public String displayName() {
			return displayName;
		}

		public CarryPoseMode next() {
			return this == PRINCESS ? DRAG : PRINCESS;
		}
	}

	// 搬运者 -> 被搬运实体数据
	public static final Map<ServerPlayer, CarriedEntityData> CARRIED_ENTITIES = new ConcurrentHashMap<>();
	// 被搬运实体 -> 搬运者（用于快速挣扎查找）
	public static final Map<Entity, ServerPlayer> CARRIED_BY = new ConcurrentHashMap<>();
	// 搬运冷却：实体 -> 冷却结束时间戳
	public static final Map<Entity, Long> CARRIED_COOLDOWN = new ConcurrentHashMap<>();
	// 挣扎计数器：被搬运实体 -> 当前潜行次数
	public static final Map<Entity, Integer> STRUGGLE_COUNTER = new ConcurrentHashMap<>();
	// 经验消耗：搬运者 -> 累积刻数
	public static final Map<ServerPlayer, Integer> CARRY_STAMINA_TICK_COUNTER = new ConcurrentHashMap<>();
	public static int CARRY_STAMINA_DRAIN_RATE = 1;

	private static final Set<UUID> FALL_DAMAGE_PROCESSING = ConcurrentHashMap.newKeySet();
	private static final Map<UUID, CarryPoseMode> CARRY_POSE_MODES = new ConcurrentHashMap<>();
	private static int nextPrincessHeadViewSessionId;

	public static class CarriedEntityData {
		public final Entity entity;
		public final boolean originalFlying;
		public final boolean originalAllowFlying;
		public final boolean originalInvulnerable;
		public final boolean originalNoGravity;
		public final boolean originalSilent;
		public final boolean originalEntityInvulnerable;
		public final boolean originalMobAiDisabled;
		// public final boolean originalServerFloating;
		private PrincessHeadView princessHeadView;

		public CarriedEntityData(Entity entity) {
			this(entity, false, false, false,
					entity != null && entity.isNoGravity(),
					entity != null && entity.isSilent(),
					entity != null && entity.isInvulnerable(),
					entity instanceof Mob mob && mob.isNoAi() /*,
					entity instanceof ServerPlayer player && floating.isFloatingServer(player.getUUID()) */);
		}

		public CarriedEntityData(Entity entity, boolean originalFlying, boolean originalAllowFlying, boolean originalInvulnerable) {
			this(entity, originalFlying, originalAllowFlying, originalInvulnerable,
					entity != null && entity.isNoGravity(),
					entity != null && entity.isSilent(),
					entity != null && entity.isInvulnerable(),
					entity instanceof Mob mob && mob.isNoAi() /*,
					entity instanceof ServerPlayer player && floating.isFloatingServer(player.getUUID()) */);
		}

		public CarriedEntityData(Entity entity, boolean originalFlying, boolean originalAllowFlying, boolean originalInvulnerable,
								 boolean originalNoGravity, boolean originalSilent, boolean originalEntityInvulnerable, boolean originalMobAiDisabled
								 /*, boolean originalServerFloating */) {
			this.entity = entity;
			this.originalFlying = originalFlying;
			this.originalAllowFlying = originalAllowFlying;
			this.originalInvulnerable = originalInvulnerable;
			this.originalNoGravity = originalNoGravity;
			this.originalSilent = originalSilent;
			this.originalEntityInvulnerable = originalEntityInvulnerable;
			this.originalMobAiDisabled = originalMobAiDisabled;
			// this.originalServerFloating = originalServerFloating;
		}

		public static CarriedEntityData capture(Entity entity) {
			boolean originalFlying = false;
			boolean originalAllowFlying = false;
			boolean originalInvulnerable = false;
			if (entity instanceof ServerPlayer player) {
				originalFlying = player.getAbilities().flying;
				originalAllowFlying = player.getAbilities().mayfly;
				originalInvulnerable = player.getAbilities().invulnerable;
			}
			return new CarriedEntityData(
					entity,
					originalFlying,
					originalAllowFlying,
					originalInvulnerable,
					entity != null && entity.isNoGravity(),
					entity != null && entity.isSilent(),
					entity != null && entity.isInvulnerable(),
					entity instanceof Mob mob && mob.isNoAi()
					/*, entity instanceof ServerPlayer player && floating.isFloatingServer(player.getUUID()) */
			);
		}
	}

	public static int getStruggleThreshold(ServerPlayer carrier, Entity carried) {
		if (!carrier.getTags().contains("qiangzhiai")) return 1;
		if (carried instanceof ServerPlayer carriedPlayer) {
			if (carriedPlayer.getTags().contains("qiangzhiai")) return 1;
			if (carriedPlayer.getTags().contains("strong_power")) return 100;
		}
		return 300;
	}

	/** Checks whether the legacy stamina rule applies to this carrier for external callers. */
	public static boolean shouldDrainCarryExperience(ServerPlayer carrier) {
		return CARRY_STAMINA_DRAIN_RATE > 0 && !carrier.isCreative() && carrier.getTags().contains("kebao");
	}

	/** Checks the legacy scoreboard threshold for external callers without changing the score. */
	public static boolean hasCarryExperience(ServerPlayer carrier) {
		return !shouldDrainCarryExperience(carrier) || getCarryStaminaScore(carrier) >= CARRY_STAMINA_DRAIN_RATE;
	}

	/**
	 * Returns the current carrier of a server-side entity, or null if the entity is not being held or dragged.
	 * Use the client carry pose state for client-side queries.
	 */
	public static ServerPlayer getCarrier(Entity entity) {
		return CARRIED_BY.get(entity);
	}

	/** Returns whether a server-side entity is currently being held or dragged. */
	public static boolean isCarried(Entity entity) {
		return getCarrier(entity) != null;
	}

	public static CarryPoseMode getCarryPoseMode(ServerPlayer player) {
		return CARRY_POSE_MODES.getOrDefault(player.getUUID(), CarryPoseMode.PRINCESS);
	}

	public static CarryPoseMode setCarryPoseMode(ServerPlayer player, CarryPoseMode mode) {
		CARRY_POSE_MODES.put(player.getUUID(), mode);
		CarriedEntityData data = CARRIED_ENTITIES.get(player);
		if (data != null) {
			syncCarryPose(player, data.entity, true);
		}
		return mode;
	}

	public static CarryPoseMode toggleCarryPoseMode(ServerPlayer player) {
		return setCarryPoseMode(player, getCarryPoseMode(player).next());
	}

	public static void syncCarryPose(ServerPlayer carrier, Entity carried, boolean active) {
		CarriedEntityData data = CARRIED_ENTITIES.get(carrier);
		if (data != null && data.entity == carried) {
			if (active && getCarryPoseMode(carrier) == CarryPoseMode.PRINCESS && carried instanceof ServerPlayer player
					&& ServerPlayNetworking.canSend(player, PrincessHeadViewPackets.StateS2C.ID)) {
				if (data.princessHeadView == null) {
					data.princessHeadView = new PrincessHeadView(carried.getId(), carrier.getId(), ++nextPrincessHeadViewSessionId);
				}
			} else {
				data.princessHeadView = null;
			}
		}
		MinecraftServer server = carrier.getServer();
		if (server == null) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sendCarryPose(player, carrier, carried, active);
			if (active && data != null && data.princessHeadView != null) {
				sendPrincessHeadView(player, data.princessHeadView.current());
			}
		}
	}

	public static void syncAllCarryPosesTo(ServerPlayer receiver) {
		for (Map.Entry<ServerPlayer, CarriedEntityData> entry : CARRIED_ENTITIES.entrySet()) {
			CarriedEntityData data = entry.getValue();
			sendCarryPose(receiver, entry.getKey(), data.entity, true);
			if (data.princessHeadView != null) {
				sendPrincessHeadView(receiver, data.princessHeadView.current());
			}
		}
	}

	static void syncTrackedPrincessHeadView(Entity carried, ServerPlayer receiver) {
		CarriedEntityData data = getCarriedEntityData(carried);
		if (data != null && data.princessHeadView != null) {
			sendPrincessHeadView(receiver, data.princessHeadView.current());
		}
	}

	public static void receivePrincessHeadView(ServerPlayer sender, PrincessHeadViewPackets.InputC2S packet) {
		CarriedEntityData data = getCarriedEntityData(sender);
		if (data != null && data.princessHeadView != null) {
			data.princessHeadView.receive(packet);
		}
	}

	private static CarriedEntityData getCarriedEntityData(Entity carried) {
		ServerPlayer carrier = getCarrier(carried);
		if (carrier == null) return null;
		CarriedEntityData data = CARRIED_ENTITIES.get(carrier);
		return data != null && data.entity == carried ? data : null;
	}

	private static void publishPrincessHeadView(ServerPlayer carrier, CarriedEntityData data) {
		if (data.princessHeadView == null) return;
		PrincessHeadViewPackets.StateS2C packet = data.princessHeadView.commit();
		if (packet == null) return;
		Collection<ServerPlayer> tracking = PlayerLookup.tracking(data.entity);
		for (ServerPlayer player : tracking) {
			if (player != data.entity) {
				sendPrincessHeadView(player, packet);
			}
		}
		if (!tracking.contains(carrier)) {
			sendPrincessHeadView(carrier, packet);
		}
	}

	private static void sendPrincessHeadView(ServerPlayer receiver, PrincessHeadViewPackets.StateS2C packet) {
		if (ServerPlayNetworking.canSend(receiver, PrincessHeadViewPackets.StateS2C.ID)) {
			ServerPlayNetworking.send(receiver, packet);
		}
	}

	private static void sendCarryPose(ServerPlayer receiver, ServerPlayer carrier, Entity carried, boolean active) {
		int carrierPose = active ? CarryPoseSyncS2CPacket.POSE_CARRIER : CarryPoseSyncS2CPacket.POSE_NONE;
		int carriedPose = active ? getCarryPoseMode(carrier).carriedPacketPose() : CarryPoseSyncS2CPacket.POSE_NONE;
		ServerPlayNetworking.send(receiver, new CarryPoseSyncS2CPacket(carrier.getId(), carrierPose, active ? carried.getId() : -1));
		ServerPlayNetworking.send(receiver, new CarryPoseSyncS2CPacket(carried.getId(), carriedPose, active ? carrier.getId() : -1));
	}

	public static void releaseCarried(ServerPlayer carrier, Entity carried) {
		releaseCarried(carrier, carried, false);
	}

	public static void releaseCarried(ServerPlayer carrier, Entity carried, boolean trySwingSeat) {
		CarriedEntityData data = CARRIED_ENTITIES.get(carrier);
		syncCarryPose(carrier, carried, false);
		CARRIED_ENTITIES.remove(carrier);
		CARRIED_BY.remove(carried);
		STRUGGLE_COUNTER.remove(carried);
		CARRY_STAMINA_TICK_COUNTER.remove(carrier);
		CARRIED_COOLDOWN.put(carried, System.currentTimeMillis() + 5000);
		restoreCarriedState(carried, data);
		if (carried.isAlive()) {
			if (trySwingSeat && carried instanceof ServerPlayer carriedPlayer
					&& SwingEntity.trySeatCarried(carrier, carriedPlayer)) {
				return;
			}
			Vec3 pos = findSafeReleasePosition(carrier, carried, 0.5D);
			carried.snapTo(pos.x, pos.y, pos.z, carried.getYRot(), carried.getXRot());
			if (carried instanceof ServerPlayer carriedPlayer) {
				carriedPlayer.teleportTo(pos.x, pos.y, pos.z);
			}
		}
	}

	public static void restoreCarriedState(Entity carried, CarriedEntityData data) {
		if (carried == null) {
			return;
		}
		carried.setNoGravity(data != null && data.originalNoGravity);
		carried.setSilent(data != null && data.originalSilent);
		carried.setInvulnerable(data != null && data.originalEntityInvulnerable);
		carried.setDeltaMovement(Vec3.ZERO);
		carried.fallDistance = 0.0F;
		if (carried instanceof Mob mob) {
			mob.setNoAi(data != null && data.originalMobAiDisabled);
			if (!mob.isNoAi()) {
				mob.getNavigation().stop();
			}
		}
		if (carried instanceof ServerPlayer carriedPlayer) {
			if (data != null) {
				// floating.setServerFloating(carriedPlayer.getUUID(), data.originalServerFloating);
				carriedPlayer.getAbilities().flying = data.originalFlying;
				carriedPlayer.getAbilities().mayfly = data.originalAllowFlying;
				carriedPlayer.getAbilities().invulnerable = data.originalInvulnerable;
			} else if (!carriedPlayer.isCreative() && !carriedPlayer.isSpectator()) {
				// floating.setServerFloating(carriedPlayer.getUUID(), false);
				carriedPlayer.getAbilities().flying = false;
				carriedPlayer.getAbilities().mayfly = false;
				carriedPlayer.getAbilities().invulnerable = false;
			}
			carriedPlayer.onUpdateAbilities();
		}
	}

	public static boolean handleFallDamage(ServerPlayer carrier, Entity carried, float damageTaken) {
		if (FALL_DAMAGE_PROCESSING.contains(carrier.getUUID())) return false;
		FALL_DAMAGE_PROCESSING.add(carrier.getUUID());
		try {
			float carrierExtra = damageTaken * 0.2F;
			float carriedDamage = damageTaken * 0.6F;
			float newCarrierHealth = carrier.getHealth() - carrierExtra;
			if (newCarrierHealth < 0) newCarrierHealth = 0;
			carrier.setHealth(newCarrierHealth);
			if (carried.isAlive()) {
				float newCarriedHealth = carried instanceof LivingEntity ? ((LivingEntity) carried).getHealth() - carriedDamage : 0;
				if (newCarriedHealth < 0) newCarriedHealth = 0;
				if (carried instanceof LivingEntity) ((LivingEntity) carried).setHealth(newCarriedHealth);
			}
			return true;
		} finally {
			FALL_DAMAGE_PROCESSING.remove(carrier.getUUID());
		}
	}

	public static void tickCarried(ServerPlayer carrier, CarriedEntityData data) {
		Entity carried = data.entity;
		if (!carried.isAlive()) {
			syncCarryPose(carrier, carried, false);
			CARRIED_ENTITIES.remove(carrier);
			CARRIED_BY.remove(carried);
			restoreCarriedState(carried, data);
			STRUGGLE_COUNTER.remove(carried);
			CARRY_STAMINA_TICK_COUNTER.remove(carrier);
			return;
		}

		Vec3 targetPos = findSafeCarryPosition(carrier, carried);


		// 计算被抱实体应该面向抱起者的水平角度
		double dx = carrier.getX() - carried.getX();
		double dz = carrier.getZ() - carried.getZ();
		float yawToCarrier = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);

		boolean dragMode = getCarryPoseMode(carrier) == CarryPoseMode.DRAG;
		float carriedYaw = dragMode ? carrier.getYRot() + 180.0F : yawToCarrier;
		float carriedPitch = dragMode ? DRAG_CARRIED_PITCH : carried.getXRot();

		if (!(carried instanceof ServerPlayer)) {
			carried.setPos(targetPos.x, targetPos.y, targetPos.z);
			carried.setYRot(carriedYaw);
			carried.setXRot(carriedPitch);
			carried.setYBodyRot(carriedYaw);
			carried.setYHeadRot(carriedYaw);
		}
		carried.setDeltaMovement(Vec3.ZERO);
		carried.setNoGravity(true);
		if (carried instanceof Mob mob) {
			mob.setNoAi(true);
			mob.getNavigation().stop();
		}

		if (carried instanceof ServerPlayer carriedPlayer) {
			if (carriedPlayer.isShiftKeyDown()) {
				int threshold = getStruggleThreshold(carrier, carried);
				if (threshold <= 1) {
					releaseCarried(carrier, carriedPlayer);
					carrier.displayClientMessage(Component.literal("§c" + tag_pitch.entityDisplayName(carriedPlayer) + " 挣脱了"), false);
					carriedPlayer.displayClientMessage(Component.literal("§c你按潜行挣脱了怀抱"), false);
					STRUGGLE_COUNTER.remove(carried);
				} else {
					int count = STRUGGLE_COUNTER.merge(carried, 1, Integer::sum);
					carriedPlayer.displayClientMessage(Component.literal("§e挣扎进度: " + count + "/" + threshold), true);
					if (count >= threshold) {
						releaseCarried(carrier, carriedPlayer);
						carrier.displayClientMessage(Component.literal("§c" + tag_pitch.entityDisplayName(carriedPlayer) + " 挣脱了"), false);
						carriedPlayer.displayClientMessage(Component.literal("§c你终于挣脱了怀抱"), false);
						STRUGGLE_COUNTER.remove(carried);
					}
				}
			} else {
				if (STRUGGLE_COUNTER.containsKey(carried)) {
					STRUGGLE_COUNTER.remove(carried);
					carriedPlayer.displayClientMessage(Component.literal("§7挣扎中断"), false);
				}
			}
			if (CARRIED_BY.get(carriedPlayer) == carrier) {
				carriedPlayer.teleportTo(targetPos.x, targetPos.y, targetPos.z);
			}
		}

		if (CARRIED_BY.get(carried) != carrier) {
			return;
		}

		publishPrincessHeadView(carrier, data);

		/* 内置体力扣除及耗尽放下已停用。
		if (carried instanceof LivingEntity && shouldDrainCarryExperience(carrier)) {
			int tickCount = CARRY_STAMINA_TICK_COUNTER.merge(carrier, 1, (oldVal, v) -> oldVal + 1);
			if (tickCount >= 20) {
				CARRY_STAMINA_TICK_COUNTER.put(carrier, 0);
				if (getCarryStaminaScore(carrier) >= CARRY_STAMINA_DRAIN_RATE) {
					removeCarryStaminaScore(carrier, CARRY_STAMINA_DRAIN_RATE);
				} else {
					releaseCarried(carrier, carried);
					carrier.displayClientMessage(Component.literal("§c体力耗尽，无法继续抱起"), false);
					if (carried instanceof ServerPlayer cp) {
						cp.displayClientMessage(Component.literal("§c" + tag_pitch.entityDisplayName(carrier) + "体力耗尽放下了你"), false);
					}
				}
			}
		}
		*/
	}

	private static int getCarryStaminaScore(ServerPlayer player) {
		Scoreboard scoreboard = player.getScoreboard();
		Objective objective = scoreboard.getObjective(STAMINA_OBJECTIVE);
		if (objective == null) return 0;
		var score = scoreboard.getPlayerScoreInfo(player, objective);
		return score == null ? 0 : score.value();
	}

	/* 内置体力扣除已停用。
	private static void removeCarryStaminaScore(ServerPlayer player, int amount) {
		if (amount <= 0) return;
		Scoreboard scoreboard = player.getScoreboard();
		Objective objective = scoreboard.getObjective(STAMINA_OBJECTIVE);
		if (objective == null) return;
		int remaining = Math.max(0, getCarryStaminaScore(player) - amount);
		scoreboard.getOrCreatePlayerScore(player, objective).set(remaining);
	}
	*/

	public static void cleanupForDisconnect(ServerPlayer player) {
		CarriedEntityData carriedData = CARRIED_ENTITIES.remove(player);
		if (carriedData != null) {
			Entity carried = carriedData.entity;
			syncCarryPose(player, carried, false);
			CARRIED_BY.remove(carried);
			restoreCarriedState(carried, carriedData);
		}
		ServerPlayer theirCarrier = CARRIED_BY.remove(player);
		if (theirCarrier != null) {
			CarriedEntityData removedData = CARRIED_ENTITIES.remove(theirCarrier);
			syncCarryPose(theirCarrier, player, false);
			restoreCarriedState(player, removedData);
			CARRY_STAMINA_TICK_COUNTER.remove(theirCarrier);
		}
		CARRIED_COOLDOWN.remove(player);
		STRUGGLE_COUNTER.remove(player);
		CARRY_STAMINA_TICK_COUNTER.remove(player);
		CARRY_POSE_MODES.remove(player.getUUID());
	}

	public static void cleanupCooldowns() {
		long now = System.currentTimeMillis();
		CARRIED_COOLDOWN.values().removeIf(expiry -> expiry <= now);
	}

	public static Vec3 findSafeCarryPosition(ServerPlayer carrier, Entity carried) {
		Vec3 lookVec = carrier.getViewVector(1.0F);
		Vec3 forward = getHorizontalForward(carrier);
		Vec3 right = new Vec3(forward.z, 0, -forward.x);
		double forwardDistance = carried instanceof ServerPlayer
				? CARRIED_PLAYER_FORWARD_DISTANCE
				: CARRIED_ENTITY_FORWARD_DISTANCE;
		Vec3 base = carrier.position();
		Vec3 eyePos = carrier.getEyePosition();
		// 主位置：跟随视线方向（含俯仰），位于眼前偏下
		Vec3 desired = eyePos.add(lookVec.scale(forwardDistance)).subtract(0, 0.4D, 0);

		return findFirstSafePosition(carrier, carried, desired,
				desired,
				// 无俯仰回退：水平方向 + 眼部高度偏下
				eyePos.add(forward.scale(forwardDistance)).subtract(0, 0.4D, 0),
				// 原候选位置（使用脚部坐标）
				base.add(forward.scale(forwardDistance)).add(0, CARRY_Y_OFFSET, 0),
				base.add(forward.scale(forwardDistance * 0.5D)).add(0, CARRY_Y_OFFSET, 0),
				base.add(forward.scale(forwardDistance)).add(0, 1.0D, 0),
				base.add(forward.scale(forwardDistance * 0.5D)).add(0, 1.0D, 0),
				base.add(right.scale(0.55D)).add(0, 0.65D, 0),
				base.subtract(right.scale(0.55D)).add(0, 0.65D, 0),
				base.add(0, CARRY_Y_OFFSET, 0),
				base.add(0, 1.2D, 0),
				base,
				carried.position()
		);
	}

	public static Vec3 findSafeReleasePosition(ServerPlayer carrier, Entity carried, double forwardDistance) {
		Vec3 lookVec = carrier.getViewVector(1.0F);
		Vec3 forward = getHorizontalForward(carrier);
		Vec3 right = new Vec3(forward.z, 0, -forward.x);
		Vec3 base = carrier.position();
		Vec3 desired = carrier.getEyePosition().add(lookVec.scale(forwardDistance)).subtract(0, 0.5D, 0);

		return findFirstSafePosition(carrier, carried, desired,
				desired,
				base.add(forward.scale(Math.min(forwardDistance, 0.8D))).add(0, 0.1D, 0),
				base.add(right.scale(0.65D)).add(0, 0.1D, 0),
				base.subtract(right.scale(0.65D)).add(0, 0.1D, 0),
				base.subtract(forward.scale(0.5D)).add(0, 0.1D, 0),
				base.add(0, 0.1D, 0),
				base.add(0, 1.0D, 0),
				carried.position()
		);
	}

	private static Vec3 getHorizontalForward(ServerPlayer carrier) {
		double rad = Math.toRadians(carrier.getYRot());
		return new Vec3(-Math.sin(rad), 0, Math.cos(rad)).normalize();
	}

	private static Vec3 findFirstSafePosition(ServerPlayer carrier, Entity carried, Vec3 fallback, Vec3... candidates) {
		for (Vec3 candidate : candidates) {
			if (isSafePosition(carrier, carried, candidate)) {
				return candidate;
			}
		}
		return fallback;
	}

	private static boolean isSafePosition(ServerPlayer carrier, Entity carried, Vec3 pos) {
		AABB box = carried.getBoundingBox()
				.move(pos.x - carried.getX(), pos.y - carried.getY(), pos.z - carried.getZ())
				.deflate(CARRY_BOX_EPSILON);
		return carrier.level().noCollision(carried, box);
	}
}
