package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to one player or the whole arena dimension: a visual effect of a feature or a gimmick (mod/docs/arenes-gameplay.md,
 * 2.5), so that no arena ever registers a payload of its own. The client hands it to the handler its client parts
 * registered for {@code channel} ({@code GimmickFx.register}).
 *
 * @param channel  who draws it: an arena id ({@code tenebres}…) or a common feature ({@code zone}, {@code tremplin}…)
 * @param kind     what to draw, the channel's own word ({@code onde}, {@code ombre}, {@code eclair}…)
 * @param points   where, as many as the effect needs
 * @param color    0xRRGGBB
 * @param ticks    how long it lasts
 * @param strength size, intensity: the channel's own meaning
 */
public record ArenaFxPayload(String channel, String kind, List<Vec3> points, int color, int ticks, float strength) implements CustomPacketPayload
{
    /** More points than this are not sent (a broken caller must not flood the client). */
    public static final int MAX_POINTS = 256;

    public static final Type<ArenaFxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_fx"));

    public static final StreamCodec<ByteBuf, ArenaFxPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.STRING_UTF8.encode(buf, p.channel());
        ByteBufCodecs.STRING_UTF8.encode(buf, p.kind());
        final int count = Math.min(MAX_POINTS, p.points().size());
        ByteBufCodecs.VAR_INT.encode(buf, count);
        for (int i = 0; i < count; i++)
        {
            final Vec3 point = p.points().get(i);
            ByteBufCodecs.DOUBLE.encode(buf, point.x);
            ByteBufCodecs.DOUBLE.encode(buf, point.y);
            ByteBufCodecs.DOUBLE.encode(buf, point.z);
        }
        ByteBufCodecs.INT.encode(buf, p.color());
        ByteBufCodecs.VAR_INT.encode(buf, p.ticks());
        ByteBufCodecs.FLOAT.encode(buf, p.strength());
    }, buf -> {
        final String channel = ByteBufCodecs.STRING_UTF8.decode(buf);
        final String kind = ByteBufCodecs.STRING_UTF8.decode(buf);
        final int count = Math.min(MAX_POINTS, Math.max(0, ByteBufCodecs.VAR_INT.decode(buf)));
        final List<Vec3> points = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
        {
            points.add(new Vec3(ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf), ByteBufCodecs.DOUBLE.decode(buf)));
        }
        return new ArenaFxPayload(channel, kind, List.copyOf(points), ByteBufCodecs.INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
          ByteBufCodecs.FLOAT.decode(buf));
    });

    /** One point. */
    public static ArenaFxPayload at(final String channel, final String kind, final Vec3 point, final int color, final int ticks, final float strength)
    {
        return new ArenaFxPayload(channel, kind, List.of(point), color, ticks, strength);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
