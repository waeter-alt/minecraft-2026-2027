package fr.kodistan.interregne.client.arena.giant;

import fr.kodistan.interregne.arena.giant.ArenaGiant;
import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Client side of the giant (docs/oneshot/arenes-geant-conception.md, 3 and 4): what each giant one sees is doing, from
 * the {@link ArenaGiantPayload}s, and the classes that want them (animations, glowing fists, block wave) as listeners.
 * Whether an entity is a giant at all is not here: it is the Rage's synced scale modifier.
 */
public final class GiantClientParts
{
    /** What a giant is doing, as this client knows it. Times are the client level's game time. */
    public static final class GiantView
    {
        /** When its hammer charge started, -1 when not charging. */
        public long chargeStart = -1;
        /** Until when it catches its breath, -1 when not. */
        public long breathUntil = -1;
        public int lastSide = -1;
        public int lastVariant;
        public long lastSweep = -1;
        /** The last slam's tier ({@link GiantNumbers.Tier} ordinal), -1 before any. */
        public int slamTier = -1;
        public long slamAt = -1;

        public boolean charging()
        {
            return chargeStart >= 0;
        }

        /** The hammer's charge now, 0 to 1, even over the server's charge time; 0 when not charging. */
        public double charge()
        {
            return chargeStart < 0 ? 0 : GiantNumbers.charge((int) Math.max(0, now() - chargeStart), ArenaGiant.chargeTicks());
        }

        public boolean breathing()
        {
            return breathUntil >= 0 && now() < breathUntil;
        }
    }

    private static final Map<Integer, GiantView> VIEWS = new ConcurrentHashMap<>();
    private static final List<Consumer<ArenaGiantPayload>> LISTENERS = new CopyOnWriteArrayList<>();

    private GiantClientParts()
    {
    }

    /** From {@code ArenaClientParts}, on a client only. */
    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> reset());
    }

    /** Called with every giant payload, after this class has read it. */
    public static void addListener(final Consumer<ArenaGiantPayload> listener)
    {
        LISTENERS.add(listener);
    }

    public static void onGiant(final ArenaGiantPayload payload)
    {
        final GiantView view = VIEWS.computeIfAbsent(payload.entityId(), id -> new GiantView());
        final long now = now();
        switch (payload.kind())
        {
            case ArenaGiantPayload.SWEEP ->
            {
                view.lastSide = payload.side();
                view.lastVariant = payload.variant();
                view.lastSweep = now;
            }
            case ArenaGiantPayload.CHARGE -> view.chargeStart = now;
            case ArenaGiantPayload.CANCEL -> view.chargeStart = -1;
            case ArenaGiantPayload.SLAM ->
            {
                view.chargeStart = -1;
                view.slamTier = payload.tier();
                view.slamAt = now;
            }
            case ArenaGiantPayload.BREATH -> view.breathUntil = now + GiantNumbers.BREATH_TICKS;
            default ->
            {
            }
        }
        for (final Consumer<ArenaGiantPayload> listener : LISTENERS)
        {
            listener.accept(payload);
        }
    }

    @Nullable
    public static GiantView view(final int entityId)
    {
        return VIEWS.get(entityId);
    }

    /** Leaving the world: every giant, stun and puppet forgotten. */
    public static void reset()
    {
        VIEWS.clear();
        StunClient.reset();
        GiantPuppet.reset();
    }

    static long now()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }
}
