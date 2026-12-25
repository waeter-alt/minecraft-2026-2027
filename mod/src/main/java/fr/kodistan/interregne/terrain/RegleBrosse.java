package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/**
 * Ce que la brosse de terraformation lit d'une colonne, et ce qui lui est interdit. La même classe chez le client (l'aperçu)
 * et le serveur (l'écriture) : l'aperçu montre l'interdit avant le clic, avec sa raison, et le serveur ne refuse rien d'autre.
 * <p>
 * Interdit, et rien de plus :
 * <ul>
 *   <li>les blocs d'un bâtiment debout et la colonne qui les touche ; l'herbe de sa cour reste à la brosse, comme la
 *   place que son niveau suivant prendra (son chantier refera le sol) ;</li>
 *   <li>tout le plan d'un bâtiment en chantier ;</li>
 *   <li>une route, un mur, tout ce qu'un joueur a posé ; un chemin de terre, lui, suit le sol ;</li>
 *   <li>les terres d'une autre ville et celles de la cité ; un chunk pas chargé.</li>
 * </ul>
 */
public final class RegleBrosse
{
    /**
     * Un bâtiment de la ville : son plan au niveau actuel, et s'il est en chantier.
     *
     * @param sol  la hauteur de son sol, {@link Integer#MIN_VALUE} si son plan ne se lit pas
     * @param murs ce qui est vraiment bâti dans son emprise ; null : toute l'emprise
     */
    public record Batiment(BoundingBox boite, boolean chantier, int sol, @org.jetbrains.annotations.Nullable Murs murs)
    {
        /** Colonnes jusqu'à ses murs, pas jusqu'au bord de sa cour : Élever refusait l'herbe nue devant le Relais (contre-visite 6). */
        int ecart(final int x, final int z)
        {
            final int boiteA = Math.max(0, Math.max(Math.max(boite.minX() - x, x - boite.maxX()), Math.max(boite.minZ() - z, z - boite.maxZ())));
            return murs == null || boiteA >= ABORDS ? boiteA : murs.ecart(x, z);
        }

        boolean contient(final int x, final int z)
        {
            return x >= boite.minX() - 1 && x <= boite.maxX() + 1 && z >= boite.minZ() - 1 && z <= boite.maxZ() + 1;
        }
    }

    /** Les colonnes bâties d'une emprise, lues au premier besoin, et la distance à la plus proche. */
    public static final class Murs
    {
        private final Level level;
        private final int x0, z0, largeur, profondeur;
        private int[] ecarts;

        public Murs(final Level level, final BoundingBox boite)
        {
            this.level = level;
            x0 = boite.minX() - ABORDS;
            z0 = boite.minZ() - ABORDS;
            largeur = boite.maxX() + ABORDS - x0 + 1;
            profondeur = boite.maxZ() + ABORDS - z0 + 1;
        }

        int ecart(final int x, final int z)
        {
            if (x < x0 || z < z0 || x >= x0 + largeur || z >= z0 + profondeur)
            {
                return ABORDS;
            }
            if (ecarts == null)
            {
                ecarts = mesurer();
            }
            return ecarts[x - x0 + largeur * (z - z0)];
        }

