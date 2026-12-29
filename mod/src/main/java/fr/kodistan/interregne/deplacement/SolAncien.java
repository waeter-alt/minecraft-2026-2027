package fr.kodistan.interregne.deplacement;

import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.ArbresEmprise;
import fr.kodistan.interregne.colony.PlacementOverlap;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.SolAuto;
import fr.kodistan.interregne.terrain.Terrassier;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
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

/**
 * Le terrain des deux emplacements. À l'ancien, un sol du biome et non le relief d'origine (décision de Duncan) : raccordé aux
 * bords, plein, avec l'eau qui reste chez elle. Au nouveau, le même sol automatique et le même abattage qu'à une pose.
 */
public final class SolAncien
{
    private static final int PASSES = 400;
    /** Profondeur de terre ou de sable sous la peau. */
    private static final int COUCHE = 3;
    /** Jusqu'où on descend chercher le terrain sous un bâtiment qui ne le touchait pas (pilotis, grotte). */
    private static final int DESCENTE = 16;
    private static final int EAU_CHERCHEE = 48;
    /** Jusqu'où une cave est suivie hors de l'emprise, pour savoir si quelqu'un s'en sert. */
    private static final int CAVE = 8;
    /** Hauteur à partir de laquelle un vide enterré est une pièce. */
    private static final int DEBOUT = 2;

    private SolAncien()
    {
    }

    /** Une colonne que le bâtiment occupait. */
    private static final class Colonne
    {
        final int x;
        final int z;
        int bas = Integer.MAX_VALUE;
        int haut = Integer.MIN_VALUE;
        final Set<Integer> prises = new HashSet<>();
        /** Le premier bloc en place sous ce que le bâtiment a quitté. */
        int reste;
        /** Ce bloc est à quelqu'un : ni couvert de trop près, ni remplacé. */
        boolean ouvrage;
        /** Le premier bloc en place au-dessus : pont, avancée, voûte. */
        int plafond;
        /** Un trou du sous-sol, avec le terrain ou un ouvrage posé juste dessus. */
        boolean enterree;
        /** Une cave de quelqu'un est dessous : on referme son toit sans la combler. */
        boolean salle;
        int attendu;
        /** Le bâtiment avait pris le sol : hauteur à calculer. */
        boolean ouverte;
        /** Le bâtiment était posé sur ce sol, resté en place : seule sa peau est à rendre. */
        boolean couverte;
        double hauteur;
        double eau;
        int sommet;
        boolean lac;

        Colonne(final int x, final int z)
        {
            this.x = x;
            this.z = z;
        }
    }

    /** Une colonne de terrain en place, qui sert de modèle. */
    private record Repere(int x, int z, int sol, boolean eau, @Nullable BlockState peau, boolean neige)
    {
    }

    private record Peau(BlockState etat, boolean neige)
    {
    }

    /** La surface attendue d'une colonne, lue en descendant de {@code haut}. */
    private record Attendu(int x, int z, int haut, int sol)
    {
    }

    /**
     * Ce qui a été refait, pour le contrôle.
     *
     * @param attendus  la surface de chaque colonne
     * @param laissees  cases quittées restées vides exprès, au-dessus du coffre de quelqu'un
     * @param ouvrages  ce qui était à quelqu'un dans ces colonnes, avant
     */
    public record Rendu(Map<BlockPos, Integer> sommets, Set<BlockPos> lacs, List<Attendu> attendus, Set<BlockPos> laissees,
                        Map<BlockPos, BlockState> ouvrages)
    {
    }

    private static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ancien emplacement

