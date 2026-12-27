package fr.kodistan.interregne.mixin;

import com.ldtteam.structurize.items.ItemBuildTool;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;

/**
 * The build wand is called « Sceptre de bâtisseur », as every text of the mod says, instead of Structurize's « Build
 * Tool ». Through a key of ours, not Structurize's: which mod's file wins a shared key is not fixed. Every name goes
 * through it: the stack's, the item's (statistics) and the dropped entity's. On the server too: the auction house, the
 * chat and the commands write names there, and a dedicated server never loads the client mixins.
 */
@Mixin(value = ItemBuildTool.class, remap = false)
public abstract class BuildToolNameMixin extends Item
{
    private BuildToolNameMixin(final Properties properties)
    {
        super(properties);
    }

    @Override
    public String getDescriptionId()
    {
        return "item.interregne.sceptre_batisseur";
    }
}
