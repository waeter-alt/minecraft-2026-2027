package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server to client: the invitations this player received and has not answered.
 *
 * @param ouvrir true when the server judged it a safe moment to show the letter (login, new invitation, retry);
 *               false for a plain update (an invitation expired, another was accepted): the client must not pop a letter
 */
public record MembresInvitationsPayload(List<Invitation> invitations, boolean ouvrir) implements CustomPacketPayload
{
    /**
     * @param couleur  the town's team colour (ARGB), 0 if unknown
     * @param banniere the town's flag ({@code BannerPatternLayers} as JSON), "" if none
     * @param texValeur the inviter's skin ({@code textures} property of their profile), "" if unknown: shown even when they are offline
     */
    public record Invitation(int id, int villeId, String villeNom, String parNom, UUID parUuid, int niveau, int habitants, long expireDansMs,
                             int couleur, String banniere, String texValeur, String texSignature)
    {
    }

    public static final Type<MembresInvitationsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_invitations"));

    public static final StreamCodec<FriendlyByteBuf, MembresInvitationsPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeVarInt(p.invitations().size());
          for (final Invitation i : p.invitations())
          {
              buf.writeVarInt(i.id());
              buf.writeVarInt(i.villeId());
              buf.writeUtf(i.villeNom(), MembresCodec.TEXTE);
              buf.writeUtf(i.parNom(), MembresCodec.TEXTE);
              buf.writeUUID(i.parUuid());
              buf.writeVarInt(i.niveau());
              buf.writeVarInt(i.habitants());
              buf.writeVarLong(i.expireDansMs());
              buf.writeInt(i.couleur());
              buf.writeUtf(i.banniere(), MembresCodec.TEXTURES);
              buf.writeUtf(i.texValeur(), MembresCodec.TEXTURES);
              buf.writeUtf(i.texSignature(), MembresCodec.TEXTURES);
          }
          buf.writeBoolean(p.ouvrir());
      },
      buf -> {
          final int n = Math.min(buf.readVarInt(), 256);
          final ArrayList<Invitation> list = new ArrayList<>(n);
          for (int k = 0; k < n; k++)
          {
              list.add(new Invitation(buf.readVarInt(), buf.readVarInt(), buf.readUtf(MembresCodec.TEXTE), buf.readUtf(MembresCodec.TEXTE),
                buf.readUUID(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readInt(), buf.readUtf(MembresCodec.TEXTURES),
                  buf.readUtf(MembresCodec.TEXTURES), buf.readUtf(MembresCodec.TEXTURES)));
          }
          return new MembresInvitationsPayload(List.copyOf(list), buf.readBoolean());
      });

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
