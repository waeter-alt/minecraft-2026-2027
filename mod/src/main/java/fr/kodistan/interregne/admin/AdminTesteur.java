package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Politics;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * The test player mode: an admin who owns a town leaves the Intendants and may found one more town in survival, which
 * then counts as his (tutorial, Influence, wars) until he becomes an Intendant again. His first town is never touched:
 * no abandon, which MineColonies may delete.
 */
public final class AdminTesteur
{
    private AdminTesteur()
    {
    }

    public static AdminActions.Result start(final ServerPlayer actor)
    {
        final AdminData data = AdminData.get(actor.server);
        if (data.isTesteur(actor.getUUID()))
        {
            return AdminActions.Result.no("Tu es déjà joueur de test.");
        }
        if (ArenaSessions.inGame(actor))
        {
            return AdminActions.Result.no(AdminTeleports.EN_PARTIE);
        }
        final IColony own = ownedTown(actor);
        final boolean intendant = Empire.get(actor.server).isIntendant(actor.getUUID());
        data.putTesteur(actor.getUUID(), new AdminData.Testeur(own == null ? -1 : own.getID(), intendant, own != null, -1));
        if (intendant)
        {
            Politics.setIntendant(actor, false);
        }
        actor.setGameMode(GameType.SURVIVAL);
        return AdminActions.Result.ok(own != null ? "Joueur de test, en survie : tu peux fonder une seconde ville." : "Joueur de test, en survie.",
          AdminRequestPayload.SERVEUR);
    }

    public static AdminActions.Result stop(final ServerPlayer actor)
    {
        final AdminData.Testeur t = AdminData.get(actor.server).removeTesteur(actor.getUUID());
        if (t == null)
        {
            return AdminActions.Result.no("Tu n'es pas joueur de test.");
        }
        if (t.intendant())
        {
            Politics.setIntendant(actor, true);
        }
        if (t.ancienneVille() >= 0 && t.reference() >= 0)
        {
            AdminData.get(actor.server).keepTown(actor.getUUID(), t.ancienneVille());
        }
        final IColony back = Membership.colonyOf(actor.server, actor.getUUID());
        return AdminActions.Result.ok("Tu redeviens Intendant" + (back != null ? " ; ta ville est " + back.getName() : "")
                                        + (t.reference() >= 0 ? ". La ville de test reste." : "."), AdminRequestPayload.SERVEUR);
    }

    /**
     * Whether MineColonies' « one town per owner » is lifted for this player: in creative, or a test player's pass. Both
     * the town hall's window (GetColonyInfoMessage) and the founding (CreateColonyMessage) ask here: if only the second
     * did, the first would offer the test player to delete or abandon his real town (NEU-01).
     */
    public static boolean mayFoundSeveral(final net.minecraft.world.entity.player.Player player)
    {
        return player.isCreative() || player.getServer() != null && AdminData.get(player.getServer()).mayFoundAgain(player.getUUID());
    }

    private static IColony ownedTown(final ServerPlayer actor)
    {
        for (final IColony colony : Membership.overworldColonies(actor.server))
        {
            if (actor.getUUID().equals(colony.getPermissions().getOwner()))
            {
                return colony;
            }
        }
        return null;
    }

    /** A town was founded: a test player's pass is used, and the new town becomes his. */
    static void onFounded(final IColony colony)
    {
        if (colony.getWorld() == null || colony.getWorld().getServer() == null || colony.getPermissions() == null)
        {
            return;
        }
        final java.util.UUID owner = colony.getPermissions().getOwner();
        final AdminData data = AdminData.get(colony.getWorld().getServer());
        if (owner != null && data.mayFoundAgain(owner))
        {
            data.founded(owner, colony.getID());
        }
    }
}
