package kairoku.cycle.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import kairoku.cycle.power.PowerType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Per-player Cycle state (server-authoritative). The life economy (lives / reroll pool / synthesized
 * slots), the current archetype, and the durable ability anchors (the warp point) persist;
 * everything else — cooldowns, meters, stacks, transient combat windows — resets on relog/death.
 */
public final class PowerData {
	/** The natural size of a cycle: everyone starts with 12 lives. */
	public static final int BASE_LIVES = 12;
	public static final int STARTING_LIVES = BASE_LIVES;
	/** Regained (Undying Skull) lives can push the cycle at most one past its base. */
	public static final int MAX_LIVES = BASE_LIVES + 1;

	// ---- persistent ----
	private int lives = STARTING_LIVES;
	private int rerolls = 0;
	/** Lives regained via the Undying Skull (drawn as gold absorption-style hearts); consumed first on death. */
	private int synthesized = 0;
	private PowerType power = null;
	/** True when the player has been deliberately left powerless ({@code /cycle set none}) — distinct
	 *  from a brand-new player who has simply not been dealt yet, so the cycle won't auto-deal one. */
	private boolean powerless = false;
	/** Warp point as {@code [dimensionId, x, y, z]} strings, empty when unset. */
	private final List<String> warpPoint = new ArrayList<>();
	/** Dharma Wheel put away by hand (shift + ability). A cosmetic preference, so it persists. */
	public boolean adaptWheelHidden = false;

	// ---- transient: shared ----
	private int cooldown = 0;
	private int cooldownMax = 0;
	/** Game time until which teleport invulnerability (Spatial Affinity) holds. */
	private long invulnUntil = 0;

	// ---- transient: Full Auto ----
	public boolean gunOut = false;
	public boolean firing = false;
	public int ammo = 40;
	public int reloadTicks = 0;
	public int fireTick = 0;

	// ---- transient: Blood Hunter ----
	public int bloodStacks = 0;
	public int bloodIdleTicks = 0;
	public int bloodDecayCounter = 0;
	public int bloodMaxStacks = 10;
	public int bloodCapTimer = 0;
	public int bloodNoDecayTimer = 0;
	public int surgeDamageTimer = 0;
	public double surgeDamageBonus = 0.0;
	public int surgeSpeedTimer = 0;
	public int surgeLifestealTimer = 0;
	public double surgeLifesteal = 0.0;

	// ---- transient: Transcendence ----
	/** The 0.4s free-dodge window opened by a dodge or an attack (chains the next slip for free). */
	public int freeDodgeTicks = 0;
	/** 0.2s gate on the physical dodge maneuver: rapid slips still negate the hit but don't re-roll it. */
	public int maneuverCooldown = 0;
	public int transcendTimer = 0;
	public int vulnerableAttackTicks = 0;
	public int vulnerableUseTicks = 0;
	public int postDodgeTicks = 0;
	public int exhaustionTimer = 0;
	/** The automatic Transcendence barrage: the foe last slipped and the shield-piercing hits left to rain. */
	public UUID barrageTarget = null;
	public int barrageTicks = 0;
	/** Shared damage budget for one dodge's whole barrage: all its hits together never exceed 4 (2 hearts). */
	public float barrageBudget = 0.0F;

	// ---- transient: Speedster ----
	public int momentumTicks = 0;
	public int overdriveTimer = 0;
	/** Overdrive's live speed multiplier (starts at 1.0 = +100%, bled off by a carried spear). */
	public double overdriveBonus = 1.0;
	public int overdriveDecayCounter = 0;

	// ---- transient: Windrider ----
	/** Ticks left in the aerial-dash window during which spear damage is capped at 10. */
	public int windDashTicks = 0;

	// ---- transient: Void ----
	public int darknessTicks = 0;
	/** True while Wisp Form holds: darkness (light < 4) has unraveled the body into black smoke. */
	public boolean wisp = false;
	/** Ticks the body stays materialized (hittable) after striking out of Wisp Form. */
	public int wispRevealTicks = 0;
	/** Shift+R toggle while a wisp: the name tag is hidden from every other player. */
	public boolean wispHideName = false;
	/** True while the wisp's flight is ours to revoke (so exiting never stomps creative flight). */
	public boolean wispFlight = false;

