package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.BoardActionPayload;
import fr.kodistan.interregne.cite.eglise.GroupBoardService;
import fr.kodistan.interregne.economy.BankCounterBlock;
import fr.kodistan.interregne.economy.mine.MineCollect;
import fr.kodistan.interregne.network.BankActionPayload;
import fr.kodistan.interregne.network.BoardRefreshPayload;
import fr.kodistan.interregne.network.MineActionPayload;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.network.TerminalDepositPayload;
import fr.kodistan.interregne.network.TerminalWithdrawPayload;
import fr.kodistan.interregne.network.ThroneActionPayload;
import fr.kodistan.interregne.politics.IntendantBoardBlock;
import fr.kodistan.interregne.politics.ThroneBlock;
import fr.kodistan.interregne.region.Regions;
import fr.kodistan.interregne.warehouse.Terminal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * CIT-04 / CIT-05 and their kin: a packet from a modified client names a position a million blocks away. Reading the world
 * there (a block, or MineColonies' colony lookup, which reads the chunk) loads and generates that chunk on the server thread:
 * a stream of such packets froze the server. Every handler that takes a position from the client must leave a far chunk
 * unloaded.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PaquetsLointainsTests
{
    private PaquetsLointainsTests()
    {
    }

    private static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(PaquetsLointainsTests.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    /**
     * Sends the packet built for a far position (each test its own, so no test loads another's chunk) and checks that the
     * chunk there is still not loaded.
     */
    private static void farStaysUnloaded(final GameTestHelper helper, final int slot, final BiConsumer<BlockPos, IPayloadContext> send)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos far = new BlockPos(1_000_000 + slot * 4_096, 64, -1_000_000 - slot * 4_096);
        final int cx = SectionPos.blockToSectionCoord(far.getX());
        final int cz = SectionPos.blockToSectionCoord(far.getZ());
        if (level.hasChunk(cx, cz))
        {
            helper.fail("the far chunk of slot " + slot + " is already loaded before the packet");
            return;
        }
        final ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "client-modifie"));
        final BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        send.accept(far, from(player));
        if (level.hasChunk(cx, cz))
        {
            helper.fail("the packet loaded a chunk a million blocks away (slot " + slot + ")");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tableauDesGroupes(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 0, (pos, context) -> GroupBoardService.onAction(new BoardActionPayload(pos, BoardActionPayload.WITHDRAW, false, 0, ""), context));
    }

    @GameTest(template = "empty")
    public static void marcheImperial(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 1, (pos, context) -> Regions.onAction(new RegionActionPayload(pos, RegionActionPayload.MARKET_BUY, 0, 1), context));
    }

    @GameTest(template = "empty")
    public static void comptoirDuDepot(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 2, (pos, context) -> Regions.onAction(new RegionActionPayload(pos, RegionActionPayload.COMPTOIR_OPEN, 0, 0), context));
    }

    @GameTest(template = "empty")
    public static void guichetDeLaBanque(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 3, (pos, context) -> BankCounterBlock.onAction(new BankActionPayload(pos, BankActionPayload.DEPOSIT, 1), context));
    }

    @GameTest(template = "empty")
    public static void tableauDesIntendants(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 4, (pos, context) -> IntendantBoardBlock.onRefresh(new BoardRefreshPayload(pos), context));
    }

    @GameTest(template = "empty")
    public static void trone(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 5, (pos, context) -> ThroneBlock.onAction(new ThroneActionPayload(pos, ThroneActionPayload.DELIVER, "", 0), context));
    }

    @GameTest(template = "empty")
    public static void mineDeCouronnes(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 6, (pos, context) -> MineCollect.onAction(new MineActionPayload(pos, MineActionPayload.COLLECT), context));
    }

    @GameTest(template = "empty")
    public static void registreDeLEntrepot(final GameTestHelper helper)
    {
        farStaysUnloaded(helper, 7, (pos, context) -> {
            Terminal.onDeposit(new TerminalDepositPayload(pos), context);
            Terminal.onWithdraw(new TerminalWithdrawPayload(pos, new ItemStack(Items.WHEAT), 1), context);
        });
    }
}
