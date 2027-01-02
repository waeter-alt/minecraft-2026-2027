package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.walls.Terrain;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Un arbre entier, et tout ce qui tomberait avec lui : tronc et branches, feuillage, lianes, nids, cacao, neige posée dessus ;
 * ou un champignon géant. Rien ne reste en l'air, et l'arbre d'à côté garde tout ce qu'il tient.
 * <p>
 * La distance que le jeu écrit dans chaque feuille n'est pas crue : le terrassier écrit sans prévenir les voisins, elle est
 * donc fausse dès le premier arbre abattu. Elle est recalculée depuis les troncs qui restent.
 */
public final class Foret
{
    private static final int BOIS_MAX = 4096;
    private static final int FEUILLES_MAX = 12000;
    /** Une feuille tient à six feuilles d'un tronc (règle du jeu). */
    private static final int TENUE = 6;
    /** Feuilles retirées jusque-là en partant du tronc (les grands arbres en ont que rien ne tient), et lues plus loin encore. */
    private static final int RETIREES = 10;
    private static final int LUES = RETIREES + TENUE;
    private static final Direction[] FACES = Direction.values();

    private Foret()
    {
    }

    /** @param bois troncs et branches ; {@code reste} : tout ce qui part avec eux */
    public record Arbre(LongSet bois, LongSet reste)
    {
        public boolean vide()
        {
            return bois.isEmpty();
        }
    }

    /** Le bloc, sans jamais charger un chunk : de l'air là où rien n'est chargé. */
    static BlockState etat(final ServerLevel level, final BlockPos pos)
    {
        return level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
    }

