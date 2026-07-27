package kairoku.cycle.item;

import kairoku.cycle.event.LifeCycle;
import kairoku.cycle.net.CycleNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Undying Skull — a regained life, crafted from a fallen player's head. Right-click (in the air) to
 * grant yourself one extra life above your current count: it appears as a gold absorption-style
 * heart, is burned first on death, and the cycle holds at most one life past its 12-life base.
 * <b>Sneak</b> + right-click opens the revive menu, listing every other player whose cycle isn't
 * full (including fallen allies stuck in spectator); picking one spends the skull on them instead.
 * Right-clicking a block still places the skull as a trophy.
 *
 * <p>It can also be worn on the head, where it is stat-for-stat a diamond helmet (see
 * {@link ModItems}) and takes the same enchantments — including at an enchanting table — via the
 * {@code minecraft:head_armor} tag. Wearing it carries a deliberately undocumented perk: dying
 * with it on consumes the skull and the death never costs a life (see
 * {@link kairoku.cycle.event.LifeCycle}).
 */
public class UndyingSkullItem extends BlockItem {
	public UndyingSkullItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}
		if (player.isShiftKeyDown()) {
			CycleNetworking.sendReviveMenu(serverPlayer); // sneak opens the revive-others menu
			return InteractionResult.SUCCESS;
		}
		if (!LifeCycle.restoreLife(serverPlayer)) {
			serverPlayer.sendSystemMessage(Component.literal("Your cycle can hold no more.")
					.withStyle(ChatFormatting.GRAY), true);
			return InteractionResult.FAIL;
		}
		consume(player, hand);
		serverPlayer.sendSystemMessage(Component.literal("A golden life settles into the cycle.")
				.withStyle(ChatFormatting.GOLD), true);
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
												  InteractionHand hand) {
		// Sneaking while aimed at a living entity still opens the menu (spectating allies can't be
		// clicked, so reviving others always routes through the menu).
		if (player.isShiftKeyDown() && player instanceof ServerPlayer donor) {
			CycleNetworking.sendReviveMenu(donor);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	private static void consume(Player player, InteractionHand hand) {
		player.getItemInHand(hand).shrink(1);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8F, 1.3F);
	}
}
