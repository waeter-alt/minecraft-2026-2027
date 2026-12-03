package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.cite.CiteClearance;
import fr.kodistan.interregne.cite.decor.Allees;
import fr.kodistan.interregne.cite.decor.Jardins;
import fr.kodistan.interregne.cite.decor.Lampadaires;
import fr.kodistan.interregne.cite.decor.Verdure;
import fr.kodistan.interregne.cite.decor.ZonesLibres;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;
import java.util.function.IntBinaryOperator;

/**
 * The safety net under free decoration: a block that is not air, above the ground, on a cell the logical plan reserves
 * ({@link CiteClearance}) is not set, and counted. Each pass is expected to ask the mask where it decides to plant (a
 * half-cut tree is worse than none); the count tells the tests when one still does not. Air goes through: clearing never
 * blocks a path.
 * <p>
 * Only the free decoration passes are wrapped. Bridges, forecourts, the fountain, the market, the town hall plot, the
 * wells, the kiosk, the dovecote and the palace garden build on reserved cells on purpose; the path tests check them.
 */
public final class ClearanceCanvas implements Canvas
{
    /** Structure ids of the free decoration (Trees is drawn by these passes, the corner gardens extend Coin). */
    public static final Set<String> FREE_DECOR = Set.of(Allees.ID, Verdure.ID, Lampadaires.ID, ZonesLibres.ID, Jardins.JardinFrancais.ID,
      Jardins.Verger.ID, Jardins.Bassin.ID, Jardins.Tonnelle.ID, Jardins.GrandArbre.ID);

    private final Canvas            inner;
    private final CiteClearance     clearance;
    private final IntBinaryOperator ground;
    private final String            structure;

    public ClearanceCanvas(final Canvas inner, final CiteClearance clearance, final IntBinaryOperator ground, final String structure)
    {
        this.inner = inner;
        this.clearance = clearance;
        this.ground = ground;
        this.structure = structure;
    }

    @Override
    public BlockState get(final int x, final int y, final int z)
    {
        return inner.get(x, y, z);
    }

    @Override
    public void set(final int x, final int y, final int z, final BlockState state)
    {
        if (!state.isAir() && clearance.reserved(x, z) && y > ground.applyAsInt(x, z))
        {
            clearance.refuse(structure, x, y, z, BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            return;
        }
        inner.set(x, y, z, state);
    }

    @Override
    public void marker(final Marker marker)
    {
        inner.marker(marker);
    }

    @Override
    public void roof(final int x, final int y, final int z)
    {
        inner.roof(x, y, z);
    }

    @Override
    public void roofFill(final int x, final int y, final int z)
    {
        inner.roofFill(x, y, z);
    }
}
