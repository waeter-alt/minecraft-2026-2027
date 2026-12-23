package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.tutorial.TutorialData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Replays or skips the tutorial of a town from /admin, through the tutorial's own data.
 */
public final class AdminTutorial
{
    private AdminTutorial()
    {
    }

    /**
     * The town starts the tutorial again without being paid twice: the actions done and the end are forgotten, the
     * objectives already paid stay paid, and what was still owed (crates, items) stays owed. Its members online see
     * the tips again.
     */
    public static AdminActions.Result replay(final MinecraftServer server, final IColony colony)
    {
        if (!Tutorial.enabled())
        {
            return AdminActions.Result.no("Le tuto est désactivé sur ce serveur.");
        }
        final TutorialData data = TutorialData.get(server);
        final TutorialData.Colony before = Tutorial.entry(server, colony);
        final Set<String> payes = new HashSet<>(before.payes());
        final Map<String, Integer> crates = Map.copyOf(before.caissesEnAttente());
        final Map<String, Integer> items = Map.copyOf(before.objetsEnAttente());
        final TutorialData.Colony fresh = data.reset(fr.kodistan.interregne.economy.RegionalTreasury.keyOf(colony), before.repere());
        payes.forEach(id -> data.pay(fresh, id));
        crates.forEach((id, n) -> data.queueCrates(fresh, id, n));
        items.forEach((id, n) -> data.queueItems(fresh, id, n));
        for (final ServerPlayer player : Membership.onlineMembers(server, colony))
        {
            final TutorialData.Player p = data.player(player.getUUID());
            data.replay(p);
            data.setFinLue(p, false);
        }
        Tutorial.advance(server, colony, null);
        Tutorial.syncColony(server, colony);
        return AdminActions.Result.ok("Tuto de " + colony.getName() + " relancé, sans nouvelle récompense.", AdminRequestPayload.VILLES);
    }

    /** The town leaves the tutorial: no speed-up, no reward, no banner. */
    public static AdminActions.Result skip(final MinecraftServer server, final IColony colony)
    {
        final TutorialData data = TutorialData.get(server);
        Tutorial.exempt(colony);
        fr.kodistan.interregne.tutorial.Rivale.abandonner(server, colony);
        data.setFini(Tutorial.entry(server, colony), true);
        Tutorial.syncColony(server, colony);
        return AdminActions.Result.ok("Tuto passé pour " + colony.getName() + ".", AdminRequestPayload.VILLES);
    }
}
