package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientCrateStock;
import fr.kodistan.interregne.client.commerce.KingdomMapScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.commerce.Contract;
import fr.kodistan.interregne.commerce.Contracts;
import fr.kodistan.interregne.commerce.RelaisActionPayload;
import fr.kodistan.interregne.commerce.RelaisShipPayload;
import fr.kodistan.interregne.commerce.RelaisStatePayload;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rarete.Rarete;
import fr.kodistan.interregne.rarete.Raretes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Relais commercial's body in its hut window: the contracts of the colony (to answer, to withdraw, caravans on their
 * way) and, on its own page, the form for a new offer. The level and its upgrade are the hut window's.
 */
public final class RelaisBody implements HutBody
{
    /** Tutorial target: the « Ouvrir la route impériale » button of the Empire tab. */
    public static final String ANCHOR_ROUTE = Anchors.PREFIX_RELAIS + "route";
    private static final String OFFER = "offre";
    private static final String IMPERIAL = "empire";
    private static final String HDV = "hdv";
    private static final int TILE = 30;
    private static final String[] CRATES = {"Bois", "Brique", "Blé", "Pierre", "Minerai"};

    @Nullable
    private static RelaisStatePayload state;
    /** False for the UiShot preview: its fake data must not be replaced by the real server's answer. */
    private static boolean live = true;
    private static int ticks;
    private static int partner;
    private static int crate;
    private static int quantity = 10;
    private static long price = 10;
    private static int escort;
    private static int dock;
    private static int empireCrate;
    private static int empireQuantity = 10;
    /** The Empire tab once the road is open: selling (false) or buying (true) crates. */
    private static boolean empireBuy;
    private static int buyCrate = 1;
    private static int buyQuantity = 5;
    /** The goods chosen for the next caravan to the Hôtel des Ventes, one of each (the whole warehouse stock of it goes). */
    private static final List<ItemStack> chosen = new ArrayList<>();

    static void receive(final RelaisStatePayload payload)
    {
        state = payload;
    }

    /**
     * Fake data that is never refreshed (UiShot).
     */
    static void preview(final RelaisStatePayload payload, final int escortTier)
    {
        state = payload;
        live = false;
        escort = escortTier;
    }

    /**
     * Back to the real server's data after a UiShot preview, which never refreshes: a capture that opens the real window
     * next (the tutorial's) would otherwise show the previous capture's fake state. The first tick asks the server again.
     */
    public static void goLive()
    {
        state = null;
        live = true;
        ticks = 9;
        escort = 0;
        dock = 0;
        empireBuy = false;
        buyCrate = 1;
        buyQuantity = 5;
        chosen.clear();
    }

    /**
     * UiShot: the Empire tab on its « Vendre » or « Acheter » side, with this crate and quantity to buy.
     */
    public static void previewEmpire(final boolean buy, final int crate, final int quantity)
    {
        empireBuy = buy;
        buyCrate = crate;
        buyQuantity = quantity;
    }

    /**
     * UiShot: these warehouse goods already chosen for the caravan.
     */
    static void previewChosen(final List<ItemStack> goods)
    {
        chosen.clear();
        goods.forEach(g -> chosen.add(g.copyWithCount(1)));
    }

