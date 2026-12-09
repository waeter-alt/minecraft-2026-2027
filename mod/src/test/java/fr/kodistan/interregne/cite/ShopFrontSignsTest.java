package fr.kodistan.interregne.cite;

import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import fr.kodistan.interregne.cite.build.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every shop must carry its big front sign (see {@link Devanture}), on a wall, with the cells around it empty: the sign is
 * drawn well beyond its own cell, so a lantern, an awning or a pillar next to it would cut through the model. Each
 * structure is built alone on flat ground: where the sign stands next to the door and whether the street sees it is
 * {@link fr.kodistan.interregne.cite.build.CiteSignsTest}'s job, on the whole city. {@code sud.StandDeTir} is not built in
 * the city (the stand there is {@code jeux.StandDeTir}): it is no longer checked here.
 */
class ShopFrontSignsTest
{
    private static final int Y = 80;

    private static Map<String, CiteStructure> shops()
    {
        final Map<String, CiteStructure> m = new LinkedHashMap<>();
        m.put("sud_apothicaire", new fr.kodistan.interregne.cite.sud.Apothicaire());
        m.put("sud_forge", new fr.kodistan.interregne.cite.sud.Forge());
        m.put("sud_atelier_armes", new fr.kodistan.interregne.cite.sud.AtelierArmes());
        m.put("sud_bijouterie", new fr.kodistan.interregne.cite.sud.Bijouterie());
        m.put("sud_enchanteur", new fr.kodistan.interregne.cite.sud.Enchanteur());
        m.put("sud_tour_mage", new fr.kodistan.interregne.cite.sud.TourDuMage());
        m.put("sud_ecuries", new fr.kodistan.interregne.cite.sud.Ecuries());
        m.put("sud_bazar", new fr.kodistan.interregne.cite.sud.Bazar());
        m.put("banque", new fr.kodistan.interregne.cite.centre.Banque());
        m.put("hotel_des_ventes", new fr.kodistan.interregne.cite.centre.HotelDesVentes());
        m.put("taverne", new fr.kodistan.interregne.cite.centre.Taverne());
        m.put("casino_imperial", new fr.kodistan.interregne.cite.jeux.CasinoImperial());
        m.put("stand_de_tir", new fr.kodistan.interregne.cite.jeux.StandDeTir());
        return m;
    }

    private static List<String> check(final String name, final CiteStructure s)
    {
        final List<String> problems = new ArrayList<>();
        final CiteStructure.Sample sample = s.samples().get(0);
        final MemoryCanvas canvas = new MemoryCanvas();
        s.build(Site.flat(canvas, sample.width(), sample.depth(), Y, sample.seed(), name + "/" + sample.name()));
        ShapeFix.apply(canvas);
        final List<int[]> signs = new ArrayList<>();
        canvas.forEach((x, y, z, state) -> {
            if (Devanture.isSign(state))
            {
                signs.add(new int[] {x, y, z, Devanture.facingOf(state).get3DDataValue()});
            }
        });
        if (signs.isEmpty())
        {
            problems.add(name + ": no front sign");
        }
        for (final int[] sign : signs)
        {
            final Direction out = Direction.from3DDataValue(sign[3]);
            final BlockPos at = new BlockPos(sign[0], sign[1], sign[2]);
            final String where = name + " sign at " + at.toShortString() + " facing " + out;
            if (canvas.get(at.getX() - out.getStepX(), at.getY(), at.getZ() - out.getStepZ()).isAir())
            {
                problems.add(where + ": nothing behind it to hang from");
            }
            final Direction lateral = out.getClockWise();
            for (int dl = -1; dl <= 1; dl++)
            {
                for (int dy = -1; dy <= 1; dy++)
                {
                    if (dl == 0 && dy == 0)
                    {
                        continue;
                    }
                    final int cx = at.getX() + lateral.getStepX() * dl;
                    final int cz = at.getZ() + lateral.getStepZ() * dl;
                    final BlockState there = canvas.get(cx, at.getY() + dy, cz);
                    if (!there.isAir() && !hugsTheWall(there, dl, dy))
                    {
                        problems.add(where + ": cell " + dl + "/" + dy + " is " + there.getBlock().getDescriptionId());
                    }
                }
            }
        }
        return problems;
    }

    /**
     * Shutters, flower boxes and closed trapdoors beside the sign (not in its own column, not under it where the shelf of the
     * shelf-type signs sticks out) stay flat against the wall: the sign's parts that reach that far sideways are in front of them.
     */
    private static boolean hugsTheWall(final BlockState state, final int dl, final int dy)
    {
        if (dl == 0 || dy == -1)
        {
            return false;
        }
        final String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.startsWith("volet") || id.equals("jardiniere") || id.endsWith("_trapdoor");
    }

    @Test
    void everyShopHasItsFrontSignWithRoomAround()
    {
        final List<String> problems = new ArrayList<>();
        shops().forEach((name, s) -> problems.addAll(check(name, s)));
        assertTrue(problems.isEmpty(), "\n  " + String.join("\n  ", problems));
    }
}
