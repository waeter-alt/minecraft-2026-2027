package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.walls.Terrain;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;

/**
 * Exécute un plan de {@link Sol} dans le monde (conception v2, 2.1 et 2.3). Utilisé par le sol automatique des bâtiments
 * ({@code colony.ConstructionSite}), par l'outil et par le territoire.
 * <ul>
 *   <li>Écrit en {@link #DRAPEAUX} : ni sable qui tombe, ni eau qui coule, ni plante qui casse pendant les travaux ; aucun
 *   objet n'est lâché.</li>
 *   <li>Ne retire que du naturel ou du dégageable, n'écrase jamais un bloc de joueur (bloc non naturel) ni le bloc
 *   {@code ignore} (la hutte déjà posée).</li>
 *   <li>Peau : celle du lieu ({@link Peau}), jamais de terre nue ni de pierre à vif posée par défaut. Dessous : les trois
 *   blocs sous la peau, en déblai comme en remblai. Une case de pierre sous toute peau qui tombe posée sur du vide.</li>
 *   <li>Plante retirée entière au-dessus d'une colonne modifiée ({@value #PLANTE_MAX} blocs au plus).</li>
 *   <li>Escarpement (nature {@code SOUTENEMENT}) : plus de mur en pavé. La face mise à nu est habillée d'un mélange de
 *   roches tiré de la position, et son pied recule de 0 à {@value #PIED_MAX} colonnes pour ne pas dessiner une ligne.</li>
 *   <li>Arbres abattus entiers avant le sol, souche recouverte de la peau du lieu ; entités vivantes des colonnes
 *   modifiées relevées à la fin.</li>
 *   <li>Toute écriture passe par l'{@link Ecrivain} quand il est donné : de quoi tout remettre, bloc pour bloc.</li>
 *   <li>Colonnes remblayées notées dans {@link Faconnage} quand une ville est donnée.</li>
 * </ul>
 */
public final class Terrassier
{
    public static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Unités de travail par tick : un bloc écrit ou une colonne calculée. */
    public static final int PAR_TICK = 3000;

    private static final int SEMELLE = 3;
    /** Même chose, au moins, sous une pente refaite. */
    private static final int SEMELLE_TALUS = 2;
    private static final int SOUS_PEAU = 3;
    private static final int LOIN_DE = 8;
    private static final int LOIN_A = 24;
    private static final int PLANTE_MAX = 16;
    /** Hauteur de face habillée, au plus. */
    private static final int ESCARPEMENT_MAX = 24;
    private static final int PIED_MAX = 2;
    private static final int SEL_ROCHE = 0x20C4E;
    private static final int SEL_PIED = 0x91ED;
    private static final int[][] COTES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Les travaux en cours, sans les retenir : un travail abandonné en route ne bloque pas ses colonnes pour toujours. */
    private static final Set<Travail> EN_COURS = Collections.newSetFromMap(new WeakHashMap<>());

    /** Reçoit chaque bloc changé, avant qu'il le soit. */
    @FunctionalInterface
    public interface Ecrivain
    {
        /**
         * @param entite l'entité de bloc d'avant (un nid d'abeilles et ses abeilles), ou null
         */
        void ecrit(BlockPos pos, BlockState avant, BlockState apres, @Nullable CompoundTag entite);
    }

    private Terrassier()
    {
    }

    /** Vrai si cette colonne appartient à un {@link Travail} qui n'a pas fini : personne d'autre ne doit y écrire. */
    public static boolean occupe(final ServerLevel level, final int x, final int z)
    {
        if (EN_COURS.isEmpty())
        {
            return false;
        }
        final long k = cle(x, z);
        for (final Travail t : EN_COURS)
        {
            if (!t.fini && t.level == level && t.colonnes.contains(k))
            {
                return true;
            }
        }
        return false;
    }

    /** Vrai si un {@link Travail} pas fini a sa première colonne à moins de {@code rayon} d'ici. */
    public static boolean enCoursPres(final ServerLevel level, final int x, final int z, final int rayon)
    {
        for (final Travail t : EN_COURS)
        {
            if (!t.fini && t.level == level && !t.cibles.isEmpty() && Math.hypot(t.cibles.get(0).x() - x, t.cibles.get(0).z() - z) <= rayon)
            {
                return true;
            }
        }
        return false;
    }

    /** Les blocs d'une colonne, lue seule (les voisines sont lues dans le monde). Seulement ceux qui changent. */
    public static List<RouteStep> blocs(final ServerLevel level, final Sol.Cible cible)
    {
        return colonne(new Lieu(level, Integer.MIN_VALUE, null), cible).pas();
    }

    /** Tout le plan, d'un coup : arbres, sol, entités relevées. */
    public static void appliquer(final ServerLevel level, final List<Sol.Cible> cibles, final int plateau)
    {
        appliquer(level, cibles, plateau, -1, null);
    }

    /**
     * @param ville  id de la ville dont le journal reçoit les colonnes remblayées, ou −1
     * @param ignore bloc à ne jamais toucher (la hutte), ou null
     */
    public static void appliquer(final ServerLevel level, final List<Sol.Cible> cibles, final int plateau, final int ville,
      @Nullable final BlockPos ignore)
    {
        appliquer(level, cibles, plateau, ville, ignore, null);
    }

    public static void appliquer(final ServerLevel level, final List<Sol.Cible> cibles, final int plateau, final int ville,
      @Nullable final BlockPos ignore, @Nullable final Ecrivain ecrivain)
    {
        new Travail(level, cibles, plateau, ville, ignore, ecrivain).avancer(Integer.MAX_VALUE);
    }

    /** Abat, entiers, les arbres des colonnes marquées {@code abattage}. */
    public static void abattre(final ServerLevel level, final List<Sol.Cible> cibles)
    {
        abattre(level, cibles, null);
    }

    /** @return le nombre de blocs écrits */
    public static int abattre(final ServerLevel level, final List<Sol.Cible> cibles, @Nullable final Ecrivain ecrivain)
    {
        final Abattage a = new Abattage(level, cibles, ecrivain);
        while (!a.fini())
        {
            a.avancer(Integer.MAX_VALUE);
        }
        return a.ecrits();
    }

