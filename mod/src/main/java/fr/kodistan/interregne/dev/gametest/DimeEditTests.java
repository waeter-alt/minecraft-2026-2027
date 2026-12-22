package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.politics.Edicts;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Influence;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.politics.Tithe;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pré-test 2026-12-22, the tithe: an edict (« Écrasante »…) only weighs on the next tithe, so a town that delivered
 * everything is never caught out by an edict passed while the tithe runs; and the late fine (100 per missing crate) is
 * taken from the late town's treasury and paid into the imperial one, never minted from nothing.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DimeEditTests
{
    /** Duncan's figure, kept here as a literal so the test also reads the rule as it was decided. */
    private static final long FINE_PER_CRATE = 100;

    private DimeEditTests()
    {
    }

    @GameTest(template = "empty", batch = "dime_edit", timeoutTicks = 100)
    public static void anEdictWaitsForTheNextTitheAndTheFineComesFromTheLateTown(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final Empire empire = Empire.get(server);
        final RegionalTreasury treasury = RegionalTreasury.get(server);
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-5, 1, -5)), helper.absolutePos(new BlockPos(50, 1, 50))))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer pa = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "dime_a"));
        final ServerPlayer pb = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), "dime_b"));
        final IColony paid = AdminTests.town(helper, pa, "Dîme payée", new BlockPos(2, 2, 2));
        final IColony late = AdminTests.town(helper, pb, "Dîme en retard", new BlockPos(40, 2, 40));
        final Empire.TitheWeight weightBefore = empire.titheWeight();
        try
        {
            Edicts.setTitheWeight(server, Empire.TitheWeight.ORDINAIRE);
            // A tithe already due, so the next tick settles it
            empire.startTithe(System.currentTimeMillis() - 1);
            final Map<Crate, Integer> basket = Tithe.basket(server, paid);
            helper.assertTrue(!basket.isEmpty(), "panier de dîme vide");
            basket.forEach((crate, count) -> empire.deliveredBy(Tithe.colonyKey(paid)).put(crate.id(), count));
            helper.assertTrue(Tithe.remaining(server, paid).isEmpty(), "la ville n'a pas tout livré");

            // The edict passed while the tithe runs: nothing more is owed now
            Edicts.setTitheWeight(server, Empire.TitheWeight.ECRASANTE);
            helper.assertTrue(Tithe.remaining(server, paid).isEmpty(), "l'édit a alourdi la dîme en cours : reste " + Tithe.describe(Tithe.remaining(server, paid)));

            final int missing = Tithe.remaining(server, late).values().stream().mapToInt(Integer::intValue).sum();
            helper.assertTrue(missing > 0, "la ville en retard ne doit rien");
            treasury.credit(late, 10_000);
            final long influencePaid = Influence.get(server, paid.getID());
            final long paidBalance = treasury.balance(paid);
            final Map<Integer, Long> balances = new HashMap<>();
            for (final IColony colony : Membership.overworldColonies(server))
            {
                balances.put(colony.getID(), treasury.balance(colony));
            }
            final long imperialBefore = empire.treasury();

            Tithe.tick(server);

            helper.assertTrue(Influence.get(server, paid.getID()) == influencePaid, "la ville qui a tout livré a perdu de l'Influence");
            helper.assertTrue(treasury.balance(paid) == paidBalance, "la ville qui a tout livré a payé une amende");
            final long lateLoss = balances.getOrDefault(late.getID(), 0L) - treasury.balance(late);
            helper.assertTrue(lateLoss == FINE_PER_CRATE * missing,
              "amende de la ville en retard : " + lateLoss + " au lieu de " + FINE_PER_CRATE * missing);
            long taken = 0;
            for (final IColony colony : Membership.overworldColonies(server))
            {
                taken += balances.getOrDefault(colony.getID(), 0L) - treasury.balance(colony);
            }
            final long imperialGain = empire.treasury() - imperialBefore;
            helper.assertTrue(imperialGain == taken, "trésor impérial +" + imperialGain + " pour " + taken + " prélevées sur les villes");

            // The next tithe is the one the edict weighs on
            helper.assertTrue(empire.titheActive(), "la dîme suivante n'est pas lancée");
            final int perTypeNext = Tithe.basket(server, paid).values().iterator().next();
            final int perTypeBefore = basket.values().iterator().next();
            helper.assertTrue(perTypeNext == perTypeBefore * 2, "la dîme suivante ne suit pas l'édit : " + perTypeNext + " par type au lieu de " + perTypeBefore * 2);
            helper.succeed();
        }
        finally
        {
            empire.setTitheWeight(weightBefore);
            empire.endTithe();
            for (final IColony town : new IColony[] {paid, late})
            {
                Wars.get(server).removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            }
            ArenaSessionTests.leave(pa);
            ArenaSessionTests.leave(pb);
        }
    }
}
