package fr.kodistan.interregne.colony;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntPredicate;

/**
 * Where an object goes in the inventory of a player whose hotbar is laid out for him (R56): the first slot stays free, the
 * build wand has the last one. Nothing is ever destroyed: what fits nowhere falls at his feet. {@link #place} is pure:
 * {@code RangementTest}.
 */
public final class Rangement
{
    /** The slot left free on the far left of the hotbar. */
    public static final int CASE_LIBRE = 0;
    /** The wand's slot, on the far right. */
    public static final int CASE_SCEPTRE = 8;
    private static final int BARRE = 9;
    private static final int TOTAL = 36;

    public enum Ordre
    {
        /** Picked up: the bag, then the hotbar, its first slot last. */
        RAMASSE,
        /** Handed to him: as the game does, but the first slot last. */
        DONNE,
        /** Put away: the bag, then the hotbar, never its first slot. */
        RANGE
    }

    private Rangement()
    {
    }

    /** The empty slot (0-35) to fill, or -1. */
    public static int place(final IntPredicate vide, final Ordre ordre)
    {
        final int sac = premiere(vide, BARRE, TOTAL);
        final int barre = premiere(vide, CASE_LIBRE + 1, BARRE);
        final int mieux = ordre == Ordre.DONNE ? barre >= 0 ? barre : sac : sac >= 0 ? sac : barre;
        return mieux < 0 && ordre != Ordre.RANGE && vide.test(CASE_LIBRE) ? CASE_LIBRE : mieux;
    }

    private static int premiere(final IntPredicate vide, final int de, final int a)
    {
        for (int i = de; i < a; i++)
        {
            if (vide.test(i))
            {
                return i;
            }
        }
        return -1;
    }

    public static int place(final Inventory inv, final Ordre ordre)
    {
        return place(i -> inv.getItem(i).isEmpty(), ordre);
    }

    /** Puts it away: onto the same objects, then {@link Ordre#RANGE}, else at his feet. */
    public static void ranger(final ServerPlayer player, final ItemStack stack)
    {
        final Inventory inv = player.getInventory();
        for (int i = CASE_LIBRE + 1; i < TOTAL && !stack.isEmpty(); i++)
        {
            final ItemStack la = inv.getItem(i);
            if (!la.isEmpty() && la.isStackable() && ItemStack.isSameItemSameComponents(la, stack))
            {
                final int n = Math.min(stack.getCount(), la.getMaxStackSize() - la.getCount());
                if (n > 0)
                {
                    la.grow(n);
                    stack.shrink(n);
                    inv.setChanged();
                }
            }
        }
        if (!stack.isEmpty())
        {
            poser(player, stack, place(inv, Ordre.RANGE));
        }
    }

    /**
     * The wand in its slot, what was there in the bag. With no room in the bag, what was there stays and the wand goes where
     * there is room, else at his feet.
     *
     * @param secours whether the first slot may take it when there is no other
     */
    public static void sceptre(final ServerPlayer player, final ItemStack sceptre, final boolean secours)
    {
        final Inventory inv = player.getInventory();
        final ItemStack avant = inv.getItem(CASE_SCEPTRE);
        if (!avant.isEmpty())
        {
            final int sac = premiere(i -> inv.getItem(i).isEmpty(), BARRE, TOTAL);
            if (sac < 0 || avant.is(sceptre.getItem()))
            {
                poser(player, sceptre, place(inv, secours ? Ordre.RAMASSE : Ordre.RANGE));
                return;
            }
            inv.setItem(sac, avant);
        }
        inv.setItem(CASE_SCEPTRE, sceptre);
    }

    private static void poser(final ServerPlayer player, final ItemStack stack, final int place)
    {
        if (place < 0)
        {
            player.drop(stack, false);
        }
        else
        {
            player.getInventory().setItem(place, stack);
        }
    }
}
