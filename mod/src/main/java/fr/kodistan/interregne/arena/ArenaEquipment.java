package fr.kodistan.interregne.arena;

import com.mojang.serialization.JsonOps;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The arena equipment (mod/docs/arenes-gameplay.md, 5, item 2): the stacks of the arena file's {@code equipement}
 * (the grapple in every arena, the glider in the Jungle, the weighted cape and the trident in the Abysses), given at
 * each appearance, on top of the kit, in their reserved slots. The {@code donjon} mod is not a compile dependency: its
 * items are looked up by id, and an id the game does not know is skipped with an error in the log and a message to the
 * admins in game (the arena still opens). The hook of a dead or leaving player's grapple is taken away, so that a dead
 * player is never pulled out of their death camera. The items go with the rest of the arena inventory at the exit.
 */
public final class ArenaEquipment
{
    /** The grapple's hook entity of the {@code donjon} mod. */
    public static final ResourceLocation HOOK = ResourceLocation.fromNamespaceAndPath("donjon", "crochet");

    /** Ids already reported missing since the arena opened: one message, not one per respawn. */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private ArenaEquipment()
    {
    }

    /** From {@link ArenaCommonParts}. */
    static void register()
    {
        ArenaSessions.addAppearHook(ArenaEquipment::give);
        ArenaSessions.addDeathHook(ArenaEquipment::removeHooks);
        ArenaRuntime.addOpenHook((level, arena) -> REPORTED.clear());
    }

    /**
     * Gives the player their arena's equipment, each stack in its slot (or the bag when the slot is taken). A stack the
     * player already has is not given twice.
     *
     * @return how many stacks were given
     */
    public static int give(final ServerPlayer player)
    {
        final String id = ArenaSessions.arenaOf(player);
        if (id == null)
        {
            return 0;
        }
        int given = 0;
        for (final ArenaLayout.Equipment entry : ArenaLayouts.get(id).equipment())
        {
            if (!BuiltInRegistries.ITEM.containsKey(entry.item()))
            {
                missing(player, id, entry.item().toString());
                continue;
            }
            final ItemStack stack;
            try
            {
                stack = ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, player.registryAccess()), entry.stack())
                  .getOrThrow(IllegalArgumentException::new);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène {} : pile d'équipement {} illisible, pas donnée", id, entry.item(), e);
                missing(player, id, entry.item().toString());
                continue;
            }
            if (stack.isDamageableItem())
            {
                stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            }
            if (place(player, entry, stack))
            {
                given++;
            }
        }
        if (given > 0)
        {
            player.inventoryMenu.broadcastChanges();
        }
        return given;
    }

    private static boolean place(final ServerPlayer player, final ArenaLayout.Equipment entry, final ItemStack stack)
    {
        final Inventory inventory = player.getInventory();
        if (entry.where().equals("accessoire"))
        {
            final ItemStack worn = ArenaAccessories.get(player, entry.accessory());
            if (worn.is(stack.getItem()) || inventory.contains(stack))
            {
                return false;
            }
            if (worn.isEmpty() && ArenaAccessories.put(player, entry.accessory(), stack))
            {
                return true;
            }
            // Never lost: in the bag, the player can still wear it by hand
            InterregneMod.LOGGER.warn("Arène : emplacement Accessories « {} » introuvable ou pris, {} mis dans le sac", entry.accessory(), entry.item());
            inventory.placeItemBackInInventory(stack);
            return true;
        }
        if (inventory.contains(stack))
        {
            return false;
        }
        final int index = entry.where().equals("barre") ? entry.index() : Inventory.getSelectionSize() + entry.index();
        if (inventory.getItem(index).isEmpty())
        {
            inventory.setItem(index, stack);
        }
        else
        {
            inventory.placeItemBackInInventory(stack);
        }
        return true;
    }

    /** An id the game does not know: the error in the log, and the admins online told once per opening. */
    private static void missing(final ServerPlayer player, final String arena, final String item)
    {
        if (!REPORTED.add(arena + "|" + item))
        {
            return;
        }
        InterregneMod.LOGGER.error("Arène {} : objet d'équipement inconnu {} (mod absent ?), sauté", arena, item);
        final Component message = Component.translatableWithFallback("interregne.arena.equipment.missing", "Équipement d'arène introuvable : %s",
          item + " (" + arena + ")").withStyle(ChatFormatting.RED);
        for (final ServerPlayer admin : player.server.getPlayerList().getPlayers())
        {
            if (admin.hasPermissions(2))
            {
                admin.sendSystemMessage(message);
            }
        }
    }

    /**
     * At a death and at the exit: every grapple hook of this player taken away, wherever it is in their level and in the
     * arena's.
     *
     * @return how many hooks were removed
     */
    public static int removeHooks(final ServerPlayer player)
    {
        final List<ServerLevel> levels = new ArrayList<>();
        levels.add(player.serverLevel());
        final String id = ArenaSessions.arenaOf(player);
        final ArenaDefinition arena = id == null ? null : Arenas.get(id);
        final ServerLevel arenaLevel = arena == null ? null : ArenaImporter.level(player.server, arena);
        if (arenaLevel != null && arenaLevel != player.serverLevel())
        {
            levels.add(arenaLevel);
        }
        int removed = 0;
        for (final ServerLevel level : levels)
        {
            final List<Projectile> hooks = new ArrayList<>();
            level.getEntities(EntityTypeTest.forClass(Projectile.class), projectile -> isHook(projectile) && projectile.getOwner() == player, hooks);
            for (final Projectile hook : hooks)
            {
                hook.discard();
                removed++;
            }
        }
        return removed;
    }

    public static boolean isHook(final Entity entity)
    {
        return HOOK.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
    }
}
