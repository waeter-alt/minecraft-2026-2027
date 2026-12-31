package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHallView;
import com.minecolonies.core.network.messages.server.colony.building.BuildRequestMessage;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.colony.BuildCosts;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Repairing a building, or tearing it down: what the « Réparer… » buttons open, in place of MineColonies' build window
 * (retour S2 de Duncan). Two cards at most, the price in the button; tearing down asks once more in the same place.
 */
public final class TravauxScreen extends ModuleScreen
{
    /** A double click must not confirm what it has just asked. */
    private static final long DELAI_CONFIRMATION_MS = 400;

    private long demandee;

    private TravauxScreen(final IBuildingView building, @Nullable final Screen parent)
    {
        super(building instanceof ITownHallView ? "Réparer" : "Réparer, démolir", building, parent, 340);
        preferredHeight = building instanceof ITownHallView || building.isDeconstructed() ? 84 : 124;
    }

    public static void open(final IBuildingView building, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new TravauxScreen(building, parent));
    }

    /** For UiShot: « Démolir » clicked once. */
    public TravauxScreen confirmer()
    {
        demandee = 1;
        return this;
    }

    /** Whether there is something to repair or tear down: a building not yet built has nothing. */
    static boolean utile(final IBuildingView building)
    {
        return building.getBuildingLevel() > 0 || building.isDeconstructed();
    }

    @Override
    protected boolean ajustee()
    {
        return true;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        return y;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        if (building.isBuilding() || building.isRepairing() || building.isDeconstructing())
        {
            return y + Ui.notice(graphics, font, x, y, width, "Chantier en cours.", Ui.State.WAIT) + 4;
        }
        final boolean free = minecraft.player.isCreative();
        final long have = UpgradeOffer.owned(building.getColony());
        final boolean debout = !building.isDeconstructed();
        y = priceCard(graphics, mouseX, mouseY, x, y, width, Icon.of(Items.IRON_PICKAXE), debout ? "Réparer" : "Reconstruire",
          Component.literal((debout ? "Remet les blocs manquants ou changés" : "Relève le bâtiment au même niveau") + ", en "
            + BuildCosts.formatSeconds(BuildCosts.secondsForFlat()) + "."),
          List.of(), debout ? "Réparer" : "Reconstruire", free ? 0 : BuildCosts.forRepair(), have, () -> {
              envoyer(BuildRequestMessage.Mode.REPAIR);
              onClose();
          });
        if (building instanceof ITownHallView || !debout)
        {
            return y;
        }
        final boolean confirme = demandee != 0;
        return priceCard(graphics, mouseX, mouseY, x, y, width, Icon.of(Items.TNT), confirme ? "Démolir ce bâtiment ?" : "Démolir",
          Component.literal("Rien n'est remboursé.").withColor(confirme ? Palette.RED : Palette.MUTED),
          List.of(), confirme ? "Confirmer" : "Démolir", free ? 0 : Config.DEMOLITION_COST.get(), have, true, () -> {
              if (demandee == 0)
              {
                  demandee = Util.getMillis();
              }
              else if (Util.getMillis() - demandee >= DELAI_CONFIRMATION_MS)
              {
                  envoyer(BuildRequestMessage.Mode.REMOVE);
                  // The building is going: back to the game, not to its window
                  minecraft.setScreen(null);
              }
          });
    }

    private void envoyer(final BuildRequestMessage.Mode mode)
    {
        new BuildRequestMessage(building, mode, BlockPos.ZERO).sendToServer();
    }
}
