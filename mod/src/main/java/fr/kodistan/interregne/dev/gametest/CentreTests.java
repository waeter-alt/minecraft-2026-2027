package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.CiteStructure;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.ShapeFix;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.centre.Banque;
import fr.kodistan.interregne.cite.centre.Banquier;
import fr.kodistan.interregne.cite.centre.HotelDesVentes;
import fr.kodistan.interregne.cite.centre.ParcelleHotelDeVille;
import fr.kodistan.interregne.cite.centre.Taverne;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.economy.BankCounterBlock;
import fr.kodistan.interregne.cite.shop.ShopBehaviour;
import fr.kodistan.interregne.economy.Couronnes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The centre's vendors on a real server ({@code ./gradlew runGameTestServer}): the banker is registered at start and serves
 * from the nearest wicket, and from none that is too far.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CentreTests
{
    private CentreTests()
    {
    }

    @GameTest(template = "empty")
    public static void bankerServesFromTheNearestWicket(final GameTestHelper helper)
    {
        final BlockPos near = new BlockPos(4, 1, 2);
        final BlockPos far = new BlockPos(14, 1, 2);
        helper.setBlock(near, Couronnes.GUICHET.get());
        helper.setBlock(far, Couronnes.GUICHET.get());
        final BlockPos banker = helper.absolutePos(new BlockPos(2, 1, 2));
        final BlockPos found = Banquier.counterNear(helper.getLevel(), banker);
        if (!helper.absolutePos(near).equals(found))
        {
            helper.fail("the banker should pick the near wicket, found " + found);
            return;
        }
        helper.setBlock(near, Blocks.AIR);
        if (Banquier.counterNear(helper.getLevel(), banker) != null)
        {
            helper.fail("a wicket 12 blocks away is out of reach");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bankerIsRegistered(final GameTestHelper helper)
    {
        if (ShopBehaviour.of(Banquier.VENDOR) == ShopBehaviour.NONE)
        {
            helper.fail("no behaviour registered for the banker");
            return;
        }
        helper.succeed();
    }

    /**
     * Each centre building drawn in memory, copied block for block into the real world, then its markers brought to life by the
     * "pnj" layer: the vendors stand where they were asked, the bank's wickets are the real counter block, nothing throws on a
     * block state the world refuses.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void centreBuildingsComeToLifeInARealWorld(final GameTestHelper helper)
    {
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        final CiteStructure[] all = {new Banque(), new HotelDesVentes(), new Taverne(), new ParcelleHotelDeVille()};
        final String[] vendors = {"banquier", "commissaire_priseur", "aubergiste"};
        int offset = 0;
        int vendorsAsked = 0;
        int wickets = 0;
        final CiteSpawns spawns = CiteSpawns.get(helper.getLevel().getServer());
        for (final CiteStructure structure : all)
        {
            final CiteStructure.Sample sample = structure.samples().get(0);
            final MemoryCanvas canvas = new MemoryCanvas();
            // 80 blocks up, as the casino (60) and the shooting range (40): these buildings are far wider than the 5-block
            // template and, at ground level, spilled into the neighbouring tests
            structure.build(Site.flat(canvas, sample.width(), sample.depth(), origin.getY() + 80, sample.seed(), "essai/" + sample.name()));
            ShapeFix.apply(canvas);
            final int ox = origin.getX() + offset;
            final int oz = origin.getZ() + 8;
            canvas.forEach((x, y, z, state) -> helper.getLevel().setBlock(new BlockPos(ox + x, y, oz + z), state, 2));
            for (final Marker m : canvas.markers())
            {
                final BlockPos at = new BlockPos(ox + m.x(), m.y(), oz + m.z());
                final Object made = spawns.apply(helper.getLevel(), m, at);
                if (m.kind() == Marker.Kind.PNJ)
                {
                    // Figurants (clients, guards) come to life too, but only the buildings' own vendors are counted
                    if (java.util.List.of(vendors).contains(m.id()))
                    {
                        vendorsAsked++;
                    }
                    if (!(made instanceof ShopkeeperEntity vendor) || !vendor.isAlive() || !m.id().equals(vendor.vendor()))
                    {
                        helper.fail("vendor " + m.id() + " was not made");
                        return;
                    }
                }
                else if (m.kind() == Marker.Kind.COMPTOIR && made == null)
                {
                    helper.fail("counter block " + m.id() + " is not registered (" + m.key() + ")");
                    return;
                }
                else if (m.kind() == Marker.Kind.COMPTOIR && m.id().equals("interregne:guichet_imperial"))
                {
                    wickets++;
                    if (!(helper.getLevel().getBlockState(at).getBlock() instanceof BankCounterBlock))
                    {
                        helper.fail("no wicket at " + at);
                        return;
                    }
                }
            }
            offset += sample.width() + 6;
        }
        if (vendorsAsked != vendors.length || wickets < 3)
        {
            helper.fail("expected " + vendors.length + " vendors and 3 wickets or more, got " + vendorsAsked + " and " + wickets);
            return;
        }
        helper.succeed();
    }
}
