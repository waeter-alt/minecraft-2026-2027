package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.AdminActionPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminResultPayload;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaMannequins;
import fr.kodistan.interregne.arena.ArenaRotation;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.gimmick.ArenaEventClock;
import fr.kodistan.interregne.arena.gimmick.ArenaEvents;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalQueues;
import fr.kodistan.interregne.cite.eglise.PortalService;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.network.BandeauPayload;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Politics;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Runs the admin actions. {@link #handle} checks the operator first, then every argument, then acts, writes the journal
 * and answers: public and free of the network, so the GameTests drive it as the payload does.
 */
public final class AdminActions
{
    private AdminActions()
    {
    }

    /**
     * What an action did.
     *
     * @param page the page to send again afterwards ({@link AdminRequestPayload} constant), -1 for none
     */
    private static Result places(final MinecraftServer server, final IColony town, final int delta)
    {
        if (delta == 0)
        {
            return Result.no("Valeur hors bornes (-1 à 1).");
        }
        final fr.kodistan.interregne.politics.membres.MembresData data = fr.kodistan.interregne.politics.membres.MembresData.get(server);
        final int avant = data.places(town.getID());
        final int apres = data.changerPlaces(town.getID(), delta);
        if (apres == avant)
        {
            return Result.no(town.getName() + " a déjà " + apres + (apres > 1 ? " places." : " place."));
        }
        fr.kodistan.interregne.politics.membres.Membres.synchroniser(server, town);
        return Result.ok(town.getName() + " : " + apres + (apres > 1 ? " places de joueurs." : " place de joueur."), AdminRequestPayload.VILLES);
    }

    public record Result(boolean ok, String message, byte page)
    {
        static Result ok(final String message, final byte page)
        {
            return new Result(true, message, page);
        }

        static Result no(final String message)
        {
            return new Result(false, message, (byte) -1);
        }
    }

    public static void onPayload(final ServerPlayer player, final AdminActionPayload payload)
    {
        if (!Admin.isAdmin(player))
        {
            InterregneMod.LOGGER.warn("[admin] action {} refusée à {} : pas opérateur", payload.action(), player.getGameProfile().getName());
            PacketDistributor.sendToPlayer(player, new AdminResultPayload(payload.action(), false, Admin.REFUS));
            return;
        }
        if (!Admin.takeRate(player.getUUID(), System.currentTimeMillis()))
        {
            InterregneMod.LOGGER.warn("[admin] action {} de {} ignorée : trop d'actions par seconde", payload.action(), player.getGameProfile().getName());
            return;
        }
        final Result result = handle(player, payload);
        PacketDistributor.sendToPlayer(player, new AdminResultPayload(payload.action(), result.ok(), result.message()));
        if (result.page() >= 0)
        {
            AdminSnapshots.send(player, new AdminRequestPayload(result.page(), payload.action() == AdminAction.FINIR_CHANTIER.id() ? payload.cible() : "", 0,
              (byte) 0));
        }
        PacketDistributor.sendToPlayer(player, Admin.header(player));
    }

    public static Result handle(final ServerPlayer actor, final AdminActionPayload p)
    {
        if (!Admin.isAdmin(actor))
        {
            InterregneMod.LOGGER.warn("[admin] action {} refusée à {} : pas opérateur", p.action(), actor.getGameProfile().getName());
            return Result.no(Admin.REFUS);
        }
        final AdminAction action = AdminAction.byId(p.action());
        if (action == null)
        {
            return Result.no("Action inconnue.");
        }
        if (!action.accepts(p.n()))
        {
            return Result.no("Valeur hors bornes (" + action.min() + " à " + action.max() + ").");
        }
        final MinecraftServer server = actor.server;
        IColony town = null;
        if (action.needsTown())
        {
            town = Politics.resolveColony(server, p.cible());
            if (town == null)
            {
                return Result.no("Ville introuvable : " + p.cible() + ".");
            }
        }
        final Result result;
        try
        {
            result = run(actor, action, p, town);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("[admin] {} a échoué", action, e);
            return Result.no("Erreur du serveur : " + e.getClass().getSimpleName() + ".");
        }
        if (result.ok())
        {
            AdminJournal.admin(server, actor.getGameProfile().getName(), action.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ')
                                                                          + (town != null ? " · " + town.getName() : p.cible().isEmpty() ? "" : " · " + p.cible())
                                                                          + " · " + result.message());
        }
        return result;
    }

    private static Result run(final ServerPlayer actor, final AdminAction action, final AdminActionPayload p, @Nullable final IColony town)
    {
        final MinecraftServer server = actor.server;
        final String who = actor.getGameProfile().getName();
        return switch (action)
        {
            case MODE -> mode(actor, (int) p.n());
            case TP_CITE -> tp(AdminTeleports.toCite(actor), "Arrivé à la cité.");
            case TP_VILLE -> tp(AdminTeleports.toVille(actor, town), "Arrivé à " + town.getName() + ".");
            case TP_ARENE -> tp(AdminTeleports.toArene(actor, p.cible()), "Tu es dans l'arène, invisible.");
            case ARENE_SORTIR -> tp(AdminTeleports.outOfArena(actor), "Sorti de l'arène.");
            case TP_DONJON -> tp(AdminTeleports.toDonjon(actor, p.cible()), "Arrivé au donjon.");
            case TP_JOUEUR -> toJoueur(actor, p.cible());
            case JOUR_SUIVANT -> paused().orElseGet(() -> {
                AdminTime.nextMorning(server);
                return Result.ok("Le jour se lève (l'arène suit le calendrier réel).", AdminRequestPayload.SERVEUR);
            });
            case DIME -> paused().orElseGet(() -> Result.ok(AdminTime.titheNow(server), AdminRequestPayload.SERVEUR));
            case FINIR_CHANTIER -> finishSite(town, p.n());
            case DON_COURONNES -> gift(AdminGifts.couronnes(server, town, p.n()));
            case DON_INFLUENCE -> gift(AdminGifts.influence(server, town, p.n(), who));
            case DON_CAISSES -> crates(town, p.arg(), (int) p.n());
            case TUTO_REJOUER -> AdminTutorial.replay(server, town);
            case TUTO_PASSER -> AdminTutorial.skip(server, town);
            case MANNEQUIN -> mannequin(actor, p.n() == 1);
            case ARENE_OUVRIR -> openArena(server, p.cible());
            case ARENE_FERMER -> {
                final int sent = sentOff(server, null);
                yield force(server, ArenaRotation.Forcing.CLOSED, "Arène fermée" + (sent > 0 ? ", " + sent + (sent > 1 ? " joueurs renvoyés" : " joueur renvoyé") : "")
                                                                  + " jusqu'au retour au calendrier.");
            }
            case ARENE_AUTO -> force(server, ArenaRotation.Forcing.AUTO, "Retour au calendrier : une arène par jour.");
            case ARENE_EVENEMENT -> event(server, p.cible(), p.arg());
            case GUERRE_FIN -> endWar(server, town, p.arg(), (int) p.n());
            case BOUCLIER_POSER -> {
                Wars.get(server).shield(town.getID(), server.overworld().getGameTime() + p.n() * 20L);
                yield Result.ok("Bouclier posé sur " + town.getName() + " pour " + duration(p.n()) + ".", AdminRequestPayload.GUERRES);
            }
            case BOUCLIER_RETIRER -> Wars.get(server).unshield(town.getID())
                                     ? Result.ok("Bouclier retiré à " + town.getName() + ".", AdminRequestPayload.GUERRES)
                                     : Result.no(town.getName() + " n'a pas de bouclier.");
            case DONJON_VIDER_FILE -> drainQueue(server, p.cible());
            case DONJON_RAMENER -> bringBack(server, p.cible());
            case ANNONCE -> announce(server, p.cible(), p.arg());
            case PAUSE -> {
                final String refusal = Pause.pause(server, who);
                yield refusal == null ? Result.ok("Jeu en pause. L'arène ferme (joueurs renvoyés, kits remboursés).", AdminRequestPayload.SERVEUR) : Result.no(refusal);
            }
            case REPRISE -> {
                final String refusal = Pause.resume(server, who);
                yield refusal == null ? Result.ok("Le jeu reprend.", AdminRequestPayload.SERVEUR) : Result.no(refusal);
            }
            case JOUEUR_TEST -> AdminTesteur.start(actor);
            case REDEVENIR_INTENDANT -> AdminTesteur.stop(actor);
            case ARRIVEE_CITE -> {
                AdminData.get(server).setCiteArrivee(new AdminData.Arrivee(actor.level().dimension(), actor.blockPosition(), actor.getYRot()));
                yield Result.ok("Arrivée de la cité réglée ici.", AdminRequestPayload.SERVEUR);
            }
            case RANGER_TABLETTE -> fr.kodistan.interregne.admin.tablette.Tablette.putAway(actor) > 0
                                    ? Result.ok("Tablette rangée. /admin pour la reprendre.", (byte) -1)
                                    : Result.no("Tu n'as pas de tablette sur toi.");
            case ESTRADE_COIN -> estradeCorner(actor, (int) p.n());
            case PUBLIC_ASSIS -> {
                final String done = fr.kodistan.interregne.admin.tablette.PublicAssis.seatAudience(server);
                yield done == null ? Result.no("Pas de sièges : règle d'abord les deux coins de l'estrade autour des bancs ou des escaliers.")
                                   : Result.ok(done, AdminRequestPayload.SERVEUR);
            }
            case PLACES -> places(server, town, (int) p.n());
            case GUERRE_DECLARER -> AdminPilotage.declare(server, town, AdminPilotage.other(server, p.arg()), p.n() == 1);
            case GUERRE_OUVRIR -> AdminPilotage.openNow(server, town, AdminPilotage.other(server, p.arg()));
            case ASSAUT_LANCER -> AdminPilotage.launchAssault(server, town, AdminPilotage.other(server, p.arg()));
            case ASSAUT_FINIR -> AdminPilotage.endAssault(town, AdminPilotage.other(server, p.arg()));
            case ALLIANCE_POSER -> AdminPilotage.ally(server, town, AdminPilotage.other(server, p.arg()));
            case ALLIANCE_ROMPRE -> AdminPilotage.breakOff(server, town, AdminPilotage.other(server, p.arg()));
            case RETRAIT_INFLUENCE -> AdminPilotage.takeInfluence(server, town, p.n(), who);
            case JOUEUR_FAIRE_VENIR -> AdminPilotage.bring(actor, p.cible());
            case JOUEUR_KIT -> AdminPilotage.starterKit(server, p.cible());
            case JOUEUR_RETIRER -> AdminPilotage.removeFromTown(server, p.cible());
            case JOUEUR_ATTENTE -> AdminPilotage.liftWait(server, p.cible());
            case JOUEUR_AJOUTER -> AdminPilotage.addToTown(server, town, p.arg());
            case NIVEAU_HDV -> AdminPilotage.townHall(town, (int) p.n());
            case VITESSE -> AdminPilotage.speed(server, (int) p.n());
            case PUBLIC_LIBERER -> {
                final int freed = fr.kodistan.interregne.admin.tablette.PublicAssis.release(server);
                yield Result.ok(freed == 0 ? "Personne n'était assis ; le public est libre." : freed + (freed > 1 ? " joueurs libérés." : " joueur libéré."),
                  AdminRequestPayload.SERVEUR);
            }
        };
    }

    private static java.util.Optional<Result> paused()
    {
        return Pause.active() ? java.util.Optional.of(Result.no(Pause.REFUS)) : java.util.Optional.empty();
    }

    private static Result tp(@Nullable final String refusal, final String done)
    {
        return refusal == null ? Result.ok(done, (byte) -1) : Result.no(refusal);
    }

    private static Result estradeCorner(final ServerPlayer actor, final int corner)
    {
        final fr.kodistan.interregne.admin.tablette.Estrade estrade = fr.kodistan.interregne.admin.tablette.Estrade.get(actor.server);
        final String refusal = estrade.setCorner(actor.serverLevel(), corner, actor.blockPosition());
        if (refusal != null)
        {
            return Result.no(refusal);
        }
        if (!estrade.whole())
        {
            return Result.ok("Premier coin de l'estrade posé ici. Va au coin opposé et pose le second.", AdminRequestPayload.SERVEUR);
        }
        final int seats = estrade.seatCount();
        return Result.ok(seats == 0 ? "Estrade réglée, mais aucun siège dedans (bancs ou escaliers posés à l'endroit)."
                                    : "Estrade réglée : " + seats + (seats > 1 ? " sièges." : " siège."), AdminRequestPayload.SERVEUR);
    }

    private static Result mode(final ServerPlayer actor, final int id)
    {
        if (ArenaSessions.inGame(actor))
        {
            return Result.no(AdminTeleports.EN_PARTIE);
        }
        final GameType type = switch (id)
        {
            case 1 -> GameType.CREATIVE;
            case 2 -> GameType.ADVENTURE;
            case 3 -> GameType.SPECTATOR;
            default -> GameType.SURVIVAL;
        };
        actor.setGameMode(type);
        final String name = switch (type)
        {
            case CREATIVE -> "Créatif (chantiers gratuits)";
            case ADVENTURE -> "Aventure";
            case SPECTATOR -> "Spectateur";
            default -> "Survie";
        };
        return Result.ok("Mode : " + name + ".", (byte) -1);
    }

    private static Result toJoueur(final ServerPlayer actor, final String uuid)
    {
        final UUID target;
        try
        {
            target = UUID.fromString(uuid);
        }
        catch (final IllegalArgumentException e)
        {
            return Result.no("Joueur inconnu.");
        }
        return tp(AdminTeleports.toJoueur(actor, target), "Arrivé près du joueur.");
    }

    private static Result finishSite(final IColony town, final long anchor)
    {
        for (final IColony[] pair : WarAssaults.running())
        {
            if (pair[1].getID() == town.getID())
            {
                return Result.no(town.getName() + " subit un assaut : ses chantiers finissent d'eux-mêmes.");
            }
        }
        return ConstructionManager.finishNow(town, BlockPos.of(anchor)) ? Result.ok("Chantier fini.", AdminRequestPayload.TESTS)
                                                                         : Result.no("Ce chantier n'existe plus.");
    }

    private static Result gift(final AdminGifts.Gift gift)
    {
        return gift.ok() ? Result.ok(gift.message(), AdminRequestPayload.VILLES) : Result.no(gift.message());
    }

    private static Result crates(final IColony town, final String id, final int count)
    {
        final Crate crate = id.isBlank() ? null : Crate.byId(id);
        if (crate == null)
        {
            return Result.no("Caisse inconnue : " + id + ".");
        }
        return gift(AdminGifts.caisses(town, crate, count));
    }

    private static Result mannequin(final ServerPlayer actor, final boolean hostile)
    {
        if (!(actor.level() instanceof ServerLevel level))
        {
            return Result.no("Monde introuvable.");
        }
        final Vec3 look = actor.getLookAngle().multiply(1, 0, 1);
        final Vec3 dir = look.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : look.normalize();
        final BlockPos column = BlockPos.containing(actor.position().add(dir.scale(3)));
        BlockPos feet = null;
        for (int dy = 2; dy >= -3; dy--)
        {
            final BlockPos at = column.above(dy);
            if (level.isLoaded(at) && level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir()
                  && !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty())
            {
                feet = at;
                break;
            }
        }
        if (feet == null)
        {
            return Result.no("Pas de place libre 3 blocs devant toi.");
        }
        final float yaw = actor.getYRot() + 180;
        final var dummy = ArenaMannequins.spawn(hostile ? ArenaMannequins.HOSTILE.get() : ArenaMannequins.MANNEQUIN.get(), level,
          Vec3.atBottomCenterOf(feet), yaw);
        if (dummy == null)
        {
            return Result.no("Le mannequin n'a pas pu apparaître.");
        }
        return Result.ok(hostile ? "Mannequin hostile posé." : "Mannequin posé.", (byte) -1);
    }

    private static Result openArena(final MinecraftServer server, final String id)
    {
        final ArenaDefinition arena = Arenas.get(id);
        if (arena == null)
        {
            return Result.no("Arène inconnue : " + id + ".");
        }
        if (!ArenaRuntime.openable(server, id))
        {
            return Result.no(arena.name() + " ne peut pas ouvrir : " + (arena.openable() ? "sa dimension manque sur le serveur." : "arène inactive ou incomplète."));
        }
        final int sent = sentOff(server, id);
        final Result r = force(server, ArenaRotation.Forcing.open(id), arena.name() + " ouverte" + (sent > 0 ? ", " + sent + (sent > 1 ? " joueurs renvoyés" : " joueur renvoyé") : "")
                                                                         + " jusqu'au retour au calendrier.");
        return r;
    }

    /** Players of the open arena other than {@code keep}, sent home by a change of arena. */
    private static int sentOff(final MinecraftServer server, @Nullable final String keep)
    {
        final String open = ArenaRuntime.open();
        return open == null || open.equals(keep) ? 0 : ArenaSessions.playingIn(server, open).size();
    }

    private static Result force(final MinecraftServer server, final ArenaRotation.Forcing forcing, final String message)
    {
        ArenaState.get(server).setForcing(forcing);
        ArenaRuntime.apply(server);
        return Result.ok(message, AdminRequestPayload.ARENE);
    }

    private static Result event(final MinecraftServer server, final String id, final String phase)
    {
        final ArenaEventClock.Phase target;
        try
        {
            target = ArenaEventClock.Phase.valueOf(phase.trim().toUpperCase(java.util.Locale.ROOT));
        }
        catch (final IllegalArgumentException e)
        {
            return Result.no("Phase inconnue : " + phase + ".");
        }
        if (!ArenaEvents.eventIds().contains(id))
        {
            return Result.no(ArenaRuntime.open() == null ? "Aucune arène ouverte." : "Cet événement n'appartient pas à l'arène ouverte.");
        }
        final String refusal = ArenaEvents.force(server, id, target);
        if (refusal != null)
        {
            return Result.no(refusal);
        }
        final boolean frozen = !ArenaRuntime.timersRun(server);
        return Result.ok(EventNames.of(id) + " : " + target.name().toLowerCase(java.util.Locale.ROOT) + (frozen ? " (figé : personne ne joue)." : "."),
          AdminRequestPayload.ARENE);
    }

    private static Result endWar(final MinecraftServer server, final IColony attacker, final String defenderId, final int issue)
    {
        final IColony defender = Politics.resolveColony(server, defenderId);
        if (defender == null)
        {
            return Result.no("Ville introuvable : " + defenderId + ".");
        }
        final String refusal = Diplomacy.forceEnd(server, attacker, defender, Diplomacy.Issue.values()[issue]);
        return refusal == null ? Result.ok("Guerre close : " + attacker.getName() + " contre " + defender.getName() + ".", AdminRequestPayload.GUERRES)
                               : Result.no(refusal);
    }

    private static String duration(final long seconds)
    {
        if (seconds >= 86400 && seconds % 86400 == 0)
        {
            return seconds / 86400 + " j";
        }
        if (seconds >= 3600 && seconds % 3600 == 0)
        {
            return seconds / 3600 + " h";
        }
        return (seconds + 59) / 60 + " min";
    }

    private static Result drainQueue(final MinecraftServer server, final String defId)
    {
        final PortalDefs.Def def = AdminTeleports.donjon(defId);
        if (def == null)
        {
            return Result.no("Donjon inconnu : " + defId + ".");
        }
        final List<UUID> gone = PortalService.QUEUES.drain(PortalQueues.key(def));
        for (final UUID id : gone)
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                player.sendSystemMessage(Component.literal("La file de " + PortalConfig.name(def) + " a été vidée par l'Intendance."));
            }
        }
        return Result.ok(gone.size() + (gone.size() > 1 ? " joueurs retirés de la file." : " joueur retiré de la file."), AdminRequestPayload.DONJONS);
    }

    /** The dimension a dungeon has to itself, null when it leads to a shared one (Overworld and the like). */
    @Nullable
    static ServerLevel dedicated(final MinecraftServer server, final PortalDefs.Def def)
    {
        final PortalConfig.Destination d = PortalConfig.destination(def);
        if (d == null)
        {
            return null;
        }
        final ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, d.dimension());
        if (key == Level.OVERWORLD || key == Level.NETHER || key == Level.END)
        {
            return null;
        }
        return server.getLevel(key);
    }

    private static Result bringBack(final MinecraftServer server, final String defId)
    {
        final PortalDefs.Def def = AdminTeleports.donjon(defId);
        if (def == null)
        {
            return Result.no("Donjon inconnu : " + defId + ".");
        }
        final ServerLevel level = dedicated(server, def);
        if (level == null)
        {
            return Result.no("Ce donjon n'a pas de dimension à lui : personne à ramener.");
        }
        int moved = 0;
        for (final ServerPlayer player : new ArrayList<>(level.players()))
        {
            if (player.isAlive() && AdminTeleports.toCite(player) == null)
            {
                player.sendSystemMessage(Component.literal("L'Intendance te ramène à la cité."));
                moved++;
            }
        }
        return Result.ok(moved + (moved > 1 ? " joueurs ramenés à la cité." : " joueur ramené à la cité."), AdminRequestPayload.DONJONS);
    }

    private static Result announce(final MinecraftServer server, final String rawTitle, final String rawText)
    {
        final String title = AdminText.clean(rawTitle, AdminText.TITRE_MAX);
        final String text = AdminText.clean(rawText, AdminText.TEXTE_MAX);
        if (title.isEmpty())
        {
            return Result.no("Il faut un titre.");
        }
        PacketDistributor.sendToAllPlayers(new BandeauPayload(title, text, true));
        return Result.ok("Annonce envoyée à " + server.getPlayerCount() + (server.getPlayerCount() > 1 ? " joueurs." : " joueur."), (byte) -1);
    }

    /** For the snapshot of the GameTests: whether a player is an Intendant now. */
    static boolean intendant(final ServerPlayer player)
    {
        return Empire.get(player.server).isIntendant(player.getUUID());
    }
}
