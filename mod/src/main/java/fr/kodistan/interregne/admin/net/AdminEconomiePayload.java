package fr.kodistan.interregne.admin.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Server to client: the « Économie » page. The imperial Treasury, what the Hôtel des Ventes bought and resold today (real
 * day) and the margin its resales brought to the Treasury, the caravans on their way to it, and its dearest lots.
 *
 * @param lotsEnRayon lots on the shelves now, out of {@code lotsMax}
 */
public record AdminEconomiePayload(long tresor, String jour, long rachetes, long rachatsPayes, long revendus, long reventesEncaissees, long marge,
                                   List<CaravaneRow> caravanes, int lotsEnRayon, int lotsMax, List<LotRow> lots) implements CustomPacketPayload
{
    public static final int MAX_CARAVANES = 100;
    public static final int MAX_LOTS = 12;

    /**
     * A caravan of goods on its way to the Hôtel des Ventes.
     *
     * @param secondes left before it arrives at its pace (more if it stops to fight)
     */
    public record CaravaneRow(String ville, int objets, long valeur, int pourcent, long secondes)
    {
        public CaravaneRow
        {
            ville = Wire.clip(ville, 40);
        }

        static void write(final FriendlyByteBuf buf, final CaravaneRow r)
        {
            buf.writeUtf(r.ville(), 40);
            buf.writeVarInt(r.objets());
            buf.writeVarLong(r.valeur());
            buf.writeVarInt(r.pourcent());
            buf.writeVarLong(r.secondes());
        }

        static CaravaneRow read(final FriendlyByteBuf buf)
        {
            return new CaravaneRow(buf.readUtf(40), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(), buf.readVarLong());
        }
    }

    /**
     * A lot on the shelves: its item (registry id, its icon), its name, how many, the price of one.
     */
    public record LotRow(String item, String nom, int nombre, long prix)
    {
        public LotRow
        {
            item = Wire.clip(item, 96);
            nom = Wire.clip(nom, 48);
        }

        static void write(final FriendlyByteBuf buf, final LotRow r)
        {
            buf.writeUtf(r.item(), 96);
            buf.writeUtf(r.nom(), 48);
            buf.writeVarInt(r.nombre());
            buf.writeVarLong(r.prix());
        }

        static LotRow read(final FriendlyByteBuf buf)
        {
            return new LotRow(buf.readUtf(96), buf.readUtf(48), buf.readVarInt(), buf.readVarLong());
        }
    }

    public static final Type<AdminEconomiePayload> TYPE = Wire.type("economie");

    public AdminEconomiePayload
    {
        jour = Wire.clip(jour, 16);
        caravanes = Wire.clip(caravanes, MAX_CARAVANES);
        lots = Wire.clip(lots, MAX_LOTS);
    }

    public static final StreamCodec<FriendlyByteBuf, AdminEconomiePayload> STREAM_CODEC = Wire.codec((buf, p) -> {
        buf.writeVarLong(p.tresor());
        buf.writeUtf(p.jour(), 16);
        buf.writeVarLong(p.rachetes());
        buf.writeVarLong(p.rachatsPayes());
        buf.writeVarLong(p.revendus());
        buf.writeVarLong(p.reventesEncaissees());
        buf.writeVarLong(p.marge());
        Wire.writeList(buf, p.caravanes(), CaravaneRow::write);
        buf.writeVarInt(p.lotsEnRayon());
        buf.writeVarInt(p.lotsMax());
        Wire.writeList(buf, p.lots(), LotRow::write);
    }, buf -> new AdminEconomiePayload(buf.readVarLong(), buf.readUtf(16), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
      buf.readVarLong(), Wire.readList(buf, MAX_CARAVANES, CaravaneRow::read), buf.readVarInt(), buf.readVarInt(), Wire.readList(buf, MAX_LOTS, LotRow::read)));

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
