package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.client.hud.AlertesHud;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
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
 * The key that opens the player's colony hub from anywhere (G by default), on its Diplomacy tab unless another page is of
 * more use ({@link PageTouche}), and straight on the war when there is one: either side can surrender without walking back to a building of its town.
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
     * player stands in when they belong to it, else the town they are a member of, wherever they are.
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
        return here != null && here.getPermissions().isColonyMember(minecraft.player) ? here : VilleJoueur.ville();
    }

    /**
     * Whether the key opens the Intendance now. During a war or before a proposal to answer it opens the diplomacy instead: the
     * Intendance's banner then names no key.
     */
    public static boolean ouvreIntendance(final Minecraft minecraft)
    {
        return playerColony(minecraft) instanceof IColonyView view && view.getTownHall() != null && page(view) == PageTouche.INTENDANCE;
    }

    private static PageTouche page(final IColonyView view)
    {
        final boolean tuto = ClientTutorial.actif();
        return PageTouche.de(tuto ? ClientTutorial.suivi() : null, tuto ? ClientTutorial.tache() : null, tuto ? ClientTutorial.aOuvrir() : null,
          attendu(view), AlertesHud.demande(view), ClientTutorial.autreVille(view));
    }

    private static boolean attendu(final IColonyView view)
    {
        final fr.kodistan.interregne.network.DiplomacySyncPayload sync = ClientDiplomacy.of(view.getID());
        return sync != null && sync.entries().stream().anyMatch(e -> e.etat().guerre()
          || e.etat() == fr.kodistan.interregne.network.DiplomacySyncPayload.Etat.RECUE);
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
                switch (page(view))
                {
                    case MEMBRES -> fr.kodistan.interregne.client.hut.membres.MembresScreen.open(view.getTownHall(), null);
                    case INTENDANCE ->
                    {
                        AlertesHud.vue();
                        ColonyHubScreen.openOn(view.getTownHall(), ColonyHubScreen.Page.INTENDANCE);
                    }
                    case DIPLOMATIE ->
                    {
                        // A war is what he presses the key for: straight to it, its back button leads to the list
                        final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry guerre = ClientDiplomacy.seuleGuerre(view.getID());
                        if (guerre != null)
                        {
                            fr.kodistan.interregne.client.hut.guerre.MarcheScreen.ouvrir(view, guerre, null);
                        }
                        else
                        {
                            ColonyHubScreen.openOn(view.getTownHall(), ColonyHubScreen.Page.DIPLOMACY);
                        }
                    }
                    case BATIMENT ->
                    {
                        final com.minecolonies.api.colony.buildings.views.IBuildingView batiment = ClientTutorial.building(ClientTutorial.aOuvrir());
                        if (batiment != null && batiment.getBuildingLevel() > 0)
                        {
                            batiment.openGui(false);
                        }
                        else
                        {
                            ColonyHubScreen.openOn(view.getTownHall(), ColonyHubScreen.Page.OVERVIEW);
                        }
                    }
                    case ENSEMBLE -> ColonyHubScreen.openOn(view.getTownHall(), ColonyHubScreen.Page.OVERVIEW);
                }
                return;
            }
            // Curios opens its screen on the same default G: only our line, short (naif-3, 003)
            minecraft.player.displayClientMessage(Component.literal("Fonde d'abord ta ville."), true);
        }
    }
}
