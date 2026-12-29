package fr.kodistan.interregne.deplacement;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.core.colony.Colony;
import com.minecolonies.core.colony.buildings.modules.BedHandlingModule;
import com.minecolonies.core.entity.citizen.citizenhandlers.CitizenSleepHandler;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.region.BuildingDepotRegional;
import fr.kodistan.interregne.region.DepotDecor;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Le déplacement d'un bâtiment, de la demande du joueur à la réponse, sans que les autres joueurs le sentent (conception sans arrêt,
 * § 1) : préparé dans une {@link Ombre} du monde par {@link Tranches}, basculé en un tick, écrit ensuite par {@link Enregistrement}.
 * Avant la bascule, un échec se dit au joueur et rien n'a changé ; pendant, il coupe le serveur ({@link ArretNet}), dont le disque
 * est encore à l'ancienne place.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Deplacement
{
    private static final Component IMPOSSIBLE = Component.literal("Impossible pour l'instant, réessaie.");
    /** Se renouvelle à chaque tick d'attente, et s'éteint seul ensuite. */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("interregne_deplacement", Comparator.comparingLong(ChunkPos::toLong), 20 * 5);
    /** Un cadre ou un habitant juste à côté compte aussi : un chunk de plus tout autour. */
    private static final int MARGE = 16;
    private static final long ATTENTE_MS = 10_000;
    private static final long ARRET_MS = 30_000;
    /** Une hauteur où il n'y a jamais rien. */
    private static final int NULLE_PART = 1900;
    /** Répétitions avant le premier déplacement d'une session : le code pas encore compilé par Java est trois fois plus lent. */
    private static final int RODAGE = 6;
    private static boolean rodee;
    /** Des terres jamais vues doivent être créées ; sans elles, la bascule les attendrait en arrêtant tout le monde. */
    private static final long TERRES_MS = 60_000;
    private static final long BUDGET_NS = 5_000_000;
    /** Quand le tick est déjà chargé, avancer quand même un peu. */
    private static final long BUDGET_CHARGE_NS = 1_000_000;
    /** Au-delà, le tick approche des 50 ms où les joueurs commencent à le sentir. */
    private static final double PLEIN_MS = 45;
    /** La bascule tient dans un seul tick : elle attend qu'il soit peu rempli. */
    private static final int CALME_MS = 12;
    /** La bascule attend un tick léger, sans attendre toujours : un serveur peut être chargé en permanence. */
    private static final int PATIENCE = 40;
    private static final int ESSAIS = 3;
    private static final int LOT = 128;
    /** Règles, lecture, ancien sol, nouveau sol, pose, intention, bascule, puis les phases d'{@link Enregistrement}. */
    public static final int ETAPES = 7 + Enregistrement.Phase.FINI.ordinal();
    private static final int BASCULE = 7;

    /**
     * @param interieur les blocs du joueur trouvés dans le bâtiment
     * @param genants   les blocs qui causent un refus à l'arrivée, s'il en vient
     * @param durees    millisecondes par étape, la première à l'indice 1 ; tout à zéro si rien n'a été exécuté
     */
    public record Resultat(DeplacementRegles.Issue issue, Component raison, List<BlockPos> interieur, List<BlockPos> genants, double[] durees)
    {
        Resultat(final DeplacementRegles.Issue issue, final Component raison, final List<BlockPos> interieur, final double[] durees)
        {
            this(issue, raison, interieur, List.of(), durees);
        }

        public double total()
        {
            return Arrays.stream(durees).sum();
        }
    }

    private static final class Attente
    {
        final UUID joueur;
        final DeplacementDemandePayload demande;
        long depuis = -1;

        Attente(final UUID joueur, final DeplacementDemandePayload demande)
        {
            this.joueur = joueur;
            this.demande = demande;
        }
    }

    /** Un déplacement demandé et accepté, jusqu'à la bascule. */
    private static final class Chantier
    {
        final Attente attente;
        Tranches<Scene> calcul;
        @Nullable
        CompletableFuture<Void> intention;
        int essais = 1;
        int patience;

        Chantier(final Attente attente)
        {
            this.attente = attente;
        }
    }

    private static final Deque<Attente> FILE = new ArrayDeque<>();
    /** Un contrôle ne bouge rien : hors de la file, le dernier de chaque joueur seulement. */
    private static final Map<UUID, Attente> CONTROLES = new LinkedHashMap<>();
    @Nullable
    private static Chantier chantier;
    @Nullable
    private static Attente controle;
    @Nullable
    private static Tranches<Resultat> calculDuControle;
    /** Ce qui reste à écrire du déplacement précédent ; le suivant attend. */
    @Nullable
    private static Enregistrement ecriture;
    private static long debutDuTick;
    /** Pour les mesures ({@code ReleveTicks}). */
    private static double dernierCout;
    private static String derniereEtape = "";

    /** Faux : rien n'est écrit, pour les tests de règles et de contenu. */
    private static boolean disque = true;
    private static ArretNet arret = ArretNet.PROCESSUS;
    /** Prévenu à la fin de chaque étape : le scénario de coupure y tue le serveur. */
    private static IntConsumer temoin = etape -> { };

    private Deplacement()
    {
    }

    /** Pour les tests ; {@link #vraisOutils} remet les vrais. */
    public static void outils(final boolean surLeDisque, final ArretNet autreArret, final IntConsumer autreTemoin)
    {
        disque = surLeDisque;
        arret = autreArret;
        temoin = autreTemoin;
    }

    public static void vraisOutils()
    {
        outils(true, ArretNet.PROCESSUS, etape -> { });
    }

    // ---------------------------------------------------------------------------------------------------------------
    // La file

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        vider();
        DeplacementNetwork.brancher(Deplacement::demander);
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        vider();
    }

    private static void vider()
    {
        abandonner();
        FILE.clear();
        CONTROLES.clear();
        ecriture = null;
        Retenue.oublier();
        PlansLus.oublier();
        EtudesGardees.oublier();
    }

    /** Une demande arrive. Rien n'est chargé pour quelqu'un qui n'a pas le droit, ni loin de la ville. */
    static void demander(final ServerPlayer joueur, final DeplacementDemandePayload demande)
    {
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(demande.ville(), joueur.serverLevel());
        final IBuilding batiment = ville == null ? null : ville.getBuildingManager().getBuilding(demande.batiment());
        if (batiment == null)
        {
            refuser(joueur, demande, IMPOSSIBLE);
            return;
        }
        if (!ville.getPermissions().hasPermission(joueur, Action.MANAGE_HUTS))
        {
            refuser(joueur, demande, Component.literal("Tu n'as pas le droit de déplacer ce bâtiment."));
            return;
        }
        if (!aLaVille(joueur.serverLevel(), ville, new ChunkPos(demande.ancre())))
        {
            refuser(joueur, demande, Component.literal("Hors de ta ville."));
            return;
        }
        final Attente attente = new Attente(joueur.getUUID(), demande);
        if (demande.controle())
        {
            CONTROLES.put(joueur.getUUID(), attente);
        }
        else if (FILE.stream().anyMatch(a -> a.joueur.equals(joueur.getUUID())) || chantier != null && chantier.attente.joueur.equals(joueur.getUUID()))
        {
            refuser(joueur, demande, IMPOSSIBLE);
        }
        else
        {
            CONTROLES.remove(joueur.getUUID());
            FILE.add(attente);
        }
    }

    private static void refuser(final ServerPlayer joueur, final DeplacementDemandePayload demande, final Component raison)
    {
        DeplacementNetwork.repondre(joueur, DeplacementReponsePayload.refus(demande, raison));
    }

    private static boolean aLaVille(final ServerLevel level, final IColony ville, final ChunkPos chunk)
    {
        final IChunkClaimData terre = IColonyManager.getInstance().getClaimData(level.dimension(), chunk);
        return terre != null && terre.getOwningColony() == ville.getID();
    }

    @SubscribeEvent
    public static void onTickPre(final ServerTickEvent.Pre event)
    {
        debutDuTick = System.nanoTime();
    }

    @SubscribeEvent
    public static void onTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        PlansLus.oublierVieux();
        dernierCout = 0;
        derniereEtape = "";
        if (ecriture == null && chantier == null && FILE.isEmpty() && controle == null && CONTROLES.isEmpty())
        {
            return;
        }
        final long debut = System.nanoTime();
        final long budget = Math.clamp((long) (PLEIN_MS * 1e6) - (debut - debutDuTick), BUDGET_CHARGE_NS, BUDGET_NS);
        // Une seule chose par tick : leurs durées ne s'ajoutent pas
        if (ecriture != null)
        {
            derniereEtape = ecriture.phase().name();
            if (ecriture.avancer(budget))
            {
                ecriture = null;
            }
        }
        else if (chantier != null || !FILE.isEmpty())
        {
            if (chantier == null)
            {
                chantier = new Chantier(FILE.poll());
            }
            derniereEtape = chantier.intention == null ? "PREPARER" : "INTENTION";
            if (avancer(server, chantier, budget))
            {
                derniereEtape = ecriture == null ? "REFUS" : "BASCULE";
                chantier = null;
                Suivi.fermer();
            }
        }
        else
        {
            derniereEtape = "CONTROLE";
            controler(server, budget);
        }
        dernierCout = (System.nanoTime() - debut) / 1e6;
    }

    /** Ce que le dernier tick a passé ici, en millisecondes. */
    public static double dernierCout()
    {
        return dernierCout;
    }

    /** Ce qu'il y a fait, ou vide. */
    public static String derniereEtape()
    {
        return derniereEtape;
    }

    /** Avant tout déchargement, plantage compris : ce qui est basculé finit de s'écrire, le reste n'a pas eu lieu. */
    public static void finirAvantArret(final MinecraftServer server)
    {
        abandonner();
        if (ecriture != null)
        {
            final Enregistrement derniere = ecriture;
            ecriture = null;
            boolean ecrit = false;
            Throwable cause = null;
            try
            {
                ecrit = derniere.finir(ARRET_MS);
            }
            catch (final RuntimeException e)
            {
                cause = e;
            }
            if (!ecrit)
            {
                // Joueurs et coffres ensemble : sinon ce qu'on vient de prendre dans un coffre serait en double
                Enregistrement.enregistrerLeReste(server, ARRET_MS);
                arret.couper("le disque ne prend pas la fin du déplacement", cause);
            }
        }
    }

    private static void abandonner()
    {
        abandonnerChantier();
        if (calculDuControle != null)
        {
            calculDuControle.abandonner();
            calculDuControle = null;
        }
        controle = null;
    }

    private static void abandonnerChantier()
    {
        if (chantier != null)
        {
            if (chantier.intention != null)
            {
                chantier.calcul.resultat().oublierIntention();
                chantier.calcul.resultat().remonter();
            }
            else if (chantier.calcul != null)
            {
                chantier.calcul.abandonner();
            }
            chantier = null;
        }
        Suivi.fermer();
    }

    /** Qui demande, et quoi, si tout existe encore. */
    private record Sujet(ServerPlayer joueur, ServerLevel level, IColony ville, IBuilding batiment)
    {
        @Nullable
        static Sujet de(final MinecraftServer server, final Attente attente)
        {
            final ServerPlayer joueur = server.getPlayerList().getPlayer(attente.joueur);
            if (joueur == null)
            {
                return null;
            }
            final IColony ville = IColonyManager.getInstance().getColonyByWorld(attente.demande.ville(), joueur.serverLevel());
            final IBuilding batiment = ville == null ? null : ville.getBuildingManager().getBuilding(attente.demande.batiment());
            if (batiment == null)
            {
                refuser(joueur, attente.demande, IMPOSSIBLE);
                return null;
            }
            return new Sujet(joueur, joueur.serverLevel(), ville, batiment);
        }
    }

    /** @return ce que l'attente des chunks a donné : prêt, pas encore (null), ou trop long (faux) */
    @Nullable
    private static Boolean chunksPrets(final Sujet s, final Attente attente)
    {
        final long maintenant = Util.getMillis();
        if (attente.depuis < 0)
        {
            attente.depuis = maintenant;
        }
        final DeplacementDemandePayload demande = attente.demande;
        if (!pret(s.level(), s.batiment(), demande.ancre(), demande.rotation()))
        {
            return maintenant - attente.depuis > ATTENTE_MS ? false : null;
        }
        if (!demande.controle() && !terresPretes(s.level(), s.batiment(), demande.ancre(), demande.rotation()))
        {
            return maintenant - attente.depuis > TERRES_MS ? false : null;
        }
        return true;
    }

    private static void controler(final MinecraftServer server, final long budget)
    {
        if (controle == null)
        {
            controle = CONTROLES.values().iterator().next();
            CONTROLES.remove(controle.joueur);
        }
        final Attente attente = controle;
        final Sujet s = Sujet.de(server, attente);
        if (s == null)
        {
            if (calculDuControle != null)
            {
                calculDuControle.abandonner();
            }
            calculDuControle = null;
            controle = null;
            return;
        }
        final DeplacementDemandePayload demande = attente.demande;
        if (calculDuControle == null)
        {
            final Boolean prets = chunksPrets(s, attente);
            if (prets == null)
            {
                // Un autre joueur n'attend pas les chunks de celui-ci
                controle = null;
                CONTROLES.putIfAbsent(attente.joueur, attente);
                return;
            }
            if (!prets)
            {
                refuser(s.joueur(), demande, IMPOSSIBLE);
                controle = null;
                return;
            }
            calculDuControle = new Tranches<>(server,
              () -> controler(s.level(), s.joueur(), s.ville(), s.batiment(), demande.ancre(), demande.rotation(), demande.averti()));
        }
        if (!calculDuControle.avancer(budget))
        {
            return;
        }
        final Tranches<Resultat> fini = calculDuControle;
        calculDuControle = null;
        controle = null;
        try
        {
            repondre(s.joueur(), demande, fini.resultat());
        }
        catch (final RuntimeException e)
        {
            impossible(s, demande, e);
        }
    }

    private static void impossible(final Sujet s, final DeplacementDemandePayload demande, final RuntimeException e)
    {
        InterregneMod.LOGGER.error("Déplacement de {} en {} impossible à préparer", s.batiment().getBuildingDisplayName(), demande.batiment().toShortString(), e);
        refuser(s.joueur(), demande, IMPOSSIBLE);
    }

    private static void repondre(final ServerPlayer joueur, final DeplacementDemandePayload demande, final Resultat resultat)
    {
        DeplacementNetwork.repondre(joueur, switch (resultat.issue())
        {
            case ACCORD -> DeplacementReponsePayload.accord(demande, resultat.interieur());
            // Un contrôle qui demanderait seulement l'avertissement est un accord : le compte des blocs le dit
            case AVERTISSEMENT -> demande.controle() ? DeplacementReponsePayload.accord(demande, resultat.interieur())
                                    : DeplacementReponsePayload.avertissement(demande, resultat.interieur());
            case REFUS, SUR_PLACE -> DeplacementReponsePayload.refus(demande, resultat.raison(), resultat.genants());
        });
    }

    /** @return vrai si cette demande a eu sa réponse, ou n'en attend plus */
    private static boolean avancer(final MinecraftServer server, final Chantier c, final long budget)
    {
        final Sujet s = Sujet.de(server, c.attente);
        if (s == null)
        {
            // Déconnecté avant la bascule : rien n'a bougé. Le contrôle d'un autre joueur continue
            abandonnerChantier();
            return true;
        }
        final DeplacementDemandePayload demande = c.attente.demande;
        final Boolean prets = chunksPrets(s, c.attente);
        if (c.calcul == null)
        {
            if (prets == null)
            {
                return false;
            }
            if (!prets)
            {
                refuser(s.joueur(), demande, IMPOSSIBLE);
                return true;
            }
            c.calcul = new Tranches<>(server, () -> Scene.preparer(s.level(), s.joueur(), s.ville(), s.batiment(), demande.ancre(), demande.rotation(), demande.averti()));
        }
        if (!c.calcul.avancer(budget))
        {
            return false;
        }
        final Scene scene;
        try
        {
            scene = c.calcul.resultat();
        }
        catch (final RuntimeException e)
        {
            Suivi.fermer();
            impossible(s, demande, e);
            return true;
        }
        if (scene.refus != null)
        {
            Suivi.fermer();
            repondre(s.joueur(), demande, scene.refus);
            return true;
        }
        if (c.intention == null)
        {
            c.intention = scene.annoncer();
        }
        final boolean entites = scene.entitesPretes();
        if (!entites && c.intention.isDone() && scene.tropLong())
        {
            scene.oublierIntention();
            scene.remonter();
            refuser(s.joueur(), demande, IMPOSSIBLE);
            return true;
        }
        if (!c.intention.isDone() || !entites || (System.nanoTime() - debutDuTick) / 1e6 > CALME_MS && c.patience++ < PATIENCE)
        {
            return false;
        }
        if (c.intention.isCompletedExceptionally())
        {
            InterregneMod.LOGGER.error("Déplacement refusé : le journal ne s'écrit pas", c.intention.exceptionNow());
            scene.remonter();
            Suivi.fermer();
            refuser(s.joueur(), demande, Component.literal("La sauvegarde du monde a échoué. Rien n'a bougé."));
            return true;
        }
        if (!scene.actuelle(s.joueur(), s.ville(), s.batiment()))
        {
            scene.oublierIntention();
            scene.remonter();
            c.intention = null;
            c.calcul = null;
            if (++c.essais > ESSAIS)
            {
                refuser(s.joueur(), demande, IMPOSSIBLE);
                return true;
            }
            return false;
        }
        try
        {
            ecriture = scene.basculer();
        }
        catch (final RuntimeException e)
        {
            // Rien n'a bougé : une panne en pleine bascule, elle, ne revient pas ici
            impossible(s, demande, e);
            return true;
        }
        repondre(s.joueur(), demande, scene.resultat());
        return true;
    }

    /** Demande les chunks des deux places et les plans ; vrai quand ils sont là, entités comprises, comme {@link #executer} l'exige. */
    public static boolean pret(final ServerLevel level, final IBuilding batiment, final BlockPos ancre, final Rotation rotation)
    {
        return charger(level, chunks(batiment, ancre, rotation)) & PlansLus.prets(level, CaptureBatiment.ensemble(batiment), rotation);
    }

    /**
     * Demande les chunks que la ville gagnera ou perdra. MineColonies charge chacun au moment de le revendiquer : jusqu'à 81 d'un
     * coup pour un bâtiment de niveau 5.
     */
    public static boolean terresPretes(final ServerLevel level, final IBuilding batiment, final BlockPos ancre, final Rotation rotation)
    {
        boolean pret = true;
        for (final IBuilding b : CaptureBatiment.ensemble(batiment))
        {
            final int rayon = b.getClaimRadius(b.getBuildingLevel());
            final BlockPos arrivee = ancre.offset(b.getPosition().subtract(batiment.getPosition()).rotate(rotation));
            for (final BlockPos centre : List.of(b.getPosition(), arrivee))
            {
                for (final ChunkPos chunk : ChunkPos.rangeClosed(new ChunkPos(centre), rayon).toList())
                {
                    level.getChunkSource().addRegionTicket(TICKET, chunk, 0, chunk);
                    pret &= level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null;
                }
            }
        }
        return pret;
    }

    /** Les chunks des deux emprises et de leurs abords. Sans lire un seul bloc : ils ne sont peut-être pas chargés. */
    static Set<ChunkPos> chunks(final IBuilding batiment, final BlockPos ancre, final Rotation rotation)
    {
        BoundingBox depart = new BoundingBox(batiment.getPosition());
        for (final IBuilding b : CaptureBatiment.ensemble(batiment))
        {
            depart = CaptureBatiment.union(depart, new BoundingBox(b.getPosition()));
            if (!CaptureBatiment.seulBloc(b) && !b.getCorners().getA().equals(BlockPos.ZERO))
            {
                depart = CaptureBatiment.union(depart, TerresFutures.emprise(b));
            }
        }
        return chunks(List.of(depart, new Transformation(batiment.getPosition(), ancre, rotation, depart).empriseArrivee()));
    }

    private static Set<ChunkPos> chunks(final Collection<BoundingBox> boites)
    {
        final Set<ChunkPos> chunks = new LinkedHashSet<>();
        for (final BoundingBox b : boites)
        {
            ChunkPos.rangeClosed(new ChunkPos(b.minX() - MARGE >> 4, b.minZ() - MARGE >> 4), new ChunkPos(b.maxX() + MARGE >> 4, b.maxZ() + MARGE >> 4)).forEach(chunks::add);
        }
        return chunks;
    }

    /** Les entités d'un chunk arrivent après ses blocs : un cadre pas encore là resterait en arrière. */
    private static boolean charger(final ServerLevel level, final Set<ChunkPos> chunks)
    {
        boolean pret = true;
        for (final ChunkPos chunk : chunks)
        {
            level.getChunkSource().addRegionTicket(TICKET, chunk, 1, chunk);
            pret &= level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null && level.areEntitiesLoaded(chunk.toLong());
        }
        return pret;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Étape 1 : les règles

    private record Preparation(List<IBuilding> famille, @Nullable Transformation t, DeplacementRegles.Verdict verdict, List<BlockPos> interieur)
    {
        static Preparation refus(final List<IBuilding> famille, final Component raison)
        {
            return new Preparation(famille, null, new DeplacementRegles.Verdict(DeplacementRegles.Issue.REFUS, raison), List.of());
        }

        Resultat resultat()
        {
            return new Resultat(verdict.issue(), verdict.raison(), interieur, verdict.genants(), new double[ETAPES + 1]);
        }
    }

    /** Dit si le bâtiment pourrait aller là, sans rien changer. Les chunks doivent être chargés. */
    public static Resultat controler(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final IBuilding batiment,
      final BlockPos ancre, final Rotation rotation, final boolean averti)
    {
        return preparer(level, joueur, ville, batiment, ancre, rotation, averti).resultat();
    }

    private static Preparation preparer(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final IBuilding batiment,
      final BlockPos ancre, final Rotation rotation, final boolean averti)
    {
        final List<IBuilding> famille = CaptureBatiment.ensemble(batiment);
        final Component refus = DeplacementRegles.refusDepart(level, joueur, ville, famille);
        if (refus != null)
        {
            return Preparation.refus(famille, refus);
        }
        final BoundingBox emprise;
        try
        {
            emprise = CaptureBatiment.emprise(level, famille);
        }
        catch (final CaptureBatiment.PlanIntrouvable e)
        {
            InterregneMod.LOGGER.warn("Déplacement refusé : {}", e.getMessage());
            return Preparation.refus(famille, Component.literal("Le plan de ce bâtiment est introuvable."));
        }
        // Le joueur a pu prendre une annexe : c'est la racine qui sert d'ancre
        final BlockPos racine = famille.getFirst().getPosition();
        final Transformation t = new Transformation(racine, new Transformation(batiment.getPosition(), ancre, rotation, emprise).deplacer(racine), rotation, emprise);
        final BoundingBox arrivee = t.empriseArrivee();
        if (arrivee.minY() < level.getMinBuildHeight() || arrivee.maxY() >= level.getMaxBuildHeight())
        {
            return Preparation.refus(famille, Component.literal(arrivee.minY() < level.getMinBuildHeight() ? "Trop bas ici." : "Trop haut ici."));
        }
        // Une boîte postale posée dans la cour suit avec les blocs du joueur ; un vrai bâtiment serait coupé en deux
        if (ville.getBuildingManager().getBuildings().values().stream().anyMatch(b -> !famille.contains(b) && !CaptureBatiment.seulBloc(b) && t.contient(b.getPosition())))
        {
            return Preparation.refus(famille, Component.literal("Un autre bâtiment est à l'intérieur."));
        }
        if (CaptureBatiment.machineDepasse(level, famille, emprise))
        {
            return Preparation.refus(famille, Component.literal("Une machine en marche dépasse du bâtiment. Arrête-la d'abord."));
        }
        if (rotation == Rotation.NONE && t.ancienneAncre().equals(t.nouvelleAncre()))
        {
            return new Preparation(famille, t, new DeplacementRegles.Verdict(DeplacementRegles.Issue.SUR_PLACE, Component.empty()), List.of());
        }
        // À travers une ombre qu'on n'écrit pas : lire le monde y rend la main au jeu
        final Ombre lu = Ombre.de(level);
        final CaptureBatiment capture = CaptureBatiment.lire(lu, famille, t);
        final Set<BlockPos> prises = capture.prises();
        final SousSol sousSol = SousSol.lire(lu, famille, t, prises);
        final Set<BlockPos> partent = new HashSet<>(prises);
        partent.addAll(sousSol.prises());
        final List<BlockPos> occupees = capture.occupees(lu);
        // Sans case occupée, les règles regardent encore toute l'emprise : le sol refait enterrerait ce qui est posé entre les murs
        final DeplacementRegles.Releve releve = new DeplacementRegles.Releve(BlocsDuJoueur.chercher(lu, famille), occupees.isEmpty() ? null : occupees,
          sousSol.occupe(lu, ville, famille, prises) ? Component.literal("Le sous-sol est occupé ici.") : null, partent::contains);
        return new Preparation(famille, t, DeplacementRegles.examiner(lu, joueur, ville, famille, t, releve, averti), releve.interieur());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // L'exécution

    /**
     * Déplace le bâtiment d'un trait, disque compris, sans découper : pour les tests et les scénarios. Les chunks doivent être
     * chargés, entités comprises.
     *
     * @param joueur null pour un essai sans joueur (droits non regardés)
     * @param ancre  où doit arriver la hutte de {@code batiment}
     * @throws RuntimeException avant la bascule : rien n'a changé. Pendant, l'appel ne revient pas, sauf dans les tests
     */
    public static Resultat executer(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final IBuilding batiment,
      final BlockPos ancre, final Rotation rotation, final boolean averti)
    {
        try
        {
            final Scene scene = Scene.preparer(level, joueur, ville, batiment, ancre, rotation, averti);
            if (scene.refus != null)
            {
                return scene.refus;
            }
            try
            {
                scene.annoncer().join();
            }
            catch (final CompletionException e)
            {
                scene.remonter();
                return new Resultat(DeplacementRegles.Issue.REFUS, Component.literal("La sauvegarde du monde a échoué. Rien n'a bougé."), scene.interieur, new double[ETAPES + 1]);
            }
            scene.basculer().finir();
            return scene.resultat();
        }
        finally
        {
            Suivi.fermer();
        }
    }

    /** « 1: 12, 2: 0, … » : ce que chaque étape a pris, en millisecondes. */
    public static String detail(final Resultat resultat)
    {
        final StringBuilder texte = new StringBuilder();
        for (int i = 1; i <= ETAPES; i++)
        {
            texte.append(i == 1 ? "" : ", ").append(i).append(": ").append(Math.round(resultat.durees()[i]));
        }
        return texte.toString();
    }

    /**
     * Un coffre resté ouvert garde l'ancien contenu : on pourrait le prendre une seconde fois. L'objet au curseur revient au joueur
     * à la fermeture.
     */
    private static void fermerMenus(final ServerLevel level, final IColony ville, final Transformation t)
    {
        final List<AABB> emprises = List.of(AABB.of(t.emprise()).inflate(MARGE), AABB.of(t.empriseArrivee()).inflate(MARGE));
        for (final ServerPlayer joueur : List.copyOf(level.getServer().getPlayerList().getPlayers()))
        {
            final boolean concerne = ville.getPermissions().getPlayers().containsKey(joueur.getUUID())
                                       || joueur.level() == level && (aLaVille(level, ville, joueur.chunkPosition()) || emprises.stream().anyMatch(b -> b.contains(joueur.position())));
            if (concerne && joueur.containerMenu != joueur.inventoryMenu)
            {
                joueur.closeContainer();
            }
        }
    }

    /**
     * Dormeurs réveillés, passagers descendus, marches arrêtées, dans les deux emprises. Pas par {@link Occupants#reveiller} : son
     * réveil d'habitant annonce aussi une nouvelle journée au bâtiment où il travaille, même s'il ne dormait pas. Le concasseur, le
     * tamis et la traite retrouvaient leur quota du jour à chaque déplacement, donc sans fin.
     */
    private static void reveiller(final ServerLevel level, final Transformation t)
    {
        final Set<Entity> tous = new HashSet<>(level.getEntities((Entity) null, AABB.of(t.emprise())));
        tous.addAll(level.getEntities((Entity) null, AABB.of(t.empriseArrivee())));
        for (final Entity e : tous)
        {
            if (!e.isAlive() || e.isSpectator() || CaptureBatiment.fixe(e))
            {
                continue;
            }
            e.ejectPassengers();
            e.stopRiding();
            if (e instanceof ServerPlayer joueur && joueur.isSleeping())
            {
                joueur.stopSleepInBed(true, true);
            }
            else if (e instanceof AbstractEntityCitizen habitant && habitant.getCitizenSleepHandler().isAsleep())
            {
                leverHabitant(habitant);
            }
            else if (e instanceof LivingEntity vivant && vivant.isSleeping())
            {
                vivant.stopSleeping();
            }
            if (e instanceof Mob mob)
            {
                mob.getNavigation().stop();
            }
        }
    }

    private static void leverHabitant(final AbstractEntityCitizen habitant)
    {
        try
        {
            ObfuscationReflectionHelper.findMethod(CitizenSleepHandler.class, "spawnCitizenFromBed").invoke(habitant.getCitizenSleepHandler());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
        habitant.setPose(Pose.STANDING);
        habitant.clearSleepingPos();
        final IBuilding maison = habitant.getCitizenColonyHandler().getHomeBuilding();
        if (maison != null)
        {
            // Rend seulement les lits libres
            maison.getModulesByType(BedHandlingModule.class).forEach(BedHandlingModule::onWakeUp);
        }
    }

    /** Un bâtiment prêt à changer de place, puis sa bascule. */
    private static final class Scene
    {
        final ServerLevel level;
        final Colony colony;
        /** Ce qu'il faut répondre s'il ne peut pas bouger ; le reste est alors vide. */
        @Nullable
        Resultat refus;
        List<IBuilding> famille;
        List<Integer> niveaux;
        List<BlockPos> interieur;
        Transformation t;
        Suivi suivi;
        CaptureBatiment capture;
        SousSol sousSol;
        Ombre ombre;
        /** Moulins et autres machines de Create, démontés pour la lecture. */
        private List<BlockPos> arretees = List.of();
        private long attendDepuis = -1;
        /** Le vrai monde a commencé à changer : plus de retour en arrière. */
        private boolean engagee;
        /** Anciennes cases et leur arrivée, bâtiment et sous-sol. */
        final Map<BlockPos, BlockPos> cases = new HashMap<>();
        int numero;

        private final List<String> morceaux = new ArrayList<>();
        private long chrono;
        final double[] durees = new double[ETAPES + 1];
        private long debut = System.nanoTime();

        private Scene(final ServerLevel level, final IColony ville)
        {
            this.level = level;
            colony = (Colony) ville;
        }

        private void fin(final int etape)
        {
            final long maintenant = System.nanoTime();
            durees[etape] += (maintenant - debut) / 1e6;
            temoin.accept(etape);
            debut = System.nanoTime();
        }

        /** Tout calculer sans rien changer au vrai monde. */
        static Scene preparer(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final IBuilding batiment, final BlockPos ancre,
          final Rotation rotation, final boolean averti)
        {
            final Scene s = new Scene(level, ville);
            // Avant la première lecture : ce qu'on pose à l'arrivée pendant l'étude serait détruit sans que personne le voie
            s.suivi = Suivi.ouvrir(level);
            final Preparation p = Deplacement.preparer(level, joueur, ville, batiment, ancre, rotation, averti);
            if (p.verdict().issue() != DeplacementRegles.Issue.ACCORD)
            {
                s.refus = p.resultat();
                return s;
            }
            s.famille = p.famille();
            s.niveaux = p.famille().stream().map(IBuilding::getBuildingLevel).toList();
            s.interieur = p.interieur();
            s.t = p.t();
            s.fin(1);
            try
            {
                s.imaginer();
            }
            catch (final Throwable e)
            {
                s.remonter();
                throw e;
            }
            return s;
        }

        private void imaginer()
        {
            arretees = CaptureBatiment.preparer(level, famille, t.emprise());
            ombre = Ombre.de(level);
            capture = CaptureBatiment.lire(ombre, famille, t);
            sousSol = SousSol.lire(ombre, famille, t, capture.prises());
            capture.prises().forEach(p -> cases.put(p, t.deplacer(p)));
            for (final BlockPos p : sousSol.prises())
            {
                final BlockPos vers = sousSol.versArrivee(p);
                if (vers != null)
                {
                    cases.putIfAbsent(p, vers);
                }
            }
            fin(2);

            CaptureBatiment.effacer(ombre, capture.prises());
            sousSol.retirer(ombre);
            final Set<BlockPos> quittees = new HashSet<>(capture.prises());
            quittees.addAll(sousSol.prises());
            final SolAncien.Rendu rendu = SolAncien.rendre(ombre, quittees, capture.plateau());
            final List<String> defauts = SolAncien.controler(ombre, quittees, rendu);
            if (!defauts.isEmpty())
            {
                // Un sol mal raccordé ne perd rien : ce n'est pas une raison de renoncer
                InterregneMod.LOGGER.error("Déplacement : {} défauts de sol en {}, {}", defauts.size(), t.ancienneAncre().toShortString(),
                  defauts.subList(0, Math.min(8, defauts.size())));
            }
            fin(3);
            SolAncien.preparerArrivee(ombre, colony, famille, t);
            fin(4);
            sousSol.poser(ombre);
            capture.poserBlocs(ombre);
            repeter();
            fin(5);
        }

        /**
         * La bascule jouée d'avance sans rien changer, étalée comme le reste. Au premier déplacement après un démarrage, charger ses
         * classes et ses données triplait la durée du seul tick qu'on ne peut pas découper.
         */
        private void repeter()
        {
            RemappageColonie.parcourirABlanc(colony, t);
            RemappageMod.parcourirABlanc(level, colony, t);
            final BlockPos nullePart = t.ancienneAncre().atY(NULLE_PART);
            final Transformation rien = new Transformation(nullePart, nullePart, Rotation.NONE, new BoundingBox(nullePart));
            for (int i = 0; i < (rodee ? 1 : RODAGE); i++)
            {
                Tranches.souffler();
                RemappageColonie.appliquer(colony, rien);
                Tranches.souffler();
                Occupants.relever(level, t, sousSol);
                capture.releverFixes(level);
                Tranches.souffler();
                CaptureBatiment.compter(level, cases.keySet(), parTerre());
                vivants();
                Tranches.souffler();
                compterNeuves(neuves());
                final Map<BlockPos, BlockState> lot = new LinkedHashMap<>();
                for (final Map.Entry<BlockPos, BlockState> c : ombre.cases().entrySet())
                {
                    if (!c.getValue().hasBlockEntity())
                    {
                        lot.put(c.getKey(), c.getValue());
                    }
                    if (lot.size() == LOT)
                    {
                        Tranches.souffler();
                        Bascule.essayer(level, lot);
                        lot.clear();
                    }
                }
            }
            rodee = true;
        }

        private Map<BlockPos, BlockEntity> neuves()
        {
            final Map<BlockPos, BlockEntity> neuves = new LinkedHashMap<>();
            ombre.cases().forEach((p, etat) -> {
                final BlockEntity be = etat.hasBlockEntity() ? ombre.neuve(p) : null;
                if (be != null)
                {
                    neuves.put(p, be);
                }
            });
            return neuves;
        }

        private Journal.Contenu journal()
        {
            return new Journal.Contenu(numero, Journal.Etat.INTENTION, level.dimension(), colony.getID(), t,
              colony.getBuildingManager().getBuildings().keySet().stream().filter(t::contient).map(BlockPos::immutable).toList(), List.copyOf(sousSol.anciennes()), List.of());
        }

        /** Le disque sait qu'un déplacement va avoir lieu, et il a la place de l'écrire. */
        CompletableFuture<Void> annoncer()
        {
            debut = System.nanoTime();
            numero = DeplacementsData.get(level.getServer()).prochain();
            if (!disque)
            {
                return CompletableFuture.completedFuture(null);
            }
            final Path monde = level.getServer().getWorldPath(LevelResource.ROOT).normalize();
            final Journal.Contenu contenu = journal();
            return Enregistrement.surLeDisque(() -> {
                Journal.intention(monde, contenu);
                return null;
            });
        }

        /** Le même numéro peut resservir : le fil du disque fait les choses dans l'ordre. */
        void oublierIntention()
        {
            if (disque)
            {
                final Path monde = level.getServer().getWorldPath(LevelResource.ROOT).normalize();
                final int n = numero;
                Enregistrement.surLeDisque(() -> {
                    Journal.retirer(monde, n);
                    return null;
                });
            }
        }

        void remonter()
        {
            remonter(false);
        }

        /** Le moulin du Dépôt et les machines du joueur ont été démontés pour la lecture. */
        private void remonter(final boolean arrive)
        {
            arretees.forEach(p -> CaptureBatiment.relancer(level, arrive ? t.deplacer(p) : p));
            for (final IBuilding b : famille)
            {
                if (b instanceof BuildingDepotRegional depot)
                {
                    DepotDecor.refresh(level, depot);
                }
            }
        }

        /** Sans leurs entités, ces chunks ne pourraient pas être photographiés après la bascule. */
        boolean entitesPretes()
        {
            final Set<ChunkPos> chunks = new HashSet<>();
            ombre.cases().keySet().forEach(p -> chunks.add(new ChunkPos(p)));
            chunks.forEach(c -> level.getChunkSource().addRegionTicket(TICKET, c, 0, c));
            return chunks.stream().allMatch(c -> level.getChunkSource().getChunkNow(c.x, c.z) != null && level.areEntitiesLoaded(c.toLong()));
        }

        boolean tropLong()
        {
            attendDepuis = attendDepuis < 0 ? Util.getMillis() : attendDepuis;
            return Util.getMillis() - attendDepuis > ATTENTE_MS;
        }

        /** Vrai si ce qui a changé depuis la lecture ne remet pas la préparation en cause. */
        boolean actuelle(@Nullable final ServerPlayer joueur, final IColony ville, final IBuilding batiment)
        {
            if (!famille.contains(batiment) || !CaptureBatiment.ensemble(batiment).equals(famille)
                  || !famille.stream().map(IBuilding::getBuildingLevel).toList().equals(niveaux)
                  || DeplacementRegles.refusDepart(level, joueur, ville, famille) != null
                  || !CaptureBatiment.structuresMobiles(level, t.emprise()).isEmpty())
            {
                return false;
            }
            final BoundingBox abords = t.emprise().inflatedBy(1);
            final BoundingBox arrivee = t.empriseArrivee();
            for (final BlockPos p : suivi.blocs())
            {
                if (cases.containsKey(p) || !abords.isInside(p) && !arrivee.isInside(p) && !ombre.cases().containsKey(p))
                {
                    continue;
                }
                final BlockState s = level.getBlockState(p);
                if (!Terrain.natural(s) && !Terrain.clearable(level, p, s))
                {
                    return false;
                }
            }
            return true;
        }

        /**
         * Le bâtiment change de place, en entier, dans ce tick.
         *
         * @return ce qu'il reste à montrer et à écrire
         */
        Enregistrement basculer()
        {
            try
            {
                return relireEtBasculer();
            }
            catch (final RuntimeException | Error e)
            {
                if (!engagee)
                {
                    oublierIntention();
                    remonter();
                }
                throw e;
            }
        }

        private Enregistrement relireEtBasculer()
        {
            fin(6);
            chrono = System.nanoTime();
            // Tant que le suivi est ouvert : un lit quitté ou un menu fermé change le bâtiment
            fermerMenus(level, colony, t);
            reveiller(level, t);
            final Map<BlockPos, BlockState> etats = new LinkedHashMap<>(ombre.cases());
            final Map<BlockPos, BlockEntity> neuves = neuves();
            final Map<CaptureBatiment.Objet, Long> contenu = CaptureBatiment.compter(level, cases.keySet(), List.of());
            final Set<BlockPos> changees = new HashSet<>(suivi.blocs());
            changees.addAll(suivi.contenus());
            Suivi.fermer();
            changees.retainAll(cases.keySet());
            relire(changees, etats, neuves);
            List<String> ecarts = CaptureBatiment.ecarts(contenu, compterNeuves(neuves));
            if (!ecarts.isEmpty())
            {
                // Un contenant change sans le dire : on relit tous ceux du bâtiment
                InterregneMod.LOGGER.warn("Déplacement : contenu changé sans prévenir, tout est relu ({})", ecarts.subList(0, Math.min(8, ecarts.size())));
                relire(cases.keySet().stream().filter(p -> level.getBlockState(p).hasBlockEntity()).toList(), etats, neuves);
                ecarts = CaptureBatiment.ecarts(contenu, compterNeuves(neuves));
            }
            if (!ecarts.isEmpty())
            {
                throw new IllegalStateException("contenu illisible, rien n'a bougé : " + ecarts.subList(0, Math.min(8, ecarts.size())));
            }

            morceau("relire");
            engagee = true;
            try
            {
                return basculer(etats, neuves, contenu);
            }
            catch (final Throwable e)
            {
                arret.couper("bascule, " + famille.getFirst().getBuildingDisplayName() + " de " + t.ancienneAncre().toShortString() + " à " + t.nouvelleAncre().toShortString(), e);
                throw new IllegalStateException("déplacement coupé pendant la bascule", e);
            }
        }

        private void morceau(final String nom)
        {
            final long maintenant = System.nanoTime();
            morceaux.add(String.format(java.util.Locale.ROOT, "%s %.1f ms", nom, (maintenant - chrono) / 1e6));
            chrono = maintenant;
        }

        private void relire(final Collection<BlockPos> lesquelles, final Map<BlockPos, BlockState> etats, final Map<BlockPos, BlockEntity> neuves)
        {
            for (final BlockPos p : lesquelles)
            {
                final CaptureBatiment.Cellule lue = capture.relire(level, p);
                final CaptureBatiment.Cellule c = lue != null ? lue : sousSol.relire(level, p);
                if (c == null)
                {
                    continue;
                }
                etats.put(c.vers(), c.etat());
                neuves.remove(c.vers());
                if (c.etat().getBlock() instanceof EntityBlock bloc && bloc.newBlockEntity(c.vers(), c.etat()) instanceof BlockEntity be)
                {
                    if (c.nbt() != null)
                    {
                        CaptureBatiment.remplir(be, c, level.registryAccess());
                    }
                    neuves.put(c.vers(), be);
                }
            }
        }

        private Map<CaptureBatiment.Objet, Long> compterNeuves(final Map<BlockPos, BlockEntity> neuves)
        {
            final Map<CaptureBatiment.Objet, Long> total = new LinkedHashMap<>();
            new HashSet<>(cases.values()).forEach(p -> CaptureBatiment.compter(level, p, neuves.get(p), total));
            return total;
        }

        private Enregistrement basculer(final Map<BlockPos, BlockState> etats, final Map<BlockPos, BlockEntity> neuves, final Map<CaptureBatiment.Objet, Long> contenu)
        {
            final Retenue retenue = disque ? Retenue.ouvrir(level) : null;
            final Consumer<ChunkPos> tenir = retenue == null ? c -> { } : retenue::tenir;
            etats.keySet().forEach(p -> tenir.accept(new ChunkPos(p)));

            final Map<IBuilding, Tuple<BlockPos, BlockPos>> coins = new HashMap<>();
            famille.stream().filter(b -> !CaptureBatiment.seulBloc(b)).forEach(b -> coins.put(b, b.getCorners()));
            final Occupants occupants = Occupants.relever(level, t, sousSol);
            capture.releverFixes(level);
            final Map<CaptureBatiment.Objet, Long> parTerre = CaptureBatiment.compter(level, List.of(), parTerre());
            final Set<UUID> vivants = vivants();

            capture.chunksDesFixes().forEach(tenir);
            morceau("relever");
            capture.decrocher();
            final List<Enregistrement.Case> changees = new ArrayList<>();
            CaptureBatiment.sansButin(() -> changees.addAll(Bascule.ecrire(level, etats, neuves)));
            ombre.programmer();
            capture.accrocher(level).forEach(e -> tenir.accept(e.chunkPosition()));

            morceau("blocs");
            // Tourné sur place, le bâtiment reprendrait les coins de sa hutte à peine reposée, et ils tourneraient deux fois
            coins.forEach((b, c) -> b.setCorners(c.getA(), c.getB()));
            final RemappageColonie.Bilan bilan = RemappageColonie.appliquer(colony, t);
            morceau("ville");
            RemappageMod.appliquer(level, colony, t, bilan.huttes());
            DeplacementsData.get(level.getServer()).enregistrer(level, t, sousSol);
            occupants.placer(level);
            occupants.chunks().forEach(tenir);
            if (retenue != null)
            {
                retenue.chunks().forEach(c -> level.getChunk(c.x, c.z).setLightCorrect(false));
            }
            morceau("mod et gens");
            verifier(contenu, parTerre, vivants);
            morceau("contrôle");
            // Compté sans lui : son décor n'est pas au joueur, et ses ailes redeviennent une entité
            remonter(true);
            montrer(this, bilan);
            morceau("effets");
            fin(BASCULE);
            InterregneMod.LOGGER.info("Déplacement {} : {} de {} à {}, {} ({}) ; bascule {}", numero, famille.getFirst().getBuildingDisplayName(), t.ancienneAncre().toShortString(),
              t.nouvelleAncre().toShortString(), t.rotation().getSerializedName(), detail(resultat()), String.join(", ", morceaux));
            return new Enregistrement(level, changees, t.nouvelleAncre(), retenue, journal(bilan), phase -> fin(BASCULE + 1 + phase.ordinal()));
        }

        /** Les huttes ont déjà bougé : leurs anciennes places viennent du remappage. */
        private Journal.Contenu journal(final RemappageColonie.Bilan bilan)
        {
            return new Journal.Contenu(numero, Journal.Etat.INTENTION, level.dimension(), colony.getID(), t, bilan.huttes(), List.copyOf(sousSol.anciennes()), List.of());
        }

        private void verifier(final Map<CaptureBatiment.Objet, Long> contenu, final Map<CaptureBatiment.Objet, Long> parTerre, final Set<UUID> vivants)
        {
            final List<String> ecarts = new ArrayList<>(CaptureBatiment.ecarts(contenu, CaptureBatiment.compter(level, new HashSet<>(cases.values()), List.of())));
            CaptureBatiment.ecarts(parTerre, CaptureBatiment.compter(level, List.of(), parTerre())).forEach(e -> ecarts.add("par terre, " + e));
            final Set<UUID> apres = vivants();
            for (final UUID id : vivants)
            {
                if (!apres.remove(id))
                {
                    ecarts.add("entité disparue : " + id);
                }
            }
            apres.forEach(id -> ecarts.add("entité en trop : " + level.getEntity(id)));
            for (final IBuilding b : famille)
            {
                if (colony.getBuildingManager().getBuilding(b.getPosition()) != b)
                {
                    ecarts.add("la ville ne retrouve pas " + b.getBuildingDisplayName() + " en " + b.getPosition().toShortString());
                }
            }
            if (!ecarts.isEmpty())
            {
                throw new IllegalStateException(ecarts.size() + " écarts après le déplacement : " + ecarts.subList(0, Math.min(8, ecarts.size())));
            }
        }

        Resultat resultat()
        {
            return new Resultat(DeplacementRegles.Issue.ACCORD, Component.empty(), interieur, durees);
        }

        private List<Entity> parTerre()
        {
            final List<Entity> objets = new ArrayList<>();
            level.getAllEntities().forEach(e -> {
                if (e instanceof ItemEntity && e.isAlive())
                {
                    objets.add(e);
                }
            });
            return objets;
        }

        private Set<UUID> vivants()
        {
            final Set<UUID> ids = new HashSet<>();
            level.getAllEntities().forEach(e -> {
                if (!e.isRemoved())
                {
                    ids.add(e.getUUID());
                }
            });
            return ids;
        }
    }

    /** Le déplacement est fait : ce qui échoue ici ne fait perdre qu'un effet. */
    private static void montrer(final Scene scene, final RemappageColonie.Bilan bilan)
    {
        try
        {
            RemappageColonie.envoyerVues(scene.colony, bilan.huttes());
            final ServerLevel level = scene.level;
            poussiere(level, scene.t.emprise(), scene.t.ancienneAncre().getY());
            poussiere(level, scene.t.empriseArrivee(), scene.t.nouvelleAncre().getY());
            level.playSound(null, scene.t.nouvelleAncre(), SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1.0F, 0.7F);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Déplacement : les effets n'ont pas pu être montrés", e);
        }
    }

    private static void poussiere(final ServerLevel level, final BoundingBox b, final int hauteur)
    {
        final BlockPos centre = b.getCenter();
        level.sendParticles(ParticleTypes.POOF, centre.getX() + 0.5, hauteur + 0.5, centre.getZ() + 0.5, 60, b.getXSpan() / 3.0, 1.0, b.getZSpan() / 3.0, 0.05);
    }

    /** Pour les tests : quelque chose attend-il encore ? */
    public static boolean enAttente()
    {
        return !FILE.isEmpty() || !CONTROLES.isEmpty() || chantier != null || controle != null || ecriture != null;
    }
}
