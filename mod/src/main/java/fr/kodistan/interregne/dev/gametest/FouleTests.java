package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.foule.FouleGraphe;
import fr.kodistan.interregne.cite.foule.FouleSim;
import fr.kodistan.interregne.cite.foule.FouleSol;
import fr.kodistan.interregne.cite.foule.FouleVoies;
import fr.kodistan.interregne.cite.foule.FouleZones;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.shop.Vendors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The crowd without entities on a real world ({@code ./gradlew runGameTestServer}): a street of about thirty blocks in an L,
 * a vendor put there by the "pnj" layer's own code ({@link CiteSpawns#apply}) and a counter beside the way; the ways are
 * drawn from the blocks of the test, cut by the zones, and the crowd walks 2 400 ticks. At no tick is a passer-by nearer
 * than R to the vendor where he really stands or to the counter, and no passer-by is an entity.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class FouleTests
{
    private static final int FLOOR = 1;
    private static final int FEET = FLOOR + 1;

    private FouleTests()
    {
    }

    @GameTest(template = "empty_large", timeoutTicks = 200)
    public static void aucunPassantDansLaZoneDUnVendeur(final GameTestHelper helper)
    {
        // An L of paving three wide: 22 blocks along x, then 12 along z
        for (int x = 1; x <= 22; x++)
        {
            for (int z = 1; z <= 3; z++)
            {
                helper.setBlock(new BlockPos(x, FLOOR, z), Blocks.STONE_BRICKS);
            }
        }
        for (int x = 20; x <= 22; x++)
        {
            for (int z = 4; z <= 14; z++)
            {
                helper.setBlock(new BlockPos(x, FLOOR, z), Blocks.STONE_BRICKS);
            }
        }
        // A post on the way: nobody walks through it
        final BlockPos post = new BlockPos(8, FEET, 2);
        helper.setBlock(post, Blocks.OAK_FENCE);

        final String key = "essai_foule/" + UUID.randomUUID();
        final BlockPos vendorAt = helper.absolutePos(new BlockPos(12, FEET, 3));
        final Marker vendor = new Marker(Marker.Kind.PNJ, vendorAt.getX(), vendorAt.getY(), vendorAt.getZ(), Direction.NORTH, "colporteur", key);
        final BlockPos counterAt = helper.absolutePos(new BlockPos(22, FEET, 13));
        final Marker counter = Marker.counter(counterAt.getX(), counterAt.getY(), counterAt.getZ(), Direction.WEST, "minecraft:barrel");
        final CiteSpawns spawns = CiteSpawns.get(helper.getLevel().getServer());
        final Object made = spawns.apply(helper.getLevel(), vendor, vendorAt);
        spawns.apply(helper.getLevel(), counter, counterAt);
        if (!(made instanceof ShopkeeperEntity keeper))
        {
            helper.fail("the vendor was not put down");
            return;
        }

        // The ways from the test's own blocks, along the middle of the L
        final BlockPos o = helper.absolutePos(BlockPos.ZERO);
        final FouleVoies.Sol sol = FouleSol.monde(helper.getLevel(), 0, 0, 0);
        final FouleVoies.Pieds pieds = (x, z) -> sol.debout(x, o.getY() + FEET, z) ? o.getY() + FEET : Integer.MIN_VALUE;
        final double[][] middle = {{o.getX() + 1.5, o.getZ() + 2.5}, {o.getX() + 21.5, o.getZ() + 2.5}, {o.getX() + 21.5, o.getZ() + 14.5}};
        final FouleGraphe brut = new FouleGraphe(FouleVoies.trace(FouleVoies.cellules(middle, false, 0), pieds));
        if (brut.longueur() < 25)
        {
            helper.fail("the street's ways are " + brut.longueur() + " blocks long, not about thirty");
            return;
        }
        final BlockPos postAbs = helper.absolutePos(post);
        for (final FouleGraphe.Voie v : brut.voies())
        {
            for (int i = 0; i < v.size(); i++)
            {
                if (v.x()[i] == postAbs.getX() && v.z()[i] == postAbs.getZ())
                {
                    helper.fail("a way goes through the post");
                    return;
                }
            }
        }

        final FouleZones zones = FouleZones.de(FouleZones.reperes(List.of(vendor, counter)), FouleZones.Ecarts.AUCUN);
        final FouleSim sim = new FouleSim(FouleVoies.clip(brut, zones), zones, 1234L, 8);
        if (sim.passants().isEmpty())
        {
            helper.fail("no passer-by on the street");
            return;
        }
        final double vx = keeper.getX();
        final double vz = keeper.getZ();
        final double cx = counterAt.getX() + 0.5;
        final double cz = counterAt.getZ() + 0.5;
        final List<String> problems = new ArrayList<>();
        for (int t = 0; t < 2400 && problems.size() < 5; t++)
        {
            sim.step();
            for (final FouleSim.Passant p : sim.passants())
            {
                final double dv = Math.hypot(p.x() - vx, p.z() - vz);
                final double dc = Math.hypot(p.x() - cx, p.z() - cz);
                if (dv < FouleZones.R || dc < FouleZones.R)
                {
                    problems.add(String.format(Locale.ROOT, "tick %d : passant %d à %.2f du vendeur, %.2f du comptoir", t, p.index, dv, dc));
                }
            }
        }
        if (!problems.isEmpty())
        {
            helper.fail(String.join(" ; ", problems));
            return;
        }
        if (sim.refus() != 0)
        {
            helper.fail(sim.refus() + " steps refused at a zone's edge");
            return;
        }
        helper.runAfterDelay(2, () -> {
            final AABB volume = new AABB(helper.absolutePos(BlockPos.ZERO)).expandTowards(24, 6, 16);
            final List<ShopkeeperEntity> people = helper.getLevel().getEntitiesOfClass(ShopkeeperEntity.class, volume);
            for (final ShopkeeperEntity e : people)
            {
                if (Vendors.STROLLERS.contains(e.vendor()))
                {
                    helper.fail("a passer-by is an entity: " + e.vendor());
                    return;
                }
            }
            if (people.size() != 1)
            {
                helper.fail(people.size() + " NPC entities in the street, the vendor only was expected");
                return;
            }
            helper.succeed();
        });
    }
}
