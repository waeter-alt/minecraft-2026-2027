package fr.kodistan.interregne.client.hut;

import com.ldtteam.blockui.BOScreen;
import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.IVisitorViewData;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHallView;
import com.minecolonies.core.client.gui.AbstractWindowModuleBuilding;
import com.minecolonies.core.client.gui.WindowBuildBuilding;
import com.minecolonies.core.client.gui.WindowBuildingBrowser;
import com.minecolonies.core.client.gui.WindowDecorationController;
import com.minecolonies.core.client.gui.WindowHutNameEntry;
import com.minecolonies.core.client.gui.WindowInteraction;
import com.minecolonies.core.client.gui.WindowPlantationField;
import com.minecolonies.core.client.gui.WindowReactivateBuilding;
import com.minecolonies.core.client.gui.WindowSuggestBuildTool;
import com.minecolonies.core.client.gui.WindowSupplies;
import com.minecolonies.core.client.gui.WindowSupplyStory;
import com.minecolonies.core.client.gui.map.WindowColonyMap;
import com.minecolonies.core.client.gui.townhall.WindowTownHallNameEntry;
import com.minecolonies.core.network.messages.server.MarkStoryReadOnItem;
import com.minecolonies.core.network.messages.server.ReactivateBuildingMessage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BaguettePortee;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.colony.QuestionScreen;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.mixin.client.AbstractWindowModuleBuildingAccessor;
import fr.kodistan.interregne.mixin.client.AncienBatimentAccessor;
import fr.kodistan.interregne.mixin.client.AnciennePositionAccessor;
import fr.kodistan.interregne.mixin.client.WindowDecorationControllerAccessor;
import fr.kodistan.interregne.mixin.client.WindowInteractionAccessor;
import fr.kodistan.interregne.mixin.client.WindowPlantationFieldAccessor;
import fr.kodistan.interregne.mixin.client.WindowSuggestBuildToolAccessor;
import fr.kodistan.interregne.mixin.client.WindowSupplyStoryAccessor;
import fr.kodistan.interregne.mixin.client.WindowTownHallNameEntryAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

