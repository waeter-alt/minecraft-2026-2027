package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.List;

/**
 * A new player gets the starter kit once, on first join: food, stone tools, torches and the build wand. Every hut, the
 * town hall included, is placed through the wand's catalogue: without it a survival player on a fresh server cannot
 * found a colony at all.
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
        if (persisted.getBoolean(GIVEN))
        {
            return;
        }
        if (!give(player))
        {
            return;
        }
        persisted.putBoolean(GIVEN, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** Hands the kit (what does not fit falls at his feet); false when the wand's mod is missing. Also /admin. */
    public static boolean give(final ServerPlayer player)
    {
        final ItemStack wand = new ItemStack(BuiltInRegistries.ITEM.get(WAND));
        if (wand.is(Items.AIR))
        {
            return false;
        }
        for (final ItemStack stack : List.of(wand,
          new ItemStack(Items.STONE_SWORD),
          new ItemStack(Items.STONE_PICKAXE),
          new ItemStack(Items.STONE_AXE),
          new ItemStack(Items.STONE_SHOVEL),
          new ItemStack(Items.BREAD, 24),
          new ItemStack(Items.COOKED_BEEF, 16),
          new ItemStack(Items.TORCH, 48)))
        {
            if (!player.getInventory().add(stack))
            {
                player.drop(stack, false);
            }
        }
        return true;
    }
}
