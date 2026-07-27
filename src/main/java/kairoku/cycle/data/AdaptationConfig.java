package kairoku.cycle.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import kairoku.cycle.CycleReborn;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The Adaptation archetype's server-wide tuning (the Mahoraga wheel), adjustable live via
 * {@code /cycle adaptation …} and persisted on the overworld's data storage (one set of numbers for
 * the whole server):
 * <ul>
 *   <li>{@code *HealPerHit} — how much the healing fraction climbs per counted hit of a kind (the
 *       wheel heals this share of every incoming blow of the kind it is turned to, up to 100%).</li>
 *   <li>{@code counterHealPct} — the share a single hit that lands as a counter mends of itself.</li>
 *   <li>{@code *Cd} — the cooldown between counted hits per kind; only one hit per window advances
 *       the wheel.</li>
 *   <li>{@code baseChancePct}/{@code healthBonusPct}/{@code damagePenaltyPct}/{@code chanceDamageRef}
 *       — the Vaporization Threshold's probability model: a hit advances the wheel with a chance that
 *       falls with the size of the blow and rises as the bearer's health drops.</li>
 *   <li>{@code vaporizeThreshold}/{@code vaporizeMult} — a single blow of an un-adapted kind past this
 *       size is multiplied (the wheel is easy to burst down before it turns).</li>
 *   <li>{@code swordDamage}/{@code swordTrueDamage}/{@code swordCd}/{@code enemyCdPenalty} — the Sword
 *       of Extermination: its base cleave, its adaptation-fuelled true-damage cleave, its cooldown,
 *       and the delay it heaps onto a struck opponent's own ability.</li>
 * </ul>
 */
public final class AdaptationConfig extends SavedData {
	public float meleeHealPerHit = 0.125F; // +12.5% healing per counted melee hit
	public float rangedHealPerHit = 0.20F; // +20% per counted ranged hit
	public float magicHealPerHit = 0.20F;  // +20% per counted magic/ability hit
	public float counterHealPct = 0.75F;   // a hit that lands as a counter mends this share of itself
	public int meleeCd = 20;   // 1 s between counted melee hits
	public int rangedCd = 40;  // 2 s between counted ranged hits
	public int magicCd = 40;   // 2 s between counted magic hits
	public int baseChancePct = 65;      // base chance a counted hit advances the wheel
	public int healthBonusPct = 35;     // added, scaled by the bearer's missing-health fraction
	public int damagePenaltyPct = 45;   // subtracted, scaled by the blow's size vs the reference
	/** The blow size (HP) at which the damage penalty is full — a fixed reference, not command-tuned. */
	public float chanceDamageRef = 12.0F;
	public int vaporizeThreshold = 8;   // HP: a single un-adapted blow past this is multiplied
	public float vaporizeMult = 1.5F;   // the multiplier applied above the threshold
	public float swordDamage = 8.0F;        // base cleave: 4 hearts
	public float swordTrueDamage = 14.0F;   // adaptation-consuming cleave: 7 hearts, armor-bypassing
	public int swordCd = 300;    // 15 s
	public int enemyCdPenalty = 100; // +5 s added to a struck opponent's ability cooldown

	public AdaptationConfig() {
	}

