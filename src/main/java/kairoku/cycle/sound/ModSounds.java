package kairoku.cycle.sound;

import kairoku.cycle.CycleReborn;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Custom sound events — the Mahoraga wheel's turn, and the louder final turn (fully adapted). Both
 *  are played client-side by the renderer. */
public final class ModSounds {
	public static final Identifier WHEEL_TURN_ID = CycleReborn.id("wheel_turn");
	public static final SoundEvent WHEEL_TURN = SoundEvent.createVariableRangeEvent(WHEEL_TURN_ID);
	public static final Identifier WHEEL_TURN_FINAL_ID = CycleReborn.id("wheel_turn_final");
	public static final SoundEvent WHEEL_TURN_FINAL = SoundEvent.createVariableRangeEvent(WHEEL_TURN_FINAL_ID);

	private ModSounds() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.SOUND_EVENT, WHEEL_TURN_ID, WHEEL_TURN);
		Registry.register(BuiltInRegistries.SOUND_EVENT, WHEEL_TURN_FINAL_ID, WHEEL_TURN_FINAL);
	}
}
