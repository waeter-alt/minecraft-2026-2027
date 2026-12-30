package fr.kodistan.interregne.client.commerce;

import com.mojang.blaze3d.platform.InputConstants;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.hut.DiplomacyKey;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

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
    static int townHallLevel(final Minecraft minecraft)
    {
        if (DiplomacyKey.playerColony(minecraft) instanceof IColonyView view)
        {
            return view.getTownHall() == null ? 0 : view.getTownHall().getBuildingLevel();
        }
        return -1;
    }

    /** The key as the player set it (« M »), null when he left it none. */
    @Nullable
    public static String touche()
    {
        return MAPPING.isUnbound() ? null : MAPPING.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
    }

    /** The town whose hall's level was last seen, and that level. */
    private static int villeVue = -1;
    private static int niveauVu;

    /**
     * Tells what level 2 unlocks to a member who does not follow the tutorial, which tells the others itself.
     */
    private static void annoncer(final Minecraft minecraft)
    {
        final IColonyView ville = minecraft.level == null ? null : DiplomacyKey.playerColony(minecraft) instanceof IColonyView view ? view : null;
        if (ville == null)
        {
            villeVue = -1;
            return;
        }
        final int niveau = townHallLevel(minecraft);
        if (villeVue == ville.getID() && niveauVu > 0 && niveauVu < BuildingUnlocks.MAPS_LEVEL && niveau >= BuildingUnlocks.MAPS_LEVEL && !ClientTutorial.actif())
        {
            Bandeaux.montrer(ville.getName() + " — niveau\u00A0" + BuildingUnlocks.MAPS_LEVEL,
              "Armée, commerce, murailles et carte " + (touche() == null ? "" : "[" + touche() + "] ") + "débloqués", true);
        }
        villeVue = ville.getID();
        niveauVu = niveau;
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
            if (minecraft.level == null || minecraft.level.getGameTime() % 20 == 0)
            {
                annoncer(minecraft);
            }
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
