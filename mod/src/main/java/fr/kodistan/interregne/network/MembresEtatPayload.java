package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Server to client: what this player sees of their town's members. Sent at login and after every change.
 * Durations are what is left when the server sent it, in real milliseconds.
 *
 * @param villeId          the player's town, -1 when they have none
 * @param villeNom         its name, "" when none
 * @param membres          the members (at most 2), the technical owner is never told apart
 * @param sorties          invitations this town sent that are still waiting
 * @param preavis          the member being sent away (notice running), null if none
 * @param preavisResteMs   time left on that notice; it waits for peace when the town is at war
 * @param guerre           the town is on one side of a declared war: no leaving, no sending away
 * @param attenteResteMs   time left before this player may found or join a town again (0 = free)
 * @param abandonActif     the last member may leave by abandoning the town (lot 4); false in this lot
 */
public record MembresEtatPayload(int villeId, String villeNom, List<Membre> membres, List<Sortie> sorties, @Nullable UUID preavis,
                                 long preavisResteMs, boolean guerre, long attenteResteMs, boolean abandonActif, int places) implements CustomPacketPayload
{
    public record Membre(UUID uuid, String nom, boolean enLigne, String texValeur, String texSignature)
    {
    }

    public record Sortie(UUID uuid, String nom, long expireDansMs, String texValeur, String texSignature)
    {
    }

    public static final MembresEtatPayload AUCUNE = new MembresEtatPayload(-1, "", List.of(), List.of(), null, 0, false, 0, false, 0);

    public static final Type<MembresEtatPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "membres_etat"));

    public static final StreamCodec<FriendlyByteBuf, MembresEtatPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
          buf.writeVarInt(p.villeId());
          buf.writeUtf(p.villeNom(), MembresCodec.TEXTE);
          buf.writeVarInt(p.membres().size());
          for (final Membre m : p.membres())
          {
              buf.writeUUID(m.uuid());
              buf.writeUtf(m.nom(), MembresCodec.TEXTE);
              buf.writeBoolean(m.enLigne());
              buf.writeUtf(m.texValeur(), MembresCodec.TEXTURES);
              buf.writeUtf(m.texSignature(), MembresCodec.TEXTURES);
          }
          buf.writeVarInt(p.sorties().size());
          for (final Sortie s : p.sorties())
          {
              buf.writeUUID(s.uuid());
              buf.writeUtf(s.nom(), MembresCodec.TEXTE);
              buf.writeVarLong(s.expireDansMs());
              buf.writeUtf(s.texValeur(), MembresCodec.TEXTURES);
              buf.writeUtf(s.texSignature(), MembresCodec.TEXTURES);
          }
          MembresCodec.writeUuid(buf, p.preavis());
          buf.writeVarLong(p.preavisResteMs());
          buf.writeBoolean(p.guerre());
          buf.writeVarLong(p.attenteResteMs());
          buf.writeBoolean(p.abandonActif());
          buf.writeVarInt(p.places());
      },
      buf -> {
          final int id = buf.readVarInt();
          final String nom = buf.readUtf(MembresCodec.TEXTE);
          final int nm = Math.min(buf.readVarInt(), 16);
          final java.util.ArrayList<Membre> membres = new java.util.ArrayList<>(nm);
          for (int i = 0; i < nm; i++)
          {
              membres.add(new Membre(buf.readUUID(), buf.readUtf(MembresCodec.TEXTE), buf.readBoolean(),
                buf.readUtf(MembresCodec.TEXTURES), buf.readUtf(MembresCodec.TEXTURES)));
          }
          final int ns = Math.min(buf.readVarInt(), 64);
          final java.util.ArrayList<Sortie> sorties = new java.util.ArrayList<>(ns);
          for (int i = 0; i < ns; i++)
          {
              sorties.add(new Sortie(buf.readUUID(), buf.readUtf(MembresCodec.TEXTE), buf.readVarLong(),
                buf.readUtf(MembresCodec.TEXTURES), buf.readUtf(MembresCodec.TEXTURES)));
          }
          return new MembresEtatPayload(id, nom, List.copyOf(membres), List.copyOf(sorties), MembresCodec.readUuid(buf), buf.readVarLong(),
            buf.readBoolean(), buf.readVarLong(), buf.readBoolean(), buf.readVarInt());
      });

    public MembresEtatPayload
    {
        villeNom = MembresCodec.texte(villeNom);
        membres = membres == null ? List.of() : membres;
        sorties = sorties == null ? List.of() : sorties;
    }

    public boolean aUneVille()
    {
        return villeId >= 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
