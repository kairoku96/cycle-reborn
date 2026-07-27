package kairoku.cycle.item;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.block.ModBlocks;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.Equippable;

import java.util.function.Function;

/** Registers the Undying Skull (regained life) and slots it into the creative inventory. */
public final class ModItems {
	// Wearable: diamond-helmet stats drawn straight from the vanilla material so they can never
	// drift (durability 363, +3 armor, +2 toughness, enchantability 10, diamond-repairable). No
	// equipment asset — the skull itself renders on the head instead of a helmet model.
	public static final Item UNDYING_SKULL = register("undying_skull",
			properties -> new UndyingSkullItem(ModBlocks.UNDYING_SKULL, properties),
			new Item.Properties().stacksTo(1).fireResistant().useBlockDescriptionPrefix()
					.durability(ArmorType.HELMET.getDurability(ArmorMaterials.DIAMOND.durability()))
					.attributes(ArmorMaterials.DIAMOND.createAttributes(ArmorType.HELMET))
					.enchantable(ArmorMaterials.DIAMOND.enchantmentValue())
					.repairable(ArmorMaterials.DIAMOND.repairIngredient())
					.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD)
							.setEquipSound(ArmorMaterials.DIAMOND.equipSound())
							.build()));

	private ModItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, CycleReborn.id(name));
		Item item = factory.apply(properties.setId(key));
		if (item instanceof net.minecraft.world.item.BlockItem blockItem) {
			blockItem.registerBlocks(Item.BY_BLOCK, item); // block.asItem() / pick-block support
		}
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	/** Forces class-load (static registration above) and adds the skull to a creative tab. */
	public static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> output.accept(UNDYING_SKULL));
	}
}
