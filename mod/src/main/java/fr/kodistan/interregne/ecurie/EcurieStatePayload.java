package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Server to client: the player's horses, for the window {@code ecran} names. {@code cible} is the horse the last action was
 * about (the one just bought, for the reveal); {@code refus} says why that action did nothing, "" when it went through.
 */
public record EcurieStatePayload(Ecran ecran, int entity, Contexte contexte, Optional<UUID> active, Optional<UUID> cible, List<Vue> montures) implements CustomPacketPayload
{
    public enum Ecran
    {
        /** The dealer's window. */
        ACHAT,
        /** The boxes' window. */
        BOX,
        /** The purchase went through: the horse comes out. */
        ARRIVEE,
        /** New state for the window that is open. */
        MAJ
    }

    /** {@code ville}: at the stables of the player's own city rather than the imperial ones; {@code armes}: the banner of that city, for who has one. */
    public record Contexte(boolean cadeau, int niveau, boolean ville, Optional<BannerPatternLayers> armes, String refus)
    {
        public static final StreamCodec<RegistryFriendlyByteBuf, Contexte> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Contexte::cadeau, ByteBufCodecs.VAR_INT, Contexte::niveau,
          ByteBufCodecs.BOOL, Contexte::ville, ByteBufCodecs.optional(BannerPatternLayers.STREAM_CODEC), Contexte::armes, ByteBufCodecs.STRING_UTF8, Contexte::refus, Contexte::new);
    }

    /** One horse: {@code repos} seconds of rest left out of {@code duree}. */
    public record Vue(UUID id, Race race, Style style, int lien, Repos repos, boolean offert)
    {
        public static final StreamCodec<ByteBuf, Vue> STREAM_CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Vue::id,
          ByteBufCodecs.idMapper(i -> Race.values()[Math.floorMod(i, Race.values().length)], Race::ordinal), Vue::race,
          Style.STREAM_CODEC, Vue::style, ByteBufCodecs.VAR_INT, Vue::lien, Repos.STREAM_CODEC, Vue::repos, ByteBufCodecs.BOOL, Vue::offert, Vue::new);

        public String nom()
        {
            return style.appele(race);
        }
    }

    public record Repos(int reste, int duree)
    {
        public static final StreamCodec<ByteBuf, Repos> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Repos::reste, ByteBufCodecs.VAR_INT, Repos::duree, Repos::new);
    }

    @Nullable
    public Vue vue(final UUID id)
    {
        return montures.stream().filter(v -> v.id().equals(id)).findFirst().orElse(null);
    }

    public static final Type<EcurieStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "ecurie_etat"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EcurieStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.idMapper(i -> Ecran.values()[Math.floorMod(i, Ecran.values().length)], Ecran::ordinal), EcurieStatePayload::ecran,
      ByteBufCodecs.VAR_INT, EcurieStatePayload::entity,
      Contexte.STREAM_CODEC, EcurieStatePayload::contexte,
      ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), EcurieStatePayload::active,
      ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), EcurieStatePayload::cible,
      Vue.STREAM_CODEC.apply(ByteBufCodecs.list()), EcurieStatePayload::montures,
      EcurieStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
