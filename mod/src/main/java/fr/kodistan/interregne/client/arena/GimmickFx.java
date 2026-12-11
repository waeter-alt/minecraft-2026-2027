package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaFxPayload;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Where the {@link ArenaFxPayload}s go on the client: to the handler a feature or an arena registered for the payload's
 * channel (an arena id, or a common feature's word), from its own client parts. A channel nobody handles is dropped.
 */
public final class GimmickFx
{
    private static final Map<String, Consumer<ArenaFxPayload>> HANDLERS = new ConcurrentHashMap<>();

    private GimmickFx()
    {
    }

    public static void register(final String channel, final Consumer<ArenaFxPayload> handler)
    {
        HANDLERS.put(channel, handler);
    }

    public static void handle(final ArenaFxPayload payload)
    {
        // The Influence gains of every arena go to the PvP HUD's gauge
        final Consumer<ArenaFxPayload> handler = InfluenceGauge.CHANNEL.equals(payload.channel()) ? InfluenceGauge::onFx
          : HANDLERS.get(payload.channel());
        if (handler == null)
        {
            return;
        }
        try
        {
            handler.accept(payload);
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : effet {} / {} en échec", payload.channel(), payload.kind(), e);
        }
    }
}
