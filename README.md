# Cycle: Reborn

A Fabric mod (Minecraft 26.2, Java 25) implementing a **12-life power cycle**: every player carries
one of thirteen archetypes, each a strict three-part object — a **passive** (always on), an
**activated ability** (`R`, cooldown-gated; `Shift+R` for alternate modes), and a conditional
**weakness**. Dying burns a life and banks a reroll.

## The 12-Life Economy

- Players start with **12 lives**. Dying loses one and **banks a reroll** — your power survives death.
- Banked **rerolls** are spent from the **Reroll button in the ability menu** (`H`), behind a confirm
  popup; the HUD counts them beside a sigil icon in the bottom-left corner.
- **Undying Skull** (a totem of undying crafted atop a fallen player's head; unstackable, also
  placeable as a trophy block) grants **one extra life above your current count**, capped one past
  the 12-life base (13 max). Regained lives show as **gold absorption-style hearts** ahead of the red
  ones and are burned first on death. `Shift`+right-click opens the revive menu to spend the skull on
  another player instead — the only way to bring back an ally stuck in spectator.
- Player heads and Undying Skulls never stack.
- At **0 lives** you respawn as a spectator until someone restores a life for you.
- Press `H` for the **ability-details menu**: your archetype's emblem plus full passive/active/weakness
  descriptions. The HUD shows the R-move indicator icon, whose color refills bottom-to-top over the
  greyscale art as the cooldown recharges.

## The Thirteen Archetypes

