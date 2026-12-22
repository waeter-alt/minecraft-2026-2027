package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Server to client: the player's own horses as they stand in the boxes of their town's Écurie, for the client to draw them
 * without any entity in the world (and for the hut sheet and the world map). Only data: where each open box is, in world
 * coordinates, and what its horse looks like, if it is in. {@code niveau} 0: no Écurie to show (no town, no hut built, no
 * horse mod), and then nothing else counts but {@code total}.
 *
 * @param total every horse the player owns, those out and beyond the places included ("Tes chevaux : n / places").
 * @param armes the town's banner.
 * @param boxes one per open place, rank 0 first.
 */
public record EcurieExpositionPayload(ResourceKey<Level> dimension, BlockPos hutte, int niveau, int total, Optional<BannerPatternLayers> armes, List<Box> boxes)
  implements CustomPacketPayload
{
    /** A horse as {@link MontureEntites#apparence} saw it, and its breed, to build one the same. */
    public record Apparence(Race race, CompoundTag tag)
    {
        public static final StreamCodec<ByteBuf, Apparence> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.idMapper(i -> Race.values()[Math.floorMod(i, Race.values().length)], Race::ordinal), Apparence::race,
          ByteBufCodecs.COMPOUND_TAG, Apparence::tag,
          Apparence::new);
    }

    /** The place of a rank: the horse's feet and its yaw (Minecraft degrees), and the horse if it is in its box. */
    public record Box(int rang, double x, double y, double z, float lacet, Optional<Apparence> cheval)
    {
        public static final StreamCodec<ByteBuf, Box> STREAM_CODEC = StreamCodec.composite(
          ByteBufCodecs.VAR_INT, Box::rang,
          ByteBufCodecs.DOUBLE, Box::x,
          ByteBufCodecs.DOUBLE, Box::y,
          ByteBufCodecs.DOUBLE, Box::z,
          ByteBufCodecs.FLOAT, Box::lacet,
          ByteBufCodecs.optional(Apparence.STREAM_CODEC), Box::cheval,
          Box::new);
    }

    /** Nothing to show, the player owning {@code total} horses. */
    public static EcurieExpositionPayload aucune(final int total)
    {
        return new EcurieExpositionPayload(Level.OVERWORLD, BlockPos.ZERO, 0, total, Optional.empty(), List.of());
    }

    /** Is there an Écurie to show? */
    public boolean ecurie()
    {
        return niveau > 0;
    }

    @Nullable
    public Box box(final int rang)
    {
        return boxes.stream().filter(b -> b.rang() == rang).findFirst().orElse(null);
    }

    public static final Type<EcurieExpositionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "ecurie_exposition"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EcurieExpositionPayload> STREAM_CODEC = StreamCodec.composite(
      ResourceKey.streamCodec(Registries.DIMENSION), EcurieExpositionPayload::dimension,
      BlockPos.STREAM_CODEC, EcurieExpositionPayload::hutte,
      ByteBufCodecs.VAR_INT, EcurieExpositionPayload::niveau,
      ByteBufCodecs.VAR_INT, EcurieExpositionPayload::total,
      ByteBufCodecs.optional(BannerPatternLayers.STREAM_CODEC), EcurieExpositionPayload::armes,
      Box.STREAM_CODEC.apply(ByteBufCodecs.list()), EcurieExpositionPayload::boxes,
      EcurieExpositionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
