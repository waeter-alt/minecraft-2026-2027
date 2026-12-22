package fr.kodistan.interregne.client.warehouse;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.colony.BuildingNames;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.MagicTransferPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The magic network as players see it: a circle opens above the roof the goods leave and draws them up, its twin opens
 * above the roof they reach and lets them down. This class holds what is going on, moved on once a tick (one packet per
 * transfer is all the server sends); {@link MagicCircleRenderer} draws it.
 * <p>
 * One circle per building at most: transfers that follow each other use the circle already open, which closes a moment
 * after the last one.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class MagicCircles
{
    /** Every detail within this distance, for at most {@link #FULL_BUDGET} circles, the nearest. */
    static final double NEAR = 48;
    /** A couple of items within this distance, beyond it the circle and its column of light. */
    static final double MIDDLE = 128;
    static final int FULL_BUDGET = 12;

    private static final int MAX_CIRCLES = 128;
    /** Transfers shown at the same time by one circle; more are not drawn. */
    private static final int MAX_STREAMS = 16;
    static final int MAX_ITEMS = 6;

    enum Detail
    {
        FAR, MIDDLE, FULL
    }

    /** The goods of one transfer at one end of it. */
    static final class Stream
    {
        final boolean up;
        final long start;
        final ItemStack[] items;
        final BakedModel[] models;
        /** For each item, all it takes to draw it from afar; null when its model has drawing code of its own. */
        final List<BakedQuad>[] faces;
        final float phase;

        private Stream(final boolean up, final long start, final ItemStack[] items, final BakedModel[] models, final List<BakedQuad>[] faces, final float phase)
        {
            this.up = up;
            this.start = start;
            this.items = items;
            this.models = models;
            this.faces = faces;
            this.phase = phase;
        }

        int itemTicks()
        {
            return up ? CircleMotion.UP_TICKS : CircleMotion.DOWN_TICKS;
        }

        private long end()
        {
            return start + itemTicks() + (long) Math.max(0, items.length - 1) * CircleMotion.GAP_TICKS;
        }
    }

    static final class Circle
    {
        final BlockPos pos;
        final boolean heart;
        final double x;
        /** The plane of the circle. */
        final double y;
        final double z;
        /** How far under the circle the goods meet the roof. */
        final float drop;
        final float radius;
        final AABB box;
        final List<Stream> streams = new ArrayList<>(4);
        /** Which way the sparks go: set by the transfer that opened the circle, both ways for the warehouse. */
        final boolean up;
        CircleTint tint = CircleTint.UNKNOWN;
        private long lingerUntil;
        float open;
        float openBefore;
        float spin;
        float spinBefore;
        /** Brightness of the moment: it swells when an item goes through. */
        float glow;
        float glowBefore;
        /** When the last item went through: a ring runs outward from there. */
        long rippleAt = Long.MIN_VALUE / 2;
        Detail detail = Detail.FAR;
        /** 0 to 1, follows {@link #detail} smoothly: what only a near circle has fades in and out. */
        float fine;
        float fineBefore;
        double distance2;

        private Circle(final ClientLevel level, final BlockPos pos, final boolean heart, final boolean up)
        {
            this.pos = pos;
            this.heart = heart;
            this.up = up;
            final Vec3 roof = BuildingNames.roof(level, pos);
            radius = heart ? 6.5f : 2.6f;
            x = roof.x;
            y = roof.y + (heart ? 5.0 : 3.2);
            z = roof.z;
            // Over the middle of the footprint the roof may be lower than its ridge or its chimney
            final int middle = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
            drop = (float) Mth.clamp(y - middle, heart ? 4.5 : 2.8, heart ? 14 : 9);
            box = new AABB(x - radius * 2.7, y - Math.max(drop + 1, radius * 2.7), z - radius * 2.7, x + radius * 2.7,
              y + MagicCircleRenderer.columnHeight(heart), z + radius * 2.7);
        }
    }

    private static final List<Circle> CIRCLES = new ArrayList<>();
    private static final Comparator<Circle> NEAREST = Comparator.comparingDouble(circle -> circle.distance2);
    private static ClientLevel level;
    private static long now;

    private MagicCircles()
    {
    }

    /** Nearest first. */
    static List<Circle> circles()
    {
        return CIRCLES;
    }

    static ClientLevel level()
    {
        return level;
    }

    static long now()
    {
        return now;
    }

    public static void receive(final MagicTransferPayload transfer)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return;
        }
        follow(minecraft.level);
        final ItemStack[] items = pick(transfer.goods());
        final BakedModel[] models = new BakedModel[items.length];
        @SuppressWarnings("unchecked") final List<BakedQuad>[] faces = new List[items.length];
        for (int i = 0; i < items.length; i++)
        {
            models[i] = minecraft.getItemRenderer().getModel(items[i], level, null, 0);
            faces[i] = faces(items[i], models[i]);
        }
        final float phase = level.random.nextFloat();
        final long start = now + transfer.delay() + CircleMotion.LEAD_TICKS;
        final CircleTint tint = CircleTint.of(ColonyColors.ofColony(transfer.colony(), true));
        add(tint, transfer.from(), transfer.heart() == MagicTransferPayload.FROM, new Stream(true, start, items, models, faces, phase));
        add(tint, transfer.to(), transfer.heart() == MagicTransferPayload.TO, new Stream(false, start + CircleMotion.ARRIVAL_DELAY_TICKS, items, models, faces, phase));
    }

    /** A flat item's edge is a hundred tiny faces or so, which nobody sees from afar: its front and its back will do. */
    private static List<BakedQuad> faces(final ItemStack item, final BakedModel model)
    {
        if (model.isCustomRenderer() || !List.of(model).equals(model.getRenderPasses(item, true)))
        {
            return null;
        }
        final List<BakedQuad> faces = new ArrayList<>();
        for (final BakedQuad quad : model.getQuads(null, null, level.random))
        {
            if (model.isGui3d() || quad.getDirection().getAxis() == Direction.Axis.Z)
            {
                faces.add(quad);
            }
        }
        for (final Direction side : Direction.values())
        {
            faces.addAll(model.getQuads(null, side, level.random));
        }
        return faces.isEmpty() ? null : faces;
    }

    private static void add(final CircleTint tint, final BlockPos pos, final boolean heart, final Stream stream)
    {
        Circle circle = null;
        for (final Circle other : CIRCLES)
        {
            if (other.pos.equals(pos))
            {
                circle = other;
                break;
            }
        }
        if (circle == null)
        {
            if (CIRCLES.size() >= MAX_CIRCLES)
            {
                return;
            }
            circle = new Circle(level, pos, heart, stream.up);
            CIRCLES.add(circle);
        }
        circle.tint = tint;
        if (circle.streams.size() < MAX_STREAMS)
        {
            circle.streams.add(stream);
        }
    }

    /**
     * The items shown for these goods: every kind at least once, more of them for a bigger load, but never a crowd.
     */
    private static ItemStack[] pick(final List<ItemStack> goods)
    {
        if (goods.isEmpty())
        {
            return new ItemStack[0];
        }
        int total = 0;
        for (final ItemStack stack : goods)
        {
            total += stack.getCount();
        }
        final int shown = Mth.clamp(1 + Mth.log2(Math.max(1, total)), goods.size(), Math.min(MAX_ITEMS, Math.max(total, goods.size())));
        final ItemStack[] items = new ItemStack[shown];
        for (int i = 0; i < shown; i++)
        {
            items[i] = goods.get(i % goods.size());
        }
        return items;
    }

    private static void follow(final ClientLevel current)
    {
        if (level != current)
        {
            level = current;
            CIRCLES.clear();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        follow(null);
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused())
        {
            return;
        }
        now++;
        if (CIRCLES.isEmpty())
        {
            return;
        }
        follow(minecraft.level);
        final Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        for (int i = CIRCLES.size() - 1; i >= 0; i--)
        {
            final Circle circle = CIRCLES.get(i);
            advance(circle);
            if (circle.streams.isEmpty() && circle.open <= 0 && circle.openBefore <= 0)
            {
                CIRCLES.remove(i);
                continue;
            }
            circle.distance2 = eye.distanceToSqr(circle.x, circle.y, circle.z);
        }
        CIRCLES.sort(NEAREST);
        int full = 0;
        for (int i = 0; i < CIRCLES.size(); i++)
        {
            final Circle circle = CIRCLES.get(i);
            if (circle.open <= 0)
            {
                // Waiting for its goods: takes nobody's place
                circle.detail = circle.distance2 < NEAR * NEAR ? Detail.FULL : Detail.MIDDLE;
            }
            else if (circle.distance2 < NEAR * NEAR && full < FULL_BUDGET)
            {
                circle.detail = Detail.FULL;
                full++;
            }
            else
            {
                circle.detail = circle.distance2 < MIDDLE * MIDDLE ? Detail.MIDDLE : Detail.FAR;
            }
            circle.fineBefore = circle.fine;
            circle.fine = Mth.approach(circle.fine, circle.detail == Detail.FULL ? 1 : 0, 0.1f);
        }
    }

    private static void advance(final Circle circle)
    {
        boolean active = now < circle.lingerUntil;
        circle.glowBefore = circle.glow;
        circle.glow *= 0.86f;
        for (int s = circle.streams.size() - 1; s >= 0; s--)
        {
            final Stream stream = circle.streams.get(s);
            final long elapsed = now - stream.start;
            if (elapsed >= -CircleMotion.LEAD_TICKS)
            {
                active = true;
            }
            // Through the circle at the end of the way up, at the start of the way down
            final long through = elapsed - (stream.up ? stream.itemTicks() - 3 : 1);
            if (through >= 0 && through % CircleMotion.GAP_TICKS == 0 && through / CircleMotion.GAP_TICKS < stream.items.length)
            {
                circle.glow = Math.min(1, circle.glow + 0.55f);
                if (now - circle.rippleAt > MagicCircleRenderer.RIPPLE_TICKS)
                {
                    circle.rippleAt = now;
                }
            }
            if (now >= stream.end())
            {
                circle.streams.remove(s);
                circle.lingerUntil = now + CircleMotion.LINGER_TICKS;
                active = true;
            }
        }
        circle.openBefore = circle.open;
        circle.open = active ? Math.min(1, circle.open + 1f / CircleMotion.OPEN_TICKS) : Math.max(0, circle.open - 1f / CircleMotion.CLOSE_TICKS);
        circle.spinBefore = circle.spin;
        // Slow once open; it winds up and down with the opening and the closing
        circle.spin += (circle.heart ? 0.010f : 0.016f) + 0.16f * (1 - circle.open) * (1 - circle.open);
    }
}
