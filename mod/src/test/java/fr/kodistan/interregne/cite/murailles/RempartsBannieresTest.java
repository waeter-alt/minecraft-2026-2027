package fr.kodistan.interregne.cite.murailles;

import fr.kodistan.interregne.cite.build.CiteScene;
import fr.kodistan.interregne.cite.eglise.BanniereTissuBlock;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reliquat B2 (R8): the small banners of the ramparts (about 117 places, two or three stacked) are medium cloth banners
 * now, 2 wide and 4 high, each with room for its cloth: a full wall behind its 4 rows, nothing in front of the wall where
 * it hangs, a block to each side included. No vanilla wall banner on the ramparts (the pennants on poles over the
 * curtains are standing banners, not wall ones).
 */
class RempartsBannieresTest
{
    /** The structures of the ramparts (cite/murailles): curtains, towers, gates of the inner walls, south gate, bridge, tolls. */
    private static final Set<String> REMPARTS = Set.of("tours", PortesDeVille.ID, "porte_sud", "pont_levis", "peage");

    private static boolean rempart(final String job)
    {
        final String id = job.contains("/") ? job.substring(0, job.indexOf('/')) : job;
        return REMPARTS.contains(id) || id.startsWith("courtine_");
    }

    private static String id(final BlockState s)
    {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    @Test
    void theRampartsHangMediumClothBannersWithRoom()
    {
        final CiteScene scene = CiteScene.get();
        final List<String> small = new ArrayList<>();
        final List<String> cramped = new ArrayList<>();
        final int[] medium = {0};
        for (final CiteScene.Part part : scene.parts)
        {
            if (!rempart(part.job().name()))
            {
                continue;
            }
            part.canvas().forEach((x, y, z, s) -> {
                final String id = id(s);
                if (id.equals("banniere_imperiale") || id.equals("banniere_imperiale_grande"))
                {
                    small.add(part.job().name() + " " + id + " " + x + " " + y + " " + z);
                    return;
                }
                if (!(s.getBlock() instanceof BanniereTissuBlock))
                {
                    return;
                }
                if (BanniereTissuBlock.taille(s) != BanniereTissuBlock.Taille.MOYENNE)
                {
                    small.add(part.job().name() + " big cloth banner " + x + " " + y + " " + z);
                    return;
                }
                medium[0]++;
                final Direction out = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
                final Direction side = out.getClockWise();
                final List<String> wrong = new ArrayList<>();
                for (int dy = 0; dy < Pierre.BANNIERE_RANGS; dy++)
                {
                    if (!scene.solid(x - out.getStepX(), y - dy, z - out.getStepZ()))
                    {
                        wrong.add("no wall behind row " + -dy);
                    }
                    for (int dl = -1; dl <= 1; dl++)
                    {
                        if (dy == 0 && dl == 0)
                        {
                            continue;
                        }
                        final int cx = x + dl * side.getStepX();
                        final int cz = z + dl * side.getStepZ();
                        final BlockState n = scene.drawnState(cx, y - dy, cz);
                        final boolean empty = n == null ? !scene.solid(cx, y - dy, cz) : n.isAir() || n.getBlock() instanceof VineBlock;
                        if (!empty)
                        {
                            wrong.add((n == null ? "ground" : id(n)) + " at " + cx + " " + (y - dy) + " " + cz);
                        }
                    }
                }
                if (!wrong.isEmpty())
                {
                    cramped.add(part.job().name() + ": banner at " + x + " " + y + " " + z + " facing " + out + ": " + String.join(", ", wrong));
                }
            });
        }
        System.out.println("[remparts] " + medium[0] + " bannières moyennes en tissu, " + small.size() + " autres, " + cramped.size() + " sans la place");
        assertTrue(medium[0] >= 60, "only " + medium[0] + " medium cloth banners on the ramparts");
        assertTrue(small.isEmpty(), small.size() + " banners of another size on the ramparts:\n  " + String.join("\n  ", small.subList(0, Math.min(40, small.size()))));
        assertTrue(cramped.isEmpty(), cramped.size() + " rampart banners without room:\n  " + String.join("\n  ", cramped.subList(0, Math.min(40, cramped.size()))));
    }

    /**
     * No vanilla wall banner left on the ramparts. The other buildings are outside this point: the mage's tower, the weapon
     * workshop, the stables and the palace still hang some (39 on 2026-12-11).
     */
    @Test
    void noVanillaWallBannerOnTheRamparts()
    {
        final List<String> vanilla = new ArrayList<>();
        for (final CiteScene.Part part : CiteScene.get().parts)
        {
            if (!rempart(part.job().name()))
            {
                continue;
            }
            part.canvas().forEach((x, y, z, s) -> {
                if (s.getBlock() instanceof WallBannerBlock)
                {
                    vanilla.add(part.job().name() + " " + id(s) + " " + x + " " + y + " " + z);
                }
            });
        }
        assertTrue(vanilla.isEmpty(), vanilla.size() + " vanilla wall banners on the ramparts:\n  " + String.join("\n  ", vanilla.subList(0, Math.min(40, vanilla.size()))));
    }
}
