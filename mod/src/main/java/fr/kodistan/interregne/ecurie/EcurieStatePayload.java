package fr.kodistan.interregne.ecurie;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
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

    /**
     * One horse: {@code repos} seconds of rest left out of {@code duree}; {@code trait}: a draft horse for Icy's Better Horses,
     * the only kind that pulls the {@link Charrette#CHARIOT}.
     */
    public record Vue(UUID id, Race race, Style style, int lien, Repos repos, boolean offert, boolean trait)
    {
        // Seven fields: one more than vanilla's composite takes
        public static final StreamCodec<ByteBuf, Vue> STREAM_CODEC = NeoForgeStreamCodecs.composite(UUIDUtil.STREAM_CODEC, Vue::id,
          ByteBufCodecs.idMapper(i -> Race.values()[Math.floorMod(i, Race.values().length)], Race::ordinal), Vue::race,
          Style.STREAM_CODEC, Vue::style, ByteBufCodecs.VAR_INT, Vue::lien, Repos.STREAM_CODEC, Vue::repos, ByteBufCodecs.BOOL, Vue::offert,
          ByteBufCodecs.BOOL, Vue::trait, Vue::new);

        public String nom()
        {
            return style.appele(race);
        }
    }

    /**
     * The carts of Icy's Better Horses as the stables sell and hitch them: one item, {@link #OBJET}, whose type is in its
     * custom data ({@code {Cart:{Type:"buggy"|"wagon"}}}, what {@code HorseCartItem.storedType} reads). Read here without the
     * mod's classes, so the screens and the saddler's notes work on either side. Prices: the saddler's
     * ({@code cite_shops/palefrenier.json}), keep both the same.
     */
    public enum Charrette
    {
        AUCUNE("", "Aucune", 0),
        CHARRETTE("buggy", "Charrette", 250),
        /** Draft horses only. */
        CHARIOT("wagon", "Grand chariot", 600);

        public static final String OBJET = "icys-better-horses:horse_cart_gear";

        /** The mod's {@code CartType} id. */
        public final String id;
        public final String nom;
        public final int    prix;

        Charrette(final String id, final String nom, final int prix)
        {
            this.id = id;
            this.nom = nom;
            this.prix = prix;
        }

        @Nullable
        public static Charrette de(final String id)
        {
            for (final Charrette c : values())
            {
                if (c.id.equals(id))
                {
                    return c;
                }
            }
            return null;
        }

        /**
         * The cart this item is; AUCUNE for any other item, and for a cart item without a type (the mod would give it the
         * horse's default: a wagon to a draft horse).
         */
        public static Charrette de(final ItemStack stack)
        {
            if (stack.isEmpty() || !OBJET.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()))
            {
                return AUCUNE;
            }
            final CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            final Charrette c = data == null ? null : de(data.copyTag().getCompound("Cart").getString("Type"));
            return c == null ? AUCUNE : c;
        }

        /** How many of this cart the inventory holds. */
        public int dans(final Inventory inventaire)
        {
            int n = 0;
            for (int i = 0; i < inventaire.getContainerSize(); i++)
            {
                n += this != AUCUNE && de(inventaire.getItem(i)) == this ? inventaire.getItem(i).getCount() : 0;
            }
            return n;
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