	// ---- transient: Blaze ----
	public int wetLockTicks = 0;
	/** Fall-damage grace after the Inferno Blast's 4x self-launch (the intentional rocket jump). */
	public int blazeLaunchTicks = 0;

	// ---- transient: Rift Stalker ----
	public UUID tagTarget = null;
	public int tagTimer = 0;
	/** Ticks before the recall matrix's charge is spent (22 s from planting). */
	public int warpTicks = 0;

	// ---- transient: Prowler ----
	/** Kinetic spear charges (max 2, one back every 20 s). */
	public int spearCharges = 2;
	public int spearRechargeTicks = 0;
	/** Ticks left on the lunge's fixed track (the dash is mid-flight). */
	public int lungeTicks = 0;
	/** The lunge's heading — velocity is SET to this every tick, so the track length is fixed. */
	public double lungeX = 0.0;
	public double lungeY = 0.0;
	public double lungeZ = 0.0;
	/** Everybody this lunge has already struck — the dash pierces through, hitting each body once. */
	public final java.util.Set<java.util.UUID> lungeVictims = new java.util.HashSet<>();
	/** Resonance Rupture: ticks the kinetics stay locked after a blast or a hard fall. */
	public int ruptureLockTicks = 0;
	/** Ticks left on the temporary absorption heart granted by popping an Echo Mark. */
	public int popAbsorbTicks = 0;

	// ---- transient: Adaptation (the Mahoraga wheel) ----
	// One slot per damage kind (Adaptation.MELEE/RANGED/MAGIC). All of it dies with the body — the
	// wheel always starts a life unturned.
	/** Healing fraction (0..1) per kind: the share of an incoming blow of that kind the wheel mends
	 *  back. Climbs per counted hit; at 1.0 the kind is fully adapted (the whole blow is healed). */
	public final float[] adaptFraction = new float[3];
	/** Which kinds currently hold a counter (are actively being counted toward adaptation). All three
	 *  at once — or two while some kind is already fully adapted (CalyrexYT keeps all three regardless). */
	public final boolean[] adaptCounting = new boolean[3];
	/** Ticks until each kind may count another hit (the per-kind adaptation cooldown). */
	public final int[] adaptCd = new int[3];
	/** The healing share resolved for the blow currently in flight (set as the blow is sorted, applied
	 *  after it lands so a full health bar never wastes the mend). */
	public float adaptPendingHeal = 0.0F;
	/** Ticks left on the combat window that keeps the Dharma Wheel manifested overhead. */
	public int adaptCombatTicks = 0;

	public PowerData() {
	}

