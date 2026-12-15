package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.commerce.ImperialGate;
import fr.kodistan.interregne.region.Crates;
import fr.kodistan.interregne.region.MarketSites;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * The counter of the city's Entrepôts de la Couronne opens the same market as the dock block, but caravans never
 * arrive at it: otherwise a colony near the city would get its imperial road traced through the ramparts.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EntrepotsTests
{
    private EntrepotsTests()
    {
    }

    /**
     * Placing then using the counter leaves the docks as they were; placing the dock block still registers it.
     * Everything set here is taken back before the test ends: the market sites are shared with the road tests, and
     * the test world is kept from one run to the next.
     */
    @GameTest(template = "empty", batch = "entrepots")
    public static void entrepotsComptoirNestPasUnQuai(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final MarketSites sites = MarketSites.get(server);
        final BlockPos from = helper.absolutePos(BlockPos.ZERO);
        final List<BlockPos> before = ImperialGate.docks(server, from).stream().map(ImperialGate.Dock::pos).toList();

        final BlockPos counter = helper.absolutePos(new BlockPos(1, 1, 1));
        final BlockPos dock = helper.absolutePos(new BlockPos(3, 1, 1));
        try
        {
            helper.getLevel().setBlockAndUpdate(counter, Crates.COMPTOIR.get().defaultBlockState());
            final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "client-entrepots"));
            player.moveTo(counter.getX() + 0.5, counter.getY(), counter.getZ() + 2.5);
            helper.getLevel().getBlockState(counter).useWithoutItem(helper.getLevel(), player,
              new BlockHitResult(Vec3.atCenterOf(counter), Direction.SOUTH, counter, false));

            if (sites.all().contains(counter))
            {
                helper.fail("the counter of the Entrepôts must never become a dock");
                return;
            }
            final List<BlockPos> after = ImperialGate.docks(server, from).stream().map(ImperialGate.Dock::pos).toList();
            if (!after.equals(before))
            {
                helper.fail("the counter changed the docks: " + before + " before, " + after + " after");
                return;
            }

            helper.getLevel().setBlockAndUpdate(dock, Crates.MARCHE.get().defaultBlockState());
            if (!sites.all().contains(dock))
            {
                helper.fail("placing the marche_imperial block must still make it a dock");
                return;
            }
            helper.succeed();
        }
        finally
        {
            sites.remove(dock);
            sites.remove(counter);
            helper.getLevel().setBlockAndUpdate(dock, Blocks.AIR.defaultBlockState());
            helper.getLevel().setBlockAndUpdate(counter, Blocks.AIR.defaultBlockState());
        }
    }
}
