package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.colony.StarterKit;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Politics;
import fr.kodistan.interregne.politics.membres.Membres;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.UUID;

/**
 * The tablet's tools for a test game with two towns: the whole war cycle and the alliances between two chosen towns,
 * Influence taken back, actions on one chosen player, the town hall's level, the members, and the speed of the game.
 */
final class AdminPilotage
{
    /** The troops of an assault launched from the tablet: those of {@code /war assaut-de} and two archers. */
    static final int LEGIONNAIRES = 4;
    static final int ARCHERS = 2;
    static final int HDV_MAX = 5;

    private AdminPilotage()
    {
    }

    private static AdminActions.Result of(@Nullable final String refusal, final String done, final byte page)
    {
        return refusal == null ? AdminActions.Result.ok(done, page) : AdminActions.Result.no(refusal);
    }

    // --- Wars and alliances: cible = first town (attacker), arg = second (defender) ---

    @Nullable
    static IColony other(final MinecraftServer server, final String id)
    {
        return Politics.resolveColony(server, id);
    }

    static AdminActions.Result declare(final MinecraftServer server, final IColony a, @Nullable final IColony b, final boolean immediate)
    {
        if (b == null)
        {
            return AdminActions.Result.no("Ville introuvable.");
        }
        if (Pause.active())
        {
            return AdminActions.Result.no(Pause.REFUS);
        }
        return of(Diplomacy.adminDeclare(server, a, b, immediate),
          a.getName() + " déclare la guerre à " + b.getName() + (immediate ? ", ouverte tout de suite." : ", préavis en cours."), AdminRequestPayload.GUERRES);
    }

    static AdminActions.Result openNow(final MinecraftServer server, final IColony a, @Nullable final IColony b)
    {
        if (b == null)
        {
            return AdminActions.Result.no("Ville introuvable.");
        }
        return of(Diplomacy.adminOpenNow(server, a, b), "Préavis levé : " + a.getName() + " peut attaquer " + b.getName() + ".", AdminRequestPayload.GUERRES);
    }

    static AdminActions.Result launchAssault(final MinecraftServer server, final IColony a, @Nullable final IColony b)
    {
        if (b == null)
        {
            return AdminActions.Result.no("Ville introuvable.");
        }
        if (WarAssaults.assaulting(a.getID(), b.getID()))
        {
            return AdminActions.Result.no("Un assaut de " + a.getName() + " tourne déjà.");
        }
        final String refusal = WarAssaults.launch(server.overworld(), a, b, null, Collections.nCopies(LEGIONNAIRES, 0), Collections.nCopies(ARCHERS, 0),
          null, false);
        return of(refusal, "Assaut lancé sur " + b.getName() + " : " + LEGIONNAIRES + " légionnaires, " + ARCHERS + " archers.", AdminRequestPayload.GUERRES);
    }

    static AdminActions.Result endAssault(final IColony a, @Nullable final IColony b)
    {
        if (b == null)
        {
            return AdminActions.Result.no("Ville introuvable.");
        }
        if (!WarAssaults.assaulting(a.getID(), b.getID()))
        {
            return AdminActions.Result.no("Aucun assaut de " + a.getName() + " sur " + b.getName() + ".");
        }
        WarAssaults.debugRunOutClock(b);
        return AdminActions.Result.ok("Chrono écoulé : l'assaut sur " + b.getName() + " se termine, comme à la fin du temps.", AdminRequestPayload.GUERRES);
    }

    static AdminActions.Result ally(final MinecraftServer server, final IColony a, @Nullable final IColony b)
    {
        if (b == null)
        {
            return AdminActions.Result.no("Ville introuvable.");
        }
        return of(Diplomacy.adminAlly(server, a, b), "Alliance conclue entre " + a.getName() + " et " + b.getName() + ".", AdminRequestPayload.GUERRES);
    }

    static AdminActions.Result breakOff(final MinecraftServer server, final IColony a, @Nullable final IColony b)
    {
        if (b == null)
        {
            return AdminActions.Result.no("Ville introuvable.");
        }
        return of(Diplomacy.adminBreak(server, a, b), "Alliance rompue entre " + a.getName() + " et " + b.getName() + ".", AdminRequestPayload.GUERRES);
    }

    static AdminActions.Result takeInfluence(final MinecraftServer server, final IColony town, final long amount, final String who)
    {
        final long taken = Influence.remove(server, town.getID(), amount, "retrait admin (" + who + ")");
        return taken > 0 ? AdminActions.Result.ok("−" + taken + " ★ pour " + town.getName() + ".", AdminRequestPayload.VILLES)
                         : AdminActions.Result.no(town.getName() + " n'a pas d'Influence à retirer.");
    }

    // --- One player: cible = his UUID ---

    @Nullable
    static UUID uuid(final String raw)
    {
        try
        {
            return UUID.fromString(raw);
        }
        catch (final IllegalArgumentException e)
        {
            return null;
        }
    }

