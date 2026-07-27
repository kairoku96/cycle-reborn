package kairoku.cycle.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import kairoku.cycle.data.AdaptationConfig;
import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.event.LifeCycle;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.power.PowerManager;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * Admin commands (permission level 2) for testing and moderation. Every subcommand runs on the
 * command source by default, or on an optional {@code <targets>} entity selector (@a, @e, @p, a name…)
 * so the whole server can be rerolled or reset in one command:
 * {@code /cycle set <power> [targets]}, {@code /cycle lives <n> [targets]},
 * {@code /cycle rerolls <n> [targets]}, {@code /cycle reroll [targets]}, and the Adaptation
 * archetype's server-wide tuning under {@code /cycle adaptation} (bare = show the numbers;
 * {@code heal <melee> <ranged> <magic>}, {@code counter <percent>},
 * {@code cooldown <melee> <ranged> <magic>}, {@code chance <base> <healthbonus> <damagepenalty>},
 * {@code vaporize <hearts> <multiplier>}, {@code sword <hearts> <truehearts> <cooldown> <enemypenalty>}
 * set them).
 * The special power {@code none} clears a player's power entirely — the way to start an SMP with no
 * cycle dealt yet.
 */
public final class CycleCommands {
	/** Clears the player's power entirely (start an SMP with nobody holding a cycle). */
	private static final String NONE = "none";
	private static final SuggestionProvider<CommandSourceStack> POWERS = (ctx, b) ->
			SharedSuggestionProvider.suggest(
					Stream.concat(Stream.of(NONE), Arrays.stream(PowerType.values())
							.filter(PowerType::isPlayerAccessible).map(PowerType::key)), b);
	private static final SuggestionProvider<CommandSourceStack> WHEEL_ACTIONS = (ctx, b) ->
			SharedSuggestionProvider.suggest(
					Stream.of("show", "hide", "turn45", "turn90", "final45", "final90", "ult"), b);