    /** Pose à {@code cible + 1} toute entité vivante de la colonne. */
    public static void relever(final ServerLevel level, final Sol.Cible c)
    {
        final int bas = Math.min(c.sol(), c.cible()) - 2;
        final int haut = Math.max(c.sol(), c.cible()) + 3;
        final AABB colonne = new AABB(c.x(), bas, c.z(), c.x() + 1, haut, c.z() + 1);
        for (final LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, colonne))
        {
            if (Math.abs(e.getY() - (c.cible() + 1)) > 0.01)
            {
                e.teleportTo(e.getX(), c.cible() + 1, e.getZ());
                e.fallDistance = 0;
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Le lieu : ce qu'un travail sait de ses colonnes

    private static final class Lieu
    {
        final ServerLevel level;
        final int plateau;
        @Nullable
        final BlockPos ignore;
        /** Cible et sol d'origine des colonnes du plan. */
        final Map<Long, Integer> parCle = new HashMap<>();
        final Map<Long, Integer> origines = new HashMap<>();
        /** Peau lue ou posée par colonne ; de l'air pour « rien à en tirer » (eau, chunk absent, bloc de joueur). */
        final Map<Long, BlockState> peaux = new HashMap<>();
        /** Peau du lieu au-delà d'une plaque de roche, par carré de 4 colonnes ({@link Terrassier#auLoin}). */
        final Map<Long, java.util.Optional<BlockState>> loin = new HashMap<>();
        /** Colonnes dont une face est mise à nu par le recul du pied d'un escarpement : habillées elles aussi. */
        final Set<Long> escarpes = new HashSet<>();
        /** Vrai : face en grès ; faux : en roches ; null : selon la peau de la colonne. */
        @Nullable
        Boolean sable;
        /** L'outil du joueur : ce qu'il aplanit reverdit dès que le tiers des alentours est vivant, la moitié sinon. */
        boolean outil;

        Lieu(final ServerLevel level, final int plateau, @Nullable final BlockPos ignore)
        {
            this.level = level;
            this.plateau = plateau;
            this.ignore = ignore;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Abattage

    /**
     * L'abattage des arbres des colonnes marquées {@code abattage}, qu'on avance de quelques blocs à la fois : bûches,
     * nids d'abeilles accrochés, feuilles orphelines, puis la souche recouverte de la peau du lieu.
     */
    public static final class Abattage
    {
        private final Lieu lieu;
        private final List<Sol.Cible> cibles;
        @Nullable
        private final Ecrivain ecrivain;
        private final Deque<RouteStep> file = new ArrayDeque<>();
        private LongSet bois = LongSet.of();
        private int prochain;
        private int ecrits;

        public Abattage(final ServerLevel level, final List<Sol.Cible> cibles, @Nullable final Ecrivain ecrivain)
        {
            this(new Lieu(level, Integer.MIN_VALUE, null), cibles, ecrivain);
        }

        private Abattage(final Lieu lieu, final List<Sol.Cible> cibles, @Nullable final Ecrivain ecrivain)
        {
            this.lieu = lieu;
            this.cibles = cibles;
            this.ecrivain = ecrivain;
        }

        /**
         * Écrit au plus {@code max} blocs.
         *
         * @return le nombre de blocs écrits par cet appel
         */
        public int avancer(final int max)
        {
            int n = 0;
            while (n < max)
            {
                if (!file.isEmpty())
                {
                    final RouteStep s = file.poll();
                    if (poser(lieu.level, s.pos(), s.state(), ecrivain))
                    {
                        n++;
                    }
                }
                else if (!bois.isEmpty())
                {
                    souches();
                }
                else if (prochain < cibles.size())
                {
                    ouvrir(cibles.get(prochain++));
                }
                else
                {
                    break;
                }
            }
            ecrits += n;
            return n;
        }

        public boolean fini()
        {
            return file.isEmpty() && bois.isEmpty() && prochain >= cibles.size();
        }

        /** Blocs écrits depuis le début. */
        public int ecrits()
        {
            return ecrits;
        }

        /** L'arbre entier et tout ce qu'il tenait ({@link Foret}), du haut vers le bas. */
        private void ouvrir(final Sol.Cible c)
        {
            if (!c.abattage())
            {
                return;
            }
            final Foret.Arbre arbre = Foret.arbre(lieu.level, new BlockPos(c.x(), c.sol() + 1, c.z()));
            bois = arbre.bois();
            final BlockState air = Blocks.AIR.defaultBlockState();
            arbre.reste().forEach(b -> file.add(new RouteStep(BlockPos.of(b), air)));
            bois.forEach(b -> file.add(new RouteStep(BlockPos.of(b), air)));
        }

        /** La terre nue laissée sous un tronc prend la peau du lieu (une colonne que le plan refait la reçoit de lui). */
        private void souches()
        {
            final ServerLevel level = lieu.level;
            final LongSet buches = bois;
            bois = LongSet.of();
            for (final long b : buches)
            {
                final BlockPos sous = BlockPos.of(b).below();
                if (buches.contains(sous.asLong()))
                {
                    continue;
                }
                final Integer cible = lieu.parCle.get(cle(sous.getX(), sous.getZ()));
                final BlockState terre = level.getBlockState(sous);
                if (cible != null && cible != sous.getY() || code(terre) != Peau.TERRE || !level.getBlockState(sous.above()).isAir())
                {
                    continue;
                }
                file.add(new RouteStep(sous, peau(lieu, sous.getX(), sous.getZ(), terre)));
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Travail étalé

    /**
     * Un terrassement étalé. Rien n'est lu ni écrit à la création : {@link #avancer} abat les arbres, calcule les colonnes
     * une à une et les écrit, le tout compté dans son plafond. Ses colonnes sont {@link Terrassier#occupe occupées}
     * de la création à la fin.
     */
    public static final class Travail
    {
        private final ServerLevel level;
        private List<Sol.Cible> cibles;
        private final int ville;
        @Nullable
        private final Ecrivain ecrivain;
        private final Lieu lieu;
        private final LongOpenHashSet colonnes = new LongOpenHashSet();
        private final Deque<RouteStep> file = new ArrayDeque<>();
        private final List<int[]> remblais = new ArrayList<>();
        private final int estimation;
        @Nullable
        private Abattage abattage;
        private int curseur;
        private int ecrits;
        private boolean fini;

        public Travail(final ServerLevel level, final List<Sol.Cible> cibles, final int plateau, final int ville, @Nullable final BlockPos ignore)
        {
            this(level, cibles, plateau, ville, ignore, null);
        }

        public Travail(final ServerLevel level, final List<Sol.Cible> cibles, final int plateau, final int ville, @Nullable final BlockPos ignore,
          @Nullable final Ecrivain ecrivain)
        {
            this.level = level;
            this.cibles = List.copyOf(cibles);
            this.ville = ville;
            this.ecrivain = ecrivain;
            lieu = new Lieu(level, plateau, ignore);
            lieu.outil = ecrivain != null;
            int blocs = 0;
            for (final Sol.Cible c : cibles)
            {
                colonnes.add(cle(c.x(), c.z()));
                blocs += c.cible() == c.sol() ? 0 : Math.abs(c.cible() - c.sol()) + 1;
            }
            estimation = blocs;
            EN_COURS.add(this);
        }

        /** Blocs du travail : une estimation tirée du plan tant qu'il n'est pas fini (rien n'est lu avant), le vrai compte ensuite. */
        public int total()
        {
            return fini ? ecrits : Math.max(estimation, ecrits);
        }

        /** Blocs réellement écrits jusqu'ici, arbres compris. */
        public int ecrits()
        {
            return ecrits;
        }

        public boolean fini()
        {
            return fini;
        }

        /**
         * Avance d'au plus {@code max} unités (un bloc écrit ou une colonne calculée) : jamais plus de {@code max} blocs écrits.
         *
         * @return vrai une fois tout posé (entités relevées, journal écrit)
         */
        public boolean avancer(final int max)
        {
            pousser(max);
            return fini;
        }

        /**
         * Comme {@link #avancer}.
         *
         * @return les unités consommées par cet appel
         */
        public int pousser(final int max)
        {
            if (fini)
            {
                return 0;
            }
            if (abattage == null)
            {
                preparer();
            }
            int n = 0;
            if (!abattage.fini())
            {
                final int abattus = abattage.avancer(max);
                n += abattus;
                ecrits += abattus;
                if (!abattage.fini())
                {
                    return n;
                }
            }
            while (true)
            {
                while (n < max && !file.isEmpty())
                {
                    final RouteStep s = file.poll();
                    if (poser(level, s.pos(), s.state(), ecrivain))
                    {
                        n++;
                        ecrits++;
                    }
                }
                if (!file.isEmpty() || curseur < cibles.size() && n >= max)
                {
                    return n;
                }
                if (curseur >= cibles.size())
                {
                    break;
                }
                final Sol.Cible c = cibles.get(curseur++);
                final Colonne col = colonne(lieu, c);
                n++;
                file.addAll(col.pas());
                if (col.remblai())
                {
                    remblais.add(new int[] {c.x(), c.z(), col.base(), c.cible()});
                }
            }
            terminer();
            return n;
        }

        /** Ce que les colonnes ont besoin de savoir les unes des autres, sans rien écrire. */
        private void preparer()
        {
            int murs = 0;
            int sables = 0;
            for (final Sol.Cible c : cibles)
            {
                lieu.parCle.put(cle(c.x(), c.z()), c.cible());
                lieu.origines.put(cle(c.x(), c.z()), c.sol());
                if (c.nature() == Sol.Nature.SOUTENEMENT)
                {
                    final BlockState peau = level.getBlockState(new BlockPos(c.x(), c.sol(), c.z()));
                    if (peau.getFluidState().isEmpty())
                    {
                        murs++;
                        sables += peau.is(BlockTags.SAND) ? 1 : 0;
                    }
                }
            }
            // Une seule famille pour toute la face (partie j1 de la v1 : bandes verticales de grès dans la pierre)
            lieu.sable = murs == 0 ? null : 2 * sables > murs;
            cibles = semelles(cibles);
            cibles = pied(lieu, cibles);
            abattage = new Abattage(lieu, cibles, ecrivain);
        }

        /**
         * Une colonne de la plateforme déjà à P n'est pas dans le plan, donc sans semelle. Sur une voûte d'un bloc (une
         * grotte juste sous le sol), le plan qui vide sa propre boîte au niveau du sol (sous un débord de toit) ouvrait la
         * grotte sous le bâtiment : 17 blocs de vide à {@code creux24} (T9). Toute colonne à P, de sol naturel, posée sur
         * du vide et prise entre deux colonnes de la plateforme (sur sa ligne ou sa colonne) reçoit donc la sienne.
         */
        private List<Sol.Cible> semelles(final List<Sol.Cible> cibles)
        {
            final int p = lieu.plateau;
            final Set<Long> plate = new HashSet<>();
            int minX = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (final Sol.Cible c : cibles)
            {
                if (c.nature() == Sol.Nature.PLATEFORME && c.cible() == p)
                {
                    plate.add(cle(c.x(), c.z()));
                    minX = Math.min(minX, c.x());
                    minZ = Math.min(minZ, c.z());
                    maxX = Math.max(maxX, c.x());
                    maxZ = Math.max(maxZ, c.z());
                }
            }
            if (plate.isEmpty())
            {
                return cibles;
            }
            final List<Sol.Cible> out = new ArrayList<>(cibles);
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int z = minZ + 1; z < maxZ; z++)
            {
                for (int x = minX + 1; x < maxX; x++)
                {
                    if (colonnes.contains(cle(x, z)))
                    {
                        continue;
                    }
                    final boolean entre = plate(plate, x, z, -1, 0, minX, minZ, maxX, maxZ) && plate(plate, x, z, 1, 0, minX, minZ, maxX, maxZ)
                                            || plate(plate, x, z, 0, -1, minX, minZ, maxX, maxZ) && plate(plate, x, z, 0, 1, minX, minZ, maxX, maxZ);
                    if (!entre || !terreau(level.getBlockState(pos.set(x, p, z))) || !level.getBlockState(pos.set(x, p - 1, z)).isAir())
                    {
                        continue;
                    }
                    out.add(new Sol.Cible(x, z, p, p, Sol.Nature.PLATEFORME, false));
                    colonnes.add(cle(x, z));
                }
            }
            return out;
        }

        private static boolean plate(final Set<Long> plate, final int x, final int z, final int dx, final int dz, final int minX, final int minZ,
          final int maxX, final int maxZ)
        {
            for (int cx = x + dx, cz = z + dz; cx >= minX && cz >= minZ && cx <= maxX && cz <= maxZ; cx += dx, cz += dz)
            {
                if (plate.contains(cle(cx, cz)))
                {
                    return true;
                }
            }
            return false;
        }

        private void terminer()
        {
            for (final Sol.Cible c : cibles)
            {
                if (c.cible() != c.sol() || c.nature() == Sol.Nature.DIGUE)
                {
                    relever(level, c);
                }
            }
            if (ville >= 0 && !remblais.isEmpty())
            {
                final Faconnage journal = Faconnage.get(level);
                for (final int[] r : remblais)
                {
                    final int[] e = journal.entree(ville, r[0], r[1]);
                    final boolean neuf = e == null || e[1] > e[2];
                    journal.noter(ville, r[0], r[1], e == null ? r[2] : e[0], neuf ? r[2] + 1 : Math.min(e[1], r[2] + 1),
                      neuf ? r[3] : Math.max(e[2], r[3]));
                }
            }
            fini = true;
            EN_COURS.remove(this);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Escarpement

    /**
     * Le pied d'un escarpement recule de 0 à {@value #PIED_MAX} colonnes selon un bruit de position : là où le talus bute
     * sur une colonne hors du plan avec au moins 2 blocs d'écart, la colonne de bord (et parfois celle de derrière) est
     * laissée à la hauteur de cette voisine, et c'est la suivante qui porte la face. Jamais une colonne de la plateforme,
     * jamais près de l'eau, et seulement si ça rapproche la colonne de son sol d'origine.
     */
    private static List<Sol.Cible> pied(final Lieu lieu, final List<Sol.Cible> cibles)
    {
        final Map<Long, Integer> rang = new HashMap<>();
        boolean escarpement = false;
        for (int i = 0; i < cibles.size(); i++)
        {
            final Sol.Cible c = cibles.get(i);
            // Une colonne donnée deux fois (arbre puis sol, pour le territoire) : la dernière est celle du sol
            rang.put(cle(c.x(), c.z()), i);
            escarpement |= c.nature() == Sol.Nature.SOUTENEMENT;
        }
        if (!escarpement)
        {
            return cibles;
        }
        final List<Sol.Cible> out = new ArrayList<>(cibles);
        final List<long[]> recules = new ArrayList<>();
        for (final Sol.Cible c : cibles)
        {
            if (c.nature() != Sol.Nature.SOUTENEMENT || !reculable(lieu, c))
            {
                continue;
            }
            int[] vers = null;
            int g = 0;
            int ecart = 1;
            boolean eau = false;
            for (final int[] d : COTES)
            {
                if (lieu.origines.containsKey(cle(c.x() + d[0], c.z() + d[1])))
                {
                    continue;
                }
                final Terrain.Probe p = Terrain.probe(lieu.level, c.x() + d[0], c.z() + d[1]);
                if (!p.loaded() || p.water())
                {
                    eau = true;
                    break;
                }
                if (!p.blocked() && Math.abs(c.cible() - p.ground()) > ecart)
                {
                    ecart = Math.abs(c.cible() - p.ground());
                    g = p.ground();
                    vers = d;
                }
            }
            if (eau || vers == null)
            {
                continue;
            }
            final int recul = (int) (Bruit.lisse(c.x(), c.z(), 3, SEL_PIED) * (PIED_MAX + 1));
            for (int pas = 0; pas < recul; pas++)
            {
                final int x = c.x() - vers[0] * pas;
                final int z = c.z() - vers[1] * pas;
                final Integer i = rang.get(cle(x, z));
                if (i == null)
                {
                    break;
                }
                final Sol.Cible cc = cibles.get(i);
                if (!reculable(lieu, cc) || Math.abs(g - cc.sol()) > Math.abs(cc.cible() - cc.sol()))
                {
                    break;
                }
                out.set(i, new Sol.Cible(x, z, cc.sol(), g, cc.nature(), cc.abattage()));
                recules.add(new long[] {x, z, g});
            }
        }
        for (final long[] r : recules)
        {
            lieu.parCle.put(cle((int) r[0], (int) r[1]), (int) r[2]);
            for (final int[] d : COTES)
            {
                lieu.escarpes.add(cle((int) r[0] + d[0], (int) r[1] + d[1]));
            }
        }
        return out;
    }

    private static boolean reculable(final Lieu lieu, final Sol.Cible c)
    {
        return (c.nature() == Sol.Nature.SOUTENEMENT || c.nature() == Sol.Nature.TALUS) && c.cible() != lieu.plateau && c.cible() != c.sol()
                 && lieu.level.getFluidState(new BlockPos(c.x(), c.sol(), c.z())).isEmpty();
    }

    /**
     * La roche d'une case de face : des plaques (bruit lissé, qui glisse avec la hauteur) piquées de grain. Rien que des
     * blocs que {@link Terrain#natural} reconnaît : le pavé moussu d'avant passait pour une construction au terrassement
     * suivant, qui creusait tout autour et laissait des piliers.
     */
    private static BlockState roche(final int x, final int y, final int z)
    {
        final float v = 0.6f * Bruit.lisse(x + 3 * y, z - 2 * y, 3, SEL_ROCHE) + 0.4f * Bruit.grain(x * 31 + y, z, SEL_ROCHE);
        return (v < 0.5f ? Blocks.STONE : v < 0.78f ? Blocks.ANDESITE : Blocks.COARSE_DIRT).defaultBlockState();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Une colonne

    private record Colonne(List<RouteStep> pas, int base, boolean remblai)
    {
    }

    /** Les blocs d'une colonne qui changent, dans l'ordre où les poser. */
    private static Colonne colonne(final Lieu lieu, final Sol.Cible c)
    {
        final ServerLevel level = lieu.level;
        final BlockPos ignore = lieu.ignore;
        final int x = c.x();
        final int z = c.z();
        final int cible = c.cible();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, c.sol(), z);
        final BlockState solEtat = level.getBlockState(pos);
        final boolean eau = !solEtat.getFluidState().isEmpty();
        int base = c.sol();
        if (eau)
        {
            base = c.sol() - 1;
            while (base > level.getMinBuildHeight())
            {
                pos.setY(base);
                final BlockState s = level.getBlockState(pos);
                if (s.getFluidState().isEmpty() && !Terrain.clearable(level, pos, s))
                {
                    break;
                }
                base--;
            }
        }
        pos.setY(base);
        final BlockState fond = level.getBlockState(pos);
        final boolean refaite = cible != c.sol() || eau;
        // Sur l'eau comblée, pas de peau à soi : celle des rives
        final BlockState peau = !refaite ? filtre(solEtat)
                                  : solEtat.is(Blocks.DIRT_PATH) && c.nature() != Sol.Nature.SOUTENEMENT && cible != lieu.plateau ? solEtat
                                      : peau(lieu, x, z, eau ? cible > base ? null : fond : solEtat);
        final BlockState dessus = level.getBlockState(pos.setY(c.sol() + 1));
        final boolean neige = dessus.is(Blocks.SNOW);
        final boolean pose = posee(level, pos, dessus) && !pos.equals(ignore);

        // Ce que la colonne devient, du bas vers le haut : y → état
        final Map<Integer, BlockState> ecrit = new LinkedHashMap<>();
        boolean remblai = false;
        if (cible < c.sol())
        {
            // Seulement le naturel du dessus : un bloc de joueur arrête la coupe (le toit d'un bâtiment déjà debout, à
            // l'amélioration, garde tout ce qu'il couvre ; le plan vide sa propre boîte)
            for (int y = c.sol(); y > cible; y--)
            {
                pos.setY(y);
                if (pos.equals(ignore) || level.getBlockState(pos).isAir())
                {
                    continue;
                }
                if (level.getFluidState(pos).isEmpty() && !retirable(level, pos, ignore) && !pave(level.getBlockState(pos)))
                {
                    break;
                }
                ecrit.put(y, Blocks.AIR.defaultBlockState());
            }
        }
        if (cible > base)
        {
            remblai = true;
            for (int y = eau ? base + 1 : base; y < cible; y++)
            {
                if (!ecrivable(level, pos.setY(y), ignore))
                {
                    continue;
                }
                ecrit.put(y, cible - y <= SOUS_PEAU ? sous(peau) : Blocks.STONE.defaultBlockState());
            }
        }
        if (refaite)
        {
            if (ecrivable(level, pos.setY(cible), ignore))
            {
                ecrit.put(cible, peau);
            }
            // Le dessous, en déblai comme en remblai : une coupe dans la pierre ne laisse pas l'herbe posée sur de la pierre
            final BlockState dessous = sous(peau);
            for (int y = cible - 1; y >= cible - SOUS_PEAU; y--)
            {
                final BlockState s = etat(level, ecrit, pos.setY(y));
                if (s != dessous && terreau(s) && !pos.equals(ignore))
                {
                    ecrit.put(y, dessous);
                }
            }
            // Herbes, fleurs et plantes hautes au-dessus du nouveau sol, entières (les arbres sont abattus à part)
            final int haut = Math.max(cible, c.sol());
            for (int y = cible + 1; y <= haut + PLANTE_MAX; y++)
            {
                final BlockState s = level.getBlockState(pos.setY(y));
                final boolean plante = !s.isAir() && s.getFluidState().isEmpty() && !s.is(BlockTags.LOGS) && !(s.getBlock() instanceof LeavesBlock)
                                         && !Foret.chapeau(s) && !s.is(Blocks.MUSHROOM_STEM)
                                         && Terrain.clearable(level, pos, s) && !pos.equals(ignore);
                if (plante)
                {
                    ecrit.put(y, Blocks.AIR.defaultBlockState());
                }
                else if (y > haut + 2)
                {
                    // Au-delà des deux cases du dessus, on ne suit qu'une plante d'un seul tenant
                    break;
                }
            }
            if (neige && ecrivable(level, pos.setY(cible + 1), ignore))
            {
                ecrit.put(cible + 1, Blocks.SNOW.defaultBlockState());
            }
            if (pose)
            {
                // Une torche, un tapis : ça suit le sol
                if (cible < c.sol())
                {
                    ecrit.put(c.sol() + 1, Blocks.AIR.defaultBlockState());
                }
                ecrit.put(cible + 1, dessus);
            }
        }

        if (c.nature() == Sol.Nature.SOUTENEMENT || lieu.escarpes.contains(cle(x, z)))
        {
            // La face que le plan met à nu, côté par côté : au-dessus du nouveau sol de la voisine, sauf ce qui était déjà
            // à nu avant (au-dessus de l'ancien sol de la voisine et sous l'ancien sol de la colonne)
            final TreeSet<Integer> face = new TreeSet<>();
            final int bas = cible - ESCARPEMENT_MAX;
            for (final int[] d : COTES)
            {
                final long k = cle(x + d[0], z + d[1]);
                final Integer v = lieu.parCle.get(k);
                final int fin = v != null ? v : Terrain.probe(level, x + d[0], z + d[1]).ground();
                final int avant = v != null ? lieu.origines.getOrDefault(k, v) : fin;
                for (int y = Math.max(fin + 1, bas); y < cible; y++)
                {
                    if (y <= avant || y > c.sol())
                    {
                        face.add(y);
                    }
                }
            }
            final boolean sable = lieu.sable != null ? lieu.sable : peau.is(BlockTags.SAND);
            final List<Integer> habillees = new ArrayList<>();
            for (final int y : face)
            {
                final BlockState s = etat(level, ecrit, pos.setY(y));
                if (!pos.equals(ignore) && (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Tags.Blocks.GRAVELS) || ecrit.containsKey(y) && !s.isAir()))
                {
                    ecrit.put(y, sable ? Blocks.SANDSTONE.defaultBlockState() : roche(x, y, z));
                    habillees.add(y);
                }
            }
            // De l'herbe sur toute case habillée dont le dessus est à l'air
            for (final int y : habillees)
            {
                if (!sable && etat(level, ecrit, pos.setY(y + 1)).isAir())
                {
                    ecrit.put(y, Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }
        }

        // Semelle : la plateforme ne repose jamais sur une grotte ; une peau qui tombe ne repose jamais sur du vide
        final boolean plateforme = c.nature() == Sol.Nature.PLATEFORME || c.nature() == Sol.Nature.SOUTENEMENT && cible == lieu.plateau;
        final BlockState peauFinale = etat(level, ecrit, pos.setY(cible));
        for (int y = cible - 1; y >= cible - (plateforme ? SEMELLE : 1); y--)
        {
            final BlockState s = etat(level, ecrit, pos.setY(y));
            final boolean vide = s.isAir() || !s.getFluidState().isEmpty();
            if (vide && (plateforme || peauFinale.getBlock() instanceof FallingBlock) && ecrivable(level, pos, ignore))
            {
                ecrit.put(y, Blocks.STONE.defaultBlockState());
            }
        }
        // Une peau d'un bloc sur une grotte se voyait percée dans la pente (contre-visite 8) : pleine jusqu'au pied de la marche
        int pied = cible - SEMELLE_TALUS;
        for (final int[] d : refaite ? COTES : new int[0][])
        {
            final Integer v = lieu.parCle.get(cle(x + d[0], z + d[1]));
            pied = Math.min(pied, v != null ? v : level.hasChunk((x + d[0]) >> 4, (z + d[1]) >> 4) ? Terrain.probe(level, x + d[0], z + d[1]).ground() : cible);
        }
        for (int y = cible - 1; refaite && y >= Math.max(pied, cible - ESCARPEMENT_MAX); y--)
        {
            if (etat(level, ecrit, pos.setY(y)).isAir() && ecrivable(level, pos, ignore))
            {
                ecrit.put(y, sous(peau));
            }
        }
        if (refaite)
        {
            lieu.peaux.put(cle(x, z), peauFinale.getFluidState().isEmpty() ? peauFinale : Blocks.AIR.defaultBlockState());
        }

        final List<RouteStep> pas = new ArrayList<>(ecrit.size());
        ecrit.forEach((y, s) -> {
            final BlockPos at = new BlockPos(x, y, z);
            if (!at.equals(ignore) && level.getBlockState(at) != s)
            {
                pas.add(new RouteStep(at, s));
            }
        });
        // Une poche d'eau ou de lave ouverte par la coupe est rebouchée : elle resterait suspendue
        for (final Map.Entry<Integer, BlockState> e : ecrit.entrySet())
        {
            for (final int[] d : e.getValue().isAir() ? COTES : new int[0][])
            {
                final BlockPos cote = new BlockPos(x + d[0], e.getKey(), z + d[1]);
                if (!cote.equals(ignore) && level.hasChunk(cote.getX() >> 4, cote.getZ() >> 4) && !level.getFluidState(cote).isEmpty())
                {
                    pas.add(new RouteStep(cote, e.getKey() == c.sol() ? peau : Blocks.STONE.defaultBlockState()));
                }
            }
        }
        // Du bas vers le haut pour un remblai, du haut vers le bas pour un déblai
        pas.sort((a, b) -> cible >= c.sol() ? Integer.compare(a.pos().getY(), b.pos().getY()) : Integer.compare(b.pos().getY(), a.pos().getY()));
        return new Colonne(pas, base, remblai);
    }

    /** Toute écriture passe par ici : rien si le bloc y est déjà, l'écrivain prévenu avant, l'entité de bloc retirée sans rien lâcher. */
    private static boolean poser(final ServerLevel level, final BlockPos pos, final BlockState state, @Nullable final Ecrivain ecrivain)
    {
        final BlockState avant = level.getBlockState(pos);
        if (avant == state)
        {
            return false;
        }
        final BlockEntity entite = avant.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        if (ecrivain != null)
        {
            ecrivain.ecrit(pos, avant, state, entite == null ? null : entite.saveWithFullMetadata(level.registryAccess()));
        }
        if (entite != null)
        {
            level.removeBlockEntity(pos);
        }
        level.setBlock(pos, state, DRAPEAUX);
        return true;
    }

    private static BlockState etat(final ServerLevel level, final Map<Integer, BlockState> ecrit, final BlockPos pos)
    {
        final BlockState s = ecrit.get(pos.getY());
        return s != null ? s : level.getBlockState(pos);
    }

    /** Un bloc qu'un déblai retire : naturel ou dégageable, ni bloc de joueur, ni la hutte, ni un fluide. */
    private static boolean retirable(final ServerLevel level, final BlockPos pos, @Nullable final BlockPos ignore)
    {
        final BlockState s = level.getBlockState(pos);
        return !s.isAir() && !pos.equals(ignore) && s.getFluidState().isEmpty() && !s.hasBlockEntity()
                 && (Terrain.natural(s) || Terrain.clearable(level, pos, s));
    }

    /** Du pavé pris dans le terrain (rocher de taïga, coulée refroidie, ancien escarpement). */
    private static boolean pave(final BlockState s)
    {
        return s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.COBBLESTONE);
    }

    /** Un petit objet posé sur le sol, sans matière : une torche, un tapis. Il suit le sol au lieu de l'arrêter. */
    private static boolean posee(final ServerLevel level, final BlockPos pos, final BlockState s)
    {
        return !s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && !s.blocksMotion() && !Terrain.clearable(level, pos, s);
    }

    /** Une case qu'un remblai peut remplir : vide, fluide, dégageable ou naturelle, jamais un bloc de joueur ni la hutte. */
    private static boolean ecrivable(final ServerLevel level, final BlockPos pos, @Nullable final BlockPos ignore)
    {
        if (pos.equals(ignore))
        {
            return false;
        }
        final BlockState s = level.getBlockState(pos);
        return !s.hasBlockEntity() && (s.isAir() || !s.getFluidState().isEmpty() || Terrain.natural(s) || Terrain.clearable(level, pos, s)
                                        || posee(level, pos, s));
    }

    /** Un sol naturel plein que le dessous de la peau peut remplacer : ni fluide, ni glace, ni minerai, ni roche-mère. */
    private static boolean terreau(final BlockState s)
    {
        return !s.isAir() && s.getFluidState().isEmpty() && !s.hasBlockEntity() && Terrain.natural(s) && !s.is(Tags.Blocks.ORES)
                 && !s.is(BlockTags.ICE) && !s.is(Blocks.BEDROCK) && !s.is(Blocks.OBSIDIAN);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Peau

    /**
     * La peau d'un bloc lu seul, sans son voisinage (le dessous d'un mur) : gardée si elle est vivante ou si c'est de la
     * roche, de l'herbe sinon.
     */
    public static BlockState filtre(final BlockState s)
    {
        final Peau code = code(s);
        final Peau choisie = Peau.choisir(code, List.of(code));
        return choisie == code ? propre(s) : defaut(choisie);
    }

    /**
     * La peau à poser sur la colonne : la sienne si elle est vivante, sinon celle du lieu, lue sur les colonnes voisines.
     *
     * @param sienne le bloc de surface de la colonne, ou null si elle n'en a pas (eau comblée)
     */
    private static BlockState peau(final Lieu lieu, final int x, final int z, @Nullable final BlockState sienne)
    {
        final Peau code = sienne == null ? Peau.AUTRE : code(sienne);
        if (code.vivante())
        {
            return propre(sienne);
        }
        final List<Peau> voisinage = new ArrayList<>();
        final Map<BlockState, Integer> etats = new HashMap<>();
        for (int dz = -Peau.RAYON; dz <= Peau.RAYON; dz++)
        {
            for (int dx = -Peau.RAYON; dx <= Peau.RAYON; dx++)
            {
                final BlockState v = dx == 0 && dz == 0 ? Blocks.AIR.defaultBlockState() : surface(lieu, x + dx, z + dz);
                if (!v.isAir())
                {
                    voisinage.add(code(v));
                    etats.merge(propre(v), 1, Integer::sum);
                }
            }
        }
        final Peau choisie = Peau.choisir(code, voisinage);
        if (choisie == Peau.ROCHE)
        {
            final BlockState loin = auLoin(lieu, x, z);
            if (loin != null)
            {
                return loin;
            }
        }
        if (choisie == code && sienne != null)
        {
            return propre(sienne);
        }
        // Le bloc le plus fréquent de cette peau autour (la couleur de la terre cuite, la roche du coin)
        BlockState meilleur = defaut(choisie);
        int max = 0;
        for (final Map.Entry<BlockState, Integer> e : etats.entrySet())
        {
            if (code(e.getKey()) == choisie && (e.getValue() > max || e.getValue() == max && Block.getId(e.getKey()) < Block.getId(meilleur)))
            {
                max = e.getValue();
                meilleur = e.getKey();
            }
        }
        return meilleur;
    }

    /**
     * Autour d'une plaque de roche : la peau vivante la plus fréquente entre {@value #LOIN_DE} et {@value #LOIN_A} colonnes,
     * si elle y est assez répandue ({@link Lieu#outil}). Le fond de pierre d'un trou comblé, une dalle au milieu d'un pré :
     * leurs voisines proches sont en pierre, mais le lieu est en herbe. Null sur une montagne nue.
     */
    @Nullable
    private static BlockState auLoin(final Lieu lieu, final int x, final int z)
    {
        return lieu.loin.computeIfAbsent(cle(x >> 2, z >> 2), k -> {
            final Map<BlockState, Integer> vives = new HashMap<>();
            int total = 0;
            for (int dz = -LOIN_A; dz <= LOIN_A; dz += 4)
            {
                for (int dx = -LOIN_A; dx <= LOIN_A; dx += 4)
                {
                    final double d = Math.hypot(dx, dz);
                    final BlockState v = d < LOIN_DE || d > LOIN_A ? Blocks.AIR.defaultBlockState() : surface(lieu, (x >> 2 << 2) + dx, (z >> 2 << 2) + dz);
                    if (!v.isAir())
                    {
                        total++;
                        if (code(v).vivante())
                        {
                            vives.merge(propre(v), 1, Integer::sum);
                        }
                    }
                }
            }
            final int n = vives.values().stream().mapToInt(Integer::intValue).sum();
            return (lieu.outil ? 3 : 2) * n <= total ? java.util.Optional.<BlockState>empty()
                     : vives.entrySet().stream()
                         .max(Map.Entry.<BlockState, Integer>comparingByValue().thenComparing(e -> -Block.getId(e.getKey())))
                         .map(Map.Entry::getKey);
        }).orElse(null);
    }

    /** Rend sa peau à la pierre nue d'un lieu en herbe, là où le terrassement n'a rien eu à changer. */
    static final class Verdure
    {
        /** Les racines d'un palétuvier descendent au plus jusque-là. */
        private static final int RACINES = 12;
        private final Lieu lieu;
        @Nullable
        private final Ecrivain ecrivain;

        Verdure(final ServerLevel level)
        {
            this(level, null);
        }

        /** @param ecrivain prévenu de chaque bloc changé par {@link #poser} (l'annulation de l'outil) */
        Verdure(final ServerLevel level, @Nullable final Ecrivain ecrivain)
        {
            lieu = new Lieu(level, Integer.MIN_VALUE, null);
            lieu.outil = ecrivain != null;
            this.ecrivain = ecrivain;
        }

        private void changer(final BlockPos pos, final BlockState neuf)
        {
            final BlockState avant = lieu.level.getBlockState(pos);
            if (lieu.level.setBlock(pos, neuf, DRAPEAUX) && ecrivain != null)
            {
                ecrivain.ecrit(pos.immutable(), avant, neuf, null);
            }
        }

        /**
         * Les racines d'un palétuvier abattu passent pour du sol : elles restaient plantées dans la terrasse, creuses dessous,
         * ou laissaient un puits d'une colonne quand l'abattage les emportait.
         *
         * @return vrai si la colonne en avait en {@code y}, ou y était restée vide ; elle est pleine, avec la peau du lieu
         */
        boolean racines(final int x, final int y, final int z)
        {
            final ServerLevel level = lieu.level;
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
            if (!racine(level.getBlockState(pos)) && !puits(level, x, y, z))
            {
                return false;
            }
            final BlockState voisine = peau(lieu, x, z, null);
            final BlockState peau = code(voisine) == Peau.AUTRE || code(voisine) == Peau.ROCHE ? Blocks.GRASS_BLOCK.defaultBlockState() : voisine;
            level.setBlock(pos, peau, DRAPEAUX);
            for (int d = 1; d <= RACINES; d++)
            {
                final BlockState s = level.getBlockState(pos.setY(y - d));
                if (!s.isAir() && !racine(s) && s.getFluidState().isEmpty() && !liane(s))
                {
                    break;
                }
                level.setBlock(pos, sous(peau), DRAPEAUX);
            }
            if (level.getBlockState(pos.setY(y + 1)).is(Blocks.MOSS_CARPET))
            {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            return true;
        }

        /** Rien en {@code y} alors que le sol tient sur trois côtés au moins. */
        private static boolean puits(final ServerLevel level, final int x, final int y, final int z)
        {
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
            final BlockState s = level.getBlockState(pos);
            if (!s.isAir() && !liane(s) || occupe(level, x, z))
            {
                return false;
            }
            int pleins = 0;
            for (final net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL)
            {
                pleins += Terrain.natural(level.getBlockState(pos.set(x + d.getStepX(), y, z + d.getStepZ()))) ? 1 : 0;
            }
            return pleins >= 3;
        }

        private static boolean liane(final BlockState s)
        {
            return s.is(Blocks.VINE);
        }

        private static boolean racine(final BlockState s)
        {
            return s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.MUDDY_MANGROVE_ROOTS);
        }

        /** @return vrai si la colonne, de sol naturel en {@code y}, a changé de peau */
        boolean poser(final int x, final int y, final int z)
        {
            final ServerLevel level = lieu.level;
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
            final BlockState s = level.getBlockState(pos);
            if (code(s) != Peau.ROCHE || level.getBlockState(pos.setY(y + 1)).blocksMotion())
            {
                return false;
            }
            final BlockState peau = peau(lieu, x, z, s);
            if (!code(peau).vivante())
            {
                return false;
            }
            changer(pos.setY(y), peau);
            for (int d = 1; d <= SOUS_PEAU; d++)
            {
                if (terreau(level.getBlockState(pos.setY(y - d))))
                {
                    changer(pos, sous(peau));
                }
            }
            return true;
        }
    }

    /** Le bloc de surface d'une colonne voisine, ou de l'air s'il n'y a rien à en tirer. Lu une fois par travail. */
    private static BlockState surface(final Lieu lieu, final int x, final int z)
    {
        final long k = cle(x, z);
        BlockState s = lieu.peaux.get(k);
        if (s != null)
        {
            return s;
        }
        final Integer sol = lieu.origines.get(k);
        if (sol != null)
        {
            s = lieu.level.getBlockState(new BlockPos(x, sol, z));
        }
        else
        {
            final Terrain.Probe p = Terrain.probe(lieu.level, x, z);
            s = !p.loaded() || p.water() || p.blocked() ? Blocks.AIR.defaultBlockState() : lieu.level.getBlockState(new BlockPos(x, p.ground(), z));
        }
        if (!s.getFluidState().isEmpty())
        {
            s = Blocks.AIR.defaultBlockState();
        }
        lieu.peaux.put(k, s);
        return s;
    }

    private static Peau code(final BlockState s)
    {
        if (s.is(Blocks.GRASS_BLOCK))
        {
            return Peau.HERBE;
        }
        if (s.is(Blocks.MYCELIUM))
        {
            return Peau.MYCELIUM;
        }
        if (s.is(Blocks.PODZOL))
        {
            return Peau.PODZOL;
        }
        if (s.is(Blocks.RED_SAND))
        {
            return Peau.SABLE_ROUGE;
        }
        if (s.is(BlockTags.SAND))
        {
            return Peau.SABLE;
        }
        if (s.is(BlockTags.SNOW))
        {
            return Peau.NEIGE;
        }
        if (s.is(BlockTags.TERRACOTTA))
        {
            return Peau.TERRE_CUITE;
        }
        if (s.is(Tags.Blocks.GRAVELS))
        {
            return Peau.GRAVIER;
        }
        if (s.is(BlockTags.DIRT))
        {
            return Peau.TERRE;
        }
        if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Tags.Blocks.STONES) || s.is(Tags.Blocks.SANDSTONE_BLOCKS) || s.is(Terrain.ROCHES_NATURELLES)
              || s.is(Tags.Blocks.ORES))
        {
            return Peau.ROCHE;
        }
        return Peau.AUTRE;
    }

    /** Le bloc tel qu'on le pose : neige pleine, herbe sans son drapeau de neige. */
    private static BlockState propre(final BlockState s)
    {
        if (s.is(Blocks.POWDER_SNOW) || s.is(Blocks.SNOW))
        {
            return Blocks.SNOW_BLOCK.defaultBlockState();
        }
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MYCELIUM) || s.is(Blocks.PODZOL))
        {
            return s.getBlock().defaultBlockState();
        }
        // Monter une colonne ne fabrique pas de minerai
        if (s.is(Tags.Blocks.ORES) || s.is(Blocks.RAW_IRON_BLOCK) || s.is(Blocks.RAW_COPPER_BLOCK))
        {
            return Blocks.STONE.defaultBlockState();
        }
        return s;
    }

    private static BlockState defaut(final Peau peau)
    {
        return (switch (peau)
        {
            case HERBE -> Blocks.GRASS_BLOCK;
            case SABLE -> Blocks.SAND;
            case SABLE_ROUGE -> Blocks.RED_SAND;
            case NEIGE -> Blocks.SNOW_BLOCK;
            case ROCHE, AUTRE -> Blocks.STONE;
            case GRAVIER -> Blocks.GRAVEL;
            case TERRE_CUITE -> Blocks.TERRACOTTA;
            case MYCELIUM -> Blocks.MYCELIUM;
            case PODZOL -> Blocks.PODZOL;
            case TERRE -> Blocks.DIRT;
        }).defaultBlockState();
    }

    /** Les trois blocs sous la peau. */
    private static BlockState sous(final BlockState peau)
    {
        if (peau.is(Blocks.RED_SAND))
        {
            return Blocks.RED_SANDSTONE.defaultBlockState();
        }
        if (peau.is(BlockTags.SAND))
        {
            return Blocks.SANDSTONE.defaultBlockState();
        }
        if (peau.is(BlockTags.TERRACOTTA) || code(peau) == Peau.ROCHE)
        {
            return peau;
        }
        return Blocks.DIRT.defaultBlockState();
    }

    private static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }
}