    static AdminActions.Result bring(final ServerPlayer actor, final String raw)
    {
        final UUID id = uuid(raw);
        final ServerPlayer other = id == null ? null : actor.server.getPlayerList().getPlayer(id);
        if (other == null)
        {
            return AdminActions.Result.no("Ce joueur n'est pas en ligne.");
        }
        if (other == actor)
        {
            return AdminActions.Result.no("C'est toi.");
        }
        if (ArenaSessions.inGame(actor) || ArenaSessions.inGame(other))
        {
            return AdminActions.Result.no("Impossible pendant une partie d'arène.");
        }
        if (!other.isAlive() || other.isDeadOrDying())
        {
            return AdminActions.Result.no(other.getGameProfile().getName() + " est mort : attends qu'il réapparaisse.");
        }
        final String refusal = AdminTeleports.move(other, actor.serverLevel(), actor.getX(), actor.getY(), actor.getZ(), actor.getYRot() + 180, false, false);
        if (refusal == null)
        {
            other.sendSystemMessage(Component.literal("L'Intendance t'a fait venir."));
        }
        return of(refusal, other.getGameProfile().getName() + " est près de toi.", (byte) -1);
    }

    static AdminActions.Result starterKit(final MinecraftServer server, final String raw)
    {
        final UUID id = uuid(raw);
        final ServerPlayer other = id == null ? null : server.getPlayerList().getPlayer(id);
        if (other == null)
        {
            return AdminActions.Result.no("Ce joueur n'est pas en ligne.");
        }
        if (!StarterKit.give(other))
        {
            return AdminActions.Result.no("Le sceptre de construction manque sur le serveur : pas de kit.");
        }
        other.sendSystemMessage(Component.literal("L'Intendance te rend ton équipement de départ."));
        return AdminActions.Result.ok("Équipement de départ rendu à " + other.getGameProfile().getName() + ".", AdminRequestPayload.JOUEURS);
    }

    static AdminActions.Result removeFromTown(final MinecraftServer server, final String raw)
    {
        final UUID id = uuid(raw);
        if (id == null)
        {
            return AdminActions.Result.no("Joueur inconnu.");
        }
        final IColony town = Membership.colonyOf(server, id);
        final String name = nameOf(server, id);
        return of(Membres.retirerParAdmin(server, id), name + " ne fait plus partie de " + (town == null ? "sa ville" : town.getName()) + ".",
          AdminRequestPayload.JOUEURS);
    }

    static AdminActions.Result liftWait(final MinecraftServer server, final String raw)
    {
        final UUID id = uuid(raw);
        if (id == null)
        {
            return AdminActions.Result.no("Joueur inconnu.");
        }
        return Membres.leverAttente(server, id) ? AdminActions.Result.ok(nameOf(server, id) + " peut fonder ou rejoindre une ville.", AdminRequestPayload.JOUEURS)
                                                : AdminActions.Result.no(nameOf(server, id) + " n'attend pas.");
    }

    /** cible = town, arg = the player's UUID. */
    static AdminActions.Result addToTown(final MinecraftServer server, final IColony town, final String raw)
    {
        final UUID id = uuid(raw);
        if (id == null)
        {
            return AdminActions.Result.no("Joueur inconnu.");
        }
        final String name = nameOf(server, id);
        if (name.isEmpty())
        {
            return AdminActions.Result.no("Joueur jamais vu sur ce serveur.");
        }
        return of(Membres.ajouterParAdmin(server, town, id, name), name + " rejoint " + town.getName() + ".", AdminRequestPayload.JOUEURS);
    }

    static String nameOf(final MinecraftServer server, final UUID id)
    {
        final ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null)
        {
            return online.getGameProfile().getName();
        }
        final var seen = fr.kodistan.interregne.politics.membres.JoueursVus.get(server).de(id);
        if (seen != null)
        {
            return seen.nom();
        }
        return server.getProfileCache() == null ? "" : server.getProfileCache().get(id).map(com.mojang.authlib.GameProfile::getName).orElse("");
    }

    // --- The town ---

    /**
     * The town hall at {@code level}: each level crossed upward is completed as a builder completes it, so its unlocks
     * follow; the blocks stay as they stand (to see the real building, build it from the catalogue).
     */
    static AdminActions.Result townHall(final IColony town, final int level)
    {
        final IBuilding hall = town.getBuildingManager().getTownHall();
        if (hall == null)
        {
            return AdminActions.Result.no(town.getName() + " n'a pas d'hôtel de ville.");
        }
        final int before = hall.getBuildingLevel();
        if (before == level)
        {
            return AdminActions.Result.no("L'hôtel de ville de " + town.getName() + " est déjà au niveau " + level + ".");
        }
        for (int l = before + 1; l <= level; l++)
        {
            hall.onUpgradeComplete(l);
            hall.setBuildingLevel(l);
        }
        if (level < before)
        {
            hall.setBuildingLevel(level);
        }
        hall.markDirty();
        return AdminActions.Result.ok("Hôtel de ville de " + town.getName() + " au niveau " + level + ".", AdminRequestPayload.VILLES);
    }

    /** The whole server runs {@code times} faster (1 = normal speed): colonies, timers and deadlines alike. */
    static AdminActions.Result speed(final MinecraftServer server, final int times)
    {
        server.tickRateManager().setTickRate(20F * times);
        return AdminActions.Result.ok(times == 1 ? "Vitesse normale." : "Le jeu tourne ×" + times + ", si le serveur suit.", AdminRequestPayload.SERVEUR);
    }

    static int speedNow(final MinecraftServer server)
    {
        return Math.max(1, Math.round(server.tickRateManager().tickrate() / 20F));
    }
}