    static boolean feuille(final BlockState s)
    {
        return s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT);
    }

    static boolean chapeau(final BlockState s)
    {
        return s.is(Blocks.RED_MUSHROOM_BLOCK) || s.is(Blocks.BROWN_MUSHROOM_BLOCK);
    }

    /** Le pied d'un arbre ou d'un champignon géant : ce bloc est posé sur le sol. */
    public static boolean pied(final ServerLevel level, final BlockPos pos)
    {
        final BlockState s = etat(level, pos);
        return s.is(Blocks.MUSHROOM_STEM) || s.is(BlockTags.LOGS) && !ecorce(s) && Terrain.treeLog(level, pos);
    }

    /** Un bois écorcé n'est jamais dans un arbre : c'est un poteau. */
    private static boolean ecorce(final BlockState s)
    {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("stripped");
    }

    /** L'arbre dont ce bloc est le pied ; vide si ce n'en est pas un. */
    public static Arbre arbre(final ServerLevel level, final BlockPos pied)
    {
        final LongLinkedOpenHashSet bois = new LongLinkedOpenHashSet();
        final LongLinkedOpenHashSet reste = new LongLinkedOpenHashSet();
        if (!pied(level, pied))
        {
            return new Arbre(bois, reste);
        }
        final Block essence = level.getBlockState(pied).getBlock();
        final boolean champignon = essence == Blocks.MUSHROOM_STEM;
        tronc(level, pied, essence, champignon, bois);
        if (champignon)
        {
            chapeaux(level, bois, reste);
        }
        else
        {
            feuillage(level, bois, reste);
        }
        accroches(level, bois, reste);
        return new Arbre(bois, reste);
    }

    /** Parcourt un arbre d'un seul bloc, sans rien écrire ({@link Terraformation#onServerStarted}). */
    static void echauffer(final ServerLevel level, final BlockPos pied)
    {
        final LongLinkedOpenHashSet bois = new LongLinkedOpenHashSet();
        final LongLinkedOpenHashSet reste = new LongLinkedOpenHashSet();
        pied(level, pied);
        tronc(level, pied, Blocks.OAK_LOG, false, bois);
        feuillage(level, bois, reste);
        accroches(level, bois, reste);
    }

    /**
     * Le bois qui touche ce pied, partagé entre les arbres qui se touchent : chaque bloc revient au pied le plus proche par
     * le bois, et un tronc debout garde toute sa colonne : la branche du voisin qui le touchait lui prenait sa cime, et le bas
     * passait ensuite pour un poteau (contre-visite 8).
     */
    private static void tronc(final ServerLevel level, final BlockPos pied, final Block essence, final boolean champignon, final LongSet bois)
    {
        final LongLinkedOpenHashSet tout = new LongLinkedOpenHashSet();
        final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
        tout.add(pied.asLong());
        file.enqueue(pied.asLong());
        while (!file.isEmpty() && tout.size() < BOIS_MAX)
        {
            final BlockPos at = BlockPos.of(file.dequeueLong());
            for (final BlockPos pres : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
            {
                if (!tout.contains(pres.asLong()) && etat(level, pres).is(essence)
                      && (champignon || pres.getX() == at.getX() && pres.getZ() == at.getZ() || Terrain.treeLog(level, pres)))
                {
                    tout.add(pres.asLong());
                    file.enqueue(pres.asLong());
                }
            }
        }
        // Les pieds : du bois posé sur le sol. Ceux qui se touchent sont le même arbre (les troncs de 2 × 2)
        final LongLinkedOpenHashSet pieds = new LongLinkedOpenHashSet();
        for (final long b : tout)
        {
            final BlockPos sous = BlockPos.of(b).below();
            final BlockState s = etat(level, sous);
            if (!tout.contains(sous.asLong()) && s.getFluidState().isEmpty() && Terrain.natural(s))
            {
                pieds.add(b);
            }
        }
        final LongOpenHashSet nos = new LongOpenHashSet();
        nos.add(pied.asLong());
        pieds.add(pied.asLong());
        file.clear();
        file.enqueue(pied.asLong());
        while (!file.isEmpty())
        {
            final BlockPos at = BlockPos.of(file.dequeueLong());
            for (final BlockPos pres : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(1, 2, 1)))
            {
                if (pieds.contains(pres.asLong()) && nos.add(pres.asLong()))
                {
                    file.enqueue(pres.asLong());
                }
            }
        }
        final LongOpenHashSet vus = new LongOpenHashSet();
        final LongOpenHashSet miens = new LongOpenHashSet();
        file.clear();
        for (final long p : pieds)
        {
            for (BlockPos b = BlockPos.of(p); tout.contains(b.asLong()) && vus.add(b.asLong()); b = b.above())
            {
                if (nos.contains(p))
                {
                    miens.add(b.asLong());
                }
                file.enqueue(b.asLong());
            }
        }
        while (!file.isEmpty())
        {
            final long k = file.dequeueLong();
            final boolean mien = miens.contains(k);
            if (mien)
            {
                bois.add(k);
            }
            final BlockPos at = BlockPos.of(k);
            for (final BlockPos pres : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
            {
                final long v = pres.asLong();
                if (tout.contains(v) && vus.add(v))
                {
                    if (mien)
                    {
                        miens.add(v);
                    }
                    file.enqueue(v);
                }
            }
        }
    }

    private static void chapeaux(final ServerLevel level, final LongSet pied, final LongSet reste)
    {
        final Long2IntLinkedOpenHashMap pas = new Long2IntLinkedOpenHashMap();
        final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
        for (final long p : pied)
        {
            pas.put(p, 0);
            file.enqueue(p);
        }
        while (!file.isEmpty())
        {
            final long k = file.dequeueLong();
            final int n = pas.get(k);
            if (n >= TENUE)
            {
                continue;
            }
            final BlockPos at = BlockPos.of(k);
            for (final BlockPos pres : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
            {
                if (!pas.containsKey(pres.asLong()) && chapeau(etat(level, pres)))
                {
                    pas.put(pres.asLong(), n + 1);
                    reste.add(pres.asLong());
                    file.enqueue(pres.asLong());
                }
            }
        }
    }

    private static void feuillage(final ServerLevel level, final LongSet bois, final LongSet reste)
    {
        final Long2IntLinkedOpenHashMap pas = new Long2IntLinkedOpenHashMap();
        final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
        final Long2IntLinkedOpenHashMap tenues = new Long2IntLinkedOpenHashMap();
        final LongArrayFIFOQueue tient = new LongArrayFIFOQueue();
        for (final long b : bois)
        {
            pas.put(b, 0);
            file.enqueue(b);
        }
        final BlockPos.MutableBlockPos pres = new BlockPos.MutableBlockPos();
        while (!file.isEmpty())
        {
            final long k = file.dequeueLong();
            final int n = pas.get(k);
            final boolean feuille = n > 0;
            for (final Direction d : FACES)
            {
                pres.set(k).move(d);
                final long v = pres.asLong();
                if (pas.containsKey(v))
                {
                    continue;
                }
                final BlockState s = etat(level, pres);
                if (s.is(BlockTags.LOGS))
                {
                    if (feuille && tenues.putIfAbsent(k, 1) == 0)
                    {
                        tient.enqueue(k);
                    }
                }
                else if (n < LUES && pas.size() < FEUILLES_MAX && feuille(s))
                {
                    pas.put(v, n + 1);
                    file.enqueue(v);
                }
            }
        }
        while (!tient.isEmpty())
        {
            final long k = tient.dequeueLong();
            final int n = tenues.get(k);
            if (n >= TENUE)
            {
                continue;
            }
            for (final Direction d : FACES)
            {
                final long v = pres.set(k).move(d).asLong();
                if (pas.getOrDefault(v, 0) > 0 && tenues.putIfAbsent(v, n + 1) == 0)
                {
                    tient.enqueue(v);
                }
            }
        }
        for (final var e : pas.long2IntEntrySet())
        {
            if (e.getIntValue() > 0 && e.getIntValue() <= RETIREES && !tenues.containsKey(e.getLongKey()))
            {
                reste.add(e.getLongKey());
            }
        }
    }

    /** Ce qui ne tenait qu'à ces blocs : lianes et leurs traînes, neige, mousse, nids, cacao. Ajouté à {@code reste}. */
    static void accroches(final ServerLevel level, final LongSet bois, final LongSet reste)
    {
        final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
        bois.forEach(file::enqueue);
        reste.forEach(file::enqueue);
        final BlockPos.MutableBlockPos pres = new BlockPos.MutableBlockPos();
        while (!file.isEmpty())
        {
            final long k = file.dequeueLong();
            for (final Direction d : FACES)
            {
                pres.set(k).move(d);
                final long v = pres.asLong();
                if (bois.contains(v) || reste.contains(v))
                {
                    continue;
                }
                final BlockState s = etat(level, pres);
                final boolean part = s.getBlock() instanceof VineBlock ? !liane(level, pres.immutable(), s, bois, reste)
                                       : d == Direction.UP ? s.is(Blocks.SNOW) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.SNOW_BLOCK) && etat(level, pres.above()).isAir()
                                           : d == Direction.DOWN ? s.is(Blocks.MANGROVE_PROPAGULE) || s.is(Blocks.BEE_NEST) || s.is(Blocks.SPORE_BLOSSOM)
                                               : s.is(Blocks.COCOA) || s.is(Blocks.BEE_NEST);
                if (part)
                {
                    reste.add(v);
                    file.enqueue(v);
                }
            }
        }
    }

    /** Vrai si la liane tient encore : un bloc derrière une de ses faces, ou la même face de la liane du dessus. */
    private static boolean liane(final ServerLevel level, final BlockPos pos, final BlockState s, final LongSet bois, final LongSet reste)
    {
        final BlockPos dessus = pos.above();
        final BlockState haut = bois.contains(dessus.asLong()) || reste.contains(dessus.asLong()) ? Blocks.AIR.defaultBlockState() : etat(level, dessus);
        for (final Direction d : FACES)
        {
            if (d == Direction.DOWN || !s.getValue(VineBlock.getPropertyForFace(d)))
            {
                continue;
            }
            final BlockPos mur = pos.relative(d);
            if (!bois.contains(mur.asLong()) && !reste.contains(mur.asLong()) && VineBlock.isAcceptableNeighbour(level, mur, d))
            {
                return true;
            }
            if (d != Direction.UP && haut.getBlock() instanceof VineBlock && haut.getValue(VineBlock.getPropertyForFace(d)))
            {
                return true;
            }
        }
        return false;
    }

    /**
     * Ce bloc flotte : une feuille à plus de six feuilles de tout tronc, un chapeau sans pied, une liane ou une neige que
     * rien ne tient. Pour le balayage final d'un territoire.
     */
    public static boolean flotte(final ServerLevel level, final BlockPos pos)
    {
        return flotte(level, pos, p -> false);
    }

    /** @param bati vrai pour un bloc d'un bâtiment : ses poutres ne tiennent pas le feuillage d'un arbre abattu à côté */
    public static boolean flotte(final ServerLevel level, final BlockPos pos, final java.util.function.Predicate<BlockPos> bati)
    {
        final BlockState s = etat(level, pos);
        if (s.is(Blocks.MANGROVE_PROPAGULE))
        {
            return s.getValue(net.minecraft.world.level.block.MangrovePropaguleBlock.HANGING) && !(etat(level, pos.above()).getBlock() instanceof LeavesBlock);
        }
        if (s.getBlock() instanceof VineBlock)
        {
            return !liane(level, pos, s, LongSet.of(), LongSet.of());
        }
        if (s.is(Blocks.SNOW))
        {
            return etat(level, pos.below()).isAir();
        }
        if (s.is(BlockTags.LOGS) && !ecorce(s) || s.is(Blocks.MUSHROOM_STEM))
        {
            return boisSansPied(level, pos, s.getBlock());
        }
        final boolean chapeau = chapeau(s);
        if (!chapeau && !feuille(s))
        {
            return false;
        }
        final Long2IntLinkedOpenHashMap pas = new Long2IntLinkedOpenHashMap();
        final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
        pas.put(pos.asLong(), 0);
        file.enqueue(pos.asLong());
        final BlockPos.MutableBlockPos pres = new BlockPos.MutableBlockPos();
        while (!file.isEmpty())
        {
            final long k = file.dequeueLong();
            final int n = pas.get(k);
            for (final Direction d : FACES)
            {
                final long v = pres.set(k).move(d).asLong();
                if (pas.containsKey(v))
                {
                    continue;
                }
                final BlockState vs = etat(level, pres);
                if (chapeau ? vs.is(Blocks.MUSHROOM_STEM) : vs.is(BlockTags.LOGS) && !bati.test(pres))
                {
                    return false;
                }
                if (n + 1 < (chapeau ? 10 : TENUE) && (chapeau ? chapeau(vs) : feuille(vs)))
                {
                    pas.put(v, n + 1);
                    file.enqueue(v);
                }
            }
        }
        return true;
    }

    /** Ce bois ne descend jusqu'à aucun sol. */
    private static boolean boisSansPied(final ServerLevel level, final BlockPos pos, final Block essence)
    {
        final LongLinkedOpenHashSet vus = new LongLinkedOpenHashSet();
        final LongArrayFIFOQueue file = new LongArrayFIFOQueue();
        vus.add(pos.asLong());
        file.enqueue(pos.asLong());
        while (!file.isEmpty())
        {
            final BlockPos at = BlockPos.of(file.dequeueLong());
            final BlockState sous = etat(level, at.below());
            if (vus.size() > BOIS_MAX || !sous.isAir() && !sous.is(essence) && !Terrain.clearable(level, at.below(), sous))
            {
                return false;
            }
            for (final BlockPos pres : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
            {
                if (etat(level, pres).is(essence) && vus.add(pres.asLong()))
                {
                    file.enqueue(pres.asLong());
                }
            }
        }
        return true;
    }
}
