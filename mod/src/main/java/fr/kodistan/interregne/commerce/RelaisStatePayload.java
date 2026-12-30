package fr.kodistan.interregne.commerce;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server to client: what a colony's Relais commercial shows. {@code notice} is the server's answer to the last action
 * (a refusal, or empty).
 */
public record RelaisStatePayload(int colony, String colonyName, int level, int capacity, long available, String notice, List<Partner> partners, List<Row> contracts,
  List<Tier> tiers, Imperial imperial)
  implements CustomPacketPayload
{
    /**
     * A colony this one could trade with.
     *
     * @param ready true when it is allied and a road joins the two
     */
    public record Partner(int id, String name, boolean ready)
    {
    }

    /**
     * One contract, seen from this colony.
     *
     * @param percent how far the caravan has walked, 0 to 100
     * @param escort  the escort tier bought for it, 0 for none
     * @param soldiers how many of its soldiers are still alive
     * @param goods    for a caravan of goods to the Hôtel des Ventes, one of them (its icon); EMPTY for crates
     * @param total    what the contract pays in all
     * @param phase    for a trade with the Empire, {@code Contract.ALLER} (to the city) or {@code Contract.RETOUR} (back to the town)
     * @param progress blocks walked on the current leg
     * @param length   blocks of that leg
     * @param engaged  its escort is fighting: it stands still
     * @param offerte  the crate the Empire offered: free, and it takes no place among the contracts
     */
    public record Row(long id, int seller, String sellerName, int buyer, String buyerName, int crate, int quantity, long unitPrice, int state, int percent, int escort,
      int soldiers, net.minecraft.world.item.ItemStack goods, long total, int phase, double progress, int length, boolean engaged, boolean offerte)
    {
        /** A contract that is not the offered crate. */
        public Row(final long id, final int seller, final String sellerName, final int buyer, final String buyerName, final int crate, final int quantity,
          final long unitPrice, final int state, final int percent, final int escort, final int soldiers, final net.minecraft.world.item.ItemStack goods,
          final long total, final int phase, final double progress, final int length, final boolean engaged)
        {
            this(id, seller, sellerName, buyer, buyerName, crate, quantity, unitPrice, state, percent, escort, soldiers, goods, total, phase, progress, length,
              engaged, false);
        }

        public boolean hotelVentes()
        {
            return !goods.isEmpty();
        }

        /** A purchase from the Empire by the imperial road. */
        public boolean achatImperial()
        {
            return seller == Contract.IMPERIAL;
        }

        /** Crates or goods sold to the Empire. */
        public boolean venteImperiale()
        {
            return buyer == Contract.IMPERIAL;
        }

        /** A sale already paid, the cart walking home empty: no contract any more ({@code Contract.retourAVide}). */
        public boolean retourAVide()
        {
            return venteImperiale() && phase == Contract.RETOUR;
        }
    }

    /** The caravans to list in the window: the offered crate is among them, though {@link #enCours()} does not count it. */
    public List<Row> affichees()
    {
        return contracts.stream().filter(row -> !row.retourAVide()).toList();
    }

    /** The contracts that take a place at the Relais: for the count, never for the list ({@link #affichees()}). */
    public List<Row> enCours()
    {
        return contracts.stream().filter(row -> !row.retourAVide() && !row.offerte()).toList();
    }

    /** No place left for one more contract. */
    public boolean complet()
    {
        return enCours().size() >= capacity;
    }

    /** Most kinds of warehouse goods sent to the window. */
    public static final int MAX_GOODS = 120;

    /**
     * One kind of good in the colony's warehouse that the Hôtel des Ventes buys.
     *
     * @param item  one of it
     * @param count how many the warehouse holds
     * @param unit  what the Empire pays for one
     */
    public record Good(net.minecraft.world.item.ItemStack item, int count, long unit)
    {
    }

    /**
     * One escort tier (index 0 is tier 1): what it costs per contract and who it hires.
     */
    public record Tier(long cost, int swordsmen, int archers)
    {
    }

    /**
     * What the colony needs to sell to the Empire: the destinations and the state of its road to each, the price of opening
     * one, the largest caravan, and the Empire's stock and price curve so the client can estimate a sale itself.
     *
     * @param stock    the Empire's stock of each crate, in {@code Crate} order
     * @param curve    {baseStock, baseSell, elasticity, minFactor, maxFactor} (see {@code ImperialMarket.sellCurve})
     * @param buyCurve {baseStock, baseBuy, elasticity, minFactor, maxFactor, markup}: the counter's buy price and how much
     *                 dearer the road is ({@code Contracts.imperialBuyMarkup})
     * @param vitesse  blocks a caravan walks in a second
     * @param joinRefund what a road that ends on another one leading to the Empire gets back of its price
     * @param offre    the Empire still offers this town its first crate
     */
    public record Imperial(long routeCost, int maxCrates, int[] stock, double[] curve, double[] buyCurve, double vitesse, long joinRefund, List<Dock> docks,
      List<Good> goods, boolean offre)
    {
        /** Without an offered crate. */
        public Imperial(final long routeCost, final int maxCrates, final int[] stock, final double[] curve, final double[] buyCurve, final double vitesse,
          final long joinRefund, final List<Dock> docks, final List<Good> goods)
        {
            this(routeCost, maxCrates, stock, curve, buyCurve, vitesse, joinRefund, docks, goods, false);
        }

        public static final Imperial NONE = new Imperial(0, 0, new int[0], new double[5], new double[BUY_CURVE], 1, 0, List.of(), List.of());

        /**
         * What buying this many crates by the road costs at the Empire's current stock, as the server will charge it
         * ({@code Contracts.prixAchatImperial}): the counter's price of each crate leaving the stock, the whole raised by the
         * markup. 0 when the server sent no curve.
         */
        public long prixAchat(final int crate, final int quantity)
        {
            final long comptoir = prixComptoir(crate, quantity);
            return comptoir <= 0 ? 0 : Contract.prixAchat(comptoir, buyCurve[5]);
        }

        /** The same crates at the counter of the city, without the road's markup. */
        public long prixComptoir(final int crate, final int quantity)
        {
            if (crate < 0 || crate >= stock.length || buyCurve.length < BUY_CURVE || buyCurve[0] <= 0)
            {
                return 0;
            }
            long total = 0;
            for (int i = 0; i < quantity; i++)
            {
                total += fr.kodistan.interregne.region.ImperialMarket.sellPriceAt(stock[crate] - i - 1, buyCurve[0], buyCurve[1], buyCurve[2], buyCurve[3],
                  buyCurve[4]);
            }
            return total;
        }
    }

    /** Length of {@link Imperial#buyCurve}. */
    public static final int BUY_CURVE = 6;

    /**
     * One Entrepôts de la Couronne block a road can lead to.
     *
     * @param pos      its packed position
     * @param distance blocks from the colony
     * @param state    {@link #CLOSED}, {@link #BUILDING}, {@link #OPEN}, {@link #FAILED} or {@link #TOO_FAR}
     * @param reach    how far a road to it may run, as the crow flies (the kingdom's reach for the south gate)
     * @param porteSud the south gate of the imperial city, not an Entrepôts de la Couronne
     * @param roads    how many other towns already have a road open to it (a new one may end on theirs)
     * @param length   blocks of the open road, 0 while there is none
     * @param poses    while {@link #BUILDING}, blocks of the road's line already laid
     * @param total    blocks of that line, 0 while the way is still being studied (nothing to count yet)
     * @param secondesRestantes seconds left on the site, as the server reckons them
     */
    public record Dock(long pos, int distance, int state, int reach, boolean porteSud, int roads, int length, int poses, int total, int secondesRestantes)
    {
        /** A road with no site to follow. */
        public Dock(final long pos, final int distance, final int state, final int reach, final boolean porteSud, final int roads, final int length)
        {
            this(pos, distance, state, reach, porteSud, roads, length, 0, 0, 0);
        }

        public static final int CLOSED = 0;
        public static final int BUILDING = 1;
        public static final int OPEN = 2;
        /** Closed, and the last attempt found no way there (its price was given back): it may be tried again. */
        public static final int FAILED = 3;
        /** Further than a road may run: no road possible. */
        public static final int TOO_FAR = 4;
    }

    public static final Type<RelaisStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "relais_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RelaisStatePayload> STREAM_CODEC = StreamCodec.of(RelaisStatePayload::write, RelaisStatePayload::read);

    private static void write(final RegistryFriendlyByteBuf buf, final RelaisStatePayload p)
    {
        buf.writeVarInt(p.colony);
        buf.writeUtf(p.colonyName);
        buf.writeVarInt(p.level);
        buf.writeVarInt(p.capacity);
        buf.writeVarLong(p.available);
        buf.writeUtf(p.notice);
        buf.writeVarInt(p.partners.size());
        for (final Partner partner : p.partners)
        {
            buf.writeVarInt(partner.id);
            buf.writeUtf(partner.name);
            buf.writeBoolean(partner.ready);
        }
        buf.writeVarInt(p.contracts.size());
        for (final Row row : p.contracts)
        {
            buf.writeVarLong(row.id);
            buf.writeVarInt(row.seller);
            buf.writeUtf(row.sellerName);
            buf.writeVarInt(row.buyer);
            buf.writeUtf(row.buyerName);
            buf.writeVarInt(row.crate);
            buf.writeVarInt(row.quantity);
            buf.writeVarLong(row.unitPrice);
            buf.writeVarInt(row.state);
            buf.writeVarInt(row.percent);
            buf.writeVarInt(row.escort);
            buf.writeVarInt(row.soldiers);
            net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, row.goods);
            buf.writeVarLong(row.total);
            buf.writeVarInt(row.phase);
            buf.writeDouble(row.progress);
            buf.writeVarInt(row.length);
            buf.writeBoolean(row.engaged);
            buf.writeBoolean(row.offerte);
        }
        buf.writeVarInt(p.tiers.size());
        for (final Tier tier : p.tiers)
        {
            buf.writeVarLong(tier.cost);
            buf.writeVarInt(tier.swordsmen);
            buf.writeVarInt(tier.archers);
        }
        buf.writeVarLong(p.imperial.routeCost);
        buf.writeVarInt(p.imperial.maxCrates);
        buf.writeVarInt(p.imperial.stock.length);
        for (final int stock : p.imperial.stock)
        {
            buf.writeVarInt(stock);
        }
        for (final double value : p.imperial.curve)
        {
            buf.writeDouble(value);
        }
        for (int i = 0; i < BUY_CURVE; i++)
        {
            buf.writeDouble(i < p.imperial.buyCurve.length ? p.imperial.buyCurve[i] : 0);
        }
        buf.writeDouble(p.imperial.vitesse);
        buf.writeVarLong(p.imperial.joinRefund);
        buf.writeVarInt(p.imperial.docks.size());
        for (final Dock dock : p.imperial.docks)
        {
            buf.writeVarLong(dock.pos);
            buf.writeVarInt(dock.distance);
            buf.writeVarInt(dock.state);
            buf.writeVarInt(dock.reach);
            buf.writeBoolean(dock.porteSud);
            buf.writeVarInt(dock.roads);
            buf.writeVarInt(dock.length);
            buf.writeVarInt(dock.poses);
            buf.writeVarInt(dock.total);
            buf.writeVarInt(dock.secondesRestantes);
        }
        buf.writeVarInt(p.imperial.goods.size());
        for (final Good good : p.imperial.goods)
        {
            net.minecraft.world.item.ItemStack.STREAM_CODEC.encode(buf, good.item);
            buf.writeVarInt(good.count);
            buf.writeVarLong(good.unit);
        }
        buf.writeBoolean(p.imperial.offre);
    }

    private static RelaisStatePayload read(final RegistryFriendlyByteBuf buf)
    {
        final int colony = buf.readVarInt();
        final String name = buf.readUtf();
        final int level = buf.readVarInt();
        final int capacity = buf.readVarInt();
        final long available = buf.readVarLong();
        final String notice = buf.readUtf();
        final List<Partner> partners = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            partners.add(new Partner(buf.readVarInt(), buf.readUtf(), buf.readBoolean()));
        }
        final List<Row> rows = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            rows.add(new Row(buf.readVarLong(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(),
              buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), net.minecraft.world.item.ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
              buf.readVarLong(), buf.readVarInt(), buf.readDouble(), buf.readVarInt(), buf.readBoolean(), buf.readBoolean()));
        }
        final List<Tier> tiers = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            tiers.add(new Tier(buf.readVarLong(), buf.readVarInt(), buf.readVarInt()));
        }
        final long routeCost = buf.readVarLong();
        final int maxCrates = buf.readVarInt();
        final int[] stock = new int[buf.readVarInt()];
        for (int i = 0; i < stock.length; i++)
        {
            stock[i] = buf.readVarInt();
        }
        final double[] curve = new double[5];
        for (int i = 0; i < curve.length; i++)
        {
            curve[i] = buf.readDouble();
        }
        final double[] buyCurve = new double[BUY_CURVE];
        for (int i = 0; i < buyCurve.length; i++)
        {
            buyCurve[i] = buf.readDouble();
        }
        final double vitesse = buf.readDouble();
        final long joinRefund = buf.readVarLong();
        final List<Dock> docks = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            docks.add(new Dock(buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt(),
              buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        }
        final List<Good> goods = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--)
        {
            goods.add(new Good(net.minecraft.world.item.ItemStack.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readVarLong()));
        }
        return new RelaisStatePayload(colony, name, level, capacity, available, notice, partners, rows, tiers, new Imperial(routeCost, maxCrates, stock, curve, buyCurve, vitesse,
          joinRefund, docks, goods, buf.readBoolean()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type()
    {
        return TYPE;
    }
}
