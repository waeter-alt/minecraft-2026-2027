package fr.kodistan.interregne.terrain;

import fr.kodistan.interregne.InterregneMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client → serveur : une passe de la brosse (conception v2, 2.5), envoyée tant que le clic est tenu.
 *
 * @param ville    la ville peinte
 * @param geste    numéro du geste chez le client (de l'appui au relâchement)
 * @param debut    première passe du geste : elle l'ouvre ; une autre passe d'un geste fermé ou inconnu est ignorée
 * @param mode     rang de {@link Brosse.Mode}
 * @param diametre diamètre du pinceau, entre {@code brosseMin} et {@code brosseMax}
 * @param bouton   0 clic gauche (élever), 1 clic droit (creuser) ; ne compte qu'en Élever
 * @param lisser   Maj tenue à l'appui : le geste lisse, quel que soit le mode
 * @param x        colonne du centre
 * @param z        colonne du centre
 */
public record TerraPassePayload(int ville, int geste, boolean debut, int mode, int diametre, int bouton, boolean lisser, int x, int z)
  implements CustomPacketPayload
{
    public static final Type<TerraPassePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "terra_passe"));

    public static final StreamCodec<ByteBuf, TerraPassePayload> STREAM_CODEC = StreamCodec.of(TerraPassePayload::ecrire, TerraPassePayload::lire);

    private static void ecrire(final ByteBuf buf, final TerraPassePayload p)
    {
        VarInt.write(buf, p.ville);
        VarInt.write(buf, p.geste);
        buf.writeBoolean(p.debut);
        VarInt.write(buf, p.mode);
        VarInt.write(buf, p.diametre);
        VarInt.write(buf, p.bouton);
        buf.writeBoolean(p.lisser);
        buf.writeInt(p.x);
        buf.writeInt(p.z);
    }

    private static TerraPassePayload lire(final ByteBuf buf)
    {
        return new TerraPassePayload(VarInt.read(buf), VarInt.read(buf), buf.readBoolean(), VarInt.read(buf), VarInt.read(buf), VarInt.read(buf),
          buf.readBoolean(), buf.readInt(), buf.readInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
