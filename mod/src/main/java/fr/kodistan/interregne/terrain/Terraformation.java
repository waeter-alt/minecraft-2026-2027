package fr.kodistan.interregne.terrain;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.colony.permissions.Action;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteGarde;
import fr.kodistan.interregne.colony.ConstructionManager;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.tutorial.Tutorial;
import fr.kodistan.interregne.walls.Terrain;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'outil de terraformation côté serveur (conception v2, 2.5) : la brosse en temps réel.
 * <ul>
 *   <li>Le client envoie les passes d'un geste tenu ({@link TerraPassePayload}), puis sa fin ({@link TerraFinPayload}).
 *   Chaque passe est revalidée (droit de poser, ville, dimension, portée, bornes), mise dans la file du joueur
 *   ({@value #FILE} passes, jamais jetées ; au-delà les passes immobiles sont fondues), complétée de centres
 *   intermédiaires si la souris a sauté, puis rejouée sur le monde par {@link Brosse} et écrite par {@link Terrassier}.</li>
 *   <li>Budget global par tick, à tour de rôle entre joueurs : {@value #LUS_PAR_TICK} colonnes lues,
 *   {@value #ECRITS_PAR_TICK} blocs écrits, arbres compris, et rien de nouveau après {@value #TEMPS_PAR_TICK} ns.</li>
 *   <li>L'interdit, et sa raison, vient de {@link RegleBrosse}, la même classe que l'aperçu du client.</li>
 *   <li>Tout ce qu'un geste écrit va dans son journal (clé {@code long}, palette, entité de bloc à part) : annuler et
 *   rétablir, revalidés, par colonne entière ; une colonne bâtie, intouchable, occupée ou changée depuis est gardée.
 *   {@value #PLAFOND_JOUEUR} positions par joueur, {@value #PLAFOND_SERVEUR} pour le serveur : au-delà, les plus vieux
 *   gestes tombent.</li>
 *   <li>{@link Faconnage} est écrit à chaque passe : un geste coupé laisse ses remblais marqués.</li>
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
    private static final int LOT_ECRITS = 64;
    /** Ce que coûte une colonne de pierre remise en herbe, en blocs écrits : le voisinage lu compris. */
    private static final int DALLE = 32;
    public static final int PLAFOND_JOUEUR = 600_000;
    public static final int PLAFOND_SERVEUR = 3_000_000;

    /** Entrée de {@link Faconnage} absente avant le geste. */
    private static final int[] AUCUNE = new int[0];
    private static final long SOL = Long.MIN_VALUE;

    private static final Map<UUID, Session> SESSIONS = new LinkedHashMap<>();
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
    private record Recue(int geste, boolean debut, boolean fin, int ville, Brosse.Mode mode, int diametre, int x, int z)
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
        /** Annulations et rétablissements reçus pendant {@link #op}. */
        final Deque<TerraHistoirePayload> demandes = new ArrayDeque<>();
        /** Le plus récent en dernier. */
        final Deque<Histoire> annuler = new ArrayDeque<>();
        final Deque<Histoire> retablir = new ArrayDeque<>();
        boolean bloque;
        Brosse.Raison raison = Brosse.Raison.AUCUNE;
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
            return new TerraEtatPayload(annuler.size(), retablir.size(), bloque, op != null, gardees, bloque ? raison.ordinal() : 0);
        }
    }

    /** Un geste ouvert : la brosse, les règles calculées une fois, le journal de tout ce qu'il écrit. */
    private static final class Geste
    {
        final int id;
        final ServerLevel level;
        final IColony colony;
        final Brosse.Geste brosse;
        final Regle regle;
        final Journal journal = new Journal();
        final Long2ObjectOpenHashMap<int[]> faconnageAvant = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Sol.Colonne> cache = new Long2ObjectOpenHashMap<>();
        /** Colonnes dont la peau est faite, par une passe ou par {@link #dalles}. */
        final LongOpenHashSet verdies = new LongOpenHashSet();
        boolean premiere = true;

        Geste(final int id, final ServerLevel level, final IColony colony, final Brosse.Geste brosse, final Regle regle)
        {
            this.id = id;
            this.level = level;
            this.colony = colony;
            this.brosse = brosse;
            this.regle = regle;
        }
    }

    /** Ce que la passe en cours écrit : les arbres d'abord, un par un, puis le sol. */
    private static final class Ecriture
    {
        final ArrayDeque<Terrassier.Abattage> arbres = new ArrayDeque<>();
        final Terrassier.Travail travail;
        /** Colonnes déjà à la bonne hauteur, dont la pierre nue redevient de l'herbe si le lieu est en herbe. */
        final ArrayDeque<BlockPos> dalles;
        private final Terrassier.Verdure verdure;

        Ecriture(final Geste g, final List<Sol.Cible> cibles, final ArrayDeque<BlockPos> dalles)
        {
            this.dalles = dalles;
            verdure = new Terrassier.Verdure(g.level, (pos, avant, apres, entite) -> g.journal.ecrit(pos, avant, apres, entite, SOL));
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
                // Un arbre se cherche avant d'écrire un bloc : six à la suite tenaient dans un lot et coûtaient 17 ms
                if (System.nanoTime() > echeance)
                {
                    return n;
                }
            }
            if (n < max)
            {
                n += travail.pousser(max - n);
            }
            while (n < max && travail.fini() && !dalles.isEmpty())
            {
                final BlockPos p = dalles.poll();
                n += verdure.poser(p.getX(), p.getY(), p.getZ()) ? DALLE : 1;
            }
            return n;
        }

        boolean fini()
        {
            return arbres.isEmpty() && travail.fini() && dalles.isEmpty();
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
        /** Les positions (rang dans {@link #pos}) écrites par un arbre abattu, et le pied de cet arbre. */
        final IntArrayList rangsArbres = new IntArrayList();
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
            if (pied != SOL)
            {
                rangsArbres.add(pos.size() - 1);
                pieds.add(pied);
            }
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
        final Regle regle;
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
            this.regle = new Regle(h.level, colony);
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
        final Recue r = new Recue(p.geste(), p.debut(), false, p.ville(), mode, p.diametre(), p.x(), p.z());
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
                    enfiler(s, new Recue(r.geste(), false, false, r.ville(), mode, r.diametre(),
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
        s.file.add(new Recue(p.geste(), false, true, s.villeRecue, Brosse.Mode.APLANIR, 0, 0, 0));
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
            // Des clics plus rapides que l'annulation : chacun compte
            if (s.demandes.size() < Config.TERRA_BROSSE_ANNULATIONS.get())
            {
                s.demandes.add(p);
            }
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
        if (p.mode() < 0 || p.mode() >= Brosse.Mode.values().length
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

    /**
     * Un geste à blanc près du point d'apparition, avant que quiconque soit connecté : il lit le monde et n'y écrit rien. Le
     * premier geste après un démarrage chargeait lui-même toutes les classes de l'outil et gelait le serveur pour tout le
     * monde : trois ticks de 30 à 170 ms (ouverture, première passe, premier arbre).
     */
    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        final long t0 = System.nanoTime();
        try
        {
            echauffer(event.getServer().overworld());
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.warn("[Terraformation] échauffement interrompu", e);
        }
        InterregneMod.LOGGER.info("[Terraformation] échauffement : {} ms", ms(System.nanoTime() - t0));
    }

    private static void echauffer(final ServerLevel level)
    {
        final BlockPos o = level.getSharedSpawnPos();
        final Regle regle = new Regle(level, 0, List.of());
        tempsGc();
        Faconnage.get(level);
        for (final Brosse.Mode mode : Brosse.Mode.values())
        {
            final Geste g = new Geste(0, level, null, new Brosse.Geste(mode), regle);
            for (int i = 0; i < 16; i++)
            {
                // Des bosses : sur du plat, la brosse n'aurait rien à faire
                final Brosse.Passe passe = g.brosse.passe(Brosse.Lecture.pres((x, z) -> {
                    final int sol = regle.lire(x, z).sol() + Math.floorMod(x, 4) + Math.floorMod(z, 4);
                    return new Sol.Colonne(sol, sol, 0);
                }, regle.batiments), o.getX() + i, o.getZ(), 21);
                new Ecriture(g, List.of(), dalles(g, passe, o.getX() + i, o.getZ(), 21)).travail.avancer(1);
                for (final Sol.Cible c : passe.cibles())
                {
                    if (level.hasChunk(c.x() >> 4, c.z() >> 4))
                    {
                        Terrassier.blocs(level, c).forEach(b -> g.journal.ecrit(b.pos(), b.state(), b.state(), null, SOL));
                    }
                }
            }
        }
        new Terrassier.Abattage(level, List.of(new Sol.Cible(o.getX(), o.getZ(), level.getMaxBuildHeight() - 2, level.getMaxBuildHeight() - 2, Sol.Nature.TALUS, true)), null).avancer(1);
        Foret.echauffer(level, o.atY(level.getMaxBuildHeight() - 2));
    }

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
            if (s.enCours != null)
            {
                if (!lirePasse(s, b))
                {
                    return;
                }
                continue;
            }
            if (s.file.peek() != null && !plansLus(s, s.file.peek()))
            {
                return;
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

    /** Faux tant que les plans des bâtiments de la ville, qu'un geste qui s'ouvre consulte, se lisent hors du tick. */
    private static boolean plansLus(final Session s, final Recue r)
    {
        final IColony colony = r.debut() && s.joueur != null ? IColonyManager.getInstance().getColonyByWorld(r.ville(), s.joueur.serverLevel()) : null;
        return colony == null || PlacementOverlap.plateauxLus(colony.getWorld(), colony.getBuildingManager().getBuildings().values());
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
        s.geste = new Geste(r.geste(), level, colony, new Brosse.Geste(r.mode()), new Regle(level, colony));
        s.bloque = false;
        s.gardees = 0;
    }

    /**
     * Lit les colonnes du carré de la passe et de son bord fondu dans le budget, puis joue la passe.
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
        final int demi = d / 2 + Brosse.debord();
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
                if (b.lus <= 0 || System.nanoTime() > echeance)
                {
                    tLecture += System.nanoTime() - t0;
                    return false;
                }
                g.cache.put(k, g.regle.lire(x, z));
                b.lus--;
            }
            s.curseur++;
        }
        final long t1 = System.nanoTime();
        tLecture += t1 - t0;
        if (t1 > echeance)
        {
            return false;
        }
        final int[] lus = {0};
        final Brosse.Passe passe = g.brosse.passe(Brosse.Lecture.pres((x, z) -> {
            final Sol.Colonne c = g.cache.remove(cle(x, z));
            if (c != null)
            {
                return c;
            }
            lus[0]++;
            final long t = System.nanoTime();
            final Sol.Colonne lue = g.regle.lire(x, z);
            tFrange += System.nanoTime() - t;
            return lue;
        }, g.regle.batiments), r.x(), r.z(), d);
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
        s.raison = passe.raison();
        final ArrayDeque<BlockPos> dalles = dalles(g, passe, r.x(), r.z(), d);
        if (!passe.cibles().isEmpty() || !dalles.isEmpty())
        {
            noter(g, passe.cibles());
            s.ecriture = new Ecriture(g, passe.cibles(), dalles);
        }
        envoyer(s);
        return true;
    }

    /** Sous le pinceau, les colonnes que la passe laisse à leur hauteur. Une fois par geste chacune. */
    private static ArrayDeque<BlockPos> dalles(final Geste g, final Brosse.Passe passe, final int cx, final int cz, final int d)
    {
        final ArrayDeque<BlockPos> dalles = new ArrayDeque<>();
        passe.cibles().forEach(c -> g.verdies.add(cle(c.x(), c.z())));
        passe.interdites().forEach(p -> g.verdies.add(cle(p.x(), p.z())));
        for (int z = cz - d / 2; z <= cz + d / 2; z++)
        {
            for (int x = cx - d / 2; x <= cx + d / 2; x++)
            {
                if (Brosse.poids(cx, cz, x, z, d) > 0 && g.brosse.connue(x, z) && g.verdies.add(cle(x, z)))
                {
                    dalles.add(new BlockPos(x, g.brosse.sol(x, z, 0), z));
                }
            }
        }
        return dalles;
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
        // Le sol d'abord, les arbres à la fin. Par blocs entiers : un geste de 30 s laisse 270 000 positions, qu'une boucle
        // pas encore compilée mettait 30 ms à copier, un gel à la première fin de geste.
        final int nArbres = j.rangsArbres.size();
        final int nSol = n - nArbres;
        int lu = 0;
        for (int t = 0; t <= nArbres; t++)
        {
            final int rang = t < nArbres ? j.rangsArbres.getInt(t) : n;
            j.pos.getElements(lu, pos, lu - t, rang - lu);
            j.avant.getElements(lu, avant, lu - t, rang - lu);
            j.apres.getElements(lu, apres, lu - t, rang - lu);
            if (t < nArbres)
            {
                pos[nSol + t] = j.pos.getLong(rang);
                avant[nSol + t] = j.avant.getInt(rang);
                apres[nSol + t] = j.apres.getInt(rang);
            }
            lu = rang + 1;
        }
        final long[] pieds = j.pieds.toLongArray();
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

    private static void finirOperation(final Session s)
    {
        final Operation op = s.op;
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
        final TerraHistoirePayload suite = s.demandes.poll();
        if (suite != null && s.joueur != null)
        {
            recevoirHistoire(s.joueur, suite);
        }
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
        final Sol.Colonne lue = op.regle.lire(x, z);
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

    /**
     * Ce que le geste a laissé, à ce que la nature en a fait près : l'herbe qui gagne ou meurt, une feuille qui recalcule sa
     * distance ou tombe, une plante qui pousse, la neige, l'eau qui coule. Une égalité stricte gardait ces colonnes et
     * accusait le joueur d'avoir construit dessus (contre-visite 2 du 24/12).
     */
    private static boolean memeMatiere(final BlockState la, final BlockState attendu)
    {
        return la.is(attendu.getBlock()) || la.is(BlockTags.DIRT) && attendu.is(BlockTags.DIRT) || leger(la) && leger(attendu);
    }

    private static boolean leger(final BlockState s)
    {
        return s.isAir() || !s.getFluidState().isEmpty() || !s.is(BlockTags.LOGS) && Terrain.clearable(s, () -> false);
    }

    private static boolean conforme(final Operation op, final IntArrayList entrees)
    {
        final Histoire h = op.h;
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < entrees.size(); k++)
        {
            final int i = entrees.getInt(k);
            p.set(h.pos[i]);
            if (!memeMatiere(h.level.getBlockState(p), h.palette[op.retablir ? h.avant[i] : h.apres[i]]))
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
        s.demandes.clear();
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

    /**
     * Ce que la brosse a le droit de toucher, pour la durée d'un geste : {@link RegleBrosse}, plus les terrassements en cours
     * et la cité, que seul le serveur connaît.
     */
    private static final class Regle
    {
        private final ServerLevel level;
        private final List<RegleBrosse.Batiment> batiments = new ArrayList<>();
        private final RegleBrosse.Terres terres;

        Regle(final ServerLevel level, final IColony colony)
        {
            this(level, colony.getID(), colony.getBuildingManager().getBuildings().values());
        }

        Regle(final ServerLevel level, final int ville, final Collection<IBuilding> debout)
        {
            this.level = level;
            for (final IBuilding b : debout)
            {
                if (b.getCorners() != null && b.getCorners().getA() != null && b.getCorners().getB() != null)
                {
                    final BoundingBox boite = BoundingBox.fromCorners(b.getCorners().getA(), b.getCorners().getB());
                    batiments.add(new RegleBrosse.Batiment(boite,
                      b.getBuildingLevel() == 0 || ConstructionManager.siteLevel(b) != null,
                      b.getStructurePack() == null || b.getBlueprintPath() == null ? Integer.MIN_VALUE
                        : PlacementOverlap.plateau(level, b.getPosition(), b.getStructurePack(), b.getBlueprintPath()),
                      new RegleBrosse.Murs(level, boite)));
                }
            }
            terres = RegleBrosse.terres(level, ville,
              (x, z) -> CiteGarde.chunkProtege(level, x >> 4, z >> 4) ? Brosse.Raison.CITE : Brosse.Raison.AUCUNE);
        }

        Sol.Colonne lire(final int x, final int z)
        {
            final Sol.Colonne c = RegleBrosse.lire(level, x, z, batiments, terres);
            return (c.drapeaux() & (Sol.INTOUCHABLE | Sol.INCONNU)) == 0 && Terrassier.occupe(level, x, z)
                     ? new Sol.Colonne(c.sol(), c.lit(), c.drapeaux() | Sol.INTOUCHABLE | (c.a(Sol.BATI) ? 0 : Brosse.Raison.CHANTIER.drapeau())) : c;
        }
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

    public static void remettreMesure()
    {
        ticksLents = 0;
        tempsMax = 0;
        tempsTotal = 0;
        ticksMesures = 0;
    }
}
