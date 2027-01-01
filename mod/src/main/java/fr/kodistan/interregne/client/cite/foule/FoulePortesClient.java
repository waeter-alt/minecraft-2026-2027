package fr.kodistan.interregne.client.cite.foule;

import fr.kodistan.interregne.cite.foule.FoulePortes;
import fr.kodistan.interregne.cite.foule.FouleSim;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Opens the doors the crowd goes through, on this client's copy of the world only, and shuts them behind it: without it
 * the passers-by would melt into a closed door. A door the server speaks of meanwhile (a player used it) is the server's
 * again ({@link #serveur}): it is left as it says.
 */
public final class FoulePortesClient
{
    private static final double PORTEE = 64;
    private static final int SANS_VOISINS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** The lower blocks of the doors opened here. */
    private static final LongOpenHashSet OUVERTES = new LongOpenHashSet();

    private FoulePortesClient()
    {
    }

    static void tick(final ClientLevel level, final FouleSim sim, final double px, final double pz)
    {
        final List<FoulePortes.Porte> portes = sim.portes();
        for (int k = 0; k < portes.size(); k++)
        {
            final FoulePortes.Porte d = portes.get(k);
            final long cle = BlockPos.asLong(d.x(), d.y(), d.z());
            final boolean ouvrir = sim.passage(k) && Mth.lengthSquared(d.x() - px, d.z() - pz) < PORTEE * PORTEE;
            if (ouvrir && !OUVERTES.contains(cle))
            {
                if (tourner(level, BlockPos.of(cle), true))
                {
                    OUVERTES.add(cle);
                }
            }
            else if (!ouvrir && OUVERTES.remove(cle))
            {
                tourner(level, BlockPos.of(cle), false);
            }
        }
    }

    /** Both halves of this door; false when there is none, or when it is that way already. */
    private static boolean tourner(final ClientLevel level, final BlockPos bas, final boolean ouverte)
    {
        final BlockState b = level.getBlockState(bas);
        if (!(b.getBlock() instanceof DoorBlock) || b.getValue(DoorBlock.OPEN) == ouverte)
        {
            return false;
        }
        final BlockPos haut = bas.above();
        final BlockState h = level.getBlockState(haut);
        level.setBlock(bas, b.setValue(DoorBlock.OPEN, ouverte), SANS_VOISINS);
        if (h.is(b.getBlock()))
        {
            level.setBlock(haut, h.setValue(DoorBlock.OPEN, ouverte), SANS_VOISINS);
        }
        return true;
    }

    /** The server sets this block (ClientLevelPortesMixin). */
    public static void serveur(final BlockPos pos)
    {
        if (!OUVERTES.isEmpty())
        {
            OUVERTES.remove(pos.asLong());
            OUVERTES.remove(pos.below().asLong());
        }
    }

    /** The crowd goes away: shuts what it left open. */
    static void vider()
    {
        final ClientLevel level = Minecraft.getInstance().level;
        for (final LongIterator it = OUVERTES.iterator(); level != null && it.hasNext(); )
        {
            tourner(level, BlockPos.of(it.nextLong()), false);
        }
        OUVERTES.clear();
    }
}
