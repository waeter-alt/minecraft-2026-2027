package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.FermetureEtape;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.client.war.ClientWarRuins;
import fr.kodistan.interregne.garrison.Garrison;
import fr.kodistan.interregne.garrison.GarrisonActionPayload;
import fr.kodistan.interregne.garrison.GarrisonStatePayload;
import fr.kodistan.interregne.tutorial.Parcours;
import fr.kodistan.interregne.war.Force;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The recruiting page of the combat academy (légionnaires) and the archery (archères): guards are bought here, at the
 * level of the hut, and go to a free place in the towers. The hut's own level and upgrade are the hut window's.
 */
final class GarrisonBody implements HutBody
{
    static final int LEGIONNAIRE = 0;
    static final int ARCHERE = 1;

    @Nullable
    private static GarrisonStatePayload state;
    /** False for the UiShot preview: its fake data must not be replaced by the real server's answer. */
    private static boolean live = true;
    private static int ticks;

    static void receive(final GarrisonStatePayload payload)
    {
        state = payload;
        if (!payload.notice().isEmpty())
        {
            // Refused: a recruit of the other member within the same seconds must not close this window
            FermetureEtape.desarmer();
        }
    }

    static void preview(final GarrisonStatePayload payload)
    {
        state = payload;
        live = false;
    }

    static int kind(final IBuildingView building)
    {
        return "archery".equals(building.getBuildingType().getRegistryName().getPath()) ? ARCHERE : LEGIONNAIRE;
    }

    static void open(final IBuildingView building)
    {
        live = true;
        state = null;
        PacketDistributor.sendToServer(new GarrisonActionPayload(GarrisonActionPayload.OPEN, building.getColony().getID(), kind(building)));
    }

    @Override
    public List<Tab> tabs(final IBuildingView building)
    {
        return List.of();
    }

    @Override
    public List<String> upgradeGains(final IBuildingView building, final int target)
    {
        return Force.gains(kind(building), target);
    }

    @Override
    public void tick(final IBuildingView building)
    {
        if (live && ++ticks % 20 == 0)
        {
            PacketDistributor.sendToServer(new GarrisonActionPayload(GarrisonActionPayload.OPEN, building.getColony().getID(), kind(building)));
        }
    }

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      int y, final int width)
    {
        final GarrisonStatePayload garrison = state;
        final int kind = kind(building);
        if (garrison == null || garrison.colony() != building.getColony().getID() || garrison.kind() != kind)
        {
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        final boolean archers = kind == ARCHERE;
        if (garrison.level() < 1)
        {
            return y + Ui.banner(graphics, kit.font(), x, y, width, Ui.State.WAIT, "En construction", "") + 21;
        }
        if (!garrison.notice().isEmpty())
        {
            y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.BAD, "Refusé", garrison.notice());
            y += 25;
        }
        final ItemStack icon = new ItemStack(archers ? Items.BOW : Items.IRON_SWORD);
        final int heroTop = y;
        y = kit.hero(graphics, x, y, width, icon, archers ? "ARCHÈRES" : "LÉGIONNAIRES", String.valueOf(garrison.count()),
          "Places (tours et caserne) : " + garrison.total() + "\u00A0/\u00A0" + garrison.cap());
        kit.anchor(Anchors.GARRISON_PLACES, x, heroTop, width, y - 6 - heroTop);
        final StringBuilder recrues = new StringBuilder("Recrues de niveau " + garrison.level());
        for (int niveau = 1; niveau <= garrison.level(); niveau++)
        {
            final String bonus = Force.bonus(kind, niveau);
            recrues.append(bonus == null ? "" : " · " + bonus);
        }
        y = kit.note(graphics, x, y, width, recrues.toString(), Palette.MUTED);
        y += 4;
        final String why = ClientWarRuins.enRuines(building) ? Garrison.EN_RUINES : garrison.total() >= garrison.cap()
          ? "Plus de place : construis ou améliore une Tour de garde ou la Caserne."
          : null;
        kit.anchor(Anchors.GARRISON_RECRUIT, x, y, width, 20);
        return kit.priceButton(graphics, mouseX, mouseY, x, y, width, archers ? "Recruter une archère" : "Recruter un légionnaire", garrison.price(),
          garrison.available(), why, () -> {
              // The tutorial's last recruit closes the window (Duncan, retour 2); the others do not
              FermetureEtape.armer(Parcours.RECRUTEMENT);
              PacketDistributor.sendToServer(new GarrisonActionPayload(GarrisonActionPayload.BUY, garrison.colony(), kind));
          });
    }
}
