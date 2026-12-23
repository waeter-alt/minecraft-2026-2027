package fr.kodistan.interregne.tutorial;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.core.datalistener.DiseasesListener;
import com.minecolonies.core.datalistener.model.Disease;
import fr.kodistan.interregne.colony.IntendanceDesk;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.TreasuryPayment;
import fr.kodistan.interregne.garrison.BoughtGuards;
import fr.kodistan.interregne.mixin.CitizenDiseaseAccessor;
import fr.kodistan.interregne.politics.Influence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * « Règle une doléance »: while that objective is open, the town always has one sick citizen to cure at the Intendance, and
 * what the cure costs. Cured otherwise, gone or dead, another falls sick; the sickness does not spread meanwhile
 * ({@code GuardDiseaseMixin}). A sick citizen only works slower, it never kills him.
 */
public final class Doleance
{
    /** Prefix of the town's actions that count the helps given, so that spending elsewhere is not refilled forever. */
    private static final String AIDE = "doleance.aide";
    private static final int AIDES = 5;
    private static final long MARGE_OR = 10;

    private Doleance()
    {
    }

    /**
     * Whether the town is at that objective: level 2 paid, no cure paid yet.
     */
    public static boolean enCours(@Nullable final TutorialData.Colony entry)
    {
        return entry != null && !entry.horsTuto() && entry.payes().contains(Parcours.NIVEAU2) && !entry.payes().contains(Parcours.DOLEANCES);
    }

    /**
     * Whether this town's sickness must not spread now. Called at each contact with a sick citizen.
     */
    public static boolean sansContagion(final IColony colony)
    {
        final MinecraftServer server = colony.getWorld() == null ? null : colony.getWorld().getServer();
        if (server == null || !Tutorial.enabled())
        {
            return false;
        }
        return enCours(TutorialData.get(server).colonyIfPresent(RegionalTreasury.keyOf(colony)));
    }

    /**
     * Keeps the objective doable.
     *
     * @param presents the town's online members who follow the tutorial
     * @return the citizen who just fell sick, or null.
     */
    @Nullable
    static ICitizenData tenir(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final List<ServerPlayer> presents)
    {
        if (!enCours(entry) || presents.isEmpty())
        {
            return null;
        }
        final List<ICitizenData> citizens = colony.getCitizenManager().getCitizens();
        ICitizenData tombe = null;
        if (citizens.stream().noneMatch(citizen -> citizen.getCitizenDiseaseHandler().isSick()))
        {
            tombe = citizens.stream().filter(citizen -> !BoughtGuards.is(citizen) && citizen.getEntity().isPresent()).findFirst().orElse(null);
            final List<Disease> maladies = DiseasesListener.getDiseases();
            if (tombe == null || maladies.isEmpty() || !(tombe.getCitizenDiseaseHandler() instanceof CitizenDiseaseAccessor handler))
            {
                return null;
            }
            handler.interregne$setDisease(maladies.get(0));
            tombe.markDirty(0);
            colony.getCitizenManager().markDirty();
        }
        aider(server, colony, entry, presents);
        return tombe;
    }

    /**
     * Tops the town up to what its grievances cost now, when neither its treasury with a member's purse nor its Influence (a new
     * town has none) would do; {@link #AIDES} times at most, then the objective is let go rather than left stuck.
     */
    private static void aider(final MinecraftServer server, final IColony colony, final TutorialData.Colony entry, final List<ServerPlayer> presents)
    {
        final long prix = IntendanceDesk.careCost(colony);
        final long or = prix - presents.stream().mapToLong(player -> TreasuryPayment.available(player, colony)).max().orElse(0);
        final long influence = IntendanceDesk.influenceFor(prix) - Influence.get(server, colony.getID());
        if (or <= 0 && influence <= 0)
        {
            return;
        }
        // A little more than the price: one more hungry citizen a moment later must not ask for another help
        final TutorialData data = TutorialData.get(server);
        for (int i = 0; i < AIDES; i++)
        {
            if (data.act(entry, AIDE + i))
            {
                if (or > 0)
                {
                    RegionalTreasury.get(server).credit(colony, or + MARGE_OR);
                }
                if (influence > 0)
                {
                    Influence.add(server, colony.getID(), influence + 1, "Tutoriel");
                }
                return;
            }
        }
        data.act(entry, Parcours.SOIN);
    }
}
