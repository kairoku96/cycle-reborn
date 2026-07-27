package kairoku.cycle.client.mixin;

import kairoku.cycle.client.hud.CycleHud;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Lifts the chat clear of the bottom-left Cycle block. Vanilla parks the chat's lowest line 40px above
 * the screen edge, which lands right on top of the lives row once an archetype adds its indicator,
 * meter and overlay lines. Both the drawing path and the clickable-text capture funnel into the same
 * private overload, and its first int is the screen height the chat measures up from — trimming that
 * moves the text and its hitboxes together, so links stay clickable where they're drawn.
 */
@Mixin(ChatComponent.class)
public abstract class ChatLiftMixin {
	@ModifyVariable(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;"
			+ "IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
			at = @At("HEAD"), index = 2, argsOnly = true)
	private int cycle$liftChatAboveLives(int height) {
		return height - CycleHud.chatClearance();
	}
}
