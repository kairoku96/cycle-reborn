package kairoku.cycle.power;

import net.minecraft.util.RandomSource;

/**
 * The power archetypes. Every archetype is a strict three-part object — a passive (always
 * active), an activated ability (on-demand, cooldown-gated), and a conditional weakness — implemented
 * across {@link PowerManager}, the damage/attack events, and the pending-effect world systems.
 * The description strings feed the client's ability-details menu (default key H).
 */
public enum PowerType {
	ICE("ice", "Ice",
			"Frozen Touch", "Your fist coats the target with ice. Bare hands and non-weapons pile it "
					+ "higher, blades don't. Freezing can never harm you, and you tread powder snow like "
					+ "stone.",
			"Icicle Spear", "Hurl a piercing icicle. Freezes the target solid for a short time, and "
					+ "shatters into a frost burst that chips and freezes everything nearby.",
			"Melting Point", "Fire and the Nether sap you. Slowed and your frost halved while burning; "
					+ "in the Nether you are weakened, your frost stops sticking entirely, and the spear "
					+ "becomes harder to manifest."),
	STORM("storm", "Storm",
			"Eye of the Storm", "Under open sky your blows carry the weather. The more chaotic the "
					+ "weather, the harder you hit. Anyone who strikes you risks a static jolt that "
					+ "briefly locks them in place.",
			"Lightning Call", "Hold the ability key to draw the storm down. After a full second's charge, "
					+ "lightning strikes the point you aim at. In a thunderstorm it strikes twice and "
					+ "explodes. The bolt may also, in clearer skies, rarely trigger a raging thunderstorm.",
			"Grounded", "Cut off from the sky you weaken. No storm damage bonus, Weakness indoors and "
					+ "underground, and your bolts land a quarter weaker."),
	WINDRIDER("windrider", "Windrider",
			"Featherstep", "Falls hit you far softer, and while airborne you shrug off extra knockback. "
					+ "Targets caught off the ground take extra from your blows.",
			"Windleap", "On the ground: a soaring leap with slow falling that hurls everything in range "
					+ "with you, gently.\nIn the air: an omnidirectional dash toward wherever you're "
					+ "looking.",
			"Lightweight", "A frame built for the air, your melee hits softer while grounded and hits "
					+ "push you farther."),
	VOID("void", "Void",
			"Abyssal Adaption", "Linger in darkness (light under 5) for 2s and the void sustains you "
					+ "with night vision, regeneration, and resistance until you step back into the light. "
					+ "The undead know their own: they stay neutral unless you strike first. In deep "
					+ "darkness your body unravels into untouchable smoke and takes flight.",
			"Void Domain", "Unfold a 12-block sphere of darkness from the ground. Everyone else inside "
					+ "is blinded and walled in, while you stalk the dark on even footing. Sunlight never "
					+ "pierces the wall — only strong carried light thins it.",
			"Light Exposure", "Fire is much more deadly. It deals double damage to you and clings "
					+ "longer."),
	SPEEDSTER("speedster", "Speedster",
			"Momentum", "You start 5% faster, and sprinting winds your legs up to greater speed over "
					+ "time. Your stride runs straight up full 1-block steps without slowing. Stopping "
					+ "bleeds the momentum off fast.",
			"Overdrive", "10 seconds of greatly boosted speed, Strength, and knockback resistance, "
					+ "followed by a huge crash.",
			"Fragile Body", "A body tuned for speed, not impact means you take falls harder."),
	RIFT_STALKER("rift_stalker", "Rifter",
			"Spatial Affinity", "Teleporting leaves you completely untouchable for half a second, and "
					+ "ender pearls never hurt you.",
			"Rift Walk", "You can either tag a location or entity, and teleport back to it on command.",
			"Spatial Echo", "Every jump leaves a shimmering trail between departure and arrival."),
	FULL_AUTO("full_auto", "Full Auto",
			"Extended Reach", "Your arms strike half a block farther and every hit knocks harder.",
			"Adjudication", "Toggle your hitscan rifle. Hold attack to fire a fully automatic rifle, "
					+ "capable of 40 rounds over 4 seconds, with low damage. Hold sneak + activation for "
					+ "5s to reload fully.",
			"Heavy Weapon", "The gun weighs on you: firing and reloading slows your walk to a crawl and "
					+ "slows your turning speed."),
	BLAZE("blaze", "Blaze",
			"Fireborn", "Immune to all fire damage. Bathing in flame slowly mends you, and anyone who "
					+ "strikes you risks being seared alight.",
			"Inferno Blast", "Launch an explosive fireball that tears through terrain and deals damage "
					+ "through its searing heat.",
			"Overheated", "Getting doused — water, powder snow, or standing in rain — slows your swing "
					+ "and locks the inferno blast until shortly after you dry off."),
	ADAPTATION("adaptation", "Adaptation",
			"Adaptive Wheel", "Your body learns every wound. Blows are sorted into three kinds — melee, "
					+ "projectile, and magic (fire, blasts, and sorcery alike) — and enough separate hits "
					+ "of one kind turns the wheel: that kind bites far shallower for a while. Hits landing "
					+ "too close together only count once, going unhurt by a kind for long resets its "
					+ "progress, and the wheel holds at most two turnings — a third replaces the oldest. "
					+ "The turning is loud enough for your foe to hear.",
			"Divergent Sila", "The wheel manifests: a cleaving shockwave tears through everything ahead, "
					+ "your body instantly turns the wheel against whatever hurt it last, and the wound "
					+ "knits itself shut for a few seconds.\n"
					+ "Shift + activate puts the wheel over your head away, or calls it back — purely a "
					+ "matter of presence. Even set aside it still flickers into view for an instant "
					+ "whenever it turns.",
			"The Untested Wheel", "Nothing is yours from birth: any kind of blow the wheel has not yet "
					+ "turned against cuts deeper, and death resets the wheel entirely."),
	BLOOD_HUNTER("blood_hunter", "Blood Hunter",
			"Bloodlust", "Every clean melee hit builds a blood stack (max 10) that decays over time, but "
					+ "each stack grants bonus movement and attack speed.",
			"Blood Surge", "Spend your blood.\n0 stacks: A desperate lunge.\n1-4: Refill to 5 and surge "
					+ "with speed.\n5-9: Burn 5 for extra damage and lifesteal temporarily.\n10: Burn 10 "
					+ "for even more extra damage and lifesteal as well as frozen decay temporarily.",
			"Vampiric Drain", "All healing except your lifesteal is reduced, and at zero stacks you slow "
					+ "down and take more projectile damage."),
	TRANSCENDENCE("transcendence", "Transcendence Flow",
			"Flow State", "While your body is calm, it moves on its own, able to dodge some attacks.",
			"Transcendence", "15 seconds of perfect awareness where every readable attack is dodged with "
					+ "a massive cooldown and a temporary excessively vulnerable period afterwards.",
			"Vulnerable State", "The flow shatters while you sprint, attack, or use items."),
	PROWLER("prowler", "Prowler",
			"Pulse Talons", "Kinetic grace lets you leap again in mid-air. Charged melee blows sink Echo "
					+ "Marks into a target, and striking a fully marked foe detonates them for bonus "
					+ "damage and a fleeting absorption heart. Your marks are yours alone — no one else "
					+ "can see or spend them; the victim only hears a rising hum.",
			"Kinetic Rush", "Dash a set distance along your gaze and stop dead, passing clean through "
					+ "bodies. Dashing through a foe carrying your Echo Mark spends it for piercing "
					+ "damage and resets the dash.\nShift + activate to hurl a kinetic spear that bursts "
					+ "on impact and marks everything nearby.",
			"Resonance Rupture", "Explosions hit you harder, and a hard fall or a hit taken mid-dash "
					+ "ruptures you, locking your kinetics and shattering your shields."),
	HEALER("healer", "Healer",
			"Living Mend", "Your body never stops knitting itself back together, granting permanent "
					+ "regeneration.",
			"Healing Circle", "Consecrate the ground at your feet for 5s, where every living thing gets "
					+ "healed — you most of all — or shift + activate for instant self-healing.",
			"Frail Vessel", "A body given over to mending holds less for their own, by giving up 1 "
					+ "permanent heart.");

