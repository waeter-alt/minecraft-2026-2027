package fr.kodistan.interregne.arena.build;

import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.network.ArenaBuildActionPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.BiConsumer;

/**
 * Where the players' requests on the builds arrive. The counter's rules take them with {@link #setHandler}, from their
 * own parts, so that the network list never changes; without a handler a request does nothing.
 */
public final class ArenaBuildActions
{
    private static volatile BiConsumer<ServerPlayer, ArenaBuildActionPayload> handler = (player, payload) -> {
    };

    private ArenaBuildActions()
    {
    }

    /** @param rules checks everything: the client is never trusted */
    public static void setHandler(final BiConsumer<ServerPlayer, ArenaBuildActionPayload> rules)
    {
        handler = rules;
    }

    public static void onAction(final ArenaBuildActionPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            ArenaSessions.safely(player, "action sur un build", () -> handler.accept(player, payload));
        }
    }
}
