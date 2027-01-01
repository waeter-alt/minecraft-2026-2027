package fr.kodistan.interregne.arena.build;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * « Mon équipement » in the arena: marked copies ({@link ArenaBuildItems#PERSO}) of what the player wore when entering,
 * read from their stash, which is never written (docs/oneshot/arenes-combat-conception.md, 5.4).
 * <p>
 * Not written yet: signatures only, nothing is lent.
 */
public final class ArenaOwnGear
{
    private ArenaOwnGear()
    {
    }

    /**
     * Gives the copies to a player without a build.
     *
     * @return false when there is neither weapon nor armour to copy: the caller gives the base kit instead
     */
    public static boolean give(final ServerPlayer player)
    {
        return false;
    }

    /** Takes the copies back (a build is put on); harmless without any. */
    public static void clear(final ServerPlayer player)
    {
    }

    /** At the exit: what was read of the stash is forgotten. */
    public static void forget(final ServerPlayer player)
    {
    }

    /** Head, chest, legs, feet, main hand, off hand, for the screen's character; empty when there is nothing to show. */
    public static List<ItemStack> apercu(final ServerPlayer player)
    {
        return List.of();
    }
}
