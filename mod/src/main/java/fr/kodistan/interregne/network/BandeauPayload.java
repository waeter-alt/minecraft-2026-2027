package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

/**
 * Server to client: a tutorial banner at the top of the HUD (rewards, founding, level 2, end), in place of chat lines.
 *
 * @param titre     the main line (« ✓ Loge tes habitants », the town's name)
 * @param sousTitre the line under it (« +15 Couronnes, +1 caisse de bois »), may be empty
 * @param grand     a big title (founding, level 2) rather than an ordinary banner
 */
public record BandeauPayload(String titre, String sousTitre, boolean grand) implements CustomPacketPayload
{
    /** The title of the banner that tells the magic circles: the client draws one beside it. Nothing to do, no objective. */
    public static final String RESEAU = "Le réseau runique impérial";
    public static final String RESEAU_TEXTE = "Tu as sans doute remarqué ces cercles magiques au-dessus de tes bâtiments. Les ressources vont toutes seules de "
      + "l'entrepôt aux bâtiments de production, et inversement. Tu n'as rien à faire.";

    public static final Type<BandeauPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "tutorial_bandeau"));

    public static final StreamCodec<FriendlyByteBuf, BandeauPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeUtf(p.titre(), 256);
          buf.writeUtf(p.sousTitre(), 256);
          buf.writeBoolean(p.grand());
      },
      buf -> new BandeauPayload(buf.readUtf(256), buf.readUtf(256), buf.readBoolean()));

    /**
     * Client side: who shows the banners ({@code client/tutorial/Bandeaux}); a dedicated server never links a client class.
     */
    public static volatile Consumer<BandeauPayload> clientSink = p -> {
    };

    public BandeauPayload
    {
        titre = titre == null ? "" : titre;
        sousTitre = sousTitre == null ? "" : sousTitre;
    }

    public static void deliver(final BandeauPayload payload)
    {
        clientSink.accept(payload);
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