        private int[] mesurer()
        {
            final int[] d = new int[largeur * profondeur];
            java.util.Arrays.fill(d, ABORDS);
            final java.util.ArrayDeque<Integer> file = new java.util.ArrayDeque<>();
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int z = ABORDS; z < profondeur - ABORDS; z++)
            {
                for (int x = ABORDS; x < largeur - ABORDS; x++)
                {
                    if (!level.hasChunk((x0 + x) >> 4, (z0 + z) >> 4))
                    {
                        continue;
                    }
                    final Terrain.Probe v = Terrain.probe(level, x0 + x, z0 + z);
                    if (construit(level, x0 + x, z0 + z, v, level.getBlockState(pos.set(x0 + x, v.ground(), z0 + z))))
                    {
                        d[x + largeur * z] = 0;
                        file.add(x + largeur * z);
                    }
                }
            }
            while (!file.isEmpty())
            {
                final int i = file.poll();
                for (int k = 0; k < 9; k++)
                {
                    final int x = i % largeur + k % 3 - 1;
                    final int z = i / largeur + k / 3 - 1;
                    if (x >= 0 && z >= 0 && x < largeur && z < profondeur && d[x + largeur * z] > d[i] + 1)
                    {
                        d[x + largeur * z] = d[i] + 1;
                        file.add(x + largeur * z);
                    }
                }
            }
            return d;
        }
    }

    /**
     * Le sol rejoint celui du bâtiment le plus proche à 45° au plus : Aplanir d'un talus voisin enterrait le Relais
     * jusqu'au toit, une tranchée contre ses murs (contre-visite 5).
     */
    @org.jetbrains.annotations.Nullable
    static int[] abords(final List<Batiment> batiments, final int x, final int z)
    {
        Batiment proche = null;
        int ecart = ABORDS;
        for (final Batiment b : batiments)
        {
            final int e = b.sol() == Integer.MIN_VALUE ? ABORDS : b.ecart(x, z);
            if (e < ecart)
            {
                ecart = e;
                proche = b;
            }
        }
        final int pente = Math.max(0, ecart - 1);
        return proche == null ? null : new int[] {proche.sol() - pente, proche.sol() + pente, ecart};
    }

    /** À qui est cette colonne : {@link Brosse.Raison#AUCUNE} si la brosse peut y aller. */
    @FunctionalInterface
    public interface Terres
    {
        Brosse.Raison de(int x, int z);
    }

    private static final int[][] COTES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Largeur d'un bassin de bâtiment, en colonnes. */
    private static final int BASSIN = 8;
    private static final int COULEE = 3;
    /**
     * Plus loin d'un bâtiment, la brosse est libre : Duncan refuse toute pente imposée (R6). À huit colonnes, Aplanir laissait
     * une paroi de terre au-dessus du Relais (contre-visite 7).
     */
    private static final int ABORDS = 16;
    /** Pour Élever et Creuser, qui n'avancent que d'un bloc à la fois là où l'on vise. */
    static final int ABORDS_ELEVER = 8;

    private RegleBrosse()
    {
    }

    /**
     * Les terres vues de cette ville : la sienne et celles de personne (le bord fondu y déborde ; le centre du pinceau,
     * lui, reste dans la ville).
     */
    public static Terres terres(final Level level, final int ville, final Terres autres)
    {
        return (x, z) -> {
            if (!level.hasChunk(x >> 4, z >> 4))
            {
                return Brosse.Raison.MONDE;
            }
            final int a = com.minecolonies.api.util.ColonyUtils.getOwningColony(level.getChunk(x >> 4, z >> 4));
            return a == ville ? Brosse.Raison.AUCUNE : a > 0 ? Brosse.Raison.AUTRE_VILLE : autres.de(x, z);
        };
    }

    public static Sol.Colonne lire(final Level level, final int x, final int z, final List<Batiment> batiments, final Terres terres)
    {
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return Sol.Colonne.HORS;
        }
        final Terrain.Probe sonde = Terrain.probe(level, x, z);
        final int y = sonde.ground();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        final BlockState sol = level.getBlockState(pos);
        if (y <= level.getMinBuildHeight() || sol.isAir())
        {
            return new Sol.Colonne(y, y, Sol.INTOUCHABLE | Brosse.Raison.MONDE.drapeau());
        }
        final Brosse.Raison terre = terres.de(x, z);
        final boolean construit = construit(level, x, z, sonde, sol);
        int interdit = terre == Brosse.Raison.AUCUNE ? 0 : Sol.INTOUCHABLE | terre.drapeau();
        if (interdit == 0)
        {
            boolean dansUnPlan = false;
            for (final Batiment b : batiments)
            {
                if (b.contient(x, z))
                {
                    if (b.chantier())
                    {
                        interdit = Sol.INTOUCHABLE | Brosse.Raison.CHANTIER.drapeau();
                        break;
                    }
                    dansUnPlan = true;
                }
            }
            if (interdit == 0 && dansUnPlan && (construit || sonde.water() && bassin(level, x, z) || sol.is(Blocks.DIRT_PATH) || contre(level, x, z)))
            {
                interdit = Sol.INTOUCHABLE | Brosse.Raison.BATIMENT.drapeau();
            }
        }
        // Un toit, un mur : sa hauteur ne dit rien du terrain, elle ne compte ni pour un trou ni pour une moyenne
        int drapeaux = interdit | (construit ? Sol.BATI | (interdit == 0 ? Brosse.Raison.CONSTRUCTION.drapeau() : 0) : 0);
        if (sonde.water())
        {
            int lit = y - 1;
            while (lit > level.getMinBuildHeight())
            {
                pos.setY(lit);
                final BlockState s = level.getBlockState(pos);
                if (s.getFluidState().isEmpty() && !Terrain.clearable(level, pos, s))
                {
                    break;
                }
                lit--;
            }
            return new Sol.Colonne(y, lit, drapeaux | (sol.getFluidState().is(FluidTags.LAVA) ? Sol.LAVE : Sol.EAU));
        }
        pos.setY(y + 1);
        final BlockState pied = level.getBlockState(pos);
        if (pied.is(Blocks.MUSHROOM_STEM) || pied.is(BlockTags.LOGS) && Terrain.treeLog(level, pos.immutable()))
        {
            drapeaux |= Sol.ARBRE;
        }
        return new Sol.Colonne(y, y, drapeaux);
    }

    /** Un bloc posé par quelqu'un en surface, ou un objet à contenu (un panneau) juste au-dessus du sol. */
    private static boolean construit(final Level level, final int x, final int z, final Terrain.Probe sonde, final BlockState sol)
    {
        return sonde.blocked() && !rocher(level, x, sonde.ground(), z, sol) || level.getBlockState(new BlockPos(x, sonde.ground() + 1, z)).hasBlockEntity();
    }

    /** Du pavé que le monde a fait. Un rocher de taïga : du pavé moussu sans rien d'autre de construit autour (une route ou un mur en mêle toujours plusieurs). */
    static boolean rocher(final Level level, final int x, final int y, final int z, final BlockState sol)
    {
        if (sol.is(Blocks.COBBLESTONE) || sol.is(Blocks.OBSIDIAN))
        {
            return refroidi(level, x, y, z);
        }
        if (!sol.is(Blocks.MOSSY_COBBLESTONE))
        {
            return false;
        }
        for (final BlockPos p : BlockPos.betweenClosed(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1))
        {
            final BlockState s = level.getBlockState(p);
            if (!s.is(Blocks.MOSSY_COBBLESTONE) && !Terrain.natural(s) && !Terrain.clearable(level, p, s))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * Du pavé ou de l'obsidienne né d'une lave qui touche une eau : les deux coulent encore tout près. Pris pour une
     * construction, il gardait ouvert un gouffre de vingt-quatre blocs autour de lui à la fondation (24/12, -1356 1516).
     */
    private static boolean refroidi(final Level level, final int x, final int y, final int z)
    {
        boolean eau = false;
        boolean lave = false;
        for (final BlockPos p : BlockPos.betweenClosed(x - COULEE, y - COULEE, z - COULEE, x + COULEE, y + COULEE, z + COULEE))
        {
            final FluidState f = level.getFluidState(p);
            eau |= f.is(FluidTags.WATER);
            lave |= f.is(FluidTags.LAVA);
        }
        return eau && lave;
    }

    /**
     * Cette eau est au bâtiment : en la suivant tout droit, on bute sur une construction (bassin, douves, rigole d'un champ).
     * Une mare du terrain, dans le même lot, se bouche comme ailleurs.
     */
    private static boolean bassin(final Level level, final int x, final int z)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (final int[] d : COTES)
        {
            for (int k = 1; k <= BASSIN; k++)
            {
                final int vx = x + k * d[0];
                final int vz = z + k * d[1];
                final Terrain.Probe v = Terrain.probe(level, vx, vz);
                if (v.loaded() && v.water())
                {
                    continue;
                }
                if (v.loaded() && construit(level, vx, vz, v, level.getBlockState(pos.set(vx, v.ground(), vz))))
                {
                    return true;
                }
                break;
            }
        }
        return false;
    }

    /** Un bloc construit touche cette colonne : creuser ici déchausserait son mur. */
    private static boolean contre(final Level level, final int x, final int z)
    {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (final int[] d : COTES)
        {
            final Terrain.Probe v = Terrain.probe(level, x + d[0], z + d[1]);
            if (!v.loaded())
            {
                continue;
            }
            if (v.water() ? bassin(level, x + d[0], z + d[1]) : construit(level, x + d[0], z + d[1], v, level.getBlockState(pos.set(x + d[0], v.ground(), z + d[1]))))
            {
                return true;
            }
        }
        return false;
    }
}
