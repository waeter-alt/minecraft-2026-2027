package fr.kodistan.interregne.client.commerce;

import com.mojang.blaze3d.platform.InputConstants;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.DiplomacyKey;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/**
 * The key that opens the kingdom map from the game (M by default; the player can rebind it in the controls).
 */
public final class MapKey
{
    public static final KeyMapping MAPPING = new KeyMapping("key.interregne.carte", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "key.categories.interregne");

    private MapKey()
    {
    }

    /**
     * The player's colony's town hall level, or -1 when they have no colony (the map then stays open: nothing to level up yet).
     */
    private static int townHallLevel(final Minecraft minecraft)
    {
        if (DiplomacyKey.playerColony(minecraft) instanceof IColonyView view)
        {
            return view.getTownHall() == null ? 0 : view.getTownHall().getBuildingLevel();
        }
        return -1;
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Register
    {
        @SubscribeEvent
        public static void onKeys(final RegisterKeyMappingsEvent event)
        {
            event.register(MAPPING);
        }
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
    public static final class Tick
    {
        @SubscribeEvent
        public static void onTick(final ClientTickEvent.Post event)
        {
            final Minecraft minecraft = Minecraft.getInstance();
            while (MAPPING.consumeClick())
            {
                // Only from the game itself: a text field or another window keeps its keys
                if (minecraft.screen == null && minecraft.level != null)
                {
                    final int townHall = townHallLevel(minecraft);
                    if (townHall >= 0 && townHall < BuildingUnlocks.MAPS_LEVEL)
                    {
                        // Like the town hall's own map: both open from the same level
                        minecraft.player.displayClientMessage(Component.literal("La carte du royaume se débloque au niveau " + BuildingUnlocks.MAPS_LEVEL
                          + " de l'hôtel de ville (il est au niveau " + townHall + ")."), true);
                        continue;
                    }
                    minecraft.setScreen(new KingdomMapScreen(null));
                }
            }
        }
    }
}
