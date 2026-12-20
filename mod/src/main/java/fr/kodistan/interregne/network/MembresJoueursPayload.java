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
 * Server to client: every player the server has seen, except the asker, for the « choose a player » list.
 * {@code villeNom} is the town they belong to ("" = free, may be invited); {@code invite} = the asker's town already
 * invited them.
 */
public record MembresJoueursPayload(List<Joueur> joueurs) implements CustomPacketPayload
{
    public record Joueur(UUID uuid, String nom, boolean enLigne, String villeNom, boolean invite, String texValeur, String texSignature)
    {
    }

    public static final Type<MembresJoueursPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_joueurs"));

    public static final StreamCodec<FriendlyByteBuf, MembresJoueursPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeVarInt(p.joueurs().size());
          for (final Joueur j : p.joueurs())
          {
              buf.writeUUID(j.uuid());
              buf.writeUtf(j.nom(), MembresCodec.TEXTE);
              buf.writeBoolean(j.enLigne());
              buf.writeUtf(j.villeNom(), MembresCodec.TEXTE);
              buf.writeBoolean(j.invite());
              buf.writeUtf(j.texValeur(), MembresCodec.TEXTURES);
              buf.writeUtf(j.texSignature(), MembresCodec.TEXTURES);
          }
      },
      buf -> {
          final int n = Math.min(buf.readVarInt(), 4096);
          final ArrayList<Joueur> joueurs = new ArrayList<>(n);
          for (int i = 0; i < n; i++)
          {
              joueurs.add(new Joueur(buf.readUUID(), buf.readUtf(MembresCodec.TEXTE), buf.readBoolean(), buf.readUtf(MembresCodec.TEXTE),
                buf.readBoolean(), buf.readUtf(MembresCodec.TEXTURES), buf.readUtf(MembresCodec.TEXTURES)));
          }
          return new MembresJoueursPayload(List.copyOf(joueurs));
      });

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
