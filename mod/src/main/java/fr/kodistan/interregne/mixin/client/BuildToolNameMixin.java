package fr.kodistan.interregne.mixin.client;

import com.ldtteam.structurize.items.ItemBuildTool;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The build wand is called « Sceptre de bâtisseur », as every text of the mod says, instead of Structurize's « Build
 * Tool » (Structurize ships English only). Written here rather than in a language file: which mod's file wins a shared key
 * is not fixed, and players may play in English.
 */
@Mixin(value = ItemBuildTool.class, remap = false)
public abstract class BuildToolNameMixin extends Item
{
    private BuildToolNameMixin(final Properties properties)
    {
        super(properties);
    }

    @Override
    public Component getName(final ItemStack stack)
    {
        return Component.literal("Sceptre de bâtisseur");
    }

    /** What shows an item without a stack (statistics screen) asks here. */
    @Override
    public Component getDescription()
    {
        return Component.literal("Sceptre de bâtisseur");
    }
}
