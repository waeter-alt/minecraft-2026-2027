package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.routes.RouteStep;
import fr.kodistan.interregne.walls.Terrain;
import fr.kodistan.interregne.world.TreeFelling;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Exécute un plan de {@link Sol} dans le monde (conception A5, arbitrage 1, 7, 13, 14, 17, 22). Utilisé par le sol
 * automatique des bâtiments ({@code colony.ConstructionSite}), par l'outil et par le territoire.
 * <ul>
 *   <li>Écrit en {@link #DRAPEAUX} : ni sable qui tombe ni eau qui coule pendant les travaux.</li>
 *   <li>Ne retire que du naturel ou du dégageable, n'écrase jamais un bloc de joueur (bloc non naturel) ni le bloc
 *   {@code ignore} (la hutte déjà posée).</li>
 *   <li>Peau recopiée seulement si c'est de la terre, du sable, de la neige, de la terre cuite, de la pierre de base, du
 *   gravier ou du grès ; sinon {@code STONE}. Une case de {@code STONE} sous toute peau qui tombe posée sur du vide.</li>
 *   <li>Parement de soutènement sous la peau seulement, sur {@code murMax} blocs au plus, sur la seule face que le plan met à
 *   nu, et d'une seule famille de pierre par terrassement (grès si la plupart des peaux du mur sont du sable, sinon pavé).</li>
 *   <li>Arbres abattus entiers, arbre par arbre, avant le sol ; entités vivantes des colonnes modifiées relevées à la fin.</li>
 *   <li>Colonnes remblayées notées dans {@link Faconnage} quand une ville est donnée.</li>
 * </ul>
 */
public final class Terrassier
{
    public static final int DRAPEAUX = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** Blocs posés par tick au-delà du premier coup (le premier coup en pose autant). */
    public static final int PAR_TICK = 3000;

    private static final int MAX_BUCHES = 4096;
    private static final int SEMELLE = 3;
    private static final int SOUS_PEAU = 3;

    private Terrassier()
    {
    }

    /** Les blocs d'une colonne, lue seule (les voisines sont lues dans le monde pour le parement). */
    public static List<RouteStep> blocs(final ServerLevel level, final Sol.Cible cible)
    {
        return colonne(level, cible, Map.of(), Map.of(), null, Integer.MIN_VALUE, null).pas();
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
        new Travail(level, cibles, plateau, ville, ignore).avancer(Integer.MAX_VALUE);
    }

    /** Abat, entiers, les arbres des colonnes marquées {@code abattage}. */
    public static void abattre(final ServerLevel level, final List<Sol.Cible> cibles)
    {
        final Set<Long> abattus = new HashSet<>();
        for (final Sol.Cible c : cibles)
        {
            if (!c.abattage())
            {
                continue;
            }
            final BlockPos pied = new BlockPos(c.x(), c.sol() + 1, c.z());
            if (abattus.contains(pied.asLong()) || !level.getBlockState(pied).is(BlockTags.LOGS))
            {
                continue;
            }
            abattus.addAll(abattreArbre(level, pied));
        }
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

    /**
     * Un terrassement étalé : les arbres sont abattus et les blocs calculés à la création, puis posés par {@link #avancer}.
     */
    public static final class Travail
    {
        private final ServerLevel level;
        private final List<Sol.Cible> cibles;
        private final int ville;
        private final List<RouteStep> pas = new ArrayList<>();
        private final List<int[]> remblais = new ArrayList<>();
        @Nullable
        private final BlockPos ignore;
        private int curseur;
        private boolean fini;

        public Travail(final ServerLevel level, final List<Sol.Cible> cibles, final int plateau, final int ville, @Nullable final BlockPos ignore)
        {
            this.level = level;
            this.cibles = List.copyOf(cibles);
            this.ville = ville;
            this.ignore = ignore;
            abattre(level, cibles);
            final Map<Long, Integer> parCle = new HashMap<>();
            final Map<Long, Integer> origines = new HashMap<>();
            int murs = 0;
            int sables = 0;
            for (final Sol.Cible c : cibles)
            {
                parCle.put(cle(c.x(), c.z()), c.cible());
                origines.put(cle(c.x(), c.z()), c.sol());
                if (c.nature() == Sol.Nature.SOUTENEMENT)
                {
                    final BlockState peau = level.getBlockState(new BlockPos(c.x(), c.sol(), c.z()));
                    if (peau.getFluidState().isEmpty())
                    {
                        murs++;
                        sables += filtre(peau).is(BlockTags.SAND) ? 1 : 0;
                    }
                }
            }
            // Une seule famille pour tout le mur (partie j1 : bandes verticales de grès dans un mur de pierre)
            final Boolean sable = murs == 0 ? null : 2 * sables > murs;
            for (final Sol.Cible c : cibles)
            {
                final Colonne col = colonne(level, c, parCle, origines, ignore, plateau, sable);
                pas.addAll(col.pas());
                if (col.remblai())
                {
                    remblais.add(new int[] {c.x(), c.z(), col.base(), c.cible()});
                }
            }
        }

        public int total()
        {
            return pas.size();
        }

        /**
         * Pose au plus {@code max} blocs.
         *
         * @return vrai une fois tout posé (entités relevées, journal écrit)
         */
        public boolean avancer(final int max)
        {
            if (fini)
            {
                return true;
            }
            int n = 0;
            while (curseur < pas.size() && n < max)
            {
                final RouteStep s = pas.get(curseur++);
                if (s.pos().equals(ignore))
                {
                    continue;
                }
                if (level.getBlockState(s.pos()) != s.state())
                {
                    level.setBlock(s.pos(), s.state(), DRAPEAUX);
                }
                n++;
            }
            if (curseur < pas.size())
            {
                return false;
            }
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
            return true;
        }
    }

    private record Colonne(List<RouteStep> pas, int base, boolean remblai)
    {
    }

    /**
     * Les blocs d'une colonne. {@code parCle} : cible des autres colonnes du plan (le parement regarde ses voisines) ;
     * {@code plateau} : P, pour la semelle des colonnes du soutènement au niveau de la plateforme.
     */
    private static Colonne colonne(final ServerLevel level, final Sol.Cible c, final Map<Long, Integer> parCle, final Map<Long, Integer> origines,
      @Nullable final BlockPos ignore, final int plateau, @Nullable final Boolean sableDuMur)
    {
        final int x = c.x();
        final int z = c.z();
        final int cible = c.cible();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, c.sol(), z);
        final BlockState solEtat = level.getBlockState(pos);
        final boolean eau = solEtat.getFluidState().is(FluidTags.WATER);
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
        final BlockState peau = eau ? (cible >= c.sol() ? Blocks.GRASS_BLOCK.defaultBlockState() : filtre(fond)) : filtre(solEtat);
        pos.setY(c.sol() + 1);
        final boolean neige = level.getBlockState(pos).is(Blocks.SNOW);

        // Ce que la colonne devient, du bas vers le haut : y → état
        final Map<Integer, BlockState> ecrit = new LinkedHashMap<>();
        boolean remblai = false;
        if (cible < c.sol() && !eau)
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
                if (!retirable(level, pos, ignore))
                {
                    break;
                }
                ecrit.put(y, Blocks.AIR.defaultBlockState());
            }
        }
        else if (cible > base)
        {
            remblai = true;
            for (int y = eau ? base + 1 : base; y < cible; y++)
            {
                if (!ecrivable(level, pos.setY(y), ignore))
                {
                    continue;
                }
                final boolean dansLEau = eau && y > base;
                ecrit.put(y, cible - y <= SOUS_PEAU ? sous(peau) : dansLEau ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.STONE.defaultBlockState());
            }
        }
        if (cible != c.sol() || eau)
        {
            if (ecrivable(level, pos.setY(cible), ignore))
            {
                ecrit.put(cible, peau);
            }
            // Herbes et fleurs au-dessus du nouveau sol (les arbres sont abattus à part)
            for (int y = cible + 1; y <= Math.max(cible, c.sol()) + 2; y++)
            {
                final BlockState s = level.getBlockState(pos.setY(y));
                if (!s.isAir() && s.getFluidState().isEmpty() && !s.is(BlockTags.LOGS) && !(s.getBlock() instanceof LeavesBlock)
                      && Terrain.clearable(level, pos, s) && !pos.equals(ignore))
                {
                    ecrit.put(y, Blocks.AIR.defaultBlockState());
                }
            }
            if (neige && ecrivable(level, pos.setY(cible + 1), ignore))
            {
                ecrit.put(cible + 1, Blocks.SNOW.defaultBlockState());
            }
        }

        if (c.nature() == Sol.Nature.SOUTENEMENT)
        {
            // La face que le plan met à nu, côté par côté : au-dessus du nouveau sol de la voisine, sauf ce qui était déjà
            // à nu avant (au-dessus de l'ancien sol de la voisine et sous l'ancien sol de la colonne)
            final java.util.TreeSet<Integer> face = new java.util.TreeSet<>();
            final int bas = cible - Config.TERRA_MUR_MAX.get();
            for (final int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            {
                final long k = cle(x + d[0], z + d[1]);
                final Integer v = parCle.get(k);
                final int fin = v != null ? v : Terrain.probe(level, x + d[0], z + d[1]).ground();
                final int avant = v != null ? origines.getOrDefault(k, v) : fin;
                for (int y = Math.max(fin + 1, bas); y < cible; y++)
                {
                    if (y <= avant || y > c.sol())
                    {
                        face.add(y);
                    }
                }
            }
            final boolean sable = sableDuMur != null ? sableDuMur : peau.is(BlockTags.SAND);
            for (final int y : face)
            {
                final BlockState s = etat(level, ecrit, pos.setY(y));
                if (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Tags.Blocks.GRAVELS) || ecrit.containsKey(y) && !s.isAir())
                {
                    ecrit.put(y, sable ? Blocks.SANDSTONE.defaultBlockState()
                                       : Math.floorMod(Long.hashCode(BlockPos.asLong(x, y, z) * 0x9E3779B97F4A7C15L), 5) == 0
                                         ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
                }
            }
        }

        // Semelle : la plateforme ne repose jamais sur une grotte ; une peau qui tombe ne repose jamais sur du vide
        final boolean plateforme = c.nature() == Sol.Nature.PLATEFORME || c.nature() == Sol.Nature.SOUTENEMENT && cible == plateau;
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

        final List<RouteStep> pas = new ArrayList<>(ecrit.size());
        ecrit.forEach((y, s) -> pas.add(new RouteStep(new BlockPos(x, y, z), s)));
        // Du bas vers le haut pour un remblai, du haut vers le bas pour un déblai
        pas.sort((a, b) -> cible >= c.sol() ? Integer.compare(a.pos().getY(), b.pos().getY()) : Integer.compare(b.pos().getY(), a.pos().getY()));
        return new Colonne(pas, base, remblai);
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

    /** Une case qu'un remblai peut remplir : vide, fluide, dégageable ou naturelle, jamais un bloc de joueur ni la hutte. */
    private static boolean ecrivable(final ServerLevel level, final BlockPos pos, @Nullable final BlockPos ignore)
    {
        if (pos.equals(ignore))
        {
            return false;
        }
        final BlockState s = level.getBlockState(pos);
        return !s.hasBlockEntity() && (s.isAir() || !s.getFluidState().isEmpty() || Terrain.natural(s) || Terrain.clearable(level, pos, s));
    }

    /** La peau recopiée (arbitrage 17) : seulement les sols communs, sinon de la pierre. */
    public static BlockState filtre(final BlockState s)
    {
        if (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.SNOW) || s.is(BlockTags.TERRACOTTA)
              || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Tags.Blocks.GRAVELS) || s.is(Tags.Blocks.SANDSTONE_BLOCKS))
        {
            return s.is(Blocks.POWDER_SNOW) ? Blocks.SNOW_BLOCK.defaultBlockState() : s;
        }
        return Blocks.STONE.defaultBlockState();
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
        if (peau.is(BlockTags.BASE_STONE_OVERWORLD))
        {
            return peau;
        }
        return Blocks.DIRT.defaultBlockState();
    }

    /** Abat un arbre entier : tronc rappelé tant qu'il en reste (arbitrage 7), puis feuilles orphelines, en plusieurs passes. */
    private static Set<Long> abattreArbre(final ServerLevel level, final BlockPos pied)
    {
        final Block bois = level.getBlockState(pied).getBlock();
        final Set<Long> buches = new HashSet<>();
        TreeFelling.trunk(level, pied, buches);
        boolean pousse = true;
        while (pousse && buches.size() < MAX_BUCHES)
        {
            pousse = false;
            for (final long b : List.copyOf(buches))
            {
                final BlockPos at = BlockPos.of(b);
                for (final BlockPos pres : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
                {
                    if (!buches.contains(pres.asLong()) && level.getBlockState(pres).is(bois)
                          && (pres.getX() == at.getX() && pres.getZ() == at.getZ() || Terrain.treeLog(level, pres)))
                    {
                        TreeFelling.trunk(level, pres.immutable(), buches);
                        pousse = true;
                    }
                }
            }
        }
        Set<Long> retires = new HashSet<>(buches);
        Set<Long> feuilles = new HashSet<>();
        TreeFelling.orphans(level, buches, feuilles);
        for (final long b : buches)
        {
            level.setBlock(BlockPos.of(b), Blocks.AIR.defaultBlockState(), DRAPEAUX);
        }
        // Les feuilles au-delà du plafond de TreeFelling.orphans : on repart de ce qui vient de partir
        for (int passe = 0; passe < 8 && !feuilles.isEmpty(); passe++)
        {
            for (final long f : feuilles)
            {
                level.setBlock(BlockPos.of(f), Blocks.AIR.defaultBlockState(), DRAPEAUX);
            }
            retires.addAll(feuilles);
            final Set<Long> encore = new HashSet<>();
            TreeFelling.orphans(level, feuilles, encore);
            encore.removeAll(retires);
            feuilles = encore;
        }
        return buches;
    }

    private static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }
}