| Archetype | Passive | Active | Weakness |
|---|---|---|---|
| **Ice** | Frozen Touch — melee frost (1 s, visual + slow; 0.5 s while burning), freeze-immune, walks on powder snow | Icicle Spear — straight-line projectile, 3 blocks/tick to ~30 blocks; 8 dmg w/ 25% AP (+25% vs frozen), 3 s managed freeze + Slowness II, 3-block shatter burst (4 dmg + freeze); 12.5 s cd | Melting Point — Nether: Weakness I, no freeze at all, 15 s cd; burning outside it: Slowness I, frost halved |
| **Storm** | Eye of the Storm — +5/10/20% melee damage by weather (clear/rain/thunder); Static Discharge: direct blows have a 5% chance to lock the attacker 0.5 s (no reflected damage) | Lightning Call — hold `R` a full second, instant bolt at the aimed point (35 blocks). Clear/rain: 6 dmg w/ 25% AP in a 3-block radius + 5 s fire, 20 s cd; 7% (25% in rain) to flip the sky to thunder (the flip never counts as a thunder cast). Thunder: two strikes, 4 dmg each, 15 s cd | Grounded — no bonuses, Weakness I, bolts −25% |
| **Windrider** | Featherstep — 75% less fall damage; airborne +20% KB resist (net +10%); airborne targets take +20% from your melee | Windleap — ground launch carries everything within 5 blocks up (slow falling 2 s) / omnidirectional air dash that resets fall distance (mid-dash spear capped at 10 for 1.5 s); 10 s cd | Lightweight — −10% grounded melee, +10% knockback taken |
| **Void** | Abyssal Adaption — after 2 s in darkness (light < 5): night vision, Regen II, Resistance I; in deep dark (light < 4) become a wisp of black smoke: no hitbox, invisible body, free flight (attacking condenses you 3 s, taking a hit 5 s, interacting 2 s; no regen/resistance as smoke); Shift+`R` veils your name tag; undead stay neutral unless provoked | Void Domain — grounded cast unfolds a rendered 12-block sphere of darkness for 10 s: trapped players get a true blackout (sun never pierces; carried block light reads 8 levels dimmer), mobs get Blindness + Darkness, the wall kills outward momentum and sets bodies back inside; you get Slowness I inside and are NOT invisible. 20 s cooldown after it closes | Light Exposure — fire exactly ×2 (respects i-frames), burns 50% longer |
| **Speedster** | Momentum — +5% speed always; sprinting winds up +25% over ~5 s (bleeds 4× faster when you stop) | Overdrive — 10 s of +70% speed, Strength I, 50% KB resist; a main-hand spear bleeds the bonus −25%/0.2 s; crash = Slowness II + Nausea 10 s; 20 s cd from the crash | Fragile Body — falls +25% |
| **The Rift Stalker** | Spatial Affinity — no pearl damage, 0.5 s post-teleport invulnerability | Rift Walk — aim at a creature (≤5 blocks): tag (2 s cd, lasts 12 s), re-cast to warp behind and strike (weapon + 3 true AP, Blindness 3 s + Slowness II 3 s, 15 s cd); aim at nothing: recall matrix (2 s cd; shatters past 100 blocks, on dimension change, or after 22 s), re-cast to jump (15 s cd). A private magenta warp dot + beacon beam marks your anchor — visible to you alone. `Shift+R` discards free | Spatial Echo — every jump leaves a 5 s particle trail |
| **Full Auto** | Extended Reach — +0.5 melee reach, +0.5 attack knockback | Adjudication — toggle; 10 rounds/s hitscan to 30 blocks (0.5 dmg, 50% AP, no knockback; invulnerable targets take 25%); a raised, facing shield blocks at 1 durability/round; 2% per round to grind 4 durability off every armor piece/shield; 40-round mag, 5 s reload (auto or `Shift+R`) | Heavy Weapon — firing: −60% speed, no sprint/jump, turn speed 35%; reloading: −35% speed, no sprint |
| **Blaze** | Flameborn — complete fire immunity; bathing in fire/lava grants Regen I; direct blows on you have a 40% chance to sear the attacker alight for 3 s | Inferno Blast — fireball at 1.2 blocks/tick to ~72 blocks; power-2 terrain explosion (harmless to flesh), 4 dmg w/ 25% AP within 4 blocks, burning ground; you take no damage but 3× knockback (ignores armor/KB resist) with a 5 s fall grace — an intentional rocket jump; 15 s cd | Overheated — water/powder snow/rain: −25% attack speed and blast locked until 2.5 s after drying |
| **Adaptation** | Mahoraga Wheel — every wound is sorted into **melee / ranged / magic** (fire, blasts, and abilities merged), and each kind carries a **healing fraction**: every blow of a kind is mended by that kind's live fraction (50% melee → half of every melee blow comes back). The fraction only climbs on a **counter** — a hit that lands off the kind's cooldown (1 / 2 / 2 s) AND wins the adapt roll — and a counter also mends a flat **75%** of itself. Per-counter climb: melee **+12.5%**, ranged/magic **+20%**, up to **100%** (fully adapted → the whole blow heals). The wheel counts **two kinds at once**, or **one** while a kind is already fully adapted; a new kind never overwrites the old on contact — it must reach 100% itself, and doing so cancels the previous 100% kind. Mahoraga's **Dharma Wheel** hangs over your head in combat — no hitbox, no particles, lit by the world, visible even while invisible; it spins on every counter (a put-away wheel does the demanifested-turn cameo). `Shift+R` puts it away or calls it back (persists across relogs) | Sword of Extermination — a forward cleave (~4 blocks) for **4 hearts**; if the wheel is carrying any adaptation it **consumes the strongest one** for **7 hearts of true damage** (bypasses armor) and heaps **+5 s** onto every struck opponent's own ability cooldown; 15 s cd | Vaporization Threshold — the bigger a blow, the **less likely** it lands a counter; the lower your health, the **more likely** it does. And a single blow **past 4 hearts** of a kind you haven't started adapting to hits **×1.5** — you're easy to burst down before the wheel turns. Death resets the wheel entirely — every life starts unadapted. All numbers server-tunable via `/cycle adaptation` |
| **Blood Hunter** | Bloodlust — charged melee hits grant Blood Stacks (max 10; decay 1/s after 5 s idle); each stack +5% attack speed, +2% move speed | Blood Surge — 0 stacks: dash, gain 1, cap 5 for 5 s, 10 s cd; 1–4: refill to 5 + 10% speed 10 s; 5–9: burn 5 for +15% dmg & 12% lifesteal 8 s; 10: burn all for +25% dmg & 25% lifesteal 10 s; 25 s cd | Vampiric Drain — all healing 65% (lifesteal exempt); at 0 stacks: −5% speed, projectiles +25% |
| **Transcendence Flow** | Flow State — 40% autododge of readable frontal attacks (melee, projectiles, explosions, abilities; never lava/potions/void; flanking always lands); dodges are real maneuvers (roll/backflip/flip-behind), eyes locked on the foe; each dodge or strike opens a 0.4 s free-dodge window | Transcendence — 15 s of 100% dodge on readable frontal attacks + auto piercing barrage; afterwards Slowness II, Weakness II, Mining Fatigue I and no autododge for 10 s; 30 s cd after it ends | Vulnerable State — no autododge while sprinting, using items (+1 s after), riding/gliding, 3 s after attacking, or 0.5 s after a dodge (unless in the free window) |
| **Prowler** | Pulse Talons — double jump (5 s cd, not refunded by landing); charged melee sinks Echo Marks (10 s, max 3) — marks are private, only you can see or spend them; the victim only hears a rising hum; striking a 3-mark foe detonates them: 3 true dmg + a temporary absorption heart (10 s) back to you | Kinetic Rush — a fixed-track 7-block dash (0.25 s) ending in a dead stop, piercing clean through every body (no contact damage); dashing through a foe carrying your mark consumes it — 2 dmg 100% AP + an absorption heart — and resets the dash; 20 s cd. `Shift+R` hurls a kinetic spear (2 charges, one back every 20 s): flies straight to 80 blocks, 5-block burst of 1 true dmg, no knockback, marks everything caught | Resonance Rupture — explosions hit +25%; an explosion, an 8+ block fall, or any hit taken mid-dash locks your kinetics 3 s and shatters all your absorption |
| **Healer** | Living Mend — permanent Regeneration I, surging to Regen II at 4 hearts or below | Healing Circle — a 5 s, 5-block circle planted at your feet: 1♥/s for you, 0.5♥/s for everyone else inside (friend or foe); 20 s cd. `Shift+R` = instant 4♥ self heal, overheal → up to 2 absorption hearts; 20 s cd | Frail Vessel — 1 fewer heart of max health |

## Admin commands (`/cycle`, permission level 2)

`set <power>` · `lives <n>` · `rerolls <n>` · `reroll` · `adaptation` (show Adaptation's server-wide
tuning) · `adaptation heal <melee> <ranged> <magic>` (fraction climb % per counter) ·
`adaptation counter <percent>` (flat heal on a counter hit) ·
`adaptation cooldown <melee> <ranged> <magic>` (seconds between counters) ·
`adaptation chance <base> <healthbonus> <damagepenalty>` (adapt-roll percents) ·
`adaptation vaporize <hearts> <multiplier>` · `adaptation sword <hearts> <truehearts> <cooldown> <enemypenalty>`

## Building

Requires JDK 25 (`JAVA_HOME` must point at it):

```
./gradlew build
```

The jar lands in `build/libs/`.
