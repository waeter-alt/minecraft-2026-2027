package fr.kodistan.interregne.tutorial;

import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.colony.Rangement;
import fr.kodistan.interregne.colony.StarterKit;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;

import java.util.function.BooleanSupplier;

/**
 * During the tutorial what is picked up goes to the bag, not into the first slot of the hotbar, kept free (R56). What the
 * game hands over (shop, tablet, a class's weapon) stays where the player sees it: only before the town is founded does it
 * avoid the first slot. An object is never refused for it. Called by InventoryMixin and ItemEntityRamassageMixin.
 */
public final class CaseUne
{
    /** An object on the ground is being picked up (server thread). */
    private static boolean ramassage;

    private CaseUne()
    {
    }

    public static boolean ramasser(final BooleanSupplier ajout)
    {
        final boolean avant = ramassage;
        ramassage = true;
        try
        {
            return ajout.getAsBoolean();
        }
        finally
        {
            ramassage = avant;
        }
    }

    /** The slot a new object takes, or -1 to leave it to the game. */
    public static int place(final ServerPlayer player)
    {
        final Inventory inv = player.getInventory();
        // Full hotbar: the game already goes to the bag
        if (!barreLibre(inv) || !StarterKit.recu(player) || ArenaDimensions.isArena(player.level()) || ArcheryGame.of(player.getUUID()) != null
              || !Tutorial.enCours(player))
        {
            return -1;
        }
        if (ramassage)
        {
            return Rangement.place(inv, Rangement.Ordre.RAMASSE);
        }
        return Tutorial.referenceColony(player) == null ? Rangement.place(inv, Rangement.Ordre.DONNE) : -1;
    }

    private static boolean barreLibre(final Inventory inv)
    {
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
        {
            if (inv.getItem(i).isEmpty())
            {
                return true;
            }
        }
        return false;
    }
}
