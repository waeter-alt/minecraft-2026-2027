package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * A new player gets the starter kit once, on first join: food, stone tools, torches and the build wand. Every hut, the
 * town hall included, is placed through the wand's catalogue: without it a survival player on a fresh server cannot
 * found a colony at all. The first slot of the hotbar is left empty and in hand, the wand is in the last one: new players
 * kept it in hand and did anything with it (R56).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class StarterKit
{
    private static final String GIVEN = "interregne_starter_kit";
    private static final ResourceLocation WAND = ResourceLocation.fromNamespaceAndPath("structurize", "sceptergold");

    private StarterKit()
    {
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player))
        {
            return;
        }
        final CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean(GIVEN) || sceptre().isEmpty())
        {
            return;
        }
        // What another mod handed him just before goes to the bag
        final Inventory inv = player.getInventory();
        final List<ItemStack> avant = new ArrayList<>();
        for (int i = 0; i < Inventory.getSelectionSize(); i++)
        {
            avant.add(inv.removeItemNoUpdate(i));
        }
        give(player);
        avant.stream().filter(stack -> !stack.isEmpty()).forEach(stack -> Rangement.ranger(player, stack));
        inv.selected = Rangement.CASE_LIBRE;
        player.connection.send(new ClientboundSetCarriedItemPacket(Rangement.CASE_LIBRE));
        persisted.putBoolean(GIVEN, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Whether this player was given the kit at his first login: his hotbar is laid out by it. */
    public static boolean recu(final Player player)
    {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(GIVEN);
    }

    private static ItemStack sceptre()
    {
        return new ItemStack(BuiltInRegistries.ITEM.get(WAND));
    }

    /**
     * Hands the kit, each object in its slot when it is free, else in the bag, never in the first slot (what does not fit falls
     * at his feet); false when the wand's mod is missing. Also /admin, for a player already equipped.
     */
    public static boolean give(final ServerPlayer player)
    {
        final ItemStack wand = sceptre();
        if (wand.isEmpty())
        {
            return false;
        }
        Rangement.sceptre(player, wand, false);
        final List<ItemStack> kit = List.of(
          new ItemStack(Items.STONE_SWORD),
          new ItemStack(Items.STONE_PICKAXE),
          new ItemStack(Items.STONE_AXE),
          new ItemStack(Items.STONE_SHOVEL),
          new ItemStack(Items.BREAD, 24),
          new ItemStack(Items.COOKED_BEEF, 16),
          new ItemStack(Items.TORCH, 48));
        final List<ItemStack> reste = new ArrayList<>();
        for (int i = 0; i < kit.size(); i++)
        {
            final int place = Rangement.CASE_LIBRE + 1 + i;
            if (player.getInventory().getItem(place).isEmpty())
            {
                player.getInventory().setItem(place, kit.get(i));
            }
            else
            {
                reste.add(kit.get(i));
            }
        }
        // Once every free slot has its own object
        reste.forEach(stack -> Rangement.ranger(player, stack));
        return true;
    }
}
