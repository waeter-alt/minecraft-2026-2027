package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaTrapParts;
import fr.kodistan.interregne.arena.ArenaTraps;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the traps and consoles (T5).
 * <ul>
 *   <li>{@code arene-console}: two consoles on a stone floor in front of the player, one ready (green light), one
 *   recharging (red).</li>
 *   <li>{@code arene-piege}: the same consoles behind a trap volume: the red signal box (flashing, caught at either
 *   phase) on the left, the green box of a running gas trap on the right.</li>
 * </ul>
 * The blocks stay in the test world of the worktree after the capture.
 */
public final class TrapShots
{
    private TrapShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-console" -> targets.add(new UiScenarios.Target("arene-console", 60, () -> consoles(false)));
            case "arene-piege" -> targets.add(new UiScenarios.Target("arene-piege", 60, () -> consoles(true)));
            default -> {
                return false;
            }
        }
        return true;
    }

    private static void consoles(final boolean volumes)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null)
        {
            return;
        }
        mc.player.setXRot(volumes ? 30 : 38);
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null)
            {
                return;
            }
            final ServerLevel level = player.serverLevel();
            final Direction facing = player.getDirection();
            final Direction side = facing.getClockWise();
            final BlockPos front = player.blockPosition().relative(facing, volumes ? 7 : 3);
            final int y = player.blockPosition().getY();
            for (int along = -1; along <= 6; along++)
            {
                for (int across = -5; across <= 5; across++)
                {
                    final BlockPos floor = front.relative(facing, along).relative(side, across).atY(y - 1);
                    level.setBlock(floor, Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    for (int up = 0; up <= 3; up++)
                    {
                        level.setBlock(floor.above(up + 1), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
            final BlockPos left = front.relative(side, -1).atY(y);
            final BlockPos right = front.relative(side, 1).atY(y);
            final Direction toPlayer = facing.getOpposite();
            level.setBlock(left, ArenaTrapParts.CONSOLE.get().defaultBlockState().setValue(ArenaConsoleBlock.FACING, toPlayer)
              .setValue(ArenaConsoleBlock.READY, true), Block.UPDATE_ALL);
            level.setBlock(right, ArenaTrapParts.CONSOLE.get().defaultBlockState().setValue(ArenaConsoleBlock.FACING, toPlayer)
              .setValue(ArenaConsoleBlock.READY, false), Block.UPDATE_ALL);
            if (!volumes)
            {
                return;
            }
            final BlockPos signalFrom = front.relative(facing, 2).relative(side, -5).atY(y);
            final BlockPos signalTo = front.relative(facing, 5).relative(side, -1).atY(y + 2);
            final BlockPos gasFrom = front.relative(facing, 2).relative(side, 1).atY(y);
            final BlockPos gasTo = front.relative(facing, 5).relative(side, 5).atY(y + 2);
            mc.execute(() -> {
                GimmickFx.handle(volume(signalFrom, signalTo, "signal", ArenaTraps.SIGNAL_COLOR));
                GimmickFx.handle(volume(gasFrom, gasTo, "actif", ArenaTraps.Type.GAZ.color));
            });
        });
    }

    private static ArenaFxPayload volume(final BlockPos a, final BlockPos b, final String kind, final int color)
    {
        final Vec3 min = new Vec3(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        final Vec3 max = new Vec3(Math.max(a.getX(), b.getX()) + 1, Math.max(a.getY(), b.getY()) + 1, Math.max(a.getZ(), b.getZ()) + 1);
        return new ArenaFxPayload(ArenaTraps.CHANNEL, kind, List.of(min, max), color, 20 * 60, 1.0F);
    }
}