	public static final Codec<AdaptationConfig> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.FLOAT.optionalFieldOf("meleeHealPerHit", 0.125F).forGetter(c -> c.meleeHealPerHit),
			Codec.FLOAT.optionalFieldOf("rangedHealPerHit", 0.20F).forGetter(c -> c.rangedHealPerHit),
			Codec.FLOAT.optionalFieldOf("magicHealPerHit", 0.20F).forGetter(c -> c.magicHealPerHit),
			Codec.FLOAT.optionalFieldOf("counterHealPct", 0.75F).forGetter(c -> c.counterHealPct),
			Codec.INT.optionalFieldOf("meleeCd", 20).forGetter(c -> c.meleeCd),
			Codec.INT.optionalFieldOf("rangedCd", 40).forGetter(c -> c.rangedCd),
			Codec.INT.optionalFieldOf("magicCd", 40).forGetter(c -> c.magicCd),
			Codec.INT.optionalFieldOf("baseChancePct", 65).forGetter(c -> c.baseChancePct),
			Codec.INT.optionalFieldOf("healthBonusPct", 35).forGetter(c -> c.healthBonusPct),
			Codec.INT.optionalFieldOf("damagePenaltyPct", 45).forGetter(c -> c.damagePenaltyPct),
			Codec.INT.optionalFieldOf("vaporizeThreshold", 8).forGetter(c -> c.vaporizeThreshold),
			Codec.FLOAT.optionalFieldOf("vaporizeMult", 1.5F).forGetter(c -> c.vaporizeMult),
			Codec.FLOAT.optionalFieldOf("swordDamage", 8.0F).forGetter(c -> c.swordDamage),
			Codec.FLOAT.optionalFieldOf("swordTrueDamage", 14.0F).forGetter(c -> c.swordTrueDamage),
			Codec.INT.optionalFieldOf("swordCd", 300).forGetter(c -> c.swordCd),
			Codec.INT.optionalFieldOf("enemyCdPenalty", 100).forGetter(c -> c.enemyCdPenalty)
	).apply(instance, AdaptationConfig::fromCodec));

	public static final SavedDataType<AdaptationConfig> TYPE = new SavedDataType<>(
			CycleReborn.id("adaptation_config"),
			AdaptationConfig::new,
			CODEC,
			DataFixTypes.LEVEL
	);

	private static AdaptationConfig fromCodec(float meleeHealPerHit, float rangedHealPerHit, float magicHealPerHit,
											  float counterHealPct, int meleeCd, int rangedCd, int magicCd,
											  int baseChancePct, int healthBonusPct, int damagePenaltyPct,
											  int vaporizeThreshold, float vaporizeMult,
											  float swordDamage, float swordTrueDamage, int swordCd, int enemyCdPenalty) {
		AdaptationConfig config = new AdaptationConfig();
		config.meleeHealPerHit = clampFraction(meleeHealPerHit);
		config.rangedHealPerHit = clampFraction(rangedHealPerHit);
		config.magicHealPerHit = clampFraction(magicHealPerHit);
		config.counterHealPct = clampFraction(counterHealPct);
		config.meleeCd = Math.max(0, meleeCd);
		config.rangedCd = Math.max(0, rangedCd);
		config.magicCd = Math.max(0, magicCd);
		config.baseChancePct = Math.max(0, baseChancePct);
		config.healthBonusPct = Math.max(0, healthBonusPct);
		config.damagePenaltyPct = Math.max(0, damagePenaltyPct);
		config.vaporizeThreshold = Math.max(0, vaporizeThreshold);
		config.vaporizeMult = Math.max(1.0F, vaporizeMult);
		config.swordDamage = Math.max(0.0F, swordDamage);
		config.swordTrueDamage = Math.max(0.0F, swordTrueDamage);
		config.swordCd = Math.max(0, swordCd);
		config.enemyCdPenalty = Math.max(0, enemyCdPenalty);
		return config;
	}

	private static float clampFraction(float value) {
		return Math.min(1.0F, Math.max(0.0F, value));
	}

	/** @return the server-wide config, creating it (at the defaults) if absent. */
	public static AdaptationConfig get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	/** The healing fraction gained per counted hit of the given kind ({@code Adaptation.MELEE}…). */
	public float healPerHit(int category) {
		return switch (category) {
			case 0 -> meleeHealPerHit;
			case 1 -> rangedHealPerHit;
			default -> magicHealPerHit;
		};
	}

	/** The cooldown (ticks) between counted hits of the given kind. */
	public int cdFor(int category) {
		return switch (category) {
			case 0 -> meleeCd;
			case 1 -> rangedCd;
			default -> magicCd;
		};
	}
}
