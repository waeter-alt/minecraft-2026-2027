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
 * One puff of the smoke bomb's cloud ({@code interregne:arena_smoke}, retours 2, conception 2.2): its own life, so that
 * every puff of a cloud ends with the cloud and none needs replacing, and its size.
 *
 * @param life ticks it lasts, its last 20 fading out
 * @param size edge of its square, in blocks
 */
public record ArenaSmokeOptions(int life, float size) implements ParticleOptions
{
    public static final MapCodec<ArenaSmokeOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
      Codec.INT.fieldOf("life").forGetter(ArenaSmokeOptions::life),
      Codec.FLOAT.fieldOf("size").forGetter(ArenaSmokeOptions::size)
    ).apply(instance, ArenaSmokeOptions::new));

    public static final StreamCodec<ByteBuf, ArenaSmokeOptions> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, ArenaSmokeOptions::life,
      ByteBufCodecs.FLOAT, ArenaSmokeOptions::size,
      ArenaSmokeOptions::new);

    @Override
    public ParticleType<?> getType()
    {
        return ArenaItemParts.SMOKE_PARTICLE.get();
    }
}
