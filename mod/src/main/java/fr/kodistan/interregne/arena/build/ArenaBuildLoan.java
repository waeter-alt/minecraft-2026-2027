package fr.kodistan.interregne.arena.build;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lends a build to an arena player and takes it back (docs/oneshot/arenes-combat-conception.md, 3). In memory only: a
 * crash leaves nothing on the player, and the arena's exit destroys everything they carry anyway. Each call can be
 * repeated: the exit hook may run twice.
 * <p>
 * Only the items for now: the passives and modifiers ({@link ArenaBuild#prets}), the player's own skill tree put aside
 * and the effects cleared on a change are still to come.
 */
public final class ArenaBuildLoan
{
    /** What a player is lent now. */
    public record Porte(ArenaBuild build, int niveau)
    {
    }

    private static final Map<UUID, Porte> PORTES = new ConcurrentHashMap<>();

    private ArenaBuildLoan()
    {
    }

    /** Takes back the build worn, if any, and lends this one. */
    public static void apply(final ServerPlayer player, final ArenaBuild build, final int niveau)
    {
        clear(player);
        final Porte porte = new Porte(build, Math.clamp(niveau, 1, ArenaBuild.NIVEAU_MAX));
        PORTES.put(player.getUUID(), porte);
        placer(player, porte);
    }

    /** Takes back everything lent for a build; harmless without one. A copy of the player's own equipment stays. */
    public static void clear(final ServerPlayer player)
    {
        PORTES.remove(player.getUUID());
        if (ArenaBuildItems.retirer(player, marque -> !marque.equals(ArenaBuildItems.PERSO)) > 0)
        {
            player.inventoryMenu.broadcastChanges();
        }
    }

    /** At a respawn or a reconnection: the same build, new. Nothing without one. */
    public static void reapply(final ServerPlayer player)
    {
        final Porte porte = worn(player);
        if (porte != null)
        {
            apply(player, porte.build(), porte.niveau());
        }
    }

    @Nullable
    public static Porte worn(final ServerPlayer player)
    {
        return PORTES.get(player.getUUID());
    }

    /** At the server stop: in solo, the next world must not inherit it. */
    static void reset()
    {
        PORTES.clear();
    }

    private static void placer(final ServerPlayer player, final Porte porte)
    {
        final ArenaBuildItems.Tenue tenue = ArenaBuildItems.tenue(porte.build(), porte.niveau());
        porter(player, EquipmentSlot.HEAD, tenue.tete());
        porter(player, EquipmentSlot.CHEST, tenue.torse());
        porter(player, EquipmentSlot.LEGS, tenue.jambes());
        porter(player, EquipmentSlot.FEET, tenue.pieds());
        porter(player, EquipmentSlot.OFFHAND, tenue.gauche());
        ranger(player.getInventory(), 0, tenue.main());
        // The arrows in the bag: the hotbar keeps its places for the arena's equipment and what is picked up
        ranger(player.getInventory(), Inventory.getSelectionSize(), tenue.fleches());
        player.inventoryMenu.broadcastChanges();
    }

    private static void porter(final ServerPlayer player, final EquipmentSlot slot, final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return;
        }
        final ItemStack pris = player.getItemBySlot(slot);
        player.setItemSlot(slot, stack);
        rendre(player.getInventory(), pris);
    }

    private static void ranger(final Inventory inventory, final int index, final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return;
        }
        final ItemStack pris = inventory.getItem(index);
        inventory.setItem(index, stack);
        rendre(inventory, pris);
    }

    /** What held the place (equipment of the arena, something picked up) goes to the bag: the build is always worn. */
    private static void rendre(final Inventory inventory, final ItemStack pris)
    {
        if (!pris.isEmpty())
        {
            inventory.placeItemBackInInventory(pris);
        }
    }
}
