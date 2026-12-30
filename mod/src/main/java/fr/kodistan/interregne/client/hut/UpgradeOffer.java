package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHallView;
import com.minecolonies.core.network.messages.server.colony.building.BuildRequestMessage;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.TownHallCap;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * A building's next level: what it costs, whether it can be bought now and why not. Shared by the hut window and the
 * colony hub, so both say the same thing.
 */
record UpgradeOffer(int level, int target, @Nullable String refusal, boolean free, int cost, boolean affordable, List<CrateRows.Row> crates,
                    boolean cratesReady, int seconds, String caissesManquantes,
                    String caissesCourt)
{
    static UpgradeOffer of(final IBuildingView building)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final int level = building.getBuildingLevel();
        final int target = level + 1;
        final ITownHallView townHall = building.getColony().getTownHall();
        final boolean outside = !(building instanceof ITownHallView) && !building.getColony().isCoordInColony(minecraft.level, building.getPosition());
        final String refusal = outside ? TownHallCap.OUTSIDE
                                 : TownHallCap.refusal(building instanceof ITownHallView, target, townHall == null ? 0 : townHall.getBuildingLevel());
        final boolean free = minecraft.player.isCreative();
        final long owned = owned(building.getColony());
        final int cost = BuildCosts.forLevel(building.getBuildingType().getRegistryName().getPath(), target);
        final List<CrateRows.Row> crates = CrateRows.forBuilding(building, true);
        final String renvoi = renvoiCaisses(building, townHall);
        return new UpgradeOffer(level, target, refusal, free, cost, free || owned >= cost, crates, crates.stream().allMatch(CrateRows.Row::available),
          siteSeconds(building, target),
          renvoi == null ? "Il manque des caisses" : "Caisses : " + Character.toLowerCase(renvoi.charAt(0)) + renvoi.substring(1),
          renvoi == null ? "Caisses manquantes" : renvoi);
    }

    /** What the player can pay a site of this town with: the Trésor, then what he carries. */
    static long owned(@Nullable final com.minecolonies.api.colony.IColonyView colony)
    {
        return Wallet.value(new PlayerMainInvWrapper(Minecraft.getInstance().player.getInventory())) + ClientTreasury.of(colony);
    }

    /**
     * Where the button sends when crates are missing, once the town can have a Relais ({@link CrateRequirements#renvoi});
     * null before. Short enough for the narrowest button, where « Caisses manquantes » would lose the way there.
     */
    @Nullable
    private static String renvoiCaisses(final IBuildingView building, @Nullable final ITownHallView townHall)
    {
        final boolean relais = building.getColony().getBuildings().stream().anyMatch(
          b -> b.getBuildingLevel() >= 1 && b.getBuildingType().getRegistryName().getPath().equals("relais_commercial"));
        if (CrateRequirements.renvoi(townHall == null ? 0 : townHall.getBuildingLevel(), relais) == null)
        {
            return null;
        }
        return relais ? "Voir le Relais" : "Bâtis un Relais";
    }

    /**
     * How long this building's site to {@code target} lasts, sped up while it is one of the tutorial's objectives, as the
     * server will run it.
     */
    static int siteSeconds(final IBuildingView building, final int target)
    {
        return TutorialSpeed.apply(BuildCosts.secondsForLevel(target),
          ClientTutorial.isAccelerated(building.getBuildingType().getRegistryName().getPath(), target));
    }

    boolean canBuy()
    {
        return refusal == null && affordable && cratesReady;
    }

    String price()
    {
        return free ? "Gratuit (créatif)" : cost == 0 ? "Gratuit" : cost + " Couronnes";
    }

    /**
     * The main button's label: the action and how long its site lasts when it can be done, otherwise what is missing.
     */
    String action()
    {
        return TownHallCap.OUTSIDE.equals(refusal) ? "Hors de la ville"
                 : refusal != null ? "Hôtel de ville niv. " + target + " requis"
                 : !affordable ? "Pas assez de Couronnes"
                     : !cratesReady ? caissesManquantes
                         : (level == 0 ? "Construire" : "Améliorer") + " (" + BuildCosts.formatSeconds(seconds) + ")";
    }

    /**
     * The main button's label for a button this wide: the full sentence when it fits, a shorter one otherwise.
     */
    String action(final net.minecraft.client.gui.Font font, final int room)
    {
        final String full = action();
        if (font.width(full) <= room)
        {
            return full;
        }
        return TownHallCap.OUTSIDE.equals(refusal) ? "Hors ville"
                 : refusal != null ? "Hôtel niv. " + target + " requis"
                 : !affordable ? "Pas assez d'or"
                     : !cratesReady ? caissesCourt
                         : level == 0 ? "Construire" : "Améliorer";
    }

    void buy(final IBuildingView building)
    {
        new BuildRequestMessage(building, BuildRequestMessage.Mode.BUILD, BlockPos.ZERO).sendToServer();
    }

    /**
     * How far this building's site is, read from the boss bar our sites show to nearby players; null when none is
     * on screen. A bar naming the building wins; otherwise the only site bar, if there is just one.
     */
    @Nullable
    static Float siteProgress(final IBuildingView building, final String shownName)
    {
        final Map<?, LerpingBossEvent> events = ((BossHealthOverlayAccessor) Minecraft.getInstance().gui.getBossOverlay()).interregne$events();
        final String name = Component.translatable(building.getBuildingDisplayName()).getString();
        LerpingBossEvent only = null;
        int sites = 0;
        for (final LerpingBossEvent event : events.values())
        {
            final String text = event.getName().getString();
            if (!text.startsWith("⚒"))
            {
                continue;
            }
            if (text.contains(name) || text.contains(shownName))
            {
                return event.getProgress();
            }
            only = event;
            sites++;
        }
        return sites == 1 ? only.getProgress() : null;
    }
}