	private CycleCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) ->
				dispatcher.register(Commands.literal("cycle")
						.requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
						.then(Commands.literal("set")
								.then(Commands.argument("power", StringArgumentType.word()).suggests(POWERS)
										.executes(ctx -> setPower(ctx, self(ctx)))
										.then(Commands.argument("targets", EntityArgument.players())
												.executes(ctx -> setPower(ctx, EntityArgument.getPlayers(ctx, "targets"))))))
						.then(Commands.literal("lives")
								.then(Commands.argument("count", IntegerArgumentType.integer(0, PowerData.MAX_LIVES))
										.executes(ctx -> setLives(ctx, self(ctx)))
										.then(Commands.argument("targets", EntityArgument.players())
												.executes(ctx -> setLives(ctx, EntityArgument.getPlayers(ctx, "targets"))))))
						.then(Commands.literal("rerolls")
								.then(Commands.argument("count", IntegerArgumentType.integer(0, 64))
										.executes(ctx -> setRerolls(ctx, self(ctx)))
										.then(Commands.argument("targets", EntityArgument.players())
												.executes(ctx -> setRerolls(ctx, EntityArgument.getPlayers(ctx, "targets"))))))
						.then(Commands.literal("reroll")
								.executes(ctx -> reroll(ctx, self(ctx)))
								.then(Commands.argument("targets", EntityArgument.players())
										.executes(ctx -> reroll(ctx, EntityArgument.getPlayers(ctx, "targets")))))
						.then(Commands.literal("adaptation")
								.executes(CycleCommands::showAdaptation)
								.then(Commands.literal("heal")
										.then(Commands.argument("melee", FloatArgumentType.floatArg(0.0F, 100.0F))
												.then(Commands.argument("ranged", FloatArgumentType.floatArg(0.0F, 100.0F))
														.then(Commands.argument("magic", FloatArgumentType.floatArg(0.0F, 100.0F))
																.executes(CycleCommands::setAdaptationHeal)))))
								.then(Commands.literal("counter")
										.then(Commands.argument("percent", FloatArgumentType.floatArg(0.0F, 100.0F))
												.executes(CycleCommands::setAdaptationCounter)))
								.then(Commands.literal("cooldown")
										.then(Commands.argument("melee", FloatArgumentType.floatArg(0.0F, 60.0F))
												.then(Commands.argument("ranged", FloatArgumentType.floatArg(0.0F, 60.0F))
														.then(Commands.argument("magic", FloatArgumentType.floatArg(0.0F, 60.0F))
																.executes(CycleCommands::setAdaptationCooldown)))))
								.then(Commands.literal("chance")
										.then(Commands.argument("base", IntegerArgumentType.integer(0, 300))
												.then(Commands.argument("healthbonus", IntegerArgumentType.integer(0, 300))
														.then(Commands.argument("damagepenalty", IntegerArgumentType.integer(0, 300))
																.executes(CycleCommands::setAdaptationChance)))))
								.then(Commands.literal("vaporize")
										.then(Commands.argument("hearts", FloatArgumentType.floatArg(0.0F, 100.0F))
												.then(Commands.argument("multiplier", FloatArgumentType.floatArg(1.0F, 10.0F))
														.executes(CycleCommands::setAdaptationVaporize))))
								.then(Commands.literal("sword")
										.then(Commands.argument("hearts", FloatArgumentType.floatArg(0.0F, 100.0F))
												.then(Commands.argument("truehearts", FloatArgumentType.floatArg(0.0F, 100.0F))
														.then(Commands.argument("cooldown", FloatArgumentType.floatArg(0.0F, 600.0F))
																.then(Commands.argument("enemypenalty", FloatArgumentType.floatArg(0.0F, 60.0F))
																		.executes(CycleCommands::setAdaptationSword)))))))
						.then(Commands.literal("wheel")
								.then(Commands.argument("action", StringArgumentType.word()).suggests(WHEEL_ACTIONS)
										.executes(ctx -> wheel(ctx, self(ctx)))
										.then(Commands.argument("targets", EntityArgument.players())
												.executes(ctx -> wheel(ctx, EntityArgument.getPlayers(ctx, "targets"))))))));
	}

	/** The command runner as a single-element target list (used when no {@code <targets>} is given). */
	private static Collection<ServerPlayer> self(CommandContext<CommandSourceStack> ctx)
			throws CommandSyntaxException {
		return List.of(ctx.getSource().getPlayerOrException());
	}

	private static int setPower(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets) {
		String key = StringArgumentType.getString(ctx, "power");
		boolean none = NONE.equalsIgnoreCase(key);
		PowerType type = none ? null : PowerType.byKey(key);
		if (!none && type == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown power."));
			return 0;
		}
		if (type != null && !type.isPlayerAccessible()) {
			ctx.getSource().sendFailure(Component.literal(type.displayName()
					+ " is disabled in this build and cannot be granted."));
			return 0;
		}
		for (ServerPlayer player : targets) {
			PowerManager.setPower(player, PowerSaves.getData(player), type);
			if (none) {
				player.sendSystemMessage(Component.literal("Your power has been cleared.")
						.withStyle(ChatFormatting.GRAY));
			} else {
				PowerManager.announcePower(player, type);
			}
			CycleNetworking.sync(player);
		}
		String label = none ? "none" : type.displayName();
		int count = targets.size();
		ctx.getSource().sendSuccess(() -> Component.literal(
				"Power set to " + label + " for " + count + plural(count) + "."), false);
		return count;
	}

	private static int setLives(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets) {
		int value = IntegerArgumentType.getInteger(ctx, "count");
		for (ServerPlayer player : targets) {
			PowerData data = PowerSaves.getData(player);
			data.setLives(value);
			PowerSaves.markDirty(player);
			CycleNetworking.sync(player);
		}
		int count = targets.size();
		ctx.getSource().sendSuccess(() -> Component.literal(
				"Lives set to " + value + " for " + count + plural(count) + "."), false);
		return count;
	}

	private static int setRerolls(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets) {
		int value = IntegerArgumentType.getInteger(ctx, "count");
		for (ServerPlayer player : targets) {
			PowerData data = PowerSaves.getData(player);
			data.setRerolls(value);
			PowerSaves.markDirty(player);
			CycleNetworking.sync(player);
		}
		int count = targets.size();
		ctx.getSource().sendSuccess(() -> Component.literal(
				"Rerolls set to " + value + " for " + count + plural(count) + "."), false);
		return count;
	}

	private static int reroll(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets) {
		for (ServerPlayer player : targets) {
			PowerData data = PowerSaves.getData(player);
			data.setRerolls(data.getRerolls() + 1); // grant-then-spend so an admin reroll always lands
			LifeCycle.useReroll(player);
		}
		int count = targets.size();
		ctx.getSource().sendSuccess(() -> Component.literal(
				"Rerolled " + count + plural(count) + "."), false);
		return count;
	}

	// ---- Adaptation's server-wide tuning (one set of numbers for everyone) ----

	private static AdaptationConfig adaptationConfig(CommandContext<CommandSourceStack> ctx) {
		return AdaptationConfig.get(ctx.getSource().getServer());
	}

	private static int showAdaptation(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"Adaptation tuning — heal/hit: melee %.1f%%, ranged %.1f%%, magic %.1f%% · "
						+ "counter heal: %.1f%% · cooldown/hit: melee %.1fs, ranged %.1fs, magic %.1fs · "
						+ "adapt chance: base %d%% + up to %d%% low-health − up to %d%% big-hit · "
						+ "vaporize: >%.1f♥ un-adapted ×%.2f · "
						+ "sword: %.1f♥ / %.1f♥ true · cd %.1fs · +%.1fs to foe",
				config.meleeHealPerHit * 100.0F, config.rangedHealPerHit * 100.0F, config.magicHealPerHit * 100.0F,
				config.counterHealPct * 100.0F,
				config.meleeCd / 20.0, config.rangedCd / 20.0, config.magicCd / 20.0,
				config.baseChancePct, config.healthBonusPct, config.damagePenaltyPct,
				config.vaporizeThreshold / 2.0F, config.vaporizeMult,
				config.swordDamage / 2.0F, config.swordTrueDamage / 2.0F,
				config.swordCd / 20.0, config.enemyCdPenalty / 20.0)), false);
		return 1;
	}

	private static int setAdaptationCounter(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		config.counterHealPct = FloatArgumentType.getFloat(ctx, "percent") / 100.0F;
		config.setDirty();
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"Adaptation counter heal set to %.1f%%.", config.counterHealPct * 100.0F)), true);
		return 1;
	}

	private static int setAdaptationHeal(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		config.meleeHealPerHit = FloatArgumentType.getFloat(ctx, "melee") / 100.0F;
		config.rangedHealPerHit = FloatArgumentType.getFloat(ctx, "ranged") / 100.0F;
		config.magicHealPerHit = FloatArgumentType.getFloat(ctx, "magic") / 100.0F;
		config.setDirty();
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"Adaptation heal/hit set — melee %.1f%%, ranged %.1f%%, magic %.1f%%.",
				config.meleeHealPerHit * 100.0F, config.rangedHealPerHit * 100.0F,
				config.magicHealPerHit * 100.0F)), true);
		return 1;
	}

	private static int setAdaptationCooldown(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		config.meleeCd = Math.round(FloatArgumentType.getFloat(ctx, "melee") * 20.0F);
		config.rangedCd = Math.round(FloatArgumentType.getFloat(ctx, "ranged") * 20.0F);
		config.magicCd = Math.round(FloatArgumentType.getFloat(ctx, "magic") * 20.0F);
		config.setDirty();
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"Adaptation cooldown/hit set — melee %.1fs, ranged %.1fs, magic %.1fs.",
				config.meleeCd / 20.0, config.rangedCd / 20.0, config.magicCd / 20.0)), true);
		return 1;
	}

	private static int setAdaptationChance(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		config.baseChancePct = IntegerArgumentType.getInteger(ctx, "base");
		config.healthBonusPct = IntegerArgumentType.getInteger(ctx, "healthbonus");
		config.damagePenaltyPct = IntegerArgumentType.getInteger(ctx, "damagepenalty");
		config.setDirty();
		ctx.getSource().sendSuccess(() -> Component.literal("Adaptation chance set — base "
				+ config.baseChancePct + "%, +" + config.healthBonusPct + "% at low health, −"
				+ config.damagePenaltyPct + "% on big hits."), true);
		return 1;
	}

	private static int setAdaptationVaporize(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		config.vaporizeThreshold = Math.round(FloatArgumentType.getFloat(ctx, "hearts") * 2.0F);
		config.vaporizeMult = FloatArgumentType.getFloat(ctx, "multiplier");
		config.setDirty();
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"Adaptation vaporize set — un-adapted blows past %.1f♥ ×%.2f.",
				config.vaporizeThreshold / 2.0F, config.vaporizeMult)), true);
		return 1;
	}

	private static int setAdaptationSword(CommandContext<CommandSourceStack> ctx) {
		AdaptationConfig config = adaptationConfig(ctx);
		config.swordDamage = FloatArgumentType.getFloat(ctx, "hearts") * 2.0F;
		config.swordTrueDamage = FloatArgumentType.getFloat(ctx, "truehearts") * 2.0F;
		config.swordCd = Math.round(FloatArgumentType.getFloat(ctx, "cooldown") * 20.0F);
		config.enemyCdPenalty = Math.round(FloatArgumentType.getFloat(ctx, "enemypenalty") * 20.0F);
		config.setDirty();
		ctx.getSource().sendSuccess(() -> Component.literal(String.format(
				"Sword of Extermination set — %.1f♥ base / %.1f♥ true · cd %.1fs · +%.1fs to foe.",
				config.swordDamage / 2.0F, config.swordTrueDamage / 2.0F,
				config.swordCd / 20.0, config.enemyCdPenalty / 20.0)), true);
		return 1;
	}

	/**
	 * Drives the Dharma Wheel by hand for testing: {@code show} pins it up for 5 minutes (by holding
	 * the combat window open, so the normal rules still own it afterwards), {@code hide} drops the
	 * combat window, and {@code turn}/{@code ult} fire the one-shot flourishes. The wheel only exists
	 * for Adaptation bearers, so a target on another power is reported rather than silently ignored.
	 */
	private static int wheel(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> targets) {
		String action = StringArgumentType.getString(ctx, "action").toLowerCase();
		int touched = 0;
		for (ServerPlayer player : targets) {
			PowerData data = PowerSaves.getData(player);
			if (data.getPower() != PowerType.ADAPTATION) {
				ctx.getSource().sendFailure(Component.literal(player.getName().getString()
						+ " is not an Adaptation bearer — no wheel to drive."));
				continue;
			}
			switch (action) {
				case "show" -> {
					data.adaptCombatTicks = 6000; // 5 minutes of "in combat" so it stays up to look at
					CycleNetworking.setWheel(player, true);
				}
				case "hide" -> {
					data.adaptCombatTicks = 0;
					CycleNetworking.setWheel(player, false);
				}
				case "turn", "turn45" -> CycleNetworking.pulseWheel(player, CycleNetworking.WheelPayload.TURN45);
				case "turn90" -> CycleNetworking.pulseWheel(player, CycleNetworking.WheelPayload.TURN90);
				case "final45" -> CycleNetworking.pulseWheel(player, CycleNetworking.WheelPayload.TURN45_FINAL);
				case "final90" -> CycleNetworking.pulseWheel(player, CycleNetworking.WheelPayload.TURN90_FINAL);
				case "ult" -> CycleNetworking.pulseWheel(player, CycleNetworking.WheelPayload.ULT);
				default -> {
					ctx.getSource().sendFailure(Component.literal(
							"Use: /cycle wheel <show|hide|turn45|turn90|final45|final90|ult>"));
					return 0;
				}
			}
			touched++;
		}
		int count = touched;
		ctx.getSource().sendSuccess(() -> Component.literal(
				"Wheel '" + action + "' applied to " + count + plural(count) + "."), false);
		return count;
	}

	private static String plural(int count) {
		return " player" + (count == 1 ? "" : "s");
	}
}
