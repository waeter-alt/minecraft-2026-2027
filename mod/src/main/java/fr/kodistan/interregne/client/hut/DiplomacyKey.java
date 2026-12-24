package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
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

/**
 * The key that opens the player's colony hub on its Diplomacy tab from anywhere (G by default): an attacker far from
 * home can give up a war, a besieged defender can capitulate, without walking back to a building of their colony.
 * Not K: that is the Skill Tree of the RPG mods (Puffish Skills).
 */
public final class DiplomacyKey
{
    public static final KeyMapping MAPPING = new KeyMapping("key.interregne.diplomatie", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.interregne");

    private DiplomacyKey()
    {
    }

    /**
     * The colony the key opens, also the one the war indicator watches: the owned colony first, else the one the
     * player stands in when they belong to it.
     */
    @Nullable
    public static IColony playerColony(final Minecraft minecraft)
    {
        if (minecraft.level == null || minecraft.player == null)
        {
            return null;
        }
        final IColony owned = IColonyManager.getInstance().getIColonyByOwner(minecraft.level, minecraft.player);
        if (owned != null)
        {
            return owned;
        }
        final IColonyView here = IColonyManager.getInstance().getColonyView(minecraft.level, minecraft.player.blockPosition());
        return here != null && here.getPermissions().isColonyMember(minecraft.player) ? here : null;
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
                if (minecraft.screen == null && minecraft.level != null && minecraft.player != null)
                {
                    open(minecraft);
                }
            }
        }

        private static void open(final Minecraft minecraft)
        {
            final IColony colony = playerColony(minecraft);
            if (colony instanceof IColonyView view && view.getTownHall() != null)
            {
                // « Ouvre ton hôtel de ville » opened with G: its first page, not the diplomacy (G12)
                final fr.kodistan.interregne.tutorial.Parcours.Objectif suivi =
                  fr.kodistan.interregne.client.tutorial.ClientTutorial.actif() ? fr.kodistan.interregne.client.tutorial.ClientTutorial.suivi() : null;
                ColonyHubScreen.openOn(view.getTownHall(), suivi != null && suivi.id().equals(fr.kodistan.interregne.tutorial.Parcours.DIRIGER)
                                                             ? ColonyHubScreen.Page.OVERVIEW : ColonyHubScreen.Page.DIPLOMACY);
                return;
            }
            // Curios opens its screen on the same default G: only our line, short (naif-3, 003)
            minecraft.player.displayClientMessage(Component.literal("Fonde d'abord ta ville."), true);
        }
    }
}
