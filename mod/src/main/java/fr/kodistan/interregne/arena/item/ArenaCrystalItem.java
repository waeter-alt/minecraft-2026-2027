package fr.kodistan.interregne.arena.item;

import fr.kodistan.interregne.arena.ArenaDimensions;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * An ammunition crystal (mod/docs/mode-pvp.md, 5.2): shown on a pedestal, or on the ground where a victim dropped it.
 * It never enters an inventory: touching it turns it into the toucher's own runes or arrows, or shortens a melee kit's
 * cooldowns ({@code ArenaPickups}). One found out of an arena is gone.
 */
public final class ArenaCrystalItem extends Item
{
    private final boolean large;

    public ArenaCrystalItem(final boolean large, final Properties properties)
    {
        super(properties);
        this.large = large;
    }

    public boolean large()
    {
        return large;
    }

    @Override
    public boolean onEntityItemUpdate(final ItemStack stack, final ItemEntity entity)
    {
        if (!entity.level().isClientSide && !ArenaDimensions.isArena(entity.level()))
        {
            entity.discard();
            return true;
        }
        return false;
    }
}