	public static final Codec<PowerData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.optionalFieldOf("lives", STARTING_LIVES).forGetter(d -> d.lives),
			Codec.INT.optionalFieldOf("rerolls", 0).forGetter(d -> d.rerolls),
			Codec.INT.optionalFieldOf("synthesized", 0).forGetter(d -> d.synthesized),
			Codec.STRING.optionalFieldOf("power", "").forGetter(d -> d.power == null ? "" : d.power.key()),
			Codec.BOOL.optionalFieldOf("powerless", false).forGetter(d -> d.powerless),
			Codec.STRING.listOf().optionalFieldOf("warpPoint", List.of()).forGetter(d -> new ArrayList<>(d.warpPoint)),
			Codec.BOOL.optionalFieldOf("adaptWheelHidden", false).forGetter(d -> d.adaptWheelHidden)
	).apply(instance, PowerData::fromCodec));

	private static PowerData fromCodec(int lives, int rerolls, int synthesized, String power,
									   boolean powerless, List<String> warpPoint, boolean adaptWheelHidden) {
		PowerData data = new PowerData();
		data.lives = lives;
		data.rerolls = Math.max(0, rerolls);
		data.synthesized = Math.max(0, synthesized);
		data.power = PowerType.byKey(power);
		data.powerless = powerless;
		data.warpPoint.addAll(warpPoint);
		data.adaptWheelHidden = adaptWheelHidden;
		return data;
	}

	// --- life economy ---

	public int getLives() {
		return lives;
	}

	public void setLives(int lives) {
		this.lives = Math.max(0, Math.min(MAX_LIVES, lives));
	}

	public int getRerolls() {
		return rerolls;
	}

	public void setRerolls(int rerolls) {
		this.rerolls = Math.max(0, rerolls);
	}

	public int getSynthesized() {
		return synthesized;
	}

	public void setSynthesized(int synthesized) {
		this.synthesized = Math.max(0, synthesized);
	}

	// --- power ---

	public PowerType getPower() {
		return power;
	}

	public void setPower(PowerType power) {
		this.power = power;
	}

	/** True when this player has been deliberately cleared to no power (won't be auto-dealt one). */
	public boolean isPowerless() {
		return powerless;
	}

	public void setPowerless(boolean powerless) {
		this.powerless = powerless;
	}

	// --- cooldown ---

	public int getCooldown() {
		return cooldown;
	}

	public int getCooldownMax() {
		return cooldownMax;
	}

	public boolean isReady() {
		return cooldown <= 0;
	}

	public void setCooldown(int ticks) {
		this.cooldown = Math.max(0, ticks);
		this.cooldownMax = Math.max(this.cooldownMax, this.cooldown);
		if (this.cooldown == 0) {
			this.cooldownMax = 0;
		}
	}

	public void startCooldown(int ticks) {
		this.cooldown = Math.max(0, ticks);
		this.cooldownMax = this.cooldown;
	}

	public void tickCooldown() {
		if (cooldown > 0 && --cooldown == 0) {
			cooldownMax = 0;
		}
	}

	// --- teleport invulnerability ---

	public void grantInvuln(long gameTime, int ticks) {
		invulnUntil = Math.max(invulnUntil, gameTime + ticks);
	}

	public boolean isInvuln(long gameTime) {
		return gameTime < invulnUntil;
	}

	// --- warp point ---

	public boolean hasWarpPoint() {
		return warpPoint.size() == 4;
	}

	public void setWarpPoint(String dimension, double x, double y, double z) {
		warpPoint.clear();
		warpPoint.add(dimension);
		warpPoint.add(Double.toString(x));
		warpPoint.add(Double.toString(y));
		warpPoint.add(Double.toString(z));
	}

	public void clearWarpPoint() {
		warpPoint.clear();
	}

	public String warpDimension() {
		return warpPoint.get(0);
	}

	public double warpX() {
		return Double.parseDouble(warpPoint.get(1));
	}

	public double warpY() {
		return Double.parseDouble(warpPoint.get(2));
	}

	public double warpZ() {
		return Double.parseDouble(warpPoint.get(3));
	}

	/** Clears every transient combat state — called when the power changes or the player dies. */
	public void resetTransient() {
		cooldown = 0;
		cooldownMax = 0;
		gunOut = false;
		firing = false;
		ammo = 40;
		reloadTicks = 0;
		fireTick = 0;
		bloodStacks = 0;
		bloodIdleTicks = 0;
		bloodDecayCounter = 0;
		bloodMaxStacks = 10;
		bloodCapTimer = 0;
		bloodNoDecayTimer = 0;
		surgeDamageTimer = 0;
		surgeDamageBonus = 0.0;
		surgeSpeedTimer = 0;
		surgeLifestealTimer = 0;
		surgeLifesteal = 0.0;
		freeDodgeTicks = 0;
		maneuverCooldown = 0;
		transcendTimer = 0;
		vulnerableAttackTicks = 0;
		vulnerableUseTicks = 0;
		postDodgeTicks = 0;
		exhaustionTimer = 0;
		barrageTarget = null;
		barrageTicks = 0;
		barrageBudget = 0.0F;
		momentumTicks = 0;
		overdriveTimer = 0;
		overdriveBonus = 1.0;
		overdriveDecayCounter = 0;
		windDashTicks = 0;
		darknessTicks = 0;
		wisp = false;
		wispRevealTicks = 0;
		wispHideName = false;
		wispFlight = false;
		wetLockTicks = 0;
		blazeLaunchTicks = 0;
		tagTarget = null;
		tagTimer = 0;
		warpTicks = 0;
		spearCharges = 2;
		spearRechargeTicks = 0;
		lungeTicks = 0;
		lungeX = 0.0;
		lungeY = 0.0;
		lungeZ = 0.0;
		lungeVictims.clear();
		ruptureLockTicks = 0;
		popAbsorbTicks = 0;
		java.util.Arrays.fill(adaptFraction, 0.0F);
		java.util.Arrays.fill(adaptCounting, false);
		java.util.Arrays.fill(adaptCd, 0);
		adaptPendingHeal = 0.0F;
		adaptCombatTicks = 0;
	}
}
