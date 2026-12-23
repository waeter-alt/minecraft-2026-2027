package fr.kodistan.interregne.cite.eglise;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import fr.kodistan.interregne.network.Net;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;

/**
 * The group board on the server: it shows the live announcements and takes a new one or a withdrawal. The client
 * says what it wants; the server checks the board block is there and within reach, sanitises the note, and owns the
 * list (one announcement per player, twenty minutes each).
 */
public final class GroupBoardService
{
    /** Reach to the board, squared. */
    public static final double REACH_SQ = 8.0 * 8.0;

    private GroupBoardService()
    {
    }

    public static void register(final PayloadRegistrar r)
    {
        r.playToServer(BoardActionPayload.TYPE, BoardActionPayload.STREAM_CODEC, GroupBoardService::onAction);
        Net.toClient(r, BoardStatePayload.TYPE, BoardStatePayload.STREAM_CODEC, p -> fr.kodistan.interregne.client.cite.GroupBoardScreen.receive(p));
    }

    private static boolean boardAt(final ServerPlayer player, final BlockPos pos)
    {
        // Distance first: a position from the client read before it loads (and generates) a chunk anywhere (CIT-04)
        return player.distanceToSqr(pos.getCenter()) <= REACH_SQ && player.serverLevel().getBlockState(pos).getBlock() instanceof GroupBoardBlock;
    }

    /**
     * Right-click on a board block.
     */
    public static void open(final ServerPlayer player, final BlockPos pos)
    {
        send(player, pos, "", true);
    }

    public static void onAction(final BoardActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player) || !boardAt(player, payload.pos()))
        {
            return;
        }
        final Result result = switch (payload.action())
        {
            case BoardActionPayload.POST -> post(player, payload.dungeon(), payload.target(), payload.note());
            case BoardActionPayload.WITHDRAW -> withdraw(player);
            default -> new Result("", true);
        };
        send(player, payload.pos(), result.notice(), result.ok());
    }

    public record Result(String notice, boolean ok)
    {
    }

    public static Result post(final ServerPlayer player, final boolean dungeon, final int target, final String note)
    {
        final GroupBoardData data = GroupBoardData.get(player.server);
        final long now = player.server.overworld().getGameTime();
        final boolean had = data.posts().of(player.getUUID()) != null;
        final boolean ok = data.posts().post(new GroupPosts.Post(player.getUUID(), player.getGameProfile().getName(), dungeon, target, GroupPosts.sanitize(note), now), now);
        if (!ok)
        {
            return new Result(target < 0 || target > GroupPosts.maxTarget(dungeon) ? "Ce n'est pas une destination connue." : "Le tableau est plein : réessayez dans quelques minutes.",
              false);
        }
        data.setDirty();
        return new Result(had ? "Votre annonce est remplacée." : "Votre annonce est affichée pour vingt minutes.", true);
    }

    public static Result withdraw(final ServerPlayer player)
    {
        final GroupBoardData data = GroupBoardData.get(player.server);
        if (!data.posts().withdraw(player.getUUID()))
        {
            return new Result("Vous n'avez pas d'annonce sur le tableau.", false);
        }
        data.setDirty();
        return new Result("Votre annonce est retirée.", true);
    }

    /**
     * What the window shows this player.
     */
    public static BoardStatePayload state(final ServerPlayer player, final BlockPos pos, final String notice, final boolean ok)
    {
        final GroupBoardData data = GroupBoardData.get(player.server);
        final long now = player.server.overworld().getGameTime();
        final int purged = data.posts().purge(now);
        if (purged > 0)
        {
            data.setDirty();
        }
        final List<BoardStatePayload.Row> rows = new ArrayList<>();
        for (final GroupPosts.Post post : data.posts().list(now))
        {
            rows.add(new BoardStatePayload.Row(post.name(), post.dungeon(), post.target(), post.note(), (int) Math.max(0, post.expires() - now),
              post.player().equals(player.getUUID())));
        }
        return new BoardStatePayload(pos, rows, notice, ok);
    }

    private static void send(final ServerPlayer player, final BlockPos pos, final String notice, final boolean ok)
    {
        PacketDistributor.sendToPlayer(player, state(player, pos, notice, ok));
    }
}