    /**
     * Comble ce que le bâtiment et son sous-sol ont quitté.
     *
     * @param retirees cases vidées ({@link CaptureBatiment#prises} et {@link SousSol#prises})
     * @param plateau  hauteur du sol du bâtiment ({@link CaptureBatiment#plateau})
     */
    public static Rendu rendre(final ServerLevel level, final Collection<BlockPos> retirees, final int plateau)
    {
        final Map<Long, Colonne> colonnes = new LinkedHashMap<>();
        for (final BlockPos p : retirees)
        {
            final Colonne c = colonnes.computeIfAbsent(cle(p.getX(), p.getZ()), k -> new Colonne(p.getX(), p.getZ()));
            c.bas = Math.min(c.bas, p.getY());
            c.haut = Math.max(c.haut, p.getY());
            c.prises.add(p.getY());
        }
        final Map<BlockPos, BlockState> ouvrages = ouvrages(level, colonnes.values(), plateau);
        final Map<Long, Repere> reperes = new LinkedHashMap<>();
        for (final Colonne c : colonnes.values())
        {
            c.plafond = plafond(level, c);
            final BlockState dessus = level.getBlockState(new BlockPos(c.x, c.haut + 1, c.z));
            c.enterree = c.plafond == c.haut + 1 && (c.haut <= plateau || !dessus.getFluidState().isEmpty());
            final Terrain.Probe sol = c.enterree ? Terrain.probe(level, c.x, c.z) : descendre(level, c.x, c.z, c.haut);
            c.reste = sol.ground();
            c.ouvrage = sol.blocked();
            // Une hutte d'un bloc n'a pas de sol à elle
            c.ouverte = !c.enterree && retirees.size() > 1 && c.reste < plateau && !(c.bas > plateau && commeDehors(level, c, colonnes));
            c.hauteur = plateau;
            if (!c.ouverte)
            {
                final Repere ici = repere(level, c.x, c.z, sol);
                c.couverte = !c.enterree && ici != null && !ici.eau() && c.plafond > c.reste + 1 && c.prises.contains(c.reste + 1);
                // Sous un mur, l'herbe a tourné en terre et la neige ne tombe pas : ce sol n'apprend que sa hauteur
                reperes.put(cle(c.x, c.z), c.couverte ? new Repere(c.x, c.z, ici.sol(), false, null, false) : ici);
            }
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final int x = c.x + d.getStepX();
                final int z = c.z + d.getStepZ();
                if (!colonnes.containsKey(cle(x, z)))
                {
                    reperes.computeIfAbsent(cle(x, z), k -> repere(level, x, z, sonder(level, x, z, c.haut)));
                }
            }
        }
        raccorder(colonnes.values().stream().filter(c -> c.ouverte).toList(), colonnes, reperes);
        for (final Colonne c : colonnes.values())
        {
            c.attendu = c.ouverte ? borner(level, c) : c.reste;
            if (c.ouverte && c.ouvrage && base(level, c) > c.sommet)
            {
                // Quelque chose affleure : c'est lui le sol
                c.ouverte = false;
            }
        }
        final List<Colonne> ouvertes = colonnes.values().stream().filter(c -> c.ouverte).toList();
        salles(level, ouvertes, colonnes);
        final int niveau = eaux(ouvertes, colonnes, reperes);
        final int lit = lit(level, reperes, niveau);

