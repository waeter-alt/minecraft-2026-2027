package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaHitPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The HUD layer of the lots 5 to 8 (mod/docs/arenes-gameplay.md, 2.5), above the PvP HUD of the lots 1 to 4: it keeps
 * the last {@link ArenaGimmickPayload} and draws the {@link HudPart}s the features add. Hit markers
 * ({@link ArenaHitPayload}) go to the listeners of {@link #addHitListener}.
 */
public final class GimmickHudLayer
{
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_gimmick_hud");
    private static final ResourceLocation ARENA_HUD = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_hud");
    /** Where the top-centre parts start. */
    public static final int TOP = 6;
    /** How far above the screen's bottom the parts above the hotbar start: hotbar, health and food, a margin. */
    public static final int ABOVE_HOTBAR = 59;

    private static final List<HudPart> PARTS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<ArenaHitPayload>> HIT_LISTENERS = new CopyOnWriteArrayList<>();

    @Nullable
    private static ArenaGimmickPayload state;
    /** Client game time when the state came, to run its countdowns on. */
    private static long stateGameTime;

    private GimmickHudLayer()
    {
    }

    /** From {@code ArenaClientParts}: the layer above {@code interregne:arena_hud}, once that one is there. */
    public static void register(final IEventBus modBus)
    {
        modBus.addListener(EventPriority.LOWEST, RegisterGuiLayersEvent.class,
          event -> event.registerAbove(ARENA_HUD, ID, GimmickHudLayer::render));
    }

    public static void add(final HudPart part)
    {
        PARTS.add(part);
    }

    public static void addHitListener(final Consumer<ArenaHitPayload> listener)
    {
        HIT_LISTENERS.add(listener);
    }

    public static void onState(final ArenaGimmickPayload payload)
    {
        state = payload;
        stateGameTime = gameTime();
    }

    public static void onHit(final ArenaHitPayload payload)
    {
        for (final Consumer<ArenaHitPayload> listener : HIT_LISTENERS)
        {
            try
            {
                listener.accept(payload);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : marqueur de touche en échec", e);
            }
        }
    }

    /** The last state received in this arena, null out of an arena or before the first one. */
    @Nullable
    public static ArenaGimmickPayload state()
    {
        final ArenaGimmickPayload current = state;
        final var arena = ClientArena.arena();
        if (current == null || arena == null || !arena.arena().equals(current.arena()))
        {
            return null;
        }
        return current;
    }

    /** What is left now of a countdown the last state carried, never below 0. */
    public static int ticksLeft(final int ticksWhenSent)
    {
        return (int) Math.max(0, ticksWhenSent - Math.max(0, gameTime() - stateGameTime));
    }

    /** Fake data for the UiShot captures, as if the server had sent it now. */
    public static void demo(final ArenaGimmickPayload payload)
    {
        onState(payload);
    }

    private static long gameTime()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0 : minecraft.level.getGameTime();
    }

    private static void render(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!ClientArena.inArena() || mc.player == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || PARTS.isEmpty())
        {
            return;
        }
        final List<HudPart> parts = new ArrayList<>(PARTS);
        parts.sort(Comparator.comparingInt(HudPart::order));
        int top = TOP;
        int bottom = graphics.guiHeight() - ABOVE_HOTBAR;
        for (final HudPart part : parts)
        {
            try
            {
                switch (part.anchor())
                {
                    case TOP_CENTER -> top += Math.max(0, part.render(graphics, delta, top));
                    case ABOVE_HOTBAR -> bottom -= Math.max(0, part.render(graphics, delta, bottom));
                    case FREE -> part.render(graphics, delta, 0);
                }
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : élément de HUD {} en échec", part.getClass().getSimpleName(), e);
                PARTS.remove(part);
            }
        }
    }
}
