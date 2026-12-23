package fr.kodistan.interregne.terrain;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.util.ColonyUtils;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Terrain;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * L'outil de terraformation côté serveur (conception v2, 2.5) : la brosse en temps réel.
 * <ul>
 *   <li>Le client envoie les passes d'un geste tenu ({@link TerraPassePayload}), puis sa fin ({@link TerraFinPayload}).
 *   Chaque passe est revalidée (droit de poser, ville, dimension, portée, bornes), mise dans la file du joueur
 *   ({@value #FILE} passes, jamais jetées ; au-delà les passes immobiles sont fondues), complétée de centres
 *   intermédiaires si la souris a sauté, puis rejouée sur le monde par {@link Brosse} et écrite par {@link Terrassier}.</li>
 *   <li>Budget global par tick, à tour de rôle entre joueurs : {@value #LUS_PAR_TICK} colonnes lues,
 *   {@value #ECRITS_PAR_TICK} blocs écrits, arbres compris, et rien de nouveau après {@value #TEMPS_PAR_TICK} ns. Les plans
 *   des bâtiments (pour leur emprise) se lisent sur un autre fil.</li>
 *   <li>Tout ce qu'un geste écrit va dans son journal (clé {@code long}, palette, entité de bloc à part) : annuler et
 *   rétablir, revalidés, par colonne entière ; une colonne bâtie, intouchable, occupée ou changée depuis est gardée.
 *   {@value #PLAFOND_JOUEUR} positions par joueur, {@value #PLAFOND_SERVEUR} pour le serveur : au-delà, les plus vieux
 *   gestes tombent.</li>
 *   <li>{@link Faconnage} est écrit à chaque passe : un geste coupé laisse ses remblais marqués et la limite verticale
 *   ne se contourne pas en se déconnectant.</li>
 *   <li>Déconnexion, changement de dimension, arrêt : tout ce qui est commencé est fini d'un coup, puis l'historique est
 *   oublié.</li>
 * </ul>
 * Aucun message de discussion, aucun verrou par ville : deux membres peignent en même temps ; les colonnes d'un
 * terrassement en cours ({@link Terrassier#occupe}) leur sont intouchables.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Terraformation
{
    /** Distance horizontale au joueur au-delà de laquelle un centre de passe est refusé. */
    public static final int PORTEE = 200;

    /** Lus par l'ancien outil client jusqu'à sa réécriture (T8). */
    public static final String HORS_VILLE = "Hors de ta ville";
    public static final String RIEN = "Rien à modifier ici";

    public static final int FILE = 8;
    /** Garde-fou contre un client qui inonde : au-delà, même une passe qui bouge est ignorée. */
    private static final int FILE_MAX = 64;
    public static final int INTERPOLATION = 6;
    /** Un geste sans passe depuis ce nombre de ticks se ferme seul. */
    public static final int SANS_PASSE = 10;
    public static final int LUS_PAR_TICK = 400;
    public static final int ECRITS_PAR_TICK = 2000;
    /**
     * Au-delà de ce temps dans un tick, plus rien ne commence (passe, lot d'écriture, colonne d'annulation) : ce qui est
     * commencé finit, quelques ms au plus. Les plafonds en nombre ne suffisaient pas : une passe dont les colonnes sont déjà
     * connues ne lit presque rien, et rien ne bornait le nombre de passes jouées dans un tick (ticks de 16 à 18 ms mesurés à
     * deux joueurs).
     */
    public static final long TEMPS_PAR_TICK = 6_000_000L;
    /** Les écritures se font par lots de cette taille, l'échéance revue entre deux lots. */
    private static final int LOT_ECRITS = 256;
    public static final int PLAFOND_JOUEUR = 600_000;
    public static final int PLAFOND_SERVEUR = 3_000_000;

    /** Entrée de {@link Faconnage} absente avant le geste. */
    private static final int[] AUCUNE = new int[0];
    private static final long SOL = Long.MIN_VALUE;

    private static final Map<UUID, Session> SESSIONS = new LinkedHashMap<>();
    /** Boîtes des bâtiments déjà lues (voir {@link #boite}). */
    private static final Map<String, BoundingBox> BOITES = new HashMap<>();
    /** Plans du niveau max en lecture sur {@link #LECTEUR}, par pack et chemin. */
    private static final Map<String, Future<Blueprint>> PLANS_EN_LECTURE = new HashMap<>();
    /** Emprise d'un plan tourné relative à sa position, par pack, chemin et rotation (voir {@link #decalage}). */
    private static final Map<String, int[]> DECALAGES = new HashMap<>();
    /** Notre fil de lecture des plans : ni celui de Structurize (IOPool) ni celui de la génération, souvent occupés des secondes. */
    private static final ExecutorService LECTEUR = Executors.newSingleThreadExecutor(r -> {
        final Thread t = new Thread(r, "Interregne plans terraformation");
        t.setDaemon(true);
        return t;
    });
    private static final int BOITES_MAX = 2048;
    private static final BoundingBox PARTOUT = new BoundingBox(-30_000_000, -2048, -30_000_000, 30_000_000, 2048, 30_000_000);
    private static long sequence;
    private static long tick;
    private static int tour;
    private static int detteLus;
    private static long echeance;
    private static long tempsMax;
    /** Ce que le tick en cours a passé à chaque étape (ns), pour le journal d'un tick lent. */
    private static long tOuverture, tLecture, tBrosse, tEcriture, tHistoire;
    /** Colonnes que la brosse a lues elle-même pendant la passe (frange du talus), hors du carré lu dans le budget. */
    private static long tFrange;
    private static int nFrange;
    private static long dernierTickLent = -1_000;
    /** La cible de la conception (2.5) : l'outil n'ajoute pas plus de 15 ms à un tick ; au-delà, le détail va au journal. */
    public static final long CIBLE_TICK = 15_000_000L;
    private static long ticksLents;
    private static long tempsTotal;
    private static long ticksMesures;

    private Terraformation()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // État par joueur

    /** Une passe reçue, revalidée, en attente ; ou la fin d'un geste ({@code fin}). */
    private record Recue(int geste, boolean debut, boolean fin, int ville, Brosse.Mode mode, int sens, int diametre, int x, int z)
    {
    }

    private static final class Session
    {
        final ArrayDeque<Recue> file = new ArrayDeque<>();
        /** Dernier geste ouvert par le client, et s'il est déjà fini de son côté. */
        int gesteRecu = Integer.MIN_VALUE;
        boolean finRecue = true;
        int villeRecue;
        int dernierX, dernierZ;
        long derniereReception;
        @Nullable
        ServerPlayer joueur;
        @Nullable
        Geste geste;
        /** La passe dont les colonnes sont en train d'être lues. */
        @Nullable
        Recue enCours;
        int curseur;
        @Nullable
        Ecriture ecriture;
        @Nullable
        Operation op;
        /** Le plus récent en dernier. */
        final Deque<Histoire> annuler = new ArrayDeque<>();
        final Deque<Histoire> retablir = new ArrayDeque<>();
        boolean bloque;
        int gardees;
        TerraEtatPayload envoye = TerraEtatPayload.VIDE;

        boolean actif()
        {
            return !file.isEmpty() || geste != null || enCours != null || ecriture != null || op != null;
        }

        int positions()
        {
            int n = 0;
            for (final Histoire h : annuler)
            {
                n += h.taille();
            }
            for (final Histoire h : retablir)
            {
                n += h.taille();
            }
            return n;
        }

        TerraEtatPayload etat()
        {
            return new TerraEtatPayload(annuler.size(), retablir.size(), bloque, op != null, gardees);
        }
    }

    /** Un geste ouvert : la brosse, les règles calculées une fois, le journal de tout ce qu'il écrit. */
    private static final class Geste
    {
        final int id;
        final ServerLevel level;
        final IColony colony;
        final Brosse.Geste brosse;
        final List<IBuilding> batiments;
        final List<BoundingBox> boites = new ArrayList<>();
        /** Null tant que les boîtes des bâtiments ne sont pas toutes connues. */
        @Nullable
        SondeSol.Intouchable intouchable;
        final Journal journal = new Journal();
        final Long2ObjectOpenHashMap<int[]> faconnageAvant = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Sol.Colonne> cache = new Long2ObjectOpenHashMap<>();
        boolean premiere = true;

        Geste(final int id, final ServerLevel level, final IColony colony, final Brosse.Geste brosse)
        {
            this.id = id;
            this.level = level;
            this.colony = colony;
            this.brosse = brosse;
            this.batiments = List.copyOf(colony.getBuildingManager().getBuildings().values());
        }

        /**
         * Les boîtes des bâtiments, une fois par geste. Un plan pas encore lu l'est sur un autre fil : le geste attend
         * les ticks suivants sans rien jouer (une fois par plan et par serveur, quelques ticks).
         *
         * @return vrai quand la règle est prête
         */
        boolean preparer()
        {
            if (!boites(level, batiments, boites, false))
            {
                return false;
            }
            intouchable = intouchable(level, colony, boites);
            return true;
        }
    }

    /** Ce que la passe en cours écrit : les arbres d'abord, un par un, puis le sol. */
    private static final class Ecriture
    {
        final ArrayDeque<Terrassier.Abattage> arbres = new ArrayDeque<>();
        final Terrassier.Travail travail;

        Ecriture(final Geste g, final List<Sol.Cible> cibles)
        {
            final List<Sol.Cible> sol = new ArrayList<>(cibles.size());
            for (final Sol.Cible c : cibles)
            {
                if (c.abattage())
                {
                    final long pied = cle(c.x(), c.z());
                    arbres.add(new Terrassier.Abattage(g.level, List.of(c), (pos, avant, apres, entite) -> g.journal.ecrit(pos, avant, apres, entite, pied)));
                    sol.add(new Sol.Cible(c.x(), c.z(), c.sol(), c.cible(), c.nature(), false));
                }
                else
                {
                    sol.add(c);
                }
            }
            travail = new Terrassier.Travail(g.level, sol, Integer.MIN_VALUE, -1, null,
              (pos, avant, apres, entite) -> g.journal.ecrit(pos, avant, apres, entite, SOL));
        }

        /** @return les blocs écrits (ou colonnes calculées), au plus {@code max} */
        int pousser(final int max)
        {
            int n = 0;
            while (n < max && !arbres.isEmpty())
            {
                final Terrassier.Abattage a = arbres.peek();
                n += a.avancer(max - n);
                if (!a.fini())
                {
                    return n;
                }
                arbres.poll();
            }
            if (n < max)
            {
                n += travail.pousser(max - n);
            }
            return n;
        }

        boolean fini()
        {
            return arbres.isEmpty() && travail.fini();
        }

        void finir()
        {
            while (!fini())
            {
                pousser(Integer.MAX_VALUE);
            }
        }
    }

    /** Le journal d'un geste ouvert : pour chaque position, l'état d'avant le geste et le dernier posé. */
    private static final class Journal
    {
        final List<BlockState> palette = new ArrayList<>();
        final Object2IntOpenHashMap<BlockState> indices = new Object2IntOpenHashMap<>();
        final LongArrayList pos = new LongArrayList();
        final IntArrayList avant = new IntArrayList();
        final IntArrayList apres = new IntArrayList();
        final LongArrayList pieds = new LongArrayList();
        final Long2IntOpenHashMap index = new Long2IntOpenHashMap();
        final Long2ObjectOpenHashMap<CompoundTag> entites = new Long2ObjectOpenHashMap<>();

        Journal()
        {
            indices.defaultReturnValue(-1);
            index.defaultReturnValue(-1);
        }

        void ecrit(final BlockPos p, final BlockState av, final BlockState ap, @Nullable final CompoundTag entite, final long pied)
        {
            final long k = p.asLong();
            final int i = index.get(k);
            if (i >= 0)
            {
                apres.set(i, indice(ap));
                return;
            }
            index.put(k, pos.size());
            pos.add(k);
            avant.add(indice(av));
            apres.add(indice(ap));
            pieds.add(pied);
            if (entite != null)
            {
                entites.put(k, entite);
            }
        }

        private int indice(final BlockState s)
        {
            int i = indices.getInt(s);
            if (i < 0)
            {
                i = palette.size();
                palette.add(s);
                indices.put(s, i);
            }
            return i;
        }
    }

    /**
     * Un geste fini, tel qu'on le garde pour l'annuler ou le rétablir : tableaux primitifs, le sol d'abord
     * ({@code [0, nSol)}, groupé par la colonne de la position), puis les arbres (groupés par la colonne de leur pied).
     */
    private static final class Histoire
    {
        final long seq;
        final ServerLevel level;
        final int ville;
        final BlockState[] palette;
        final long[] pos;
        final int[] avant;
        final int[] apres;
        final int nSol;
        final long[] pieds;
        final Long2ObjectOpenHashMap<CompoundTag> entites;
        final Long2ObjectOpenHashMap<int[]> faconnageAvant;
        final Long2ObjectOpenHashMap<int[]> faconnageApres;

        Histoire(final ServerLevel level, final int ville, final BlockState[] palette, final long[] pos, final int[] avant, final int[] apres,
          final int nSol, final long[] pieds, final Long2ObjectOpenHashMap<CompoundTag> entites, final Long2ObjectOpenHashMap<int[]> faconnageAvant,
          final Long2ObjectOpenHashMap<int[]> faconnageApres)
        {
            this.seq = ++sequence;
            this.level = level;
            this.ville = ville;
            this.palette = palette;
            this.pos = pos;
            this.avant = avant;
            this.apres = apres;
            this.nSol = nSol;
            this.pieds = pieds;
            this.entites = entites;
            this.faconnageAvant = faconnageAvant;
            this.faconnageApres = faconnageApres;
        }

        int taille()
        {
            return pos.length;
        }

        long colonne(final int i)
        {
            return i < nSol ? colonneDe(pos[i]) : pieds[i - nSol];
        }

        /** Les entrées gardées, dans leur ordre, en une nouvelle histoire. */
        Histoire garder(final IntArrayList sol, final IntArrayList arbres)
        {
            final int n = sol.size() + arbres.size();
            final long[] p = new long[n];
            final int[] av = new int[n];
            final int[] ap = new int[n];
            final long[] pi = new long[arbres.size()];
            final Long2ObjectOpenHashMap<CompoundTag> e = new Long2ObjectOpenHashMap<>();
            final Long2ObjectOpenHashMap<int[]> fAv = new Long2ObjectOpenHashMap<>();
            final Long2ObjectOpenHashMap<int[]> fAp = new Long2ObjectOpenHashMap<>();
            int j = 0;
            for (final IntArrayList liste : List.of(sol, arbres))
            {
                for (int k = 0; k < liste.size(); k++)
                {
                    final int i = liste.getInt(k);
                    p[j] = pos[i];
                    av[j] = avant[i];
                    ap[j] = apres[i];
                    if (i >= nSol)
                    {
                        pi[j - sol.size()] = pieds[i - nSol];
                    }
                    final CompoundTag t = entites.get(pos[i]);
                    if (t != null)
                    {
                        e.put(pos[i], t);
                    }
                    final long c = colonne(i);
                    if (faconnageAvant.containsKey(c))
                    {
                        fAv.put(c, faconnageAvant.get(c));
                        fAp.put(c, faconnageApres.get(c));
                    }
                    j++;
                }
            }
            return new Histoire(level, ville, palette, p, av, ap, sol.size(), pi, e, fAv, fAp);
        }
    }

    /** Une annulation ou un rétablissement en cours, colonne par colonne. */
    private static final class Operation
    {
        final Histoire h;
        final boolean retablir;
        final IColony colony;
        final List<IBuilding> batiments;
        /** Null tant que les boîtes des bâtiments ne sont pas toutes connues (voir {@link Geste#preparer}). */
        @Nullable
        SondeSol.Intouchable intouchable;
        final Long2ObjectOpenHashMap<IntArrayList> sol = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<IntArrayList> arbres = new Long2ObjectOpenHashMap<>();
        final long[] colonnes;
        final IntArrayList gardeSol = new IntArrayList();
        final IntArrayList gardeArbres = new IntArrayList();
        /** Pieds des arbres dont la colonne est rendue : remis tous à la fin, pour que la lecture des colonnes ne les voie pas. */
        final LongArrayList pieds = new LongArrayList();
        int curseur;
        int gardees;

        Operation(final Histoire h, final boolean retablir, final IColony colony)
        {
            this.h = h;
            this.retablir = retablir;
            this.colony = colony;
            this.batiments = List.copyOf(colony.getBuildingManager().getBuildings().values());
            final LongArrayList ordre = new LongArrayList();
            for (int i = 0; i < h.taille(); i++)
            {
                final long c = h.colonne(i);
                if (i < h.nSol)
                {
                    IntArrayList l = sol.get(c);
                    if (l == null)
                    {
                        l = new IntArrayList();
                        sol.put(c, l);
                        ordre.add(c);
                    }
                    l.add(i);
                }
                else
                {
                    IntArrayList l = arbres.get(c);
                    if (l == null)
                    {
                        l = new IntArrayList();
                        arbres.put(c, l);
                    }
                    l.add(i);
                }
            }
            // Le pied d'un arbre dont la colonne n'a été écrite que par l'abattage (souche, peau) : sa colonne compte aussi
            for (final long c : arbres.keySet())
            {
                if (!sol.containsKey(c))
                {
                    sol.put(c, new IntArrayList());
                    ordre.add(c);
                }
            }
            colonnes = ordre.toLongArray();
        }

        boolean fini()
        {
            return curseur >= colonnes.length;
        }
    }

    /** Ce qu'il reste à lire et à écrire ce tick. */
    private static final class Budget
    {
        int lus;
        int ecrits;

        Budget(final int lus, final int ecrits)
        {
            this.lus = lus;
            this.ecrits = ecrits;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Réception

    public static void onPasse(final TerraPassePayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            recevoirPasse(player, payload);
        }
    }

    public static void onFin(final TerraFinPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            recevoirFin(player, payload);
        }
    }

    public static void onHistoire(final TerraHistoirePayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            recevoirHistoire(player, payload);
        }
    }

    /** Une passe : revalidée, mise en file, précédée de centres intermédiaires si la souris a sauté. Sinon ignorée. */
    public static void recevoirPasse(final ServerPlayer player, final TerraPassePayload p)
    {
        final Session s = session(player);
        if (s.op != null)
        {
            return;
        }
        if (!p.debut() && (s.finRecue || p.geste() != s.gesteRecu || p.ville() != s.villeRecue))
        {
            return;
        }
        if (!valide(player, p))
        {
            if (p.debut())
            {
                s.gesteRecu = p.geste();
                s.finRecue = true;
            }
            return;
        }
        final Brosse.Mode mode = p.lisser() ? Brosse.Mode.LISSER : Brosse.Mode.values()[p.mode()];
        final int sens = p.bouton() == 1 ? -1 : 1;
        final Recue r = new Recue(p.geste(), p.debut(), false, p.ville(), mode, sens, p.diametre(), p.x(), p.z());
        if (p.debut())
        {
            s.gesteRecu = p.geste();
            s.finRecue = false;
            s.villeRecue = p.ville();
        }
        else
        {
            final double dx = p.x() - s.dernierX;
            final double dz = p.z() - s.dernierZ;
            final double distance = Math.sqrt(dx * dx + dz * dz);
            final double pas = Math.max(1, p.diametre() / 2.0);
            if (distance > pas)
            {
                final int n = Math.min(INTERPOLATION, (int) Math.ceil(distance / pas) - 1);
                for (int i = 1; i <= n; i++)
                {
                    final double t = i / (double) (n + 1);
                    enfiler(s, new Recue(r.geste(), false, false, r.ville(), mode, sens, r.diametre(),
                      (int) Math.round(s.dernierX + dx * t), (int) Math.round(s.dernierZ + dz * t)));
                }
            }
        }
        s.dernierX = p.x();
        s.dernierZ = p.z();
        enfiler(s, r);
    }

    public static void recevoirFin(final ServerPlayer player, final TerraFinPayload p)
    {
        final Session s = session(player);
        if (s.finRecue || p.geste() != s.gesteRecu)
        {
            return;
        }
        s.finRecue = true;
        s.file.add(new Recue(p.geste(), false, true, s.villeRecue, Brosse.Mode.APLANIR, 1, 0, 0, 0));
    }

    /**
     * Annuler ou rétablir le dernier geste. Le geste en cours est d'abord fermé (ce qu'il écrivait est fini d'un coup).
     * Ignoré pendant une autre opération, sans droit, hors de la dimension du geste ou pour une autre ville.
     */
    public static void recevoirHistoire(final ServerPlayer player, final TerraHistoirePayload p)
    {
        final Session s = session(player);
        if (s.op != null)
        {
            return;
        }
        couper(s);
        final Deque<Histoire> pile = p.retablir() ? s.retablir : s.annuler;
        final Histoire h = pile.peekLast();
        if (h == null || h.ville != p.ville() || h.level != player.serverLevel())
        {
            envoyer(s);
            return;
        }
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(h.ville, h.level);
        if (colony == null || !colony.getPermissions().hasPermission(player, Action.PLACE_BLOCKS))
        {
            envoyer(s);
            return;
        }
        pile.removeLast();
        s.op = new Operation(h, p.retablir(), colony);
        s.gardees = 0;
        s.bloque = false;
        envoyer(s);
    }

    private static boolean valide(final ServerPlayer player, final TerraPassePayload p)
    {
        if (p.mode() < 0 || p.mode() >= Brosse.Mode.values().length || p.bouton() < 0 || p.bouton() > 1
              || p.diametre() < Config.TERRA_BROSSE_MIN.get() || p.diametre() > Config.TERRA_BROSSE_MAX.get())
        {
            return false;
        }
        final double dx = p.x() + 0.5 - player.getX();
        final double dz = p.z() + 0.5 - player.getZ();
        if (dx * dx + dz * dz > (double) PORTEE * PORTEE)
        {
            return false;
        }
        final ServerLevel level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(p.ville(), level);
        return colony != null && colony.getWorld() == level && colony.getPermissions().hasPermission(player, Action.PLACE_BLOCKS)
                 && colony.isCoordInColony(level, new BlockPos(p.x(), 0, p.z()));
    }

    private static void enfiler(final Session s, final Recue r)
    {
        s.derniereReception = tick;
        if (s.file.size() >= FILE)
        {
            final Recue derniere = s.file.peekLast();
            if (derniere != null && !derniere.fin() && derniere.geste() == r.geste() && derniere.x() == r.x() && derniere.z() == r.z()
                  && derniere.diametre() == r.diametre())
            {
                return;
            }
            if (s.file.size() >= FILE_MAX)
            {
                return;
            }
        }
        s.file.add(r);
    }

    private static Session session(final ServerPlayer player)
    {
        final Session s = SESSIONS.computeIfAbsent(player.getUUID(), u -> new Session());
        s.joueur = player;
        return s;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le tick

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        tick++;
        if (SESSIONS.isEmpty())
        {
            detteLus = 0;
            return;
        }
        final long t0 = System.nanoTime();
        final long gc0 = tempsGc();
        final List<Session> actives = new ArrayList<>();
        for (final Session s : SESSIONS.values())
        {
            if (s.actif())
            {
                actives.add(s);
            }
        }
        if (actives.isEmpty())
        {
            detteLus = 0;
            return;
        }
        tOuverture = tLecture = tBrosse = tEcriture = tHistoire = tFrange = 0;
        nFrange = 0;
        echeance = t0 + TEMPS_PAR_TICK;
        final Budget total = new Budget(LUS_PAR_TICK - detteLus, ECRITS_PAR_TICK);
        final int n = actives.size();
        final int debut = Math.floorMod(tour++, n);
        final int partLus = Math.max(0, total.lus) / n;
        final int partEcrits = total.ecrits / n;
        // Une part égale à chacun, puis le reste à tour de rôle
        for (int manche = 0; manche < 2; manche++)
        {
            for (int k = 0; k < n; k++)
            {
                final Session s = actives.get((debut + k) % n);
                final Budget part = manche == 0 ? new Budget(Math.min(partLus, total.lus), Math.min(partEcrits, total.ecrits))
                                                : new Budget(total.lus, total.ecrits);
                final int lus = part.lus;
                final int ecrits = part.ecrits;
                if (lus <= 0 && ecrits <= 0)
                {
                    continue;
                }
                avancer(s, part);
                total.lus -= lus - part.lus;
                total.ecrits -= ecrits - part.ecrits;
            }
        }
        detteLus = Math.max(0, -total.lus);
        final long dt = System.nanoTime() - t0;
        if (dt > CIBLE_TICK && tick - dernierTickLent >= 100)
        {
            dernierTickLent = tick;
            InterregneMod.LOGGER.info("[Terraformation] tick lent : {} ms (boîtes {}, lecture {}, brosse {} dont {} colonnes de frange lues en {}, écriture {}, historique {} ; ramasse-miettes {}) pour {} joueur(s)",
              ms(dt), ms(tOuverture), ms(tLecture), ms(tBrosse), nFrange, ms(tFrange), ms(tEcriture), ms(tHistoire), tempsGc() - gc0, n);
        }
        if (dt > CIBLE_TICK)
        {
            ticksLents++;
        }
        tempsMax = Math.max(tempsMax, dt);
        tempsTotal += dt;
        ticksMesures++;
    }

    /** Avance la session tant que la part le permet. */
    private static void avancer(final Session s, final Budget b)
    {
        while (true)
        {
            if (System.nanoTime() > echeance)
            {
                return;
            }
            if (s.op != null)
            {
                final long t = System.nanoTime();
                operer(s, b);
                tHistoire += System.nanoTime() - t;
                return;
            }
            if (s.ecriture != null)
            {
                if (b.ecrits <= 0)
                {
                    return;
                }
                final long t = System.nanoTime();
                b.ecrits -= s.ecriture.pousser(Math.min(b.ecrits, LOT_ECRITS));
                tEcriture += System.nanoTime() - t;
                if (!s.ecriture.fini())
                {
                    continue;
                }
                s.ecriture = null;
                continue;
            }
            if (s.geste != null && s.geste.intouchable == null)
            {
                final long t = System.nanoTime();
                final boolean pret = s.geste.preparer();
                tOuverture += System.nanoTime() - t;
                if (!pret)
                {
                    return;
                }
            }
            if (s.enCours != null)
            {
                if (!lirePasse(s, b))
                {
                    return;
                }
                continue;
            }
            final Recue r = s.file.poll();
            if (r == null)
            {
                if (s.geste != null && tick - s.derniereReception > SANS_PASSE)
                {
                    if (s.gesteRecu == s.geste.id)
                    {
                        s.finRecue = true;
                    }
                    fermer(s);
                }
                return;
            }
            if (r.fin())
            {
                if (s.geste != null && s.geste.id == r.geste())
                {
                    fermer(s);
                }
                continue;
            }
            if (r.debut())
            {
                if (s.geste != null)
                {
                    fermer(s);
                }
                ouvrir(s, r);
                if (s.geste == null)
                {
                    continue;
                }
            }
            else if (s.geste == null || s.geste.id != r.geste())
            {
                continue;
            }
            s.enCours = r;
            s.curseur = 0;
        }
    }

    private static void ouvrir(final Session s, final Recue r)
    {
        final ServerPlayer player = s.joueur;
        if (player == null)
        {
            return;
        }
        final ServerLevel level = player.serverLevel();
        final IColony colony = IColonyManager.getInstance().getColonyByWorld(r.ville(), level);
        if (colony == null)
        {
            return;
        }
        final Faconnage journal = Faconnage.get(level);
        final int ville = colony.getID();
        final Brosse.Geste brosse = new Brosse.Geste(r.mode(), r.sens(), Config.TERRA_BROSSE_LIMITE.get(), (x, z, sol) -> journal.origine(ville, x, z, sol));
        s.geste = new Geste(r.geste(), level, colony, brosse);
        s.bloque = false;
        s.gardees = 0;
    }

    /**
     * Lit les colonnes du carré de la passe (et d'un tour de plus) dans le budget, puis joue la passe.
     *
     * @return faux si le budget de lecture est épuisé avant la fin
     */
    private static boolean lirePasse(final Session s, final Budget b)
    {
        final Geste g = s.geste;
        final Recue r = s.enCours;
        if (g == null || r == null)
        {
            s.enCours = null;
            return true;
        }
        final int d = Brosse.diametre(r.diametre());
        final int demi = d / 2 + 1;
        final int cote = 2 * demi + 1;
        if (s.curseur == 0)
        {
            for (int cx = (r.x() - demi) >> 4; cx <= (r.x() + demi) >> 4; cx++)
            {
                for (int cz = (r.z() - demi) >> 4; cz <= (r.z() + demi) >> 4; cz++)
                {
                    g.level.getChunk(cx, cz);
                }
            }
        }
        final long t0 = System.nanoTime();
        while (s.curseur < cote * cote)
        {
            final int x = r.x() - demi + s.curseur % cote;
            final int z = r.z() - demi + s.curseur / cote;
            final long k = cle(x, z);
            if (!g.brosse.connue(x, z) && !g.cache.containsKey(k))
            {
                if (b.lus <= 0)
                {
                    tLecture += System.nanoTime() - t0;
                    return false;
                }
                g.cache.put(k, lire(g.level, x, z, g.intouchable));
                b.lus--;
            }
            s.curseur++;
        }
        final long t1 = System.nanoTime();
        tLecture += t1 - t0;
        final int[] lus = {0};
        final Brosse.Passe passe = g.brosse.passe((x, z) -> {
            final Sol.Colonne c = g.cache.remove(cle(x, z));
            if (c != null)
            {
                return c;
            }
            lus[0]++;
            final long t = System.nanoTime();
            final Sol.Colonne lue = lire(g.level, x, z, g.intouchable);
            tFrange += System.nanoTime() - t;
            return lue;
        }, r.x(), r.z(), d);
        nFrange += lus[0];
        g.cache.clear();
        tBrosse += System.nanoTime() - t1;
        b.lus -= lus[0];
        s.enCours = null;
        if (g.premiere)
        {
            g.premiere = false;
            Tutorial.onTerrassement(g.colony, s.joueur);
        }
        s.bloque = passe.bloquee();
        if (!passe.cibles().isEmpty())
        {
            noter(g, passe.cibles());
            s.ecriture = new Ecriture(g, passe.cibles());
        }
        envoyer(s);
        return true;
    }

    /** Le journal de façonnage, colonne par colonne, à chaque passe : l'entrée d'avant le geste est gardée pour l'annulation. */
    private static void noter(final Geste g, final List<Sol.Cible> cibles)
    {
        final Faconnage journal = Faconnage.get(g.level);
        final int ville = g.colony.getID();
        for (final Sol.Cible c : cibles)
        {
            final int[] e = journal.entree(ville, c.x(), c.z());
            g.faconnageAvant.putIfAbsent(cle(c.x(), c.z()), e == null ? AUCUNE : e);
            final int origine = e == null ? c.sol() : e[0];
            final boolean pose = e != null && e[1] <= e[2];
            if (c.cible() > c.sol())
            {
                journal.noter(ville, c.x(), c.z(), origine, pose ? Math.min(e[1], c.sol() + 1) : c.sol() + 1, pose ? Math.max(e[2], c.cible()) : c.cible());
            }
            else if (pose)
            {
                journal.noter(ville, c.x(), c.z(), origine, e[1], Math.min(e[2], c.cible()));
            }
            else
            {
                journal.noter(ville, c.x(), c.z(), origine, c.cible() + 1, c.cible());
            }
        }
    }

    /** Ferme le geste ouvert : empilé s'il a écrit quelque chose, la pile de rétablissement vidée. */
    private static void fermer(final Session s)
    {
        final Geste g = s.geste;
        if (g == null)
        {
            return;
        }
        if (s.ecriture != null)
        {
            s.ecriture.finir();
            s.ecriture = null;
        }
        s.enCours = null;
        s.geste = null;
        final Journal j = g.journal;
        if (j.pos.isEmpty())
        {
            envoyer(s);
            return;
        }
        final int n = j.pos.size();
        final long[] pos = new long[n];
        final int[] avant = new int[n];
        final int[] apres = new int[n];
        int nSol = 0;
        for (int i = 0; i < n; i++)
        {
            nSol += j.pieds.getLong(i) == SOL ? 1 : 0;
        }
        final long[] pieds = new long[n - nSol];
        int a = 0;
        int t = nSol;
        for (int i = 0; i < n; i++)
        {
            final boolean sol = j.pieds.getLong(i) == SOL;
            final int k = sol ? a++ : t++;
            pos[k] = j.pos.getLong(i);
            avant[k] = j.avant.getInt(i);
            apres[k] = j.apres.getInt(i);
            if (!sol)
            {
                pieds[k - nSol] = j.pieds.getLong(i);
            }
        }
        final Faconnage journal = Faconnage.get(g.level);
        final Long2ObjectOpenHashMap<int[]> faconnageApres = new Long2ObjectOpenHashMap<>();
        for (final long c : g.faconnageAvant.keySet())
        {
            final int[] e = journal.entree(g.colony.getID(), (int) (c >> 32), (int) c);
            faconnageApres.put(c, e == null ? AUCUNE : e);
        }
        s.annuler.addLast(new Histoire(g.level, g.colony.getID(), j.palette.toArray(new BlockState[0]), pos, avant, apres, nSol, pieds, j.entites,
          g.faconnageAvant, faconnageApres));
        s.retablir.clear();
        while (s.annuler.size() > Config.TERRA_BROSSE_ANNULATIONS.get())
        {
            s.annuler.removeFirst();
        }
        plafonner(s);
        envoyer(s);
    }

    /** Les plus vieux gestes tombent au-delà des plafonds : ceux du joueur d'abord, puis les plus vieux du serveur. */
    private static void plafonner(final Session s)
    {
        int joueur = s.positions();
        while (joueur > PLAFOND_JOUEUR && (!s.annuler.isEmpty() || !s.retablir.isEmpty()))
        {
            joueur -= (s.annuler.isEmpty() ? s.retablir.removeFirst() : s.annuler.removeFirst()).taille();
        }
        int serveur = 0;
        for (final Session o : SESSIONS.values())
        {
            serveur += o.positions();
        }
        while (serveur > PLAFOND_SERVEUR)
        {
            Session plusVieille = null;
            Deque<Histoire> pile = null;
            long seq = Long.MAX_VALUE;
            for (final Session o : SESSIONS.values())
            {
                for (final Deque<Histoire> d : List.of(o.annuler, o.retablir))
                {
                    final Histoire h = d.peekFirst();
                    if (h != null && h.seq < seq)
                    {
                        seq = h.seq;
                        plusVieille = o;
                        pile = d;
                    }
                }
            }
            if (pile == null)
            {
                break;
            }
            serveur -= pile.removeFirst().taille();
            if (plusVieille != s)
            {
                envoyer(plusVieille);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Annuler, rétablir

    /** Avance l'opération colonne par colonne ; une colonne est faite en entier, même si elle dépasse un peu la part. */
    private static void operer(final Session s, final Budget b)
    {
        final Operation op = s.op;
        if (op.intouchable == null && !preparer(op, false))
        {
            return;
        }
        while (!op.fini() && b.ecrits > 0 && b.lus > 0 && System.nanoTime() <= echeance)
        {
            final long c = op.colonnes[op.curseur++];
            b.lus--;
            b.ecrits -= colonne(op, c);
        }
        if (op.fini())
        {
            terminer(s);
        }
    }

    /** Les boîtes des bâtiments de l'opération ; {@code attendre} : bloquer jusqu'aux plans (fin de session). */
    private static boolean preparer(final Operation op, final boolean attendre)
    {
        final List<BoundingBox> boites = new ArrayList<>();
        if (!boites(op.h.level, op.batiments, boites, attendre))
        {
            return false;
        }
        op.intouchable = intouchable(op.h.level, op.colony, boites);
        return true;
    }

    private static void finirOperation(final Session s)
    {
        final Operation op = s.op;
        if (op.intouchable == null)
        {
            preparer(op, true);
        }
        while (!op.fini())
        {
            colonne(op, op.colonnes[op.curseur++]);
        }
        terminer(s);
    }

    private static void terminer(final Session s)
    {
        final Operation op = s.op;
        for (int k = 0; k < op.pieds.size(); k++)
        {
            final IntArrayList arbre = op.arbres.get(op.pieds.getLong(k));
            if (conforme(op, arbre))
            {
                ecrire(op, arbre);
                op.gardeArbres.addAll(arbre);
            }
        }
        s.op = null;
        s.gardees = op.gardees;
        final Histoire rendue = op.h.garder(op.gardeSol, op.gardeArbres);
        if (rendue.taille() > 0)
        {
            (op.retablir ? s.annuler : s.retablir).addLast(rendue);
            plafonner(s);
        }
        envoyer(s);
    }

    /**
     * Rend une colonne entière, ou la garde telle quelle : intouchable, bâtie, occupée, ou une seule de ses positions qui
     * ne vaut plus ce que le geste y avait laissé. Un arbre n'est remis que si sa colonne l'est et toutes ses cases libres.
     *
     * @return les blocs écrits
     */
    private static int colonne(final Operation op, final long c)
    {
        final Histoire h = op.h;
        final ServerLevel level = h.level;
        final int x = (int) (c >> 32);
        final int z = (int) c;
        final IntArrayList sol = op.sol.get(c);
        level.getChunk(x >> 4, z >> 4);
        final Sol.Colonne lue = lire(level, x, z, op.intouchable);
        if ((lue.drapeaux() & (Sol.BATI | Sol.INTOUCHABLE | Sol.INCONNU)) != 0 || !conforme(op, sol))
        {
            op.gardees++;
            return 0;
        }
        final int ecrits = ecrire(op, sol);
        op.gardeSol.addAll(sol);
        if (op.arbres.containsKey(c))
        {
            op.pieds.add(c);
        }
        final int[] f = op.retablir ? h.faconnageApres.get(c) : h.faconnageAvant.get(c);
        if (f != null)
        {
            final Faconnage journal = Faconnage.get(level);
            if (f.length == 0)
            {
                journal.effacer(h.ville, x, z);
            }
            else
            {
                journal.noter(h.ville, x, z, f[0], f[1], f[2]);
            }
        }
        int bas = Integer.MAX_VALUE;
        for (int k = 0; k < sol.size(); k++)
        {
            bas = Math.min(bas, BlockPos.getY(h.pos[sol.getInt(k)]));
        }
        final int nouveau = Terrain.probe(level, x, z).ground();
        // Tout ce qui vit entre le plus bas bloc rendu et le nouveau sol remonte dessus
        Terrassier.relever(level, new Sol.Cible(x, z, Math.min(bas, nouveau), nouveau, Sol.Nature.TALUS, false));
        return ecrits;
    }

    private static boolean conforme(final Operation op, final IntArrayList entrees)
    {
        final Histoire h = op.h;
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < entrees.size(); k++)
        {
            final int i = entrees.getInt(k);
            p.set(h.pos[i]);
            if (h.level.getBlockState(p) != h.palette[op.retablir ? h.avant[i] : h.apres[i]])
            {
                return false;
            }
        }
        return true;
    }

    /** Annuler : de la dernière écriture à la première ; rétablir : dans l'ordre. */
    private static int ecrire(final Operation op, final IntArrayList entrees)
    {
        final Histoire h = op.h;
        final ServerLevel level = h.level;
        int n = 0;
        for (int k = 0; k < entrees.size(); k++)
        {
            final int i = entrees.getInt(op.retablir ? k : entrees.size() - 1 - k);
            final BlockPos p = BlockPos.of(h.pos[i]);
            final BlockState etat = h.palette[op.retablir ? h.apres[i] : h.avant[i]];
            final BlockState la = level.getBlockState(p);
            if (la == etat)
            {
                continue;
            }
            if (la.hasBlockEntity())
            {
                level.removeBlockEntity(p);
            }
            level.setBlock(p, etat, Terrassier.DRAPEAUX);
            n++;
            final CompoundTag entite = op.retablir ? null : h.entites.get(h.pos[i]);
            if (entite != null)
            {
                final BlockEntity be = level.getBlockEntity(p);
                if (be != null)
                {
                    be.loadWithComponents(entite, level.registryAccess());
                    be.setChanged();
                }
            }
        }
        return n;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Fin de session

    /** Ferme le geste en cours d'un coup : file jetée, écriture finie, geste empilé. */
    private static void couper(final Session s)
    {
        s.file.clear();
        s.enCours = null;
        s.finRecue = true;
        if (s.ecriture != null)
        {
            s.ecriture.finir();
            s.ecriture = null;
        }
        if (s.geste != null)
        {
            fermer(s);
        }
    }

    /** Tout ce qui est commencé est fini d'un coup, puis l'historique est oublié. */
    private static void clore(final Session s)
    {
        couper(s);
        if (s.op != null)
        {
            finirOperation(s);
        }
        s.annuler.clear();
        s.retablir.clear();
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        final Session s = SESSIONS.remove(event.getEntity().getUUID());
        if (s != null)
        {
            s.joueur = null;
            clore(s);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        final Session s = SESSIONS.get(event.getEntity().getUUID());
        if (s != null)
        {
            clore(s);
            envoyer(s);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final Session s : SESSIONS.values())
        {
            s.joueur = null;
            clore(s);
        }
        SESSIONS.clear();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Outils

    /** Intouchable : hors de la ville, dans l'emprise (+ 1) d'un bâtiment de la ville au niveau max, ou dans un terrassement en cours. */
    private static SondeSol.Intouchable intouchable(final ServerLevel level, final IColony colony, final List<BoundingBox> boites)
    {
        final SondeSol.Intouchable regle = RegleSol.intouchable(pos -> colony.isCoordInColony(level, pos), boites);
        return (x, z) -> regle.test(x, z) || Terrassier.occupe(level, x, z);
    }

    /**
     * Les boîtes de ces bâtiments, dans leur ordre, dans {@code boites} : vrai quand elles sont toutes connues. Les plans
     * manquants sont tous demandés d'un coup à {@link #LECTEUR}.
     */
    private static boolean boites(final ServerLevel level, final List<IBuilding> batiments, final List<BoundingBox> boites, final boolean attendre)
    {
        boites.clear();
        boolean pretes = true;
        for (final IBuilding b : batiments)
        {
            final BoundingBox boite = boite(level, b, attendre);
            if (boite == null)
            {
                pretes = false;
            }
            else
            {
                boites.add(boite);
            }
        }
        if (!pretes)
        {
            boites.clear();
        }
        return pretes;
    }

    /**
     * La boîte d'un bâtiment au niveau max (+ ce qu'il occupe déjà), gardée tant que le bâtiment ne change ni de plan, ni
     * de niveau, ni de place. Le plan du niveau max se lit sur un autre fil : le lire sur celui du serveur prenait 50 à 100 ms
     * d'un tick (mesuré par le GameTest du pinceau tenu).
     *
     * @param attendre faux : rendre null tant que le plan se lit
     */
    @Nullable
    private static BoundingBox boite(final ServerLevel level, final IBuilding b, final boolean attendre)
    {
        final String cle = level.dimension().location() + "|" + b.getPosition().asLong() + "|" + b.getStructurePack() + "|" + b.getBlueprintPath() + "|"
                             + b.getBuildingLevel() + "|" + b.getMaxBuildingLevel() + "|" + b.getRotationMirror() + "|" + b.getCorners().getA() + "|"
                             + b.getCorners().getB();
        BoundingBox boite = BOITES.get(cle);
        if (boite != null)
        {
            return boite;
        }
        final BoundingBox actuelle = BoundingBox.fromCorners(b.getCorners().getA(), b.getCorners().getB());
        final String plus = b.getBuildingLevel() >= b.getMaxBuildingLevel() ? null : PlacementOverlap.cheminNiveau(b.getBlueprintPath(), b.getMaxBuildingLevel());
        if (plus == null)
        {
            boite = actuelle;
        }
        else
        {
            final int[] d = decalage(level, b.getStructurePack(), plus, b.getRotationMirror(), attendre);
            if (d == null)
            {
                return null;
            }
            final BlockPos p = b.getPosition();
            boite = d.length == 0 ? actuelle : new BoundingBox(Math.min(actuelle.minX(), p.getX() + d[0]), Math.min(actuelle.minY(), p.getY() + d[1]),
              Math.min(actuelle.minZ(), p.getZ() + d[2]), Math.max(actuelle.maxX(), p.getX() + d[3]), Math.max(actuelle.maxY(), p.getY() + d[4]),
              Math.max(actuelle.maxZ(), p.getZ() + d[5]));
        }
        if (BOITES.size() >= BOITES_MAX)
        {
            BOITES.clear();
        }
        BOITES.put(cle, boite);
        return boite;
    }

    /**
     * L'emprise d'un plan tourné, relative à la position du bâtiment ({@code min x, y, z, max x, y, z}), comme
     * {@code ColonyUtils.calculateCorners} la donne : une fois par plan et rotation pour tout le serveur. Le plan est lu sur
     * notre propre fil (le lire ici prenait 50 à 100 ms d'un tick) ; seule la rotation (quelques ms) se fait ici.
     *
     * @return null tant que le plan se lit ; un tableau vide pour un plan illisible
     */
    @Nullable
    private static int[] decalage(final ServerLevel level, final String pack, final String chemin, final RotationMirror rotation, final boolean attendre)
    {
        final String cle = pack + "|" + chemin + "|" + rotation;
        final int[] connu = DECALAGES.get(cle);
        if (connu != null)
        {
            return connu;
        }
        final String clePlan = pack + "|" + chemin;
        Future<Blueprint> lecture = PLANS_EN_LECTURE.get(clePlan);
        if (lecture == null)
        {
            final var acces = level.registryAccess();
            lecture = LECTEUR.submit(() -> StructurePacks.getBlueprint(pack, chemin, true, acces));
            PLANS_EN_LECTURE.put(clePlan, lecture);
        }
        if (!attendre && !lecture.isDone())
        {
            return null;
        }
        PLANS_EN_LECTURE.remove(clePlan);
        Blueprint plan = null;
        try
        {
            plan = lecture.get();
        }
        catch (final InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
        catch (final ExecutionException | RuntimeException e)
        {
            plan = null;
        }
        int[] d = new int[0];
        if (plan != null)
        {
            final Tuple<BlockPos, BlockPos> coins = ColonyUtils.calculateCorners(BlockPos.ZERO, level, plan, rotation);
            final BoundingBox r = BoundingBox.fromCorners(coins.getA(), coins.getB());
            d = new int[] {r.minX(), r.minY(), r.minZ(), r.maxX(), r.maxY(), r.maxZ()};
        }
        if (DECALAGES.size() >= BOITES_MAX)
        {
            DECALAGES.clear();
        }
        DECALAGES.put(cle, d);
        return d;
    }

    private static Sol.Colonne lire(final ServerLevel level, final int x, final int z, final SondeSol.Intouchable intouchable)
    {
        return SondeSol.lire(level, x, z, x, z, intouchable, null).en(x, z);
    }

    private static void envoyer(final Session s)
    {
        final TerraEtatPayload etat = s.etat();
        if (s.joueur != null && (etat.bloque() || !etat.equals(s.envoye)))
        {
            PacketDistributor.sendToPlayer(s.joueur, etat);
        }
        s.envoye = etat;
    }

    private static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private static String ms(final long ns)
    {
        return String.format(java.util.Locale.ROOT, "%.1f", ns / 1e6);
    }

    /** Temps passé (ms) par la JVM à ramasser les miettes depuis son démarrage. */
    private static long tempsGc()
    {
        long t = 0;
        for (final java.lang.management.GarbageCollectorMXBean gc : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans())
        {
            t += Math.max(0, gc.getCollectionTime());
        }
        return t;
    }

    private static long colonneDe(final long pos)
    {
        return cle(BlockPos.getX(pos), BlockPos.getZ(pos));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pour les tests et les mesures

    /** Le dernier état calculé pour ce joueur. */
    public static TerraEtatPayload etat(final ServerPlayer player)
    {
        final Session s = SESSIONS.get(player.getUUID());
        return s == null ? TerraEtatPayload.VIDE : s.etat();
    }

    /** Vrai quand les boîtes de tous les bâtiments de la ville sont connues (sinon leurs plans sont demandés). */
    public static boolean plansPrets(final ServerLevel level, final IColony colony)
    {
        return boites(level, List.copyOf(colony.getBuildingManager().getBuildings().values()), new ArrayList<>(), false);
    }

    /** Vrai tant que ce joueur a une passe en file, un geste ouvert, une écriture ou une opération en cours. */
    public static boolean actif(final ServerPlayer player)
    {
        final Session s = SESSIONS.get(player.getUUID());
        return s != null && s.actif();
    }

    /** Positions gardées dans l'historique de ce joueur. */
    public static int positions(final ServerPlayer player)
    {
        final Session s = SESSIONS.get(player.getUUID());
        return s == null ? 0 : s.positions();
    }

    /**
     * Depuis la dernière remise à zéro : temps maximal (ns) pris par l'outil en un tick, temps moyen d'un tick actif, ticks
     * actifs, et ceux au-delà de {@link #CIBLE_TICK}.
     */
    public static long[] mesure()
    {
        return new long[] {tempsMax, ticksMesures == 0 ? 0 : tempsTotal / ticksMesures, ticksMesures, ticksLents};
    }

    /** Oublie les boîtes et les plans connus : le prochain geste repart de plans à lire, comme au démarrage du serveur. */
    public static void oublierPlans()
    {
        BOITES.clear();
        DECALAGES.clear();
    }

    public static void remettreMesure()
    {
        ticksLents = 0;
        tempsMax = 0;
        tempsTotal = 0;
        ticksMesures = 0;
    }
}
