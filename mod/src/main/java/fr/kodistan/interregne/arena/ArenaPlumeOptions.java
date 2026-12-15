package fr.kodistan.interregne.arena;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One puff of a plume ({@code interregne:arena_plume}, retours 3): the thick coloured smoke of the Feu's chimneys, of the
 * airdrops and of the chest that rises from the ground. It goes up at the speed it is given, never slowing, at full
 * brightness. Send it with {@code force} (the far view of a plume is its point).
 *
 * @param life  ticks it lasts, fading out over its last third
 * @param size  edge of its square at birth, in blocks; it grows by half over its life
 * @param color 0xRRGGBB
 */
public record ArenaPlumeOptions(int life, float size, int color) implements ParticleOptions
{
    public static final MapCodec<ArenaPlumeOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
      Codec.INT.fieldOf("life").forGetter(ArenaPlumeOptions::life),
      Codec.FLOAT.fieldOf("size").forGetter(ArenaPlumeOptions::size),
      Codec.INT.fieldOf("color").forGetter(ArenaPlumeOptions::color)
    ).apply(instance, ArenaPlumeOptions::new));

    public static final StreamCodec<ByteBuf, ArenaPlumeOptions> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ArenaPlumeOptions::life,
      ByteBufCodecs.FLOAT, ArenaPlumeOptions::size,
      ByteBufCodecs.VAR_INT, ArenaPlumeOptions::color,
      ArenaPlumeOptions::new);

    @Override
    public ParticleType<?> getType()
    {
        return ArenaPlumeParts.PLUME;
    }
}
