package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Lit le monde en {@link Sol.Carte}, de la même façon côté client (aperçu) et côté serveur (terrassement, refus).
 * Le serveur charge les chunks avant d'appeler : {@link Sol#INCONNU} n'apparaît que chez le client.
 */
public final class SondeSol
{
    /**
     * Ce que l'appelant interdit d'écrire, colonne par colonne (voir {@link RegleSol#intouchable}).
     */
    @FunctionalInterface
    public interface Intouchable
    {
        boolean test(int x, int z);
    }

    private SondeSol()
    {
    }

    /**
     * @param ignore un bloc lu au travers (le bloc de hutte déjà posé quand le chantier démarre), ou null
     */
    public static Sol.Carte lire(final LevelReader level, final int minX, final int minZ, final int maxX, final int maxZ,
      final Intouchable intouchable, @Nullable final BlockPos ignore)
    {
        final int largeur = maxX - minX + 1;
        final int profondeur = maxZ - minZ + 1;
        final Sol.Colonne[] colonnes = new Sol.Colonne[largeur * profondeur];
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final int bas = level.getMinBuildHeight();
        for (int z = minZ; z <= maxZ; z++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                colonnes[(x - minX) + largeur * (z - minZ)] = colonne(level, x, z, intouchable, ignore, pos, bas);
            }
        }
        return new Sol.Carte(minX, minZ, largeur, profondeur, colonnes);
    }

    /**
     * L'emprise et {@code marge + 1} colonnes autour : ce qu'il faut à {@link Sol#plan} pour un talus de cette largeur.
     */
    public static Sol.Carte lire(final LevelReader level, final Sol.Emprise emprise, final int marge, final Intouchable intouchable,
      @Nullable final BlockPos ignore)
    {
        return etendre(level, null, emprise, marge, intouchable, ignore);
    }

    /**
     * La même carte élargie à {@code marge + 1} colonnes autour de l'emprise ; les colonnes déjà lues ne le sont pas deux fois.
     */
    public static Sol.Carte etendre(final LevelReader level, @Nullable final Sol.Carte carte, final Sol.Emprise emprise, final int marge,
      final Intouchable intouchable, @Nullable final BlockPos ignore)
    {
        final int bord = marge + 1;
        final int minX = emprise.minX() - bord;
        final int minZ = emprise.minZ() - bord;
        final int largeur = emprise.maxX() + bord - minX + 1;
        final int profondeur = emprise.maxZ() + bord - minZ + 1;
        final Sol.Colonne[] colonnes = new Sol.Colonne[largeur * profondeur];
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        final int bas = level.getMinBuildHeight();
        for (int z = minZ; z < minZ + profondeur; z++)
        {
            for (int x = minX; x < minX + largeur; x++)
            {
                colonnes[(x - minX) + largeur * (z - minZ)] = carte != null && carte.contient(x, z)
                                                                ? carte.en(x, z) : colonne(level, x, z, intouchable, ignore, pos, bas);
            }
        }
        return new Sol.Carte(minX, minZ, largeur, profondeur, colonnes);
    }

    /**
     * Lit ce qu'il faut pour poser à cette hauteur, par paliers : l'emprise + {@link Sol#PALIER} + 1 d'abord, puis le palier
     * suivant tant que {@link Sol#margeALire} le demande. Le client et le serveur lisent ainsi les mêmes colonnes. Le
     * serveur charge les chunks de la plus grande marge avant d'appeler, sinon ses colonnes sortent {@link Sol#INCONNU}.
     */
    public static Sol.Carte lireParPaliers(final LevelReader level, final Sol.Emprise emprise, final int hauteur, final Sol.Reglages reglages,
      final Intouchable intouchable, @Nullable final BlockPos ignore)
    {
        Sol.Carte carte = lire(level, emprise, Sol.PALIER, intouchable, ignore);
        for (int marge = Sol.margeALire(carte, emprise, hauteur, reglages); marge > 0; marge = Sol.margeALire(carte, emprise, hauteur, reglages))
        {
            carte = etendre(level, carte, emprise, marge, intouchable, ignore);
        }
        return carte;
    }

    private static Sol.Colonne colonne(final LevelReader level, final int x, final int z, final Intouchable intouchable,
      @Nullable final BlockPos ignore, final BlockPos.MutableBlockPos pos, final int bas)
    {
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return Sol.Colonne.HORS;
        }
        Predicate<BlockState> voir = null;
        if (ignore != null && ignore.getX() == x && ignore.getZ() == z)
        {
            final BlockState hutte = level.getBlockState(ignore);
            voir = s -> s == hutte;
        }
        final Terrain.Probe sonde = Terrain.probe(level, x, z, voir);
        final int y = sonde.ground();
        final int dur = intouchable.test(x, z) ? Sol.INTOUCHABLE : 0;
        pos.set(x, y, z);
        final BlockState sol = level.getBlockState(pos);
        if (y <= bas || sol.isAir())
        {
            // Aucun sol (vide jusqu'au bas du monde) : rien à niveler, rien à compter
            return new Sol.Colonne(y, y, Sol.INTOUCHABLE);
        }
        if (sonde.water())
        {
            if (sol.getFluidState().is(FluidTags.LAVA))
            {
                return new Sol.Colonne(y, y, Sol.LAVE | dur);
            }
            int lit = y - 1;
            while (lit > bas)
            {
                pos.setY(lit);
                final BlockState s = level.getBlockState(pos);
                if (s.getFluidState().isEmpty() && !Terrain.clearable(level, pos, s))
                {
                    break;
                }
                lit--;
            }
            return new Sol.Colonne(y, lit, Sol.EAU | dur);
        }
        int drapeaux = dur;
        if (sonde.blocked() && !(level instanceof Level monde && RegleBrosse.rocher(monde, x, y, z, sol)))
        {
            drapeaux |= Sol.BATI;
        }
        pos.setY(y + 1);
        final BlockState dessus = level.getBlockState(pos);
        if (dessus.is(Blocks.MUSHROOM_STEM) || dessus.is(BlockTags.LOGS) && Terrain.treeLog(level, pos.immutable()))
        {
            drapeaux |= Sol.ARBRE;
        }
        return new Sol.Colonne(y, y, drapeaux);
    }
}