	/**
	 * Archetypes withheld from players in this build: never rolled, never settable through commands, and
	 * migrated off any existing save (see {@link PowerManager#ensurePower}). Adaptation (the Mahoraga
	 * wheel) is gated off entirely for the 0.3.0 beta while it's still being tuned.
	 */
	public static final java.util.Set<PowerType> DISABLED = java.util.EnumSet.of(ADAPTATION);

	private final String key;
	private final String displayName;
	private final String passiveName;
	private final String passiveDescription;
	private final String activeName;
	private final String activeDescription;
	private final String weaknessName;
	private final String weaknessDescription;

	PowerType(String key, String displayName, String passiveName, String passiveDescription,
			  String activeName, String activeDescription, String weaknessName, String weaknessDescription) {
		this.key = key;
		this.displayName = displayName;
		this.passiveName = passiveName;
		this.passiveDescription = passiveDescription;
		this.activeName = activeName;
		this.activeDescription = activeDescription;
		this.weaknessName = weaknessName;
		this.weaknessDescription = weaknessDescription;
	}

	public String key() {
		return key;
	}

	public String displayName() {
		return displayName;
	}

	public String passiveName() {
		return passiveName;
	}

	public String passiveDescription() {
		return passiveDescription;
	}

	public String activeName() {
		return activeName;
	}

	public String activeDescription() {
		return activeDescription;
	}

	public String weaknessName() {
		return weaknessName;
	}

	public String weaknessDescription() {
		return weaknessDescription;
	}

	public static PowerType byKey(String key) {
		// Save migration: the old Warper and Tagger archetypes fused into the Rift Stalker.
		if ("warper".equals(key) || "tagger".equals(key)) {
			return RIFT_STALKER;
		}
		// Save migration: the admin-only Binding Exchange slot became the Rinnegan, which in turn
		// was reforged into the freely rollable Adaptation.
		if ("binding".equals(key) || "rinnegan".equals(key)) {
			return ADAPTATION;
		}
		for (PowerType type : values()) {
			if (type.key.equals(key)) {
				return type;
			}
		}
		return null;
	}

	/** True when players may roll, be dealt, or be set to this archetype (all but {@link #DISABLED}). */
	public boolean isPlayerAccessible() {
		return !DISABLED.contains(this);
	}

	/**
	 * A uniformly random player-accessible archetype, excluding {@code not} (pass null to allow every
	 * accessible archetype). Withheld archetypes ({@link #DISABLED}) are never rolled.
	 */
	public static PowerType random(RandomSource random, PowerType not) {
		PowerType[] all = values();
		PowerType rolled = all[random.nextInt(all.length)];
		while (rolled == not || DISABLED.contains(rolled)) {
			rolled = all[random.nextInt(all.length)];
		}
		return rolled;
	}
}
