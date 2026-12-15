package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.economy.ImperialBank;
import fr.kodistan.interregne.economy.RegionalTreasury;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.BoardRefreshPayload;
import fr.kodistan.interregne.network.OpenBoardPayload;
import fr.kodistan.interregne.network.OpenBoardPayload.CarrierRow;
import fr.kodistan.interregne.network.OpenBoardPayload.ColonyRow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Intendants' dashboard (n° 5), a lectern of the map room in the palace: a live ranking of the colonies, their banks and,
 * for the Intendants alone, the Couronnes the players carry about. Right-click to read; the window asks for a fresh picture
 * every couple of seconds while it stays open. It changes nothing: it only reads.
 */
public class IntendantBoardBlock extends HorizontalDirectionalBlock
{
    public static final com.mojang.serialization.MapCodec<IntendantBoardBlock> CODEC = simpleCodec(IntendantBoardBlock::new);

    private static final double REACH_SQ = 8 * 8;

    public IntendantBoardBlock(final Properties properties)
    {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec()
    {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder)
    {
        builder.add(FACING);
    }

    @Override
    protected InteractionResult useWithoutItem(final BlockState state, final Level level, final BlockPos pos, final Player player, final BlockHitResult hit)
    {
        if (player instanceof ServerPlayer serverPlayer)
        {
            open(serverPlayer, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static void onRefresh(final BoardRefreshPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player
              && player.level().getBlockState(payload.board()).getBlock() instanceof IntendantBoardBlock
              && player.distanceToSqr(payload.board().getCenter()) <= REACH_SQ)
        {
            open(player, payload.board());
        }
    }

    private static boolean mayWatchPurses(final MinecraftServer server, final ServerPlayer player)
    {
        return Empire.get(server).isIntendant(player.getUUID()) || player.hasPermissions(2);
    }

    /**
     * The picture of the Empire as the server sees it now, for this reader.
     */
    public static OpenBoardPayload picture(final MinecraftServer server, final ServerPlayer reader, final BlockPos pos)
    {
        final RegionalTreasury banks = RegionalTreasury.get(server);
        final List<ColonyRow> colonies = new ArrayList<>();
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            // Influence is keyed by Overworld colony id: a colony elsewhere has none, and must not read the Overworld namesake's
            final long influence = colony.getDimension() == Level.OVERWORLD ? Influence.get(server, colony.getID()) : 0;
            colonies.add(new ColonyRow(colony.getName(), colony.getPermissions().getOwnerName(), colony.getCitizenManager().getCurrentCitizenCount(),
              colony.getBuildingManager().getBuildings().size(), influence, banks.balance(colony), banks.capacity(colony)));
        }
        colonies.sort(Comparator.comparingLong(ColonyRow::influence).reversed().thenComparing(Comparator.comparingLong(ColonyRow::bank).reversed()));

        final boolean watch = mayWatchPurses(server, reader);
        final List<CarrierRow> carriers = new ArrayList<>();
        if (watch)
        {
            for (final ServerPlayer online : server.getPlayerList().getPlayers())
            {
                final IColony colony = ImperialBank.colonyOf(online);
                carriers.add(new CarrierRow(online.getGameProfile().getName(), colony == null ? "" : colony.getName(),
                  Wallet.value(new PlayerMainInvWrapper(online.getInventory()))));
            }
            carriers.sort(Comparator.comparingLong(CarrierRow::carried).reversed());
        }
        return new OpenBoardPayload(pos, watch, Empire.get(server).treasury(), server.getPlayerList().getPlayerCount(), colonies, carriers);
    }

    private static void open(final ServerPlayer player, final BlockPos pos)
    {
        PacketDistributor.sendToPlayer(player, picture(player.server, player, pos));
    }
}