    @Override
    public List<Tab> tabs(final IBuildingView building)
    {
        return List.of(new Tab(OFFER, "Nouvelle offre", Icon.of(Crate.values()[0].stack(1))),
          new Tab(IMPERIAL, "Empire", Icon.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT))),
          new Tab(HDV, "Ventes", Icon.of(new ItemStack(fr.kodistan.interregne.economy.Couronnes.BOURSE.get()))));
    }

    @Override
    public void tick(final IBuildingView building)
    {
        // The caravans move: ask again twice a second
        if (live && ++ticks % 10 == 0)
        {
            send(building.getColony().getID(), RelaisActionPayload.OPEN, 0, 0, 0, 0, 0, 0);
        }
    }

    private static void send(final int colony, final int action, final int other, final long contract, final int crate, final int quantity, final long price,
      final int escort)
    {
        PacketDistributor.sendToServer(new RelaisActionPayload(action, colony, other, contract, crate, quantity, price, escort));
    }

    private static List<RelaisStatePayload.Partner> ready(final RelaisStatePayload relais)
    {
        final List<RelaisStatePayload.Partner> list = new ArrayList<>();
        for (final RelaisStatePayload.Partner candidate : relais.partners())
        {
            if (candidate.ready())
            {
                list.add(candidate);
            }
        }
        return list;
    }

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      int y, final int width)
    {
        final RelaisStatePayload relais = state;
        if (relais == null || relais.colony() != building.getColony().getID())
        {
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        if (relais.level() < 1)
        {
            return y + Ui.banner(graphics, kit.font(), x, y, width, Ui.State.WAIT, "En construction", "le Relais commercial doit être terminé") + 21;
        }
        if (!relais.notice().isEmpty())
        {
            y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.BAD, "Refusé", relais.notice());
            y += 25;
        }
        if (HDV.equals(tab))
        {
            return hotelVentes(kit, graphics, mouseX, mouseY, relais, x, y, width);
        }
        if (IMPERIAL.equals(tab))
        {
            return empire(kit, graphics, mouseX, mouseY, relais, x, y, width);
        }
        return OFFER.equals(tab) ? form(kit, graphics, mouseX, mouseY, relais, x, y, width) : contracts(kit, graphics, mouseX, mouseY, relais, x, y, width);
    }

    /**
     * Trading with the Empire: open the road to its destination (the south gate of the imperial city, or an Entrepôts de la
     * Couronne in a world without one), paid by the treasury; then send caravans of crates along it, to sell them or to
     * fetch crates bought from the Empire.
     */
    private static int empire(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais, final int x, int y,
      final int width)
    {
        final var font = kit.font();
        final RelaisStatePayload.Imperial imperial = relais.imperial();
        final List<RelaisStatePayload.Dock> docks = imperial.docks();
        if (docks.isEmpty())
        {
            return kit.note(graphics, x + 2, y, width - 4, "Pas d'Entrepôts de la Couronne dans ce monde, donc aucune route possible : ils sont posés au démarrage du serveur, "
                                                             + "près du point d'apparition. S'ils ont disparu, prévenez un Intendant pour qu'il les repose.", Palette.RED) + 4;
        }
        dock = Math.clamp(dock, 0, docks.size() - 1);
        final RelaisStatePayload.Dock target = docks.get(dock);
        final boolean porte = target.porteSud();
        Ui.label(graphics, font, kit.fit(porte ? "PORTE SUD DE LA CITÉ IMPÉRIALE" : "ENTREPÔTS DE LA COURONNE", width), x, y);
        y += 12;
        final int count = docks.size();
        final String where = (count > 1 ? (dock + 1) + "/" + count + " · " : "") + "à " + target.distance() + " blocs";
        int px = x;
        if (count > 1)
        {
            px += kit.button(graphics, mouseX, mouseY, px, y, "<", Ui.ButtonStyle.SECONDARY, true, null, () -> dock = (dock + count - 1) % count) + 4;
        }
        graphics.drawString(font, where, px, y + 3, Palette.INK, false);
        px += font.width(where) + 6;
        if (count > 1)
        {
            kit.button(graphics, mouseX, mouseY, px, y, ">", Ui.ButtonStyle.SECONDARY, true, null, () -> dock = (dock + 1) % count);
        }
        y += 20;
        final String there = porte ? "la porte sud" : "ces Entrepôts";
        if (target.state() != RelaisStatePayload.Dock.OPEN)
        {
            if (target.state() == RelaisStatePayload.Dock.BUILDING)
            {
                return kit.note(graphics, x + 2, y, width - 4, "La route impériale est en chantier : vos caravanes pourront partir dès qu'elle sera achevée.", Palette.MUTED) + 4;
            }
            if (target.state() == RelaisStatePayload.Dock.TOO_FAR)
            {
                return kit.note(graphics, x + 2, y, width - 4, (porte ? "La porte sud est trop loin" : "Ces Entrepôts sont trop loin") + " : une route impériale ne dépasse pas "
                                                                 + target.reach() + " blocs à vol d'oiseau. Aucune route possible jusque-là.", Palette.RED) + 4;
            }
            final boolean failed = target.state() == RelaisStatePayload.Dock.FAILED;
            y = kit.note(graphics, x + 2, y, width - 4, failed
              ? "La dernière étude n'a trouvé aucun tracé jusqu'à " + there + " (relief, eau, villes sur le chemin) : le prix a été rendu au trésor. Vous pouvez réessayer."
              : "Aucune route jusqu'à " + there + " : il en faut une pour que vos caravanes vendent et achètent des caisses à l'Empire. Elle reste ouverte pour toujours.",
              failed ? Palette.RED : Palette.MUTED) + 4;
            if (target.roads() > 0 && imperial.joinRefund() > 0)
            {
                y = kit.note(graphics, x + 2, y, width - 4, (target.roads() == 1 ? "Une autre ville a déjà sa route impériale" : target.roads() + " villes ont déjà leur route impériale")
                                                              + " : si la vôtre passe près, elle s'y greffe, seul l'embranchement est bâti et "
                                                              + BodyKit.couronnes(imperial.joinRefund()) + " reviennent au trésor.", Palette.GREEN) + 4;
            }
            final long missing = imperial.routeCost() - imperial.treasury();
            kit.anchor(ANCHOR_ROUTE, x, y, width, 20);
            return kit.priceButton(graphics, mouseX, mouseY, x, y, width, failed ? "Réessayer la route impériale" : "Ouvrir la route impériale", imperial.routeCost(),
              imperial.treasury(), missing > 0 ? "Il manque " + BodyKit.couronnes(missing) + " au trésor régional pour ouvrir la route impériale." : null,
              () -> send(relais.colony(), RelaisActionPayload.OPEN_ROUTE, 0, target.pos(), 0, 0, 0, 0));
        }
        y = kit.segmented(graphics, mouseX, mouseY, x, x + width, y, List.of("Vendre", "Acheter"), empireBuy ? 1 : 0, i -> empireBuy = i == 1) + 3;
        return empireBuy ? empireBuy(kit, graphics, mouseX, mouseY, relais, target, x, y, width) : empireSell(kit, graphics, mouseX, mouseY, relais, target, x, y, width);
    }

    /** Selling crates to the Empire: it always accepts; the price is the Entrepôts' on arrival, so it can only be estimated here. */
    private static int empireSell(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais,
      final RelaisStatePayload.Dock target, final int x, int y, final int width)
    {
        final var font = kit.font();
        final RelaisStatePayload.Imperial imperial = relais.imperial();
        y = kit.note(graphics, x + 2, y, width - 4, "Route ouverte : l'Empire achète tout, sans négocier.", Palette.GREEN) + 4;
        final int labelW = Math.max(font.width("Caisses"), font.width("Quantité")) + 8;
        final int cx = x + labelW;
        graphics.drawString(font, "Caisses", x + 2, y + 3, Palette.INK, false);
        y = kit.segmented(graphics, mouseX, mouseY, cx, x + width, y, List.of(CRATES), empireCrate, i -> empireCrate = i) + 1;
        final Crate chosen = Crate.values()[empireCrate];
        final int maxQuantity = Math.max(1, imperial.maxCrates());
        empireQuantity = Math.clamp(empireQuantity, 1, maxQuantity);
        final int stock = ClientCrateStock.get(chosen);
        graphics.drawString(font, "Quantité", x + 2, y + 3, Palette.INK, false);
        stepper(kit, graphics, mouseX, mouseY, cx, y, String.valueOf(empireQuantity), empireQuantity > 1, empireQuantity < maxQuantity,
          d -> empireQuantity = Math.clamp((long) empireQuantity + d, 1, maxQuantity));
        y += 14;
        y = kit.note(graphics, x + 2, y + 1, width - 4, "à l'entrepôt : " + stock + " · " + maxQuantity + " par caravane au plus", stock >= empireQuantity ? Palette.MUTED : Palette.RED) + 5;
        final long estimate = estimate(imperial, chosen, empireQuantity);
        y = kit.note(graphics, x + 2, y, width - 4, "Estimation : " + BodyKit.couronnes(estimate) + " à l'arrivée. Le prix baisse quand l'Empire a trop de stock : "
                                                      + "le montant final peut être plus bas.", Palette.MUTED) + 6;
        final boolean ok = stock >= empireQuantity && relais.contracts().size() < relais.capacity();
        final String why = stock < empireQuantity ? "Pas assez de caisses à l'entrepôt." : relais.contracts().size() >= relais.capacity() ? "Trop de contrats : améliorez le Relais." : null;
        final int sellCrate = empireCrate;
        final int sellQuantity = empireQuantity;
        y = kit.bigButton(graphics, mouseX, mouseY, x, y, width, "Envoyer la caravane", ok, why,
          () -> send(relais.colony(), RelaisActionPayload.SELL_IMPERIAL, 0, target.pos(), sellCrate, sellQuantity, 0, 0));
        return y + 4;
    }

    /**
     * Buying crates from the Empire: dearer than the counter of the city, paid now from the regional treasury at the price
     * shown in the button, fetched by a caravan that goes out empty and comes back loaded to the warehouse.
     */
    private static int empireBuy(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais,
      final RelaisStatePayload.Dock target, final int x, int y, final int width)
    {
        final var font = kit.font();
        final RelaisStatePayload.Imperial imperial = relais.imperial();
        final int labelW = Math.max(font.width("Caisses"), font.width("Quantité")) + 8;
        final int cx = x + labelW;
        graphics.drawString(font, "Caisses", x + 2, y + 3, Palette.INK, false);
        buyCrate = Math.clamp(buyCrate, 0, Crate.values().length - 1);
        y = kit.segmented(graphics, mouseX, mouseY, cx, x + width, y, List.of(CRATES), buyCrate, i -> buyCrate = i) + 1;
        final Crate chosen = Crate.values()[buyCrate];
        final int maxQuantity = Math.max(1, imperial.maxCrates());
        buyQuantity = Math.clamp(buyQuantity, 1, maxQuantity);
        graphics.drawString(font, "Quantité", x + 2, y + 3, Palette.INK, false);
        stepper(kit, graphics, mouseX, mouseY, cx, y, String.valueOf(buyQuantity), buyQuantity > 1, buyQuantity < maxQuantity,
          d -> buyQuantity = Math.clamp((long) buyQuantity + d, 1, maxQuantity));
        y += 14;
        final int empireStock = chosen.ordinal() < imperial.stock().length ? imperial.stock()[chosen.ordinal()] : 0;
        final long comptoir = imperial.prixComptoir(chosen.ordinal(), buyQuantity);
        y = kit.note(graphics, x + 2, y + 1, width - 4, "stock de l'Empire : " + empireStock + " · au comptoir : " + Wallet.format(comptoir),
          empireStock >= buyQuantity ? Palette.MUTED : Palette.RED) + 5;
        y = kit.note(graphics, x + 2, y, width - 4, "Payé par le trésor régional, livré à l'entrepôt par caravane. Pillée à l'aller : prix rendu ; au retour : caisses perdues.",
          Palette.MUTED) + 6;
        final long cost = imperial.prixAchat(chosen.ordinal(), buyQuantity);
        final long missing = cost - imperial.treasury();
        final String why = empireStock < buyQuantity ? "L'Empire n'a que " + empireStock + " caisses de ce type en réserve."
          : relais.contracts().size() >= relais.capacity() ? "Trop de contrats : améliorez le Relais."
          : missing > 0 ? "Il manque " + BodyKit.couronnes(missing) + " au trésor régional." : null;
        final int crateId = buyCrate;
        final int quantity = buyQuantity;
        y = kit.priceButton(graphics, mouseX, mouseY, x, y, width, "Acheter et faire venir", cost, imperial.treasury(), why,
          () -> send(relais.colony(), RelaisActionPayload.BUY_IMPERIAL, 0, target.pos(), crateId, quantity, cost, 0));
        return y + 4;
    }

    /**
     * Selling warehouse goods to the Hôtel des Ventes: a grid of what the warehouse holds that the Empire buys, its fixed
     * price under each tile; a click puts the whole stock of a good on the caravan (or takes it off). The price is the
     * Empire's, fixed now, paid to the town's treasury when the caravan arrives.
     */
    private static int hotelVentes(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais, final int x, int y,
      final int width)
    {
        final var font = kit.font();
        final RelaisStatePayload.Imperial imperial = relais.imperial();
        final List<RelaisStatePayload.Dock> docks = imperial.docks();
        final RelaisStatePayload.Dock target = docks.isEmpty() ? null : docks.get(Math.clamp(dock, 0, docks.size() - 1));
        if (target == null || target.state() != RelaisStatePayload.Dock.OPEN)
        {
            return kit.note(graphics, x + 2, y, width - 4, "Les caravanes vers l'Hôtel des Ventes prennent la route impériale : ouvre-la d'abord dans l'onglet Empire.",
              Palette.MUTED) + 4;
        }
        y = kit.note(graphics, x + 2, y, width - 4, "L'Empire rachète à prix fixe ce que ta caravane lui apporte, puis le revend à l'Hôtel des Ventes. "
                                                      + "Le prix est versé au trésor de la ville à l'arrivée.", Palette.MUTED) + 4;
        final List<RelaisStatePayload.Good> goods = imperial.goods();
        chosen.removeIf(c -> goods.stream().noneMatch(g -> ItemStack.isSameItemSameComponents(g.item(), c)));
        Ui.label(graphics, font, kit.fit("TON ENTREPÔT", width), x, y);
        y += 12;
        if (goods.isEmpty())
        {
            graphics.drawString(font, kit.fit("Rien à l'entrepôt que l'Empire rachète.", width - 4), x + 2, y, Palette.MUTED, false);
            return y + 14;
        }
        final int columns = Math.max(1, (width + 2) / (TILE + 2));
        long total = 0;
        int units = 0;
        int stacks = 0;
        for (int i = 0; i < goods.size(); i++)
        {
            final RelaisStatePayload.Good good = goods.get(i);
            final int tx = x + (i % columns) * (TILE + 2);
            final int ty = y + (i / columns) * (TILE + 12);
            final boolean on = isChosen(good.item());
            if (on)
            {
                total += good.unit() * good.count();
                units += good.count();
                stacks += (good.count() + good.item().getMaxStackSize() - 1) / Math.max(1, good.item().getMaxStackSize());
            }
            tile(kit, graphics, mouseX, mouseY, tx, ty, good, on);
        }
        y += ((goods.size() + columns - 1) / columns) * (TILE + 12) + 2;
        final int max = Math.max(1, imperial.maxCrates());
        y = kit.note(graphics, x + 2, y, width - 4, chosen.isEmpty() ? "Clique sur un objet pour le charger, tout son stock part."
          : "Chargement : " + units + " objets, " + stacks + " / " + max + " piles", stacks > max ? Palette.RED : Palette.MUTED) + 5;
        final String why = chosen.isEmpty() ? "Choisis ce que la caravane emporte." : stacks > max ? "Une caravane porte " + max + " piles au plus."
          : relais.contracts().size() >= relais.capacity() ? "Trop de contrats : améliore le Relais." : null;
        final List<ItemStack> load = new ArrayList<>();
        for (final RelaisStatePayload.Good good : goods)
        {
            if (isChosen(good.item()))
            {
                load.add(good.item().copyWithCount(good.count()));
            }
        }
        final long quote = total;
        y = kit.priceButton(graphics, mouseX, mouseY, x, y, width, "Vendre la cargaison", quote, quote, why, () -> {
            PacketDistributor.sendToServer(new RelaisShipPayload(relais.colony(), target.pos(), load, quote));
            chosen.clear();
        });
        return y + 4;
    }

    private static boolean isChosen(final ItemStack item)
    {
        return chosen.stream().anyMatch(c -> ItemStack.isSameItemSameComponents(c, item));
    }

    /**
     * One good of the warehouse: its icon in a frame of its rarity, how many the warehouse holds, the Empire's price of one
     * under it; green and ticked when it is on the caravan.
     */
    private static void tile(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y,
      final RelaisStatePayload.Good good, final boolean on)
    {
        final var font = kit.font();
        final boolean over = Ui.inside(mouseX, mouseY, x, y, TILE, TILE + 10);
        final Rarete rarete = Raretes.of(good.item());
        final int frame = on ? Palette.GREEN : rarete.aCadre() ? 0xFF000000 | rarete.cadre() : Palette.EDGE;
        graphics.fill(x, y, x + TILE, y + TILE, frame);
        graphics.fill(x + 1, y + 1, x + TILE - 1, y + TILE - 1, on ? Palette.GREEN_LIGHT : over ? Palette.PAPER : Palette.PAPER_DARK);
        final int ix = x + (TILE - 16) / 2;
        final int iy = y + (TILE - 16) / 2 - 2;
        graphics.renderItem(good.item(), ix, iy);
        kit.slot(ix, iy, 16, good.item());
        final String count = good.count() >= 1_000 ? String.format(java.util.Locale.FRANCE, "%.1fk", good.count() / 1000.0).replace(",0k", "k") : String.valueOf(good.count());
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.drawString(font, count, x + TILE - 2 - font.width(count), y + TILE - 10, Palette.INK, false);
        if (on)
        {
            graphics.drawString(font, "✔", x + 2, y + 2, Palette.GREEN, false);
        }
        graphics.pose().popPose();
        final String price = Wallet.format(good.unit());
        final int pw = ColonyHubScreen.PRICE_ICON + 2 + font.width(price);
        final int px = x + (TILE - pw) / 2;
        Ui.coin(graphics, px, y + TILE + 1, ColonyHubScreen.PRICE_ICON);
        graphics.drawString(font, price, px + ColonyHubScreen.PRICE_ICON + 2, y + TILE + 1, Palette.INK, false);
        kit.hit(x, y, TILE, TILE + 10, () -> {
            if (!chosen.removeIf(c -> ItemStack.isSameItemSameComponents(c, good.item())))
            {
                chosen.add(good.item().copyWithCount(1));
            }
        });
    }

    /**
     * What the Empire would pay for this many crates at its current stock, each one lowering the price of the next.
     */
    static long estimate(final RelaisStatePayload.Imperial imperial, final Crate crate, final int quantity)
    {
        if (imperial.stock().length <= crate.ordinal())
        {
            return 0;
        }
        final double[] curve = imperial.curve();
        long total = 0;
        for (int i = 0; i < quantity; i++)
        {
            total += fr.kodistan.interregne.region.ImperialMarket.sellPriceAt(imperial.stock()[crate.ordinal()] + i, curve[0], curve[1], curve[2], curve[3], curve[4]);
        }
        return total;
    }

    private static int contracts(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais, final int x, int y,
      final int width)
    {
        final int heroTop = y;
        y = kit.hero(graphics, x, y, width, Crate.values()[0].stack(1), "CONTRATS EN COURS", relais.contracts().size() + " / " + relais.capacity(),
          "Chaque niveau du Relais ouvre deux contrats de plus.");
        kit.anchor(Anchors.RELAIS_CONTRATS, x, heroTop, width, y - 6 - heroTop);
        Ui.label(graphics, kit.font(), "CONTRATS", x, y);
        final String map = "Carte du royaume";
        kit.anchor(Anchors.RELAIS_CARTE, x + width - kit.buttonWidth(map), y - 3, kit.buttonWidth(map), 14);
        kit.button(graphics, mouseX, mouseY, x + width - kit.buttonWidth(map), y - 3, map, Ui.ButtonStyle.SECONDARY, true, "Voir les routes et les caravanes en route (touche "
          + fr.kodistan.interregne.client.commerce.MapKey.MAPPING.getTranslatedKeyMessage().getString() + ")",
          () -> Minecraft.getInstance().setScreen(new KingdomMapScreen(Minecraft.getInstance().screen)));
        y += 12;
        if (relais.contracts().isEmpty())
        {
            graphics.drawString(kit.font(), "Aucun contrat pour l'instant.", x + 2, y, Palette.MUTED, false);
            return y + 14;
        }
        for (final RelaisStatePayload.Row row : relais.contracts())
        {
            y = row(kit, graphics, mouseX, mouseY, relais, x, y, width, row);
        }
        return y;
    }

    private static int form(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais, final int x, int y,
      final int width)
    {
        final var font = kit.font();
        final List<RelaisStatePayload.Partner> partners = ready(relais);
        if (partners.isEmpty())
        {
            for (final FormattedCharSequence line : font.split(Component.literal(
              "Aucun allié relié par une route : concluez une alliance depuis l'onglet Diplomatie de l'hôtel de ville, la route se trace toute seule. "
                + "Si elle a échoué, « Tracer la route » sur la ligne de l'allié la relance."), width - 4))
            {
                graphics.drawString(font, line, x + 2, y, Palette.MUTED, false);
                y += 10;
            }
            return y + 8;
        }
        // Labels take the room they need, the controls start after the longest one
        final int labelW = Math.max(font.width("Quantité"), Math.max(font.width("Prix pièce"), font.width("Escorte"))) + 8;
        final int cx = x + labelW;
        partner = Math.clamp(partner, 0, partners.size() - 1);
        graphics.drawString(font, "Acheteur", x + 2, y + 3, Palette.INK, false);
        final int count = partners.size();
        int px = cx;
        px += kit.button(graphics, mouseX, mouseY, px, y, "<", Ui.ButtonStyle.SECONDARY, count > 1, null, () -> partner = (partner + count - 1) % count) + 4;
        final String chosenName = kit.fit(partners.get(partner).name(), Math.max(30, width - labelW - 40));
        graphics.drawString(font, chosenName, px, y + 3, Palette.INK, false);
        px += font.width(chosenName) + 6;
        kit.button(graphics, mouseX, mouseY, px, y, ">", Ui.ButtonStyle.SECONDARY, count > 1, null, () -> partner = (partner + 1) % count);
        y += 18;
        graphics.drawString(font, "Caisses", x + 2, y + 3, Palette.INK, false);
        y = kit.segmented(graphics, mouseX, mouseY, cx, x + width, y, List.of(CRATES), crate, i -> crate = i) + 1;

        final Crate chosen = Crate.values()[crate];
        final int stock = ClientCrateStock.get(chosen);
        graphics.drawString(font, "Quantité", x + 2, y + 3, Palette.INK, false);
        stepper(kit, graphics, mouseX, mouseY, cx, y, String.valueOf(quantity), quantity > 1, quantity < Contracts.MAX_QUANTITY,
          d -> quantity = Math.clamp((long) quantity + d, 1, Contracts.MAX_QUANTITY));
        y += 14;
        y = kit.note(graphics, x + 2, y + 1, width - 4, "à l'entrepôt : " + stock, stock >= quantity ? Palette.MUTED : Palette.RED) + 5;

        graphics.drawString(font, "Prix pièce", x + 2, y + 3, Palette.INK, false);
        stepper(kit, graphics, mouseX, mouseY, cx, y, String.valueOf(price), price > 1, true, d -> price = Math.max(1, price + d));
        y += 14;
        y = kit.note(graphics, x + 2, y + 1, width - 4, "total " + price * quantity, Palette.MUTED) + 6;

        final int maxEscort = Math.min(relais.level(), relais.tiers().size());
        escort = Math.clamp(escort, 0, maxEscort);
        graphics.drawString(font, "Escorte", x + 2, y + 3, Palette.INK, false);
        int ex = cx;
        ex += kit.button(graphics, mouseX, mouseY, ex, y, "<", Ui.ButtonStyle.SECONDARY, escort > 0, null, () -> escort--) + 4;
        graphics.drawString(font, escort == 0 ? "Aucune" : "Palier " + escort, ex, y + 3, Palette.INK, false);
        ex += Math.max(font.width("Palier 5"), font.width("Aucune")) + 6;
        kit.button(graphics, mouseX, mouseY, ex, y, ">", Ui.ButtonStyle.SECONDARY, escort < maxEscort,
          escort < maxEscort ? null : "Chaque niveau du Relais ouvre un palier d'escorte de plus.", () -> escort++);
        y += 15;
        final long escortCost = escort == 0 ? 0 : relais.tiers().get(escort - 1).cost();
        final String escortLine = escort == 0 ? "Sans escorte, la caravane ne se défend pas seule."
          : relais.tiers().get(escort - 1).swordsmen() + " épéistes et " + relais.tiers().get(escort - 1).archers() + " archers · " + escortCost + " à chaque contrat";
        y = kit.note(graphics, x + 2, y, width - 4, escortLine, escort > 0 && relais.available() < escortCost ? Palette.RED : Palette.MUTED) + 6;

        final boolean ok = stock >= quantity && relais.contracts().size() < relais.capacity() && relais.available() >= escortCost;
        final String why = stock < quantity ? "Pas assez de caisses à l'entrepôt." : relais.contracts().size() >= relais.capacity() ? "Trop de contrats : améliorez le Relais."
          : relais.available() < escortCost ? "Il vous faut " + escortCost + " pour l'escorte (trésor régional et couronnes sur vous)." : null;
        final RelaisStatePayload.Partner target = partners.get(partner);
        y = kit.bigButton(graphics, mouseX, mouseY, x, y, width, "Proposer à " + target.name(), ok, why,
          () -> send(relais.colony(), RelaisActionPayload.OFFER, target.id(), 0, crate, quantity, price, escort));
        return y + 4;
    }

    /**
     * "-10 -1 value +1 +10": one row to adjust a number.
     */
    private static void stepper(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final String value,
      final boolean canLower, final boolean canRaise, final java.util.function.IntConsumer change)
    {
        int bx = x;
        bx += kit.button(graphics, mouseX, mouseY, bx, y, "-10", Ui.ButtonStyle.SECONDARY, canLower, null, () -> change.accept(-10)) + 2;
        bx += kit.button(graphics, mouseX, mouseY, bx, y, "-1", Ui.ButtonStyle.SECONDARY, canLower, null, () -> change.accept(-1)) + 4;
        graphics.drawString(kit.font(), value, bx, y + 3, Palette.INK, false);
        bx += Math.max(24, kit.font().width(value) + 6);
        bx += kit.button(graphics, mouseX, mouseY, bx, y, "+1", Ui.ButtonStyle.SECONDARY, canRaise, null, () -> change.accept(1)) + 2;
        kit.button(graphics, mouseX, mouseY, bx, y, "+10", Ui.ButtonStyle.SECONDARY, canRaise, null, () -> change.accept(10));
    }

    private static int row(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais, final int x, final int y,
      final int width, final RelaisStatePayload.Row row)
    {
        if (row.hotelVentes())
        {
            return goodsRow(kit, graphics, x, y, width, row);
        }
        final boolean selling = row.seller() == relais.colony();
        final Crate what = Crate.values()[Math.clamp(row.crate(), 0, Crate.values().length - 1)];
        final String title = (selling ? "Vente à " + row.buyerName() : "Achat à " + row.sellerName()) + " · " + row.quantity() + " × " + what.displayName().toLowerCase();
        if (row.state() == Contract.OFFER)
        {
            final String status = row.unitPrice() + " pièce, " + row.unitPrice() * row.quantity() + " au total · " + (selling ? "en attente de réponse" : "vous devez répondre")
                                  + (row.escort() > 0 ? " · escorte palier " + row.escort() + " (" + row.soldiers() + " soldats)" : "");
            final Runnable action = selling ? () -> send(relais.colony(), RelaisActionPayload.CANCEL, 0, row.id(), 0, 0, 0, 0)
                                            : () -> send(relais.colony(), RelaisActionPayload.ACCEPT, 0, row.id(), 0, 0, 0, 0);
            return kit.actionCard(graphics, mouseX, mouseY, x, y, width, Icon.of(what.stack(1)), title, status, selling ? "Retirer" : "Accepter", true, null, action);
        }
        final String leg = !row.achatImperial() ? "caravane en route : " : row.phase() == Contract.RETOUR ? "retour, chargée : " : "aller, à vide : ";
        final String status = row.state() == Contract.WAITING ? "arrivée : en attente de place à l'entrepôt" : leg + row.percent() + " %"
                                                                                                           + (row.escort() > 0 ? " · escorte " + row.soldiers() + " soldat"
                                                                                                                                 + (row.soldiers() > 1 ? "s" : "") : "");
        // The title and the status wrap in the room the icon leaves; the card grows to hold them and the progress bar
        final int textW = width - 36;
        final int titleLines = kit.font().split(Component.literal(title), textW).size();
        final int statusLines = kit.font().split(Component.literal(status), textW).size();
        final int height = 14 + titleLines * 10 + statusLines * 10 + 8;
        Ui.card(graphics, x, y, width, height, false, false, false);
        Icon.of(what.stack(1)).draw(graphics, x + 5, y + (height - 16) / 2, 16);
        int ty = Ui.wrapped(graphics, kit.font(), Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD), x + 26, y + 6, textW, Palette.INK, 10);
        ty = Ui.wrapped(graphics, kit.font(), Component.literal(status), x + 26, ty + 1, textW, Palette.MUTED, 10);
        final int barY = y + height - 8;
        graphics.fill(x + 26, barY, x + 26 + textW, barY + 2, Palette.RULE);
        graphics.fill(x + 26, barY, x + 26 + textW * row.percent() / 100, barY + 2, Palette.GREEN);
        return y + height + 4;
    }

    /** A caravan of goods to the Hôtel des Ventes on its way: what it carries, what it will bring, how far it has walked. */
    private static int goodsRow(final BodyKit kit, final GuiGraphics graphics, final int x, final int y, final int width, final RelaisStatePayload.Row row)
    {
        final String title = "Vente à l'Hôtel des Ventes · " + row.quantity() + " objets";
        final String status = "caravane en route : " + row.percent() + " % · " + BodyKit.couronnes(row.total()) + " à l'arrivée"
                              + (row.escort() > 0 ? " · escorte " + row.soldiers() + " soldat" + (row.soldiers() > 1 ? "s" : "") : "");
        final int textW = width - 36;
        final int titleLines = kit.font().split(Component.literal(title), textW).size();
        final int statusLines = kit.font().split(Component.literal(status), textW).size();
        final int height = 14 + titleLines * 10 + statusLines * 10 + 8;
        Ui.card(graphics, x, y, width, height, false, false, false);
        Icon.of(row.goods()).draw(graphics, x + 5, y + (height - 16) / 2, 16);
        int ty = Ui.wrapped(graphics, kit.font(), Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD), x + 26, y + 6, textW, Palette.INK, 10);
        Ui.wrapped(graphics, kit.font(), Component.literal(status), x + 26, ty + 1, textW, Palette.MUTED, 10);
        final int barY = y + height - 8;
        graphics.fill(x + 26, barY, x + 26 + textW, barY + 2, Palette.RULE);
        graphics.fill(x + 26, barY, x + 26 + textW * row.percent() / 100, barY + 2, Palette.GREEN);
        return y + height + 4;
    }
}