        final Map<BlockPos, Integer> sommets = new HashMap<>();
        final Set<BlockPos> lacs = new LinkedHashSet<>();
        final List<Attendu> attendus = new ArrayList<>();
        final Set<BlockPos> laissees = new HashSet<>();
        final List<Repere> modeles = reperes.values().stream().filter(r -> r != null && r.peau() != null).toList();
        for (final Colonne c : colonnes.values())
        {
            final BlockPos ici = new BlockPos(c.x, 0, c.z);
            if (!c.ouverte)
            {
                c.sommet = c.reste;
                if (c.couverte)
                {
                    habiller(level, c, peau(level, modeles, c));
                }
            }
            else if (c.lac)
            {
                c.sommet = niveau;
                c.attendu = niveau;
                lacs.add(ici);
                remplir(level, c, lit, new Peau(fond(modeles, level, c), false), false);
                noyer(level, c, niveau);
            }
            else
            {
                c.attendu = borner(level, c);
                final boolean surface = c.plafond > c.sommet + 1;
                remplir(level, c, c.sommet, surface ? peau(level, modeles, c) : new Peau(Blocks.STONE.defaultBlockState(), false), surface);
                if (c.ouvrage && !couvrable(level, c) && c.prises.contains(c.reste + 1))
                {
                    laissees.add(ici.atY(c.reste + 1));
                }
            }
            reboucher(level, c);
            sommets.put(ici, c.sommet);
            if (!c.enterree)
            {
                attendus.add(new Attendu(c.x, c.z, Math.max(c.haut, c.attendu), c.attendu));
            }
        }
        nettoyer(level, retirees, colonnes);
        return new Rendu(sommets, lacs, attendus, laissees, ouvrages);
    }

    /** Un bloc que quelqu'un a posé : ni terrain, ni végétation sauvage. */
    private static boolean ouvrage(final ServerLevel level, final BlockPos p, final BlockState s)
    {
        return !s.isAir() && !Terrain.natural(s) && !Terrain.clearable(level, p, s);
    }

    /** Un vide, de l'eau ou une herbe : ce qu'on peut combler. */
    private static boolean creux(final ServerLevel level, final BlockPos p)
    {
        final BlockState s = level.getBlockState(p);
        return !SousSol.plein(level, p, s) && !ouvrage(level, p, s);
    }

    private static Map<BlockPos, BlockState> ouvrages(final ServerLevel level, final Collection<Colonne> colonnes, final int plateau)
    {
        final Map<BlockPos, BlockState> ouvrages = new HashMap<>();
        for (final Colonne c : colonnes)
        {
            for (int y = Math.max(level.getMinBuildHeight(), Math.min(c.bas, plateau) - DESCENTE - 1); y <= Math.max(c.haut, plateau) + 2; y++)
            {
                final BlockPos p = new BlockPos(c.x, y, c.z);
                final BlockState s = level.getBlockState(p);
                if (ouvrage(level, p, s))
                {
                    ouvrages.put(p, s);
                }
            }
        }
        return ouvrages;
    }

    /** {@link Integer#MAX_VALUE} à ciel ouvert. */
    private static int plafond(final ServerLevel level, final Colonne c)
    {
        final int haut = level.getHeight(Heightmap.Types.WORLD_SURFACE, c.x, c.z);
        for (int y = c.haut + 1; y < haut; y++)
        {
            final BlockPos p = new BlockPos(c.x, y, c.z);
            if (!Terrain.clearable(level, p, level.getBlockState(p)))
            {
                return y;
            }
        }
        return Integer.MAX_VALUE;
    }

    /** Comme {@link Terrain#probe}, mais depuis {@code haut} : ce qui passe au-dessus n'est pas le sol. */
    private static Terrain.Probe descendre(final ServerLevel level, final int x, final int z, final int haut)
    {
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return Terrain.Probe.UNKNOWN;
        }
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, haut, z);
        BlockState s = level.getBlockState(p);
        while (p.getY() > level.getMinBuildHeight() && !Terrain.submergedPlant(s) && Terrain.clearable(level, p, s))
        {
            p.move(Direction.DOWN);
            s = level.getBlockState(p);
        }
        final boolean eau = s.getBlock() instanceof LiquidBlock || Terrain.submergedPlant(s);
        return new Terrain.Probe(p.getY(), !eau && !Terrain.natural(s), eau, true);
    }

    /** Le sol d'une colonne d'à côté, sous le pont qui la couvrirait à cette hauteur. */
    private static Terrain.Probe sonder(final ServerLevel level, final int x, final int z, final int haut)
    {
        if (!level.hasChunk(x >> 4, z >> 4) || level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 <= haut)
        {
            return Terrain.probe(level, x, z);
        }
        final BlockPos p = new BlockPos(x, haut, z);
        final BlockState s = level.getBlockState(p);
        if (Terrain.clearable(level, p, s))
        {
            return descendre(level, x, z, haut);
        }
        return ouvrage(level, p, s) ? Terrain.Probe.UNKNOWN : Terrain.probe(level, x, z);
    }

    /** Le bâtiment passait au-dessus sans toucher le sol, qui est au niveau du dehors : ce n'est pas un trou. */
    private static boolean commeDehors(final ServerLevel level, final Colonne c, final Map<Long, Colonne> colonnes)
    {
        for (final Direction d : Direction.Plane.HORIZONTAL)
        {
            final int x = c.x + d.getStepX();
            final int z = c.z + d.getStepZ();
            if (!colonnes.containsKey(cle(x, z)))
            {
                final Terrain.Probe sol = sonder(level, x, z, c.haut);
                if (sol.loaded() && sol.ground() <= c.reste)
                {
                    return true;
                }
            }
        }
        return false;
    }

    /** La surface ne descend pas sous le sol en place et ne traverse pas ce qui est au-dessus. */
    private static int borner(final ServerLevel level, final Colonne c)
    {
        if (!c.ouvrage)
        {
            c.sommet = Math.max(c.sommet, c.reste);
        }
        if (c.plafond != Integer.MAX_VALUE)
        {
            final BlockPos p = new BlockPos(c.x, c.plafond, c.z);
            c.sommet = Math.min(c.sommet, ouvrage(level, p, level.getBlockState(p)) ? c.plafond - 1 : Math.max(c.haut, c.reste));
        }
        return c.sommet;
    }

    /** Un plancher se couvre ; un coffre garde de quoi s'ouvrir, une torche sa place. */
    private static boolean couvrable(final ServerLevel level, final Colonne c)
    {
        final BlockPos p = new BlockPos(c.x, c.reste, c.z);
        return level.getBlockEntity(p) == null && level.getBlockState(p).isCollisionShapeFullBlock(level, p);
    }

    private static int base(final ServerLevel level, final Colonne c)
    {
        return c.reste + (couvrable(level, c) ? 1 : 2);
    }

    /** Les vides sous le bâtiment où quelqu'un a posé quelque chose, même hors de l'emprise. */
    private static void salles(final ServerLevel level, final List<Colonne> ouvertes, final Map<Long, Colonne> colonnes)
    {
        if (ouvertes.isEmpty())
        {
            return;
        }
        BoundingBox zone = null;
        for (final Colonne c : ouvertes)
        {
            final int haut = sousLeToit(c);
            final BoundingBox b = new BoundingBox(c.x, Math.max(level.getMinBuildHeight(), haut - DESCENTE), c.z, c.x, haut, c.z);
            zone = zone == null ? b : CaptureBatiment.union(zone, b);
        }
        zone = zone.inflatedBy(CAVE, 0, CAVE);
        final Map<BlockPos, Boolean> connues = new HashMap<>();
        for (final Colonne c : ouvertes)
        {
            final BlockPos depart = new BlockPos(c.x, sousLeToit(c), c.z);
            if (!connues.containsKey(depart) && vide(level, depart, colonnes))
            {
                boolean habitee = false;
                final Set<BlockPos> piece = new HashSet<>(Set.of(depart));
                final Deque<BlockPos> file = new ArrayDeque<>(piece);
                while (!file.isEmpty())
                {
                    final BlockPos p = file.poll();
                    for (final Direction d : Direction.values())
                    {
                        final BlockPos q = p.relative(d);
                        if (!zone.isInside(q) || piece.contains(q) || !level.hasChunkAt(q))
                        {
                            continue;
                        }
                        if (ouvrage(level, q, level.getBlockState(q)))
                        {
                            habitee = true;
                        }
                        else if (vide(level, q, colonnes))
                        {
                            piece.add(q);
                            file.add(q);
                        }
                    }
                }
                for (final BlockPos p : piece)
                {
                    connues.put(p, habitee);
                }
            }
            c.salle = connues.getOrDefault(depart, false);
        }
    }

    /** La case juste sous ce qui sera comblé. */
    private static int sousLeToit(final Colonne c)
    {
        return Math.min(c.bas, c.sommet + 1) - 1;
    }

    /** Un vide sec et couvert, que le bâtiment n'occupait pas. */
    private static boolean vide(final ServerLevel level, final BlockPos p, final Map<Long, Colonne> colonnes)
    {
        final Colonne c = colonnes.get(cle(p.getX(), p.getZ()));
        final boolean couvert = c == null || !c.ouverte ? p.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) - 1 : p.getY() <= c.sommet;
        return couvert && (c == null || !c.prises.contains(p.getY())) && level.getFluidState(p).isEmpty() && creux(level, p);
    }

    /** Les cases quittées sous le sol en place, ou sous l'ouvrage de quelqu'un. Rien d'autre n'est touché. */
    private static void reboucher(final ServerLevel level, final Colonne c)
    {
        final BlockPos dessus = new BlockPos(c.x, c.haut + 1, c.z);
        boolean noye = c.enterree && level.getFluidState(dessus).is(FluidTags.WATER);
        for (int y = Math.min(c.haut, c.reste - 1); y >= c.bas; y--)
        {
            final BlockPos p = new BlockPos(c.x, y, c.z);
            if (!c.prises.contains(y) || !creux(level, p))
            {
                noye = false;
                continue;
            }
            if (!level.getFluidState(p).isSource())
            {
                ecrire(level, p, noye ? Blocks.WATER.defaultBlockState() : SousSol.roche(level, p));
            }
        }
    }

    /** Null si la colonne n'apprend rien : bâtiment ou muraille d'à côté, terrain pas chargé. */
    @Nullable
    private static Repere repere(final ServerLevel level, final int x, final int z, final Terrain.Probe sol)
    {
        if (!sol.loaded() || sol.blocked())
        {
            return null;
        }
        final BlockPos p = new BlockPos(x, sol.ground(), z);
        final BlockState s = level.getBlockState(p);
        return new Repere(x, z, sol.ground(), sol.water(), sol.water() || !SousSol.plein(level, p, s) && !s.is(Blocks.DIRT_PATH) ? null : Terrassier.filtre(s),
          level.getBlockState(p.above()).is(Blocks.SNOW));
    }

    /** Une surface tendue entre les bords, comme une toile : plate entre bords plats, en pente douce entre bords inégaux. */
    private static void raccorder(final List<Colonne> ouvertes, final Map<Long, Colonne> colonnes, final Map<Long, Repere> reperes)
    {
        for (int passe = 0; passe < PASSES; passe++)
        {
            double ecart = 0;
            for (final Colonne c : ouvertes)
            {
                double hauteurs = 0;
                double eaux = 0;
                int n = 0;
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final long k = cle(c.x + d.getStepX(), c.z + d.getStepZ());
                    final Colonne voisine = colonnes.get(k);
                    final Repere r = reperes.get(k);
                    if (voisine != null && voisine.ouverte)
                    {
                        hauteurs += voisine.hauteur;
                        eaux += voisine.eau;
                        n++;
                    }
                    else if (r != null)
                    {
                        hauteurs += r.sol();
                        eaux += r.eau() ? 1 : 0;
                        n++;
                    }
                }
                if (n > 0)
                {
                    ecart = Math.max(ecart, Math.max(Math.abs(c.hauteur - hauteurs / n), Math.abs(c.eau - eaux / n)));
                    c.hauteur = hauteurs / n;
                    c.eau = eaux / n;
                }
            }
            if (ecart < 0.005)
            {
                break;
            }
        }
        ouvertes.forEach(c -> c.sommet = (int) Math.round(c.hauteur));
    }

    /**
     * Où l'eau revient : là où elle entoure surtout la colonne, et seulement si rien autour n'est plus bas qu'elle. Partout
     * ailleurs, la terre monte au moins à son niveau.
     *
     * @return le niveau de l'eau, sans objet s'il n'y en a pas
     */
    private static int eaux(final List<Colonne> ouvertes, final Map<Long, Colonne> colonnes, final Map<Long, Repere> reperes)
    {
        final Map<Integer, Integer> niveaux = new HashMap<>();
        reperes.values().stream().filter(r -> r != null && r.eau()).forEach(r -> niveaux.merge(r.sol(), 1, Integer::sum));
        final int niveau = niveaux.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(Integer.MIN_VALUE);
        // Ni dans une cave, ni par-dessus un pont
        ouvertes.forEach(c -> c.lac = c.eau > 0.5 && !c.salle && c.plafond > niveau);
        boolean change = true;
        while (change)
        {
            change = false;
            for (final Colonne c : ouvertes)
            {
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    final long k = cle(c.x + d.getStepX(), c.z + d.getStepZ());
                    final Colonne voisine = colonnes.get(k);
                    final Repere r = reperes.get(k);
                    final boolean ouverte = voisine != null && voisine.ouverte;
                    if (c.lac && !ouverte && (r == null || r.sol() < niveau))
                    {
                        c.lac = false;
                        c.sommet = niveau;
                        change = true;
                    }
                    if (!c.lac)
                    {
                        final int eau = ouverte ? voisine.lac ? niveau : Integer.MIN_VALUE : r != null && r.eau() ? r.sol() : Integer.MIN_VALUE;
                        if (eau > c.sommet)
                        {
                            c.sommet = eau;
                            change = true;
                        }
                    }
                }
            }
        }
        return niveau;
    }

    /** Le fond de l'eau d'à côté. */
    private static int lit(final ServerLevel level, final Map<Long, Repere> reperes, final int niveau)
    {
        int somme = 0;
        int n = 0;
        for (final Repere r : reperes.values())
        {
            if (r != null && r.eau())
            {
                BlockPos p = new BlockPos(r.x(), r.sol(), r.z());
                while (p.getY() > r.sol() - EAU_CHERCHEE && !level.getFluidState(p).isEmpty())
                {
                    p = p.below();
                }
                somme += p.getY();
                n++;
            }
        }
        return n == 0 ? niveau - 1 : Math.min(niveau - 1, Math.round((float) somme / n));
    }

    /**
     * Rend pleine la colonne jusqu'à {@code sommet} : ce que le bâtiment a quitté, et le vide qu'il cachait dessous. Une cave
     * habitée garde sa hauteur, sous un toit refermé ; un bloc posé par quelqu'un n'est jamais remplacé.
     */
    private static void remplir(final ServerLevel level, final Colonne c, final int sommet, final Peau peau, final boolean surface)
    {
        int bas = Math.min(c.bas, sommet + 1);
        if (c.ouvrage)
        {
            bas = Math.max(bas, base(level, c));
        }
        else if (surface)
        {
            final int limite = Math.max(level.getMinBuildHeight() + 1, bas - DESCENTE);
            int fond = bas;
            while (fond > limite && creux(level, new BlockPos(c.x, fond - 1, c.z)))
            {
                fond--;
            }
            if (!c.salle || bas - fond < DEBOUT)
            {
                bas = fond;
            }
        }
        if (bas > sommet && creux(level, new BlockPos(c.x, sommet, c.z)))
        {
            bas = sommet;
        }
        for (int y = surface ? Math.min(bas, sommet - COUCHE) : bas; y <= sommet; y++)
        {
            final BlockPos p = new BlockPos(c.x, y, c.z);
            final BlockState la = level.getBlockState(p);
            // Une terre nue en surface, une herbe enterrée : le plan et le comblement en laissent
            final boolean nue = surface && y == sommet && (la.is(Blocks.DIRT) || la.is(Blocks.COARSE_DIRT));
            final boolean enterree = surface && y < sommet && la.hasProperty(SnowyDirtBlock.SNOWY);
            if (nue || enterree || y >= bas && creux(level, p))
            {
                final int profondeur = sommet - y;
                ecrire(level, p, tenu(level, p, !surface || profondeur > COUCHE ? SousSol.roche(level, p) : profondeur == 0 ? peau.etat() : dessous(peau.etat(), profondeur)));
            }
        }
        if (surface)
        {
            enneiger(level, new BlockPos(c.x, sommet, c.z), peau);
        }
    }

    /** La terre nue laissée sous les murs redevient le sol d'autour. */
    private static void habiller(final ServerLevel level, final Colonne c, final Peau peau)
    {
        final BlockPos p = new BlockPos(c.x, c.reste, c.z);
        final BlockState s = level.getBlockState(p);
        if (s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT))
        {
            ecrire(level, p, tenu(level, p, peau.etat()));
        }
        if (plein(level, p))
        {
            enneiger(level, p, peau);
        }
    }

    private static void enneiger(final ServerLevel level, final BlockPos p, final Peau peau)
    {
        final BlockPos dessus = p.above();
        if (peau.neige() && level.getBlockState(dessus).isAir())
        {
            ecrire(level, dessus, Blocks.SNOW.defaultBlockState());
        }
        final BlockState s = level.getBlockState(p);
        if (s.hasProperty(SnowyDirtBlock.SNOWY))
        {
            ecrire(level, p, s.setValue(SnowyDirtBlock.SNOWY, level.getBlockState(dessus).is(BlockTags.SNOW)));
        }
    }

    /** Du sable au-dessus d'une cave tomberait dedans. */
    private static BlockState tenu(final ServerLevel level, final BlockPos p, final BlockState s)
    {
        if (!(s.getBlock() instanceof FallingBlock) || !FallingBlock.isFree(level.getBlockState(p.below())))
        {
            return s;
        }
        return s.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE.defaultBlockState() : s.is(BlockTags.SAND) ? Blocks.SANDSTONE.defaultBlockState() : SousSol.roche(level, p);
    }

    private static boolean plein(final ServerLevel level, final BlockPos p)
    {
        return SousSol.plein(level, p, level.getBlockState(p));
    }

    private static void noyer(final ServerLevel level, final Colonne c, final int niveau)
    {
        for (int y = niveau; y > level.getMinBuildHeight(); y--)
        {
            final BlockPos p = new BlockPos(c.x, y, c.z);
            if (plein(level, p) || ouvrage(level, p, level.getBlockState(p)))
            {
                return;
            }
            if (!level.getFluidState(p).isSource())
            {
                ecrire(level, p, Blocks.WATER.defaultBlockState());
            }
        }
    }

    private static void ecrire(final ServerLevel level, final BlockPos p, final BlockState s)
    {
        if (level.getBlockState(p) != s)
        {
            level.setBlock(p, s, CaptureBatiment.DRAPEAUX);
        }
    }

    private static BlockState dessous(final BlockState peau, final int profondeur)
    {
        if (peau.is(BlockTags.DIRT) || peau.is(BlockTags.SNOW))
        {
            return Blocks.DIRT.defaultBlockState();
        }
        if (peau.is(BlockTags.SAND) && profondeur == COUCHE)
        {
            return (peau.is(Blocks.RED_SAND) ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
        }
        return peau;
    }

    /** La peau des alentours, les plus proches comptant le plus ; celle du biome si rien n'est resté autour. */
    private static Peau peau(final ServerLevel level, final List<Repere> modeles, final Colonne c)
    {
        final Map<BlockState, Double> votes = new HashMap<>();
        double neige = 0;
        double total = 0;
        for (final Repere r : modeles)
        {
            final double dx = r.x() - c.x;
            final double dz = r.z() - c.z;
            final double poids = 1 / (1 + dx * dx + dz * dz);
            votes.merge(r.peau(), poids, Double::sum);
            total += poids;
            neige += r.neige() ? poids : 0;
        }
        if (votes.isEmpty())
        {
            return duBiome(level, new BlockPos(c.x, c.sommet, c.z));
        }
        final BlockState etat = votes.entrySet().stream()
                                  .max(Map.Entry.<BlockState, Double>comparingByValue().thenComparing(e -> -Block.getId(e.getKey()))).get().getKey();
        return new Peau(etat, neige > total / 2);
    }

    private static BlockState fond(final List<Repere> modeles, final ServerLevel level, final Colonne c)
    {
        final BlockState peau = peau(level, modeles, c).etat();
        return peau.is(BlockTags.SAND) ? peau : Blocks.DIRT.defaultBlockState();
    }

    private static Peau duBiome(final ServerLevel level, final BlockPos p)
    {
        final Holder<Biome> biome = level.getBiome(p);
        final Block bloc = biome.is(BiomeTags.IS_BADLANDS) ? Blocks.RED_SAND
          : biome.is(Tags.Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BEACH) ? Blocks.SAND : Blocks.GRASS_BLOCK;
        return new Peau(bloc.defaultBlockState(), biome.value().coldEnoughToSnow(p));
    }

    /** Les herbes sans sol disparaissent, les clôtures d'à côté se referment. */
    private static void nettoyer(final ServerLevel level, final Collection<BlockPos> retirees, final Map<Long, Colonne> colonnes)
    {
        final Set<BlockPos> bords = new LinkedHashSet<>();
        for (final BlockPos p : retirees)
        {
            for (final Direction d : Direction.values())
            {
                bords.add(p.relative(d));
            }
        }
        colonnes.values().forEach(c -> bords.add(new BlockPos(c.x, c.sommet + 1, c.z)));
        CaptureBatiment.sansButin(() -> bords.stream().sorted(Comparator.comparingInt(BlockPos::getY)).forEach(p -> {
            final BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty() && s.canBeReplaced())
            {
                return;
            }
            if (!s.canSurvive(level, p))
            {
                // Ce qui est à quelqu'un est parti avec le bâtiment ; il ne reste ici que de la végétation
                if (Terrain.clearable(level, p, s))
                {
                    ecrire(level, p, Blocks.AIR.defaultBlockState());
                }
                return;
            }
            final BlockState ajuste = Block.updateFromNeighbourShapes(s, level, p);
            if (ajuste != s && ajuste.is(s.getBlock()))
            {
                ecrire(level, p, ajuste);
            }
        }));
    }

    /**
     * Les défauts de l'ancien emplacement : bloc de quelqu'un changé, trou ou pilier en surface, colonne creuse, reste de
     * bâtiment, eau qui s'échappe. Vide si tout va bien.
     */
    public static List<String> controler(final ServerLevel level, final Collection<BlockPos> retirees, final Rendu rendu)
    {
        final List<String> defauts = new ArrayList<>();
        rendu.ouvrages().forEach((p, avant) -> {
            if (!level.getBlockState(p).is(avant.getBlock()))
            {
                defauts.add("bloc de quelqu'un changé en " + p.toShortString() + " : " + avant + " devenu " + level.getBlockState(p));
            }
        });
        for (final Attendu a : rendu.attendus())
        {
            final Terrain.Probe sol = descendre(level, a.x(), a.z(), a.haut());
            // Un bloc de quelqu'un qui affleure peut laisser une marche
            if (sol.ground() < a.sol() - (sol.blocked() ? 1 : 0))
            {
                defauts.add("trou en " + a.x() + " " + a.z() + " : sol à " + sol.ground() + ", attendu à " + a.sol());
            }
            else if (sol.ground() > a.sol() && !sol.blocked())
            {
                defauts.add("pilier en " + a.x() + " " + a.z() + " : sol à " + sol.ground() + ", attendu à " + a.sol());
            }
        }
        for (final BlockPos p : retirees)
        {
            final BlockPos ici = new BlockPos(p.getX(), 0, p.getZ());
            final int sommet = rendu.sommets().get(ici);
            final BlockState s = level.getBlockState(p);
            final boolean lac = rendu.lacs().contains(ici);
            if (p.getY() <= sommet && !rendu.laissees().contains(p) && !SousSol.plein(level, p, s) && !(lac && s.getFluidState().isSource()) && !s.getFluidState().is(FluidTags.WATER))
            {
                defauts.add("creux en " + p.toShortString() + " : " + s);
            }
            else if (p.getY() > sommet && !Terrain.clearable(level, p, s))
            {
                defauts.add("reste en " + p.toShortString() + " : " + s);
            }
            if (s.getFluidState().is(FluidTags.WATER))
            {
                for (final Direction d : Direction.Plane.HORIZONTAL)
                {
                    if (level.getBlockState(p.relative(d)).isAir())
                    {
                        defauts.add("eau ouverte en " + p.toShortString());
                    }
                }
            }
        }
        return defauts;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Nouvel emplacement

    /**
     * Le sol automatique et l'abattage d'une pose, à appeler une fois l'ancien bâtiment retiré et avant de poser. Un refus du
     * terrain doit avoir été vérifié avant ({@link SolAuto#refus} avec {@link #sansLe}) : ici il est seulement noté.
     */
    public static void preparerArrivee(final ServerLevel level, final IColony colony, final List<IBuilding> ensemble, final Transformation t)
    {
        final IBuilding racine = ensemble.getFirst();
        if (CaptureBatiment.seulBloc(racine))
        {
            return;
        }
        final Blueprint plan = CaptureBatiment.plan(level, racine, CaptureBatiment.sens(racine).rotate(t.rotation()));
        if (plan == null)
        {
            throw new CaptureBatiment.PlanIntrouvable(racine);
        }
        final String chemin = PlacementOverlap.cheminNiveau(racine.getBlueprintPath(), Math.max(1, racine.getBuildingLevel()));
        final SolAuto.Etude etude = SolAuto.etudier(level, sansLe(colony, ensemble), plan, racine.getStructurePack(),
          chemin == null ? racine.getBlueprintPath() : chemin, t.nouvelleAncre(), plan.getRotationMirror());
        if (!etude.pourLEau())
        {
            final Sol.Plan sol = etude.plan();
            if (sol.refus())
            {
                InterregneMod.LOGGER.warn("Déplacement : sol refusé en {} ({}), bâtiment posé sur le terrain tel quel", t.nouvelleAncre(), sol.raison());
            }
            else
            {
                Terrassier.appliquer(level, sol.cibles(), sol.hauteur(), colony.getID(), null);
            }
        }
        CaptureBatiment.sansButin(() -> Terrassier.abattre(level, ArbresEmprise.aAbattre(level, plan, t.nouvelleAncre())));
    }

    /**
     * La même ville, sans ces bâtiments : l'étude du sol et les chevauchements ne doivent pas voir comme un voisin le bâtiment
     * qui s'en va.
     */
    public static IColony sansLe(final IColony colony, final List<IBuilding> ensemble)
    {
        final Set<BlockPos> partis = new LinkedHashSet<>();
        ensemble.forEach(b -> partis.add(b.getPosition()));
        final var tous = colony.getBuildingManager();
        final Class<?> type;
        try
        {
            type = IColony.class.getMethod("getBuildingManager").getReturnType();
        }
        catch (final NoSuchMethodException e)
        {
            throw new IllegalStateException(e);
        }
        final Object autres = masquer(type, tous, "getBuildings", () -> {
            final Map<BlockPos, IBuilding> reste = new LinkedHashMap<>(tous.getBuildings());
            reste.keySet().removeAll(partis);
            return com.google.common.collect.ImmutableMap.copyOf(reste);
        }, partis);
        return (IColony) masquer(IColony.class, colony, "getBuildingManager", () -> autres, Set.of());
    }

    private static Object masquer(final Class<?> type, final Object vrai, final String nom, final java.util.function.Supplier<?> remplace, final Set<BlockPos> partis)
    {
        return Proxy.newProxyInstance(SolAncien.class.getClassLoader(), new Class<?>[] {type}, (proxy, methode, args) -> {
            if (methode.getName().equals(nom) && methode.getParameterCount() == 0)
            {
                return remplace.get();
            }
            if (methode.getName().equals("getBuilding") && args != null && args.length == 1 && partis.contains(args[0]))
            {
                return null;
            }
            try
            {
                return methode.invoke(vrai, args);
            }
            catch (final InvocationTargetException e)
            {
                throw e.getCause();
            }
        });
    }
}
