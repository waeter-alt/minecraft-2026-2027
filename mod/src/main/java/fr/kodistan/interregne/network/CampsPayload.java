package fr.kodistan.interregne.network;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.war.Camps;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Server to one player: the assaults he has a side in, as he sees them (war.CampsSync). Sent when it changes, empty once he
 * has no side any more.
 *
 * @param allies    entity ids of the troops, guards and players on his side
 * @param ennemis   those of the other side
 * @param etendards the siege banners, by the attacked colony's id
 */
public record CampsPayload(IntSet allies, IntSet ennemis, Map<Integer, Camps.Etendard> etendards) implements CustomPacketPayload
{
    public static final CampsPayload VIDE = new CampsPayload(new IntOpenHashSet(), new IntOpenHashSet(), Map.of());

    public static final Type<CampsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "war_camps"));

    public static final StreamCodec<FriendlyByteBuf, CampsPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
        ecrire(buf, p.allies());
        ecrire(buf, p.ennemis());
        buf.writeVarInt(p.etendards().size());
        p.etendards().forEach((defenseur, etendard) -> {
            buf.writeVarInt(defenseur);
            buf.writeEnum(etendard);
        });
    }, buf -> {
        final IntSet allies = lire(buf);
        final IntSet ennemis = lire(buf);
        final int n = buf.readVarInt();
        final Map<Integer, Camps.Etendard> etendards = new HashMap<>();
        for (int i = 0; i < n; i++)
        {
            etendards.put(buf.readVarInt(), buf.readEnum(Camps.Etendard.class));
        }
        return new CampsPayload(allies, ennemis, etendards);
    });

    public boolean vide()
    {
        return allies.isEmpty() && ennemis.isEmpty() && etendards.isEmpty();
    }

    private static void ecrire(final FriendlyByteBuf buf, final IntSet ids)
    {
        buf.writeVarInt(ids.size());
        for (final int id : ids)
        {
            buf.writeVarInt(id);
        }
    }

    private static IntSet lire(final FriendlyByteBuf buf)
    {
        final int n = buf.readVarInt();
        final IntSet ids = new IntOpenHashSet();
        for (int i = 0; i < n; i++)
        {
            ids.add(buf.readVarInt());
        }
        return ids;
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
