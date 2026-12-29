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
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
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
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

/**
 * Le déplacement d'un bâtiment, de la demande du joueur à la réponse (conception, § 2) : une demande à la fois, ses chunks tenus
 * chargés, puis tout dans un seul tick. Avant l'étape 5 un échec se dit au joueur, rien n'a changé ; à partir de là il coupe le
 * serveur ({@link ArretNet}), qui redémarre dans l'état d'avant.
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
    /** Des terres lointaines ou jamais vues ne font pas échouer la demande : elles se chargeront pendant le déplacement. */
    private static final long TERRES_MS = 3_000;
    /** Après un déplacement, dix fois sa durée de répit, pour que personne ne gèle le serveur en les enchaînant. */
    private static final int REPIT = 10;
    private static final long REPIT_MAX_MS = 5_000;
    public static final int ETAPES = 11;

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
        @Nullable
        Avance avance;

        Attente(final UUID joueur, final DeplacementDemandePayload demande)
        {
            this.joueur = joueur;
            this.demande = demande;
        }
    }

    private static final Deque<Attente> FILE = new ArrayDeque<>();
    /** Un contrôle ne bouge rien : hors de la file, le dernier de chaque joueur seulement. */
    private static final Map<UUID, Attente> CONTROLES = new LinkedHashMap<>();
    private static long libreA;

    private static Barriere barriere = Barriere.DISQUE;
    private static ArretNet arret = ArretNet.PROCESSUS;
    /** Prévenu à la fin de chaque étape : le scénario de coupure y tue le serveur. */
    private static IntConsumer temoin = etape -> { };

    private Deplacement()
    {
    }

    /** Pour les tests ; {@link #vraisOutils} remet les vrais. */
    public static void outils(final Barriere autreBarriere, final ArretNet autreArret, final IntConsumer autreTemoin)
    {
        barriere = autreBarriere;
        arret = autreArret;
        temoin = autreTemoin;
    }

    public static void vraisOutils()
    {
        outils(Barriere.DISQUE, ArretNet.PROCESSUS, etape -> { });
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
        FILE.clear();
        CONTROLES.clear();
        libreA = 0;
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
        else if (FILE.stream().anyMatch(a -> a.joueur.equals(joueur.getUUID())))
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
    public static void onTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        final long maintenant = Util.getMillis();
        PlansLus.oublierVieux();
        if (!FILE.isEmpty())
        {
            final Attente premiere = FILE.peek();
            if (avancer(server, premiere, maintenant, maintenant >= libreA))
            {
                FILE.poll();
            }
            return;
        }
        if (!CONTROLES.isEmpty())
        {
            // Un par tick : le relevé d'un grand bâtiment prend du temps
            final Attente controle = CONTROLES.values().iterator().next();
            CONTROLES.remove(controle.joueur);
            if (!avancer(server, controle, maintenant, true))
            {
                CONTROLES.putIfAbsent(controle.joueur, controle);
            }
        }
    }

    /** @return vrai si cette demande a eu sa réponse, ou n'en attend plus */
    private static boolean avancer(final MinecraftServer server, final Attente attente, final long maintenant, final boolean libre)
    {
        final ServerPlayer joueur = server.getPlayerList().getPlayer(attente.joueur);
        if (joueur == null)
        {
            return true;
        }
        final DeplacementDemandePayload demande = attente.demande;
        final ServerLevel level = joueur.serverLevel();
        final IColony ville = IColonyManager.getInstance().getColonyByWorld(demande.ville(), level);
        final IBuilding batiment = ville == null ? null : ville.getBuildingManager().getBuilding(demande.batiment());
        if (batiment == null)
        {
            refuser(joueur, demande, IMPOSSIBLE);
            return true;
        }
        if (attente.depuis < 0)
        {
            attente.depuis = maintenant;
        }
        boolean pret = pret(level, batiment, demande.ancre(), demande.rotation());
        if (!demande.controle())
        {
            pret &= terresPretes(level, batiment, demande.ancre(), demande.rotation()) || maintenant - attente.depuis > TERRES_MS;
        }
        if (!pret || !libre)
        {
            if (!pret && maintenant - attente.depuis > ATTENTE_MS)
            {
                refuser(joueur, demande, IMPOSSIBLE);
                return true;
            }
            return false;
        }
        final Resultat resultat;
        try
        {
            if (!demande.controle() && barriere != Barriere.SANS)
            {
                if (attente.avance == null)
                {
                    attente.avance = new Avance(server);
                }
                if (!attente.avance.continuer())
                {
                    return false;
                }
            }
            resultat = demande.controle() ? controler(level, joueur, ville, batiment, demande.ancre(), demande.rotation(), demande.averti())
                         : executer(level, joueur, ville, batiment, demande.ancre(), demande.rotation(), demande.averti());
        }
        catch (final RuntimeException e)
        {
            // Avant l'étape 5 : rien n'a changé
            InterregneMod.LOGGER.error("Déplacement de {} en {} impossible à préparer", batiment.getBuildingDisplayName(), demande.batiment().toShortString(), e);
            refuser(joueur, demande, IMPOSSIBLE);
            return true;
        }
        if (!demande.controle())
        {
            libreA = Util.getMillis() + Math.min(REPIT_MAX_MS, Math.round(REPIT * resultat.total()));
        }
        DeplacementNetwork.repondre(joueur, switch (resultat.issue())
        {
            case ACCORD -> DeplacementReponsePayload.accord(demande, resultat.interieur());
            // Un contrôle qui demanderait seulement l'avertissement est un accord : le compte des blocs le dit
            case AVERTISSEMENT -> demande.controle() ? DeplacementReponsePayload.accord(demande, resultat.interieur())
                                    : DeplacementReponsePayload.avertissement(demande, resultat.interieur());
            case REFUS, SUR_PLACE -> DeplacementReponsePayload.refus(demande, resultat.raison(), resultat.genants());
        });
        return true;
    }

    /**
     * Le monde enregistré un peu à chaque tick avant le déplacement, comme le fait Minecraft tout seul : le déplacement, lui, doit
     * tout enregistrer d'un coup, et des centaines de chunks en retard gèleraient le serveur près d'une seconde.
     */
    public static final class Avance
    {
        private static final long PAR_TICK_NS = 10_000_000;
        /** Autour d'un joueur qui marche, il en part sans cesse. */
        private static final long DECHARGEMENT_MS = 3_000;
        private final long depuis = Util.getMillis();
        private final MinecraftServer server;
        private final Deque<Map.Entry<ResourceKey<Level>, ChunkPos>> restent = new ArrayDeque<>();
        /** Les fils d'écriture finissent après nous : le déplacement attendrait leur retard. */
        private final List<CompletableFuture<?>> fils = new ArrayList<>();
        private final Deque<ServerLevel> mondes = new ArrayDeque<>();

        public Avance(final MinecraftServer server)
        {
            this.server = server;
            server.getAllLevels().forEach(mondes::add);
            Barriere.modifies(server).forEach((dimension, chunks) -> chunks.forEach(c -> restent.add(Map.entry(dimension, c))));
        }

        /** @return vrai quand il ne reste rien ; un chunk modifié depuis attendra le déplacement */
        public boolean continuer()
        {
            final long debut = System.nanoTime();
            while (!restent.isEmpty())
            {
                if (System.nanoTime() - debut > PAR_TICK_NS)
                {
                    return false;
                }
                final var suivant = restent.poll();
                final ServerLevel level = server.getLevel(suivant.getKey());
                final LevelChunk chunk = level == null ? null : level.getChunkSource().getChunkNow(suivant.getValue().x, suivant.getValue().z);
                if (chunk != null)
                {
                    enregistrer(level, chunk);
                }
            }
            if (!mondes.isEmpty())
            {
                // Entités et données d'un monde par tick : elles ne se découpent pas
                final ServerLevel level = mondes.poll();
                final PersistentEntitySectionManager<Entity> entites = ObfuscationReflectionHelper.getPrivateValue(ServerLevel.class, level, "entityManager");
                entites.autoSave();
                level.getDataStorage().save();
                final EntityStorage disque = ObfuscationReflectionHelper.getPrivateValue(PersistentEntitySectionManager.class, entites, "permanentStorage");
                final SimpleRegionStorage fil = ObfuscationReflectionHelper.getPrivateValue(EntityStorage.class, disque, "simpleRegionStorage");
                fils.add(fil.synchronize(true));
                fils.add(((IOWorker) level.getChunkSource().chunkMap.chunkScanner()).synchronize(true));
                return false;
            }
            if (!fils.stream().allMatch(CompletableFuture::isDone))
            {
                return false;
            }
            if (Util.getMillis() - depuis > DECHARGEMENT_MS || dechargements() == 0)
            {
                return true;
            }
            // Ceux qui viennent de partir ont encore à s'écrire
            server.getAllLevels().forEach(l -> fils.add(((IOWorker) l.getChunkSource().chunkMap.chunkScanner()).synchronize(true)));
            return false;
        }

        /** Un chunk que plus personne ne regarde s'enregistre en partant, et tout enregistrer d'un coup les fait tous partir. */
        private int dechargements()
        {
            int n = 0;
            for (final ServerLevel level : server.getAllLevels())
            {
                final Map<?, ?> partent = ObfuscationReflectionHelper.getPrivateValue(ChunkMap.class, level.getChunkSource().chunkMap, "pendingUnloads");
                n += partent.size();
            }
            return n;
        }

        private static void enregistrer(final ServerLevel level, final LevelChunk chunk)
        {
            try
            {
                ObfuscationReflectionHelper.findMethod(ChunkMap.class, "save", ChunkAccess.class).invoke(level.getChunkSource().chunkMap, chunk);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException(e);
            }
        }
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
        if (rotation == Rotation.NONE && t.ancienneAncre().equals(t.nouvelleAncre()))
        {
            return new Preparation(famille, t, new DeplacementRegles.Verdict(DeplacementRegles.Issue.SUR_PLACE, Component.empty()), List.of());
        }
        final CaptureBatiment capture = CaptureBatiment.lire(level, famille, t);
        final Set<BlockPos> prises = capture.prises();
        final SousSol sousSol = SousSol.lire(level, famille, t, prises);
        final Set<BlockPos> partent = new HashSet<>(prises);
        partent.addAll(sousSol.prises());
        final List<BlockPos> occupees = capture.occupees(level);
        // Sans case occupée, les règles regardent encore toute l'emprise : le sol refait enterrerait ce qui est posé entre les murs
        final DeplacementRegles.Releve releve = new DeplacementRegles.Releve(BlocsDuJoueur.chercher(level, famille), occupees.isEmpty() ? null : occupees,
          sousSol.occupe(level, ville, famille, prises) ? Component.literal("Le sous-sol est occupé ici.") : null, partent::contains);
        return new Preparation(famille, t, DeplacementRegles.examiner(level, joueur, ville, famille, t, releve, averti), releve.interieur());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // L'exécution

    /** Le temps passé, étape par étape. */
    private static final class Chrono
    {
        final double[] durees = new double[ETAPES + 1];
        private long debut = System.nanoTime();

        void fin(final int etape)
        {
            final long maintenant = System.nanoTime();
            durees[etape] += (maintenant - debut) / 1e6;
            temoin.accept(etape);
            debut = System.nanoTime();
        }
    }

    /**
     * Déplace le bâtiment, en entier, dans le tick en cours. Les chunks doivent être chargés, entités comprises.
     *
     * @param joueur null pour un essai sans joueur (droits non regardés)
     * @param ancre  où doit arriver la hutte de {@code batiment}
     * @throws RuntimeException avant l'étape 5 : rien n'a changé. Après, l'appel ne revient pas, sauf dans les tests
     */
    public static Resultat executer(final ServerLevel level, @Nullable final ServerPlayer joueur, final IColony ville, final IBuilding batiment,
      final BlockPos ancre, final Rotation rotation, final boolean averti)
    {
        final Chrono chrono = new Chrono();
        final Preparation p = preparer(level, joueur, ville, batiment, ancre, rotation, averti);
        if (p.verdict().issue() != DeplacementRegles.Issue.ACCORD)
        {
            return p.resultat();
        }
        final Transformation t = p.t();
        final Colony colony = (Colony) ville;
        final MinecraftServer server = level.getServer();
        chrono.fin(1);

        fermerMenus(level, ville, t);
        chrono.fin(2);

        final Set<ChunkPos> chunks = chunks(List.of(t.emprise(), t.empriseArrivee()));
        completer(server, Map.of(level.dimension(), chunks));
        final List<String> echecs = barriere.franchir(server, new Barriere.Portee(true, Map.of(level.dimension(), chunks),
          p.famille().stream().map(b -> new Barriere.Batiment(level.dimension(), ville.getID(), b.getPosition(), null)).toList()));
        if (!echecs.isEmpty())
        {
            return new Resultat(DeplacementRegles.Issue.REFUS, Component.literal("La sauvegarde du monde a échoué. Rien n'a bougé."), p.interieur(), new double[ETAPES + 1]);
        }
        chrono.fin(3);

        // Démonter le moulin du Dépôt change déjà le monde : la suite va au bout, ou coupe net
        int etape = 4;
        try
        {
            final Scene scene = new Scene(level, colony, p.famille(), t);
            scene.capturer();
            chrono.fin(etape);
            etape = 5;
            scene.retirer();
            chrono.fin(etape);
            etape = 6;
            scene.poser();
            chrono.fin(etape);
            etape = 7;
            final int numero = DeplacementsData.get(server).prochain();
            scene.remapper();
            chrono.fin(etape);
            etape = 8;
            scene.occupants.placer(level);
            chrono.fin(etape);
            etape = 9;
            scene.compter();
            chrono.fin(etape);
            etape = 10;
            if (barriere != Barriere.SANS)
            {
                scene.enregistrer(numero);
            }
            chrono.fin(etape);
            etape = 11;
            montrer(scene);
            chrono.fin(etape);
        }
        catch (final Throwable e)
        {
            arret.couper("étape " + etape + ", " + batiment.getBuildingDisplayName() + " de " + t.ancienneAncre().toShortString() + " à " + t.nouvelleAncre().toShortString(), e);
            throw new IllegalStateException("déplacement coupé à l'étape " + etape, e);
        }
        final Resultat resultat = new Resultat(DeplacementRegles.Issue.ACCORD, Component.empty(), p.interieur(), chrono.durees);
        InterregneMod.LOGGER.info("Déplacement : {} de {} à {}, {}, {} ms ({})", batiment.getBuildingDisplayName(), t.ancienneAncre().toShortString(),
          t.nouvelleAncre().toShortString(), t.rotation().getSerializedName(), Math.round(resultat.total()), detail(resultat));
        return resultat;
    }

    /**
     * Accessories n'attache ses données à une entité qu'après sa première sauvegarde : un porte-armure qui n'en a pas encore eu
     * différerait du disque, et la barrière verrait un échec. Cette première fois a donc lieu avant.
     */
    private static void completer(final MinecraftServer server, final Map<ResourceKey<Level>, Set<ChunkPos>> chunks)
    {
        chunks.forEach((dimension, ceux) -> {
            for (final Entity e : server.getLevel(dimension).getAllEntities())
            {
                if (e.shouldBeSaved() && ceux.contains(e.chunkPosition()))
                {
                    e.save(new CompoundTag());
                }
            }
        });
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

    /** Ce qui se passe entre les deux barrières. */
    private static final class Scene
    {
        final ServerLevel level;
        final Colony colony;
        final List<IBuilding> famille;
        final Transformation t;

        CaptureBatiment capture;
        SousSol sousSol;
        Occupants occupants;
        RemappageColonie.Bilan bilan;
        /** Anciennes cases et leur arrivée, bâtiment et sous-sol. */
        final Map<BlockPos, BlockPos> cases = new HashMap<>();
        Map<CaptureBatiment.Objet, Long> contenu;
        Map<CaptureBatiment.Objet, Long> parTerre;
        Set<UUID> vivants;
        /** Tourné sur place, le bâtiment reprendrait d'elle-même les coins de sa hutte à peine reposée, et ils tourneraient deux fois. */
        final Map<IBuilding, Tuple<BlockPos, BlockPos>> coins = new HashMap<>();

        Scene(final ServerLevel level, final Colony colony, final List<IBuilding> famille, final Transformation t)
        {
            this.level = level;
            this.colony = colony;
            this.famille = famille;
            this.t = t;
        }

        void capturer()
        {
            CaptureBatiment.preparer(level, famille, t.emprise());
            famille.stream().filter(b -> !CaptureBatiment.seulBloc(b)).forEach(b -> coins.put(b, b.getCorners()));
            reveiller(level, t);
            capture = CaptureBatiment.lire(level, famille, t);
            sousSol = SousSol.lire(level, famille, t, capture.prises());
            occupants = Occupants.relever(level, t, sousSol);
            capture.prises().forEach(p -> cases.put(p, t.deplacer(p)));
            for (final BlockPos p : sousSol.prises())
            {
                final BlockPos vers = sousSol.versArrivee(p);
                if (vers != null)
                {
                    cases.putIfAbsent(p, vers);
                }
            }
            contenu = CaptureBatiment.compter(level, cases.keySet(), List.of());
            parTerre = CaptureBatiment.compter(level, List.of(), parTerre());
            vivants = vivants();
        }

        void retirer()
        {
            capture.retirer(level);
            sousSol.retirer(level);
            final Set<BlockPos> quittees = new HashSet<>(capture.prises());
            quittees.addAll(sousSol.prises());
            final SolAncien.Rendu rendu = SolAncien.rendre(level, quittees, capture.plateau());
            final List<String> defauts = SolAncien.controler(level, quittees, rendu);
            if (!defauts.isEmpty())
            {
                // Un sol mal raccordé ne perd rien : ce n'est pas une raison de couper le serveur
                InterregneMod.LOGGER.error("Déplacement : {} défauts de sol en {}, {}", defauts.size(), t.ancienneAncre().toShortString(),
                  defauts.subList(0, Math.min(8, defauts.size())));
            }
        }

        void poser()
        {
            SolAncien.preparerArrivee(level, colony, famille, t);
            sousSol.poser(level);
            capture.poser(level);
        }

        void remapper()
        {
            coins.forEach((b, c) -> b.setCorners(c.getA(), c.getB()));
            bilan = RemappageColonie.appliquer(colony, t);
            RemappageMod.appliquer(level, colony, t, bilan.huttes());
            DeplacementsData.get(level.getServer()).enregistrer(level, t, sousSol);
        }

        void compter()
        {
            final List<String> ecarts = new ArrayList<>(RemappageColonie.controler(colony, t, bilan));
            ecarts.addAll(CaptureBatiment.ecarts(contenu, CaptureBatiment.compter(level, cases.values(), List.of())));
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
            // Compté sans lui : son décor n'est pas au joueur, et ses ailes redeviennent une entité
            for (final IBuilding b : famille)
            {
                if (b instanceof BuildingDepotRegional depot)
                {
                    DepotDecor.refresh(level, depot);
                }
            }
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

        void enregistrer(final int numero) throws IOException
        {
            final MinecraftServer server = level.getServer();
            final Path monde = Barriere.monde(server);
            final Map<ResourceKey<Level>, Set<ChunkPos>> chunks = Barriere.modifies(server);
            chunks.computeIfAbsent(level.dimension(), k -> new LinkedHashSet<>()).addAll(occupants.chunks());
            chunks.get(level.dimension()).addAll(chunks(List.of(t.emprise(), t.empriseArrivee())));
            CopieDeSecours.poser(monde, CopieDeSecours.relever(monde, numero, level.dimension(), t, chunks, Barriere.fichiers(server)));

            completer(server, chunks);
            final Set<BlockPos> arrivees = bilan.huttes().stream().map(t::deplacer).collect(Collectors.toSet());
            final Barriere.Portee portee = new Barriere.Portee(false, chunks, bilan.huttes().stream()
              .map(h -> new Barriere.Batiment(level.dimension(), colony.getID(), t.deplacer(h), arrivees.contains(h) ? null : h)).toList());
            final List<String> echecs = CopieDeSecours.conclure(monde, () -> barriere.franchir(server, portee));
            if (!echecs.isEmpty())
            {
                throw new IOException("nouvel état pas enregistré : " + echecs.subList(0, Math.min(8, echecs.size())));
            }
        }
    }

    /** Le déplacement est fait et enregistré : ce qui échoue ici ne fait perdre qu'un effet. */
    private static void montrer(final Scene scene)
    {
        try
        {
            RemappageColonie.envoyerVues(scene.colony, scene.bilan.huttes());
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
        return !FILE.isEmpty() || !CONTROLES.isEmpty();
    }
}