/**
 * No MineColonies nor Structurize window ever shows to a player (retour S2 de Duncan : « les joueurs ne doivent pas voir ça ;
 * jamais »). Whatever asks for one goes through {@link #intercepter}: our screen opens in its place when we have one;
 * otherwise nothing opens and a line over the hotbar says why. {@link EcransConnus} lists every window of these mods, and
 * its test fails when a new version of them brings one nobody looked at; even then it stays closed. One exception, for now:
 * the flag's window ({@link EcransConnus#PROVISOIRES}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class AnciensEcrans
{
    private AnciensEcrans()
    {
    }

    /**
     * A window is about to open, no other replacement having taken it: ours instead, or none.
     *
     * @return true when the window must not open.
     */
    public static boolean intercepter(final BOWindow window)
    {
        if (Minecraft.getInstance().player == null)
        {
            return false;
        }
        return remplacer(window) || refuser(window.getClass());
    }

    /**
     * What MineColonies or Structurize puts on the screen by another way than a window's {@code open} (a layer, a plain
     * game screen): the same rule.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onOpening(final ScreenEvent.Opening event)
    {
        final Screen screen = event.getNewScreen();
        if (screen == null || Minecraft.getInstance().player == null)
        {
            return;
        }
        final Class<?> type = screen instanceof BOScreen old ? old.getWindow().getClass() : screen.getClass();
        if (EcransConnus.surveille(type.getName()) && refuser(type))
        {
            event.setCanceled(true);
        }
    }

    /** A line over the hotbar. */
    static void dire(final String texte)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null)
        {
            minecraft.player.displayClientMessage(Component.literal(texte), true);
        }
    }

    private static boolean refuser(final Class<?> type)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final EcransConnus.Sort sort = EcransConnus.sort(type.getName());
        if (sort == EcransConnus.Sort.INVENTAIRE || sort == EcransConnus.Sort.PROVISOIRE)
        {
            return false;
        }
        final boolean admin = minecraft.player.isCreative() && minecraft.player.hasPermissions(2);
        if (sort == EcransConnus.Sort.OUTIL_ADMIN && admin)
        {
            return false;
        }
        InterregneMod.LOGGER.info("Ancien écran refusé : {}", type.getName());
        dire(EcransConnus.refus(type.getName()));
        return true;
    }

    private static boolean remplacer(final BOWindow window)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (window instanceof WindowBuildBuilding)
        {
            TravauxScreen.open(((AncienBatimentAccessor) window).interregne$building(), minecraft.screen);
        }
        else if (window instanceof WindowDecorationController)
        {
            DecorationScreen.decoration(((WindowDecorationControllerAccessor) window).interregne$controller().getBlockPos());
        }
        else if (window instanceof WindowPlantationField)
        {
            DecorationScreen.champ(((WindowPlantationFieldAccessor) window).interregne$field());
        }
        else if (window instanceof WindowHutNameEntry)
        {
            RenommerScreen.batiment(((AncienBatimentAccessor) window).interregne$building(), minecraft.screen);
        }
        else if (window instanceof WindowTownHallNameEntry)
        {
            RenommerScreen.ville(((WindowTownHallNameEntryAccessor) window).interregne$colony(), minecraft.screen);
        }
        else if (window instanceof WindowInteraction)
        {
            final ICitizenDataView citizen = ((WindowInteractionAccessor) window).interregne$citizen();
            if (!(citizen instanceof IVisitorViewData visitor) || !VisiteurScreen.open(visitor))
            {
                CitizenScreen.open(citizen, null);
            }
        }
        else if (window instanceof WindowReactivateBuilding)
        {
            final BlockPos pos = ((AnciennePositionAccessor) window).interregne$pos();
            minecraft.setScreen(new QuestionScreen("Bâtiment abandonné", "Le remettre en service ? Il rejoint ta ville tel qu'il est.", "Remettre en service",
              () -> new ReactivateBuildingMessage(pos).sendToServer()));
        }
        else if (window instanceof WindowSuggestBuildTool)
        {
            // A hut's block set down by hand: the build mode with this very hut, its ghost on the spot the block was meant for
            if (BaguettePortee.ouvre())
            {
                BuildMode.openFor(((WindowSuggestBuildToolAccessor) window).interregne$building().getBlock(), ((AnciennePositionAccessor) window).interregne$pos());
            }
        }
        else if (window instanceof WindowSupplyStory)
        {
            final WindowSupplyStoryAccessor story = (WindowSupplyStoryAccessor) window;
            new MarkStoryReadOnItem(story.interregne$hand()).sendToServer();
            new WindowSupplies(((AnciennePositionAccessor) window).interregne$pos(), story.interregne$type()).open();
        }
        else if (window instanceof WindowBuildingBrowser)
        {
            BuildMode.open();
        }
        else if (window instanceof WindowColonyMap)
        {
            final ITownHallView townHall = VilleJoueur.ville() instanceof IColonyView colony ? colony.getTownHall() : null;
            final String why = townHall == null ? "il te faut une ville." : ColonyHubScreen.openMap(townHall);
            if (why != null)
            {
                dire("Carte : " + why);
            }
        }
        else if (window instanceof AbstractWindowModuleBuilding<?>)
        {
            // Any other window of a building (the builder's own, a page of the town hall): our window of that building
            final IBuildingView building = ((AbstractWindowModuleBuildingAccessor) window).interregne$building();
            if (building == null)
            {
                return false;
            }
            if (building instanceof ITownHallView)
            {
                ColonyHubScreen.open(building);
            }
            else
            {
                HutScreen.open(building);
            }
        }
        else
        {
            return false;
        }
        return true;
    }
}
