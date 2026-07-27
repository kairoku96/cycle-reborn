package kairoku.cycle.event;

import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.item.ModItems;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.power.PowerManager;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.GameType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The 12-Life Economy. Dying burns a life and banks a reroll — the power itself survives death, and
 * the reroll is spent on demand (the ability menu's Reroll button) for a fresh random archetype. Regained (Undying
 * Skull) life slots are consumed first on death. At zero lives the player is moved to spectator
 * until a life is restored.
 */
public final class LifeCycle {
	/**
	 * Players whose current death was absorbed by a worn Undying Skull. Set in ALLOW_DEATH (the last
	 * moment the equipment is still on the body — by AFTER_DEATH the inventory has already dropped)
	 * and consumed in {@link #onDeath}. Undocumented on purpose: the wearer learns it the hard way.
	 */
	private static final Set<UUID> SKULL_SHIELDED = new HashSet<>();

	private LifeCycle() {
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			// Hidden effect: dying with an Undying Skull worn on the head silently consumes it and
			// the cycle keeps the life. Runs before death loot drops, so the skull never hits the
			// ground — to onlookers it is an ordinary death.
			if (entity instanceof ServerPlayer player) {
				ItemStack helm = player.getItemBySlot(EquipmentSlot.HEAD);
				if (helm.is(ModItems.UNDYING_SKULL)) {
					helm.shrink(1);
					SKULL_SHIELDED.add(player.getUUID());
				}
			}
			return true;
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				dropPlayerHeadIfPlayerKill(player, source);
				onDeath(player);
			}
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			PowerData data = PowerSaves.getData(newPlayer);
			if (data.getLives() <= 0) {
				newPlayer.setGameMode(GameType.SPECTATOR);
				newPlayer.sendSystemMessage(Component.literal(
						"Your cycle has ended. An Undying Skull can restore you.").withStyle(ChatFormatting.DARK_RED));
			}
			CycleNetworking.sync(newPlayer);
		});
	}

	private static void onDeath(ServerPlayer player) {
		PowerData data = PowerSaves.getData(player);
		if (SKULL_SHIELDED.remove(player.getUUID())) {
			// The worn skull already burned in its owner's place: no life lost, no reroll banked —
			// the cycle never registers the death. Only the wearer is told.
			data.resetTransient();
			PowerSaves.markDirty(player);
			player.sendSystemMessage(Component.literal(
					"The skull crumbles upon your brow — the cycle never felt you fall.")
					.withStyle(ChatFormatting.GOLD));
			return;
		}
		if (data.getLives() <= 0) {
			return;
		}
		if (data.getSynthesized() > 0) {
			data.setSynthesized(data.getSynthesized() - 1);
		}
		data.setLives(data.getLives() - 1);
		// Death keeps the power but banks a reroll, spent on demand from the ability menu.
		data.setRerolls(data.getRerolls() + 1);
		data.resetTransient();

		player.sendSystemMessage(Component.literal("A life fades — " + data.getLives() + " remain. ")
				.withStyle(ChatFormatting.RED)
				.append(Component.literal("A reroll is banked (" + data.getRerolls()
						+ " held) — press your reroll key to turn the cycle.").withStyle(ChatFormatting.GRAY)));
		PowerSaves.markDirty(player);
	}

	/** A PvP kill always leaves the victim's own head behind — the keystone of the Undying Skull recipe. */
	private static void dropPlayerHeadIfPlayerKill(ServerPlayer victim, DamageSource source) {
		if (!(source.getEntity() instanceof Player killer) || killer == victim) {
			return;
		}
		ItemStack head = new ItemStack(Items.PLAYER_HEAD);
		head.set(DataComponents.PROFILE, ResolvableProfile.createResolved(victim.getGameProfile()));
		head.set(DataComponents.MAX_STACK_SIZE, 1); // trophies don't stack
		victim.spawnAtLocation(victim.level(), head);
	}

	/** Spends one banked reroll on a fresh random power. */
	public static void useReroll(ServerPlayer player) {
		PowerData data = PowerSaves.getData(player);
		if (data.getRerolls() <= 0) {
			player.sendSystemMessage(Component.literal("No rerolls banked.").withStyle(ChatFormatting.GRAY), true);
			return;
		}
		data.setRerolls(data.getRerolls() - 1);
		PowerType rolled = PowerType.random(player.getRandom(), data.getPower());
		PowerManager.setPower(player, data, rolled);
		PowerManager.announcePower(player, rolled); // the reroll notification: full breakdown, once
		if (data.getRerolls() > 0) {
			player.sendSystemMessage(Component.literal(data.getRerolls() + " reroll"
					+ (data.getRerolls() == 1 ? "" : "s") + " left").withStyle(ChatFormatting.GRAY), true);
		}
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.2F);
		CycleNetworking.sync(player);
	}

	/**
	 * Undying Skull revive-menu action: the donor spends one held skull to restore a life to the chosen
	 * player (looked up by UUID string). Validates the donor still holds a skull and the target is
	 * still restorable, so a stale menu can't dupe or misfire.
	 */
	public static void reviveByUuid(ServerPlayer donor, String uuid) {
		UUID targetId;
		try {
			targetId = UUID.fromString(uuid);
		} catch (IllegalArgumentException e) {
			return;
		}
		ServerPlayer target = donor.level().getServer().getPlayerList().getPlayer(targetId);
		if (target == null || target == donor) {
			donor.sendSystemMessage(Component.literal("That player is no longer here.")
					.withStyle(ChatFormatting.GRAY), true);
			return;
		}
		InteractionHand skullHand = null;
		for (InteractionHand hand : InteractionHand.values()) {
			if (donor.getItemInHand(hand).is(ModItems.UNDYING_SKULL)) {
				skullHand = hand;
				break;
			}
		}
		if (skullHand == null) {
			donor.sendSystemMessage(Component.literal("You no longer hold an Undying Skull.")
					.withStyle(ChatFormatting.GRAY), true);
			return;
		}
		if (!restoreLife(target)) {
			donor.sendSystemMessage(Component.literal(target.getName().getString() + "'s cycle is already brimming.")
					.withStyle(ChatFormatting.GRAY), true);
			return;
		}
		ItemStack held = donor.getItemInHand(skullHand);
		held.shrink(1);
		donor.level().playSound(null, donor.getX(), donor.getY(), donor.getZ(),
				SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8F, 1.3F);
		donor.sendSystemMessage(Component.literal("You restore a life to ")
				.append(target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
		target.sendSystemMessage(Component.literal(donor.getName().getString()
				+ " restores a life to your cycle.").withStyle(ChatFormatting.GOLD));
	}

	/**
	 * Restores one regained life slot (the Undying Skull): +1 life above the current count, drawn as a
	 * gold absorption-style heart and burned first on death. Capped one past the 12-life base.
	 * @return true if a life was restored.
	 */
	public static boolean restoreLife(ServerPlayer player) {
		PowerData data = PowerSaves.getData(player);
		if (data.getLives() >= PowerData.MAX_LIVES) {
			return false;
		}
		data.setLives(data.getLives() + 1);
		data.setSynthesized(data.getSynthesized() + 1);
		PowerSaves.markDirty(player);
		if (data.getLives() == 1 && player.isSpectator()) {
			player.setGameMode(GameType.SURVIVAL);
			player.sendSystemMessage(Component.literal("The cycle takes you back.").withStyle(ChatFormatting.GOLD));
		}
		CycleNetworking.sync(player);
		return true;
	}
}
