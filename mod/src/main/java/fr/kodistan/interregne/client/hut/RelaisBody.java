package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientCrateStock;
import fr.kodistan.interregne.client.commerce.KingdomMapScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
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
    /** A tile, its price under it, and room for the tutorial's frame around both. */
    private static final int RANG = TILE + 6 + ColonyHubScreen.PRICE_ICON;
    private static final String[] CRATES = {"Bois", "Briques", "Blé", "Pierre", "Minerai"};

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
    /** The Empire tab once the road is open: buying (true) or selling (false) crates. */
    private static boolean empireBuy = true;
    private static int empireCrate = 1;
    private static int empireQuantity = 5;
    /** The side was just opened: if there is none of the crate chosen, take the first there is. */
    private static boolean empireNeuf = true;
    /** A crate was clicked since the window opened or the side changed: the page no longer picks one for the player. */
    private static boolean caisseChoisie;
    private static final SuiviCaravane SUIVI = new SuiviCaravane();
    /** The server's last refusal, kept on screen: the state asked again twice a second carries none. */
    private static String refus = "";
    private static long refusA;
    private static final long REFUS_MS = 6_000;
    /** The goods chosen for the next caravan to the Hôtel des Ventes, with how many of each. */
    private static final List<ItemStack> chosen = new ArrayList<>();
    /** The good clicked last: the one the quantity row counts. */
    private static ItemStack compte = ItemStack.EMPTY;
    /** « Vendre la cargaison » was clicked: the first caravan of goods not listed at {@link #connues} is the one that leaves. */
    private static boolean attendDepart;
    private static java.util.Set<Long> connues = java.util.Set.of();
    private static String partie = "";
    private static long partieA;

    static void receive(final RelaisStatePayload payload)
    {
        state = payload;
        suivre(payload);
    }

    private static void suivre(final RelaisStatePayload payload)
    {
        final long now = net.minecraft.Util.getMillis();
        if (!payload.notice().isEmpty())
        {
            refus = payload.notice();
            refusA = now;
            attendDepart = false;
        }
        for (final RelaisStatePayload.Row row : payload.contracts())
        {
            if (attendDepart && row.hotelVentes() && !connues.contains(row.id()))
            {
                attendDepart = false;
                partie = row.quantity() + (row.quantity() > 1 ? " objets" : " objet") + ", " + BodyKit.couronnes(row.total()) + " à l'arrivée";
                partieA = now;
            }
            if (imperiale(row))
            {
                final boolean arrete = row.engaged() || row.state() == Contract.WAITING;
                SUIVI.recu(row.id(), (row.phase() == Contract.RETOUR ? row.length() : 0) + row.progress(), arrete ? 0 : payload.imperial().vitesse(), 2.0 * row.length(), now);
            }
        }
        SUIVI.garder(payload.contracts().stream().map(RelaisStatePayload.Row::id).collect(java.util.stream.Collectors.toSet()));
        final List<RelaisStatePayload.Dock> docks = payload.imperial().docks();
        if (!docks.isEmpty())
        {
            PageRoute.recu(payload.colony(), docks.get(Math.clamp(dock, 0, docks.size() - 1)), now);
        }
    }

    private static boolean imperiale(final RelaisStatePayload.Row row)
    {
        return row.state() != Contract.OFFER && (row.achatImperial() || row.venteImperiale());
    }

    /**
     * Fake data that is never refreshed (UiShot).
     */
    static void preview(final RelaisStatePayload payload, final int escortTier)
    {
        state = payload;
        live = false;
        refus = "";
        SUIVI.garder(java.util.Set.of());
        PageRoute.previewRecu();
        caisseChoisie = false;
        suivre(payload);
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
        empireBuy = true;
        empireCrate = 1;
        empireQuantity = 5;
        empireNeuf = true;
        caisseChoisie = false;
        refus = "";
        partie = "";
        attendDepart = false;
        chosen.clear();
        PageRoute.live();
    }

    /**
     * UiShot: the Empire tab on its « Vendre » or « Acheter » side, with this crate and quantity to buy.
     */
    public static void previewEmpire(final boolean buy, final int crate, final int quantity)
    {
        empireBuy = buy;
        empireCrate = crate;
        empireQuantity = quantity;
        empireNeuf = false;
    }

    /**
     * UiShot: these warehouse goods already chosen for the caravan.
     */
    static void previewChosen(final List<ItemStack> goods)
    {
        chosen.clear();
        goods.forEach(g -> chosen.add(g.copy()));
        compte = chosen.isEmpty() ? ItemStack.EMPTY : chosen.getLast();
    }

    @Override
    public List<Tab> tabs(final IBuildingView building)
    {
        return List.of(new Tab(OFFER, "Nouvelle offre", Icon.of(Crate.values()[0].stack(1))),
          new Tab(IMPERIAL, "Empire", Icon.of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT))),
          new Tab(HDV, "Ventes", Icon.of(new ItemStack(fr.kodistan.interregne.economy.Couronnes.BOURSE.get()))));
    }

    /**
     * The tutorial's target on a page of the left column, or null.
     */
    @Nullable
    static String ancreOnglet(final String tab)
    {
        return IMPERIAL.equals(tab) ? Anchors.RELAIS_ONGLET_EMPIRE : HDV.equals(tab) ? Anchors.RELAIS_ONGLET_VENTES : null;
    }

    @Override
    public void opened(final IBuildingView building)
    {
        caisseChoisie = false;
    }

    @Override
    public void removed()
    {
        PageRoute.fermee();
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
        if (action != RelaisActionPayload.OPEN)
        {
            refus = "";
        }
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
            return y + Ui.banner(graphics, kit.font(), x, y, width, Ui.State.WAIT, "En construction", "") + 21;
        }
        if (!refus.isEmpty() && (!live || net.minecraft.Util.getMillis() - refusA < REFUS_MS))
        {
            y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.BAD, "Refusé", refus);
            y += 25;
        }
        if (HDV.equals(tab))
        {
            if (refus.isEmpty() && !partie.isEmpty() && (!live || net.minecraft.Util.getMillis() - partieA < REFUS_MS))
            {
                y += Ui.banner(graphics, kit.font(), x, y, width, Ui.State.OK, "Caravane partie", partie);
                y += 25;
            }
            return hotelVentes(kit, graphics, mouseX, mouseY, relais, x, y, width);
        }
        if (IMPERIAL.equals(tab))
        {
            return empire(kit, graphics, mouseX, mouseY, relais, building, x, y, width);
        }
        return OFFER.equals(tab) ? form(kit, graphics, mouseX, mouseY, relais, x, y, width) : contracts(kit, graphics, mouseX, mouseY, relais, x, y, width);
    }

    /**
     * Trading with the Empire: open the road to its destination (the south gate of the imperial city, or an Entrepôts de la
     * Couronne in a world without one), paid by the treasury; then send caravans of crates along it, to sell them or to
     * fetch crates bought from the Empire.
     */
    private static int empire(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais,
      final IBuildingView building, final int x, int y, final int width)
    {
        final var font = kit.font();
        final int haut = y;
        final RelaisStatePayload.Imperial imperial = relais.imperial();
        final List<RelaisStatePayload.Dock> docks = imperial.docks();
        if (docks.isEmpty())
        {
            return kit.note(graphics, x + 2, y, width - 4, "Pas d'Entrepôts de la Couronne dans ce monde : préviens un Intendant.", Palette.RED) + 4;
        }
        dock = Math.clamp(dock, 0, docks.size() - 1);
        final RelaisStatePayload.Dock target = docks.get(dock);
        final boolean porte = target.porteSud();
        final int count = docks.size();
        if (count > 1)
        {
            // Several destinations only in a world without a city
            int px = x + kit.button(graphics, mouseX, mouseY, x, y, "<", Ui.ButtonStyle.SECONDARY, true, null, () -> dock = (dock + count - 1) % count) + 4;
            final String where = "Entrepôts " + (dock + 1) + "/" + count;
            graphics.drawString(font, where, px, y + 3, Palette.INK, false);
            px += font.width(where) + 6;
            kit.button(graphics, mouseX, mouseY, px, y, ">", Ui.ButtonStyle.SECONDARY, true, null, () -> dock = (dock + 1) % count);
            y += 18;
        }
        final String there = porte ? "la porte sud" : "ces Entrepôts";
        if (target.state() != RelaisStatePayload.Dock.OPEN)
        {
            if (target.state() == RelaisStatePayload.Dock.BUILDING)
            {
                return PageRoute.chantier(kit, graphics, target, x, y, width, y - haut);
            }
            if (target.state() == RelaisStatePayload.Dock.TOO_FAR)
            {
                return kit.note(graphics, x + 2, y, width - 4, (porte ? "La porte sud est trop loin" : "Ces Entrepôts sont trop loin") + " : une route impériale ne dépasse pas "
                                                                 + target.reach() + " blocs.", Palette.RED) + 4;
            }
            final boolean failed = target.state() == RelaisStatePayload.Dock.FAILED;
            y = kit.note(graphics, x + 2, y, width - 4, failed
              ? "Aucun tracé trouvé jusqu'à " + there + " : le prix a été rendu."
              : "Il faut une route pour envoyer des caravanes. Elle reste ouverte pour toujours.",
              failed ? Palette.RED : Palette.MUTED) + 4;
            final long missing = imperial.routeCost() - relais.available();
            if (missing <= 0)
            {
                kit.anchor(ANCHOR_ROUTE, x, y, width, 20);
            }
            y = kit.priceButton(graphics, mouseX, mouseY, x, y, width, failed ? "Réessayer la route impériale" : "Ouvrir la route impériale", imperial.routeCost(),
              relais.available(), missing > 0 ? "Il manque " + BodyKit.couronnes(missing) + "." : null,
              () -> send(relais.colony(), RelaisActionPayload.OPEN_ROUTE, 0, target.pos(), 0, 0, 0, 0));
            return missing > 0 && bati(building, "mine_couronnes") ? kit.note(graphics, x + 2, y, width - 4, "Ramasse les couronnes de ta mine.", Palette.RED) + 4 : y;
        }
        if (PageRoute.ouverteAMontrer(relais.colony(), building.getColony().getCenter(), target, live))
        {
            return PageRoute.ouverte(kit, graphics, mouseX, mouseY, relais.colony(), building.getColony().getCenter(), target, x, y, width, y - haut, () -> {
                empireBuy = true;
                empireNeuf = true;
                caisseChoisie = false;
            });
        }
        return comptoir(kit, graphics, mouseX, mouseY, relais, target, !live || entrepot(building), x, y, width);
    }

    /** Whether the town has a warehouse to receive what it buys. */
    private static boolean entrepot(final IBuildingView building)
    {
        return bati(building, "warehouse");
    }

    private static boolean bati(final IBuildingView building, final String type)
    {
        for (final IBuildingView view : building.getColony().getBuildings())
        {
            if (view.getBuildingLevel() > 0 && view.getBuildingType() != null && type.equals(view.getBuildingType().getRegistryName().getPath()))
            {
                return true;
            }
        }
        return false;
    }

    private static final String[] NOMS = {"Bois", "Briques", "Blé", "Pierre", "Minerai"};
    /** The open road's page from top to bottom, and squeezed for a small window: its button must show without scrolling. */
    private static final int COMPTOIR_H = 232;

    /** Heights of the page: the tiles, their picture, the road, and what starts where. */
    private record Mesures(int tuiles, int tuile, int image, int quantite, int route, int suivi, int bouton, int ligne, int fin)
    {
        static final Mesures LARGE = new Mesures(24, 66, 30, 98, 124, 60, 190, 219, COMPTOIR_H);
        static final Mesures SERRE = new Mesures(21, 52, 26, 76, 95, 50, 148, 174, 184);
        /** SERRE with « Tu as » and the number on a line each. */
        static final Mesures SERRE_DEUX = new Mesures(21, 58, 24, 82, 101, 50, 154, 180, 190);
    }

    private static final int SUIVI_H = 60;
    private static final int CHARRETTE = 20;
    private static final net.minecraft.resources.ResourceLocation CHARRETTE_ICONE =
      net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("icys-better-horses", "textures/item/horse_cart_gear.png");

    /** The open road's page: buy or sell, the crate, how many, the caravans on the road, the button. */
    private static int comptoir(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final RelaisStatePayload relais,
      final RelaisStatePayload.Dock target, final boolean entrepot, final int x, final int y, final int width)
    {
        final var font = kit.font();
        final RelaisStatePayload.Imperial imperial = relais.imperial();
        final Crate[] crates = Crate.values();
        // The Empire's gift: one crate of any kind, whatever its stock, the purse and the contracts under way
        final boolean offre = empireBuy && imperial.offre();
        final int[] tuiles = largeurs(kit.font(), width - 4);
        // « Tu as 23 » on one line, or on two as soon as one tile is too narrow: a chest and 23 read as the Empire's stock
        final boolean court = java.util.Arrays.stream(tuiles).anyMatch(t -> kit.font().width("Tu as 999") > t - 6);
        final Mesures m = kit.visible() >= COMPTOIR_H + 4 ? Mesures.LARGE : court ? Mesures.SERRE_DEUX : Mesures.SERRE;
        final int half = (width - 2) / 2;
        volet(kit, graphics, mouseX, mouseY, x, y, half, "Acheter", true);
        volet(kit, graphics, mouseX, mouseY, x + width - half, y, half, "Vendre", false);

        final int[] dispo = new int[crates.length];
        for (int i = 0; i < crates.length; i++)
        {
            dispo[i] = offre ? 1 : !empireBuy ? ClientCrateStock.get(crates[i]) : i < imperial.stock().length ? imperial.stock()[i] : 0;
        }
        empireCrate = Math.clamp(empireCrate, 0, crates.length - 1);
        // Selling, the choice left from another visit may have run out since: until the player clicks, take one the town has
        final boolean libre = empireNeuf || !empireBuy && !caisseChoisie;
        if (offre && !caisseChoisie)
        {
            // The gift: the crate the town lacks most, not the one its own Dépôt makes
            for (int i = 0; i < crates.length; i++)
            {
                empireCrate = ClientCrateStock.get(crates[i]) < ClientCrateStock.get(crates[empireCrate]) ? i : empireCrate;
            }
        }
        for (int i = 0; libre && dispo[empireCrate] <= 0 && i < crates.length; i++)
        {
            empireCrate = dispo[i] > 0 ? i : empireCrate;
        }
        empireNeuf = false;
        for (int i = 0, gauche = x; i < crates.length; gauche += tuiles[i] + 1, i++)
        {
            caisse(kit, graphics, mouseX, mouseY, gauche, y + m.tuiles, tuiles[i], i, dispo[i], m, court);
        }

        final int max = offre ? 1 : Math.max(1, Math.min(imperial.maxCrates(), dispo[empireCrate]));
        empireQuantity = Math.clamp(empireQuantity, 1, max);
        final int dix = width < 198 ? 28 : 40;
        final int un = width < 198 ? 22 : 34;
        final int milieu = x + width / 2;
        final int qy = y + m.quantite;
        pas(kit, graphics, mouseX, mouseY, milieu - 24 - un - dix, qy, dix, -10, empireQuantity > 1, max);
        pas(kit, graphics, mouseX, mouseY, milieu - 21 - un, qy, un, -1, empireQuantity > 1, max);
        final String nombre = String.valueOf(empireQuantity);
        graphics.pose().pushPose();
        graphics.pose().translate(milieu - font.width(nombre), qy + 1, 0);
        graphics.pose().scale(2, 2, 1);
        graphics.drawString(font, nombre, 0, 0, Palette.INK, false);
        graphics.pose().popPose();
        pas(kit, graphics, mouseX, mouseY, milieu + 21, qy, un, 1, empireQuantity < max, max);
        pas(kit, graphics, mouseX, mouseY, milieu + 24 + un, qy, dix, 10, empireQuantity < max, max);

        route(kit, graphics, relais, target, x, y + m.route, width, m.suivi);

        final Crate crate = crates[empireCrate];
        final long prix = offre ? 0 : empireBuy ? imperial.prixAchat(empireCrate, empireQuantity) : estimate(imperial, crate, empireQuantity);
        final boolean vide = dispo[empireCrate] <= 0;
        final boolean pauvre = empireBuy && !vide && prix > relais.available();
        final String manque = empireBuy && !entrepot ? "Il faut un Entrepôt construit." : relais.complet() && !offre ? "Trop de contrats : améliore le Relais."
          : pauvre ? "Il manque " + Wallet.format(prix - relais.available()) + "."
          : !empireBuy && java.util.Arrays.stream(dispo).allMatch(n -> n <= 0) ? "Récolte des caisses au dépôt." : null;
        final boolean ok = manque == null && !vide;
        final int achat = empireCrate;
        final int nombreEnvoye = empireQuantity;
        final String verbe = empireBuy ? "Acheter " : "Vendre ";
        if (ok)
        {
            kit.anchor(Anchors.RELAIS_ENVOYER, x, y + m.bouton, width, 22);
        }
        envoyer(kit, graphics, mouseX, mouseY, x, y + m.bouton, width,
          offre ? List.of("Acheter · Offerte")
                : List.of(verbe + crate.count(empireQuantity), verbe + empireQuantity + (empireQuantity > 1 ? " caisses" : " caisse"), verbe.trim()),
          offre ? "" : (empireBuy ? "" : "environ ") + Wallet.format(prix), ok, pauvre, () -> {
              ClientTutorial.caravaneEnvoyee();
              refus = "";
              caisseChoisie = false;
              PacketDistributor.sendToServer(new RelaisActionPayload(empireBuy ? RelaisActionPayload.BUY_IMPERIAL : RelaisActionPayload.SELL_IMPERIAL,
                relais.colony(), 0, target.pos(), achat, nombreEnvoye, empireBuy ? prix : 0, 0, offre));
          });
        final String ligne = manque != null ? manque
          : empireBuy && !vide && !offre ? Wallet.format(imperial.prixComptoir(empireCrate, empireQuantity)) + " si tu vas les chercher à la cité." : "";
        graphics.drawString(font, ligne, x + (width - font.width(ligne)) / 2, y + m.ligne, manque != null ? Palette.RED : Palette.MUTED, false);
        return y + m.fin;
    }

    private static void volet(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String nom,
      final boolean achat)
    {
        final boolean on = empireBuy == achat;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, 18);
        Ui.plate(graphics, x, y, x + width, y + 18, on ? Palette.GREEN : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, Palette.EDGE, on ? Palette.GREEN_LIGHT : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT);
        final Component texte = on ? Component.literal(nom).withStyle(net.minecraft.ChatFormatting.BOLD) : Component.literal(nom);
        graphics.drawString(kit.font(), texte, x + (width - kit.font().width(texte)) / 2, y + 5, on ? Palette.GREEN_TEXT : Palette.INK, false);
        fr.kodistan.interregne.client.dev.PlayDriver.seen(nom, x, y, width, 18, true);
        if (!on)
        {
            kit.anchor(achat ? Anchors.RELAIS_VOLET_ACHETER : Anchors.RELAIS_VOLET_VENDRE, x, y, width, 18);
        }
        kit.hit(x, y, width, 18, () -> {
            empireNeuf = empireBuy != achat;
            caisseChoisie = caisseChoisie && !empireNeuf;
            empireBuy = achat;
        });
    }

    /**
     * The five tiles' widths, one apart: equal, unless the longest name would touch its tile's edge (« Briques » at GUI
     * scale 4), when the short names give it room.
     */
    private static int[] largeurs(final net.minecraft.client.gui.Font font, final int total)
    {
        final int[] out = new int[NOMS.length];
        final int egale = total / NOMS.length;
        java.util.Arrays.fill(out, egale);
        if (java.util.Arrays.stream(NOMS).allMatch(n -> font.width(n) + 6 <= egale))
        {
            return out;
        }
        final int[] mini = java.util.Arrays.stream(NOMS).mapToInt(n -> Math.max(font.width(n) + 4, font.width("Épuisé") + 4)).toArray();
        int reste = total - java.util.Arrays.stream(mini).sum();
        if (reste < 0)
        {
            return out;
        }
        System.arraycopy(mini, 0, out, 0, out.length);
        final Integer[] parLongueur = java.util.stream.IntStream.range(0, NOMS.length).boxed()
          .sorted((a, b) -> font.width(NOMS[b]) - font.width(NOMS[a])).toArray(Integer[]::new);
        for (final int i : parLongueur)
        {
            final int plus = Math.min(4, reste);
            out[i] += plus;
            reste -= plus;
        }
        for (int i = 0; reste > 0; i = (i + 1) % out.length, reste--)
        {
            out[i]++;
        }
        return out;
    }

    /** One crate to buy or to sell: its picture, its name, how many the town has (or that there is none to trade). */
    private static void caisse(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final int i,
      final int dispo, final Mesures m, final boolean court)
    {
        final var font = kit.font();
        final boolean ok = dispo > 0;
        final boolean on = empireCrate == i;
        final boolean over = ok && Ui.inside(mouseX, mouseY, x, y, width, m.tuile);
        final int fond = on ? 0xFFDDEBC4 : over ? Palette.PAPER_LIGHT : Palette.PAPER;
        Ui.plate(graphics, x, y, x + width, y + m.tuile, fond, on ? Palette.GREEN : Palette.RULE, fond);
        if (on)
        {
            Ui.plate(graphics, x + 1, y + 1, x + width - 1, y + m.tuile - 1, fond, Palette.GREEN, fond);
        }
        final int ix = x + (width - m.image) / 2;
        Icon.of(Crate.values()[i].stack(1)).draw(graphics, ix, y + 4, m.image);
        if (!ok)
        {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            graphics.fill(ix, y + 4, ix + m.image, y + 4 + m.image, 0xA6000000 | fond & 0xFFFFFF);
            graphics.pose().popPose();
        }
        final Component gras = Component.literal(NOMS[i]).withStyle(net.minecraft.ChatFormatting.BOLD);
        final Component nom = on && font.width(gras) <= width - 4 ? gras : Component.literal(NOMS[i]);
        final boolean serre = m != Mesures.LARGE;
        final int haut = y + (court ? m.image + (serre ? 6 : 5) : m.tuile - 29 + (serre ? 8 : 0));
        graphics.drawString(font, nom, x + (width - font.width(nom) + 1) / 2, haut, ok ? Palette.INK : Palette.MUTED, false);
        final int stock = ClientCrateStock.get(Crate.values()[i]);
        final String compte = empireBuy && !ok ? "Épuisé" : stock > 0 || empireBuy || court ? "Tu as " + stock : "Aucune";
        final int couleur = empireBuy && !ok ? Palette.RED : Palette.MUTED;
        if (court && compte.startsWith("Tu as "))
        {
            final String nombre = String.valueOf(stock);
            graphics.drawString(font, "Tu as", x + (width - font.width("Tu as")) / 2, haut + (serre ? 9 : 10), couleur, false);
            graphics.drawString(font, nombre, x + (width - font.width(nombre)) / 2, haut + (serre ? 18 : 20), couleur, false);
        }
        else
        {
            graphics.drawString(font, compte, x + (width - font.width(compte)) / 2,
              court ? haut + (serre ? 9 : 10) : y + m.tuile - (serre ? 11 : 15), couleur, false);
        }
        fr.kodistan.interregne.client.dev.PlayDriver.seen(NOMS[i], x, y, width, m.tuile, ok);
        if (ok)
        {
            kit.hit(x, y, width, m.tuile, () -> {
                empireCrate = i;
                caisseChoisie = true;
            });
        }
    }

    private static void pas(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final int de,
      final boolean on, final int max)
    {
        final boolean over = on && Ui.inside(mouseX, mouseY, x, y, width, 16);
        final int fond = !on ? Palette.PAPER_DARK : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
        Ui.plate(graphics, x, y, x + width, y + 16, fond, on ? Palette.EDGE : Palette.RULE, fond);
        final String texte = (de > 0 ? "+" : "") + de;
        graphics.drawString(kit.font(), texte, x + (width - kit.font().width(texte)) / 2, y + 4, on ? Palette.INK : Palette.RULE, false);
        fr.kodistan.interregne.client.dev.PlayDriver.seen(texte, x, y, width, 16, on);
        if (on)
        {
            kit.hit(x, y, width, 16, () -> empireQuantity = Math.clamp((long) empireQuantity + de, 1, max));
        }
    }

    /** The road between the town and the city, with every caravan on it where it really is, and when it is due. */
    private static void route(final BodyKit kit, final GuiGraphics graphics, final RelaisStatePayload relais, final RelaisStatePayload.Dock target, final int x, final int y,
      final int width, final int hauteur)
    {
        final var font = kit.font();
        final int monte = (SUIVI_H - hauteur) / 2;
        final double vitesse = relais.imperial().vitesse();
        Ui.plate(graphics, x, y, x + width, y + hauteur, Palette.LEATHER, Palette.EDGE, Palette.LEATHER);
        graphics.drawString(font, "Ta ville", x + 9, y + 14 - monte, Palette.GOLD_TEXT, false);
        graphics.drawString(font, "La cité", x + width - 9 - font.width("La cité"), y + 14 - monte, Palette.GOLD_TEXT, false);
        final int a = x + 54;
        final int b = x + width - 54;
        for (int k = a; k < b; k += 7)
        {
            graphics.fill(k, y + 18 - monte, k + 4, y + 19 - monte, Palette.RULE);
        }
        final List<String> textes = new ArrayList<>();
        final long now = net.minecraft.Util.getMillis();
        for (final RelaisStatePayload.Row row : relais.contracts())
        {
            if (!imperiale(row) || row.length() <= 0)
            {
                continue;
            }
            final double parcouru = SUIVI.position(row.id(), vitesse, now);
            final boolean retour = parcouru >= row.length();
            final double place = (retour ? 2.0 * row.length() - parcouru : parcouru) / row.length();
            final float ix = (float) (a + place * (b - a - CHARRETTE));
            graphics.pose().pushPose();
            graphics.pose().translate(ix, y + 8 - monte, 0);
            if (row.achatImperial() == retour)
            {
                (row.hotelVentes() ? Icon.of(row.goods()) : Icon.of(Crate.values()[Math.clamp(row.crate(), 0, Crate.values().length - 1)].stack(1))).draw(graphics, 0, 0, CHARRETTE);
            }
            else
            {
                charrette(graphics, !retour, 1);
            }
            graphics.pose().popPose();
            if (textes.size() < 2)
            {
                textes.add(echeance(row, parcouru, retour, vitesse));
            }
        }
        if (textes.isEmpty())
        {
            graphics.pose().pushPose();
            graphics.pose().translate(a, y + 8 - monte, 0);
            charrette(graphics, true, 0.45F);
            graphics.pose().popPose();
            textes.add(empireBuy ? "Livraison en " + SuiviCaravane.minutes(2.0 * target.length(), vitesse) + " min environ"
                                 : "Trajet de " + SuiviCaravane.minutes(target.length(), vitesse) + " min environ");
        }
        for (int i = 0; i < textes.size(); i++)
        {
            final String texte = kit.fit(textes.get(i), width - 8);
            graphics.drawString(font, texte, x + (width - font.width(texte)) / 2, y + (textes.size() > 1 ? 32 - monte + i * (12 - monte / 3) : 38 - monte), Palette.GOLD_TEXT, false);
        }
    }

    private static String echeance(final RelaisStatePayload.Row row, final double parcouru, final boolean retour, final double vitesse)
    {
        final String chezToi = SuiviCaravane.minutes(2.0 * row.length() - parcouru, vitesse) + " min";
        if (row.venteImperiale() && retour)
        {
            return "Caravane vide : retour dans " + chezToi;
        }
        final String quoi = row.quantity() + (row.hotelVentes() ? row.quantity() > 1 ? " objets" : " objet"
                                                : " × " + NOMS[Math.clamp(row.crate(), 0, NOMS.length - 1)].toLowerCase(java.util.Locale.ROOT));
        return row.state() == Contract.WAITING ? quoi + " : en attente de place à l'entrepôt"
                 : row.achatImperial() ? quoi + " : livraison dans " + chezToi
                 : quoi + " : vente dans " + SuiviCaravane.minutes(row.length() - parcouru, vitesse) + " min";
    }

    /** The empty cart, at the pose's origin; its picture faces the town, so it is mirrored on its way to the city. */
    private static void charrette(final GuiGraphics graphics, final boolean versLaCite, final float opacite)
    {
        if (!fr.kodistan.interregne.ecurie.Montures.disponible())
        {
            Icon.of(Items.MINECART).draw(graphics, 0, 0, CHARRETTE);
            return;
        }
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        graphics.setColor(1, 1, 1, opacite);
        graphics.blit(CHARRETTE_ICONE, 0, 0, CHARRETTE, CHARRETTE, versLaCite ? 16 : 0, 0, versLaCite ? -16 : 16, 16, 16, 16);
        graphics.setColor(1, 1, 1, 1);
    }

    /** The page's one action, what it costs (or brings) inside, nothing when {@code prix} is empty; {@code pauvre} turns the price red. */
    private static void envoyer(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final List<String> verbes, final String prix, final boolean ok, final boolean pauvre, final Runnable action)
    {
        final var font = kit.font();
        final boolean over = ok && Ui.inside(mouseX, mouseY, x, y, width, 22);
        Ui.plate(graphics, x, y, x + width, y + 22, !ok ? Palette.PAPER_DARK : over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, ok ? Palette.GREEN_LIGHT : Palette.PAPER_DARK);
        // The fullest wording that fits: the crate and how many are already shown above
        final int pied = prix.isEmpty() ? 0 : 24 + font.width(prix);
        final String verbe = verbes.stream().filter(v -> font.width(Component.literal(v).withStyle(net.minecraft.ChatFormatting.BOLD)) + pied <= width - 12)
          .findFirst().orElse(verbes.getLast());
        final Component gras = Component.literal(verbe).withStyle(net.minecraft.ChatFormatting.BOLD);
        int cx = x + (width - font.width(gras) - pied) / 2;
        graphics.drawString(font, gras, cx, y + 7, ok ? Palette.GREEN_TEXT : Palette.MUTED, false);
        if (!prix.isEmpty())
        {
            cx += font.width(gras) + 9;
            Ui.coin(graphics, cx, y + 5, 12);
            graphics.drawString(font, prix, cx + 15, y + 7, ok ? Palette.GREEN_TEXT : pauvre ? Palette.RED : Palette.MUTED, false);
        }
        fr.kodistan.interregne.client.dev.PlayDriver.seen(verbes.getFirst(), x, y, width, 22, ok);
        if (ok)
        {
            kit.hit(x, y, width, 22, action);
        }
    }

    /**
     * Selling warehouse goods to the Hôtel des Ventes: a grid of what the warehouse holds that the Empire buys, its fixed
     * price under each tile; a click puts one of a good on the caravan, the row under the grid says how many. The price is the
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
            return kit.note(graphics, x + 2, y, width - 4, "Ouvre d'abord la route impériale, dans l'onglet Empire.",
              Palette.MUTED) + 4;
        }
        y = kit.note(graphics, x + 2, y, width - 4, "Payé au Trésor à l'arrivée de la caravane", Palette.MUTED) + 4;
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
        int stacks = 0;
        for (int i = 0; i < goods.size(); i++)
        {
            final RelaisStatePayload.Good good = goods.get(i);
            final int tx = x + (i % columns) * (TILE + 2);
            final int ty = y + (i / columns) * RANG;
            final ItemStack pris = choisi(good.item());
            if (pris != null)
            {
                // The stock may have gone down since
                pris.setCount(Math.clamp(pris.getCount(), 1, good.count()));
                total += good.unit() * pris.getCount();
                stacks += (pris.getCount() + good.item().getMaxStackSize() - 1) / Math.max(1, good.item().getMaxStackSize());
            }
            tile(kit, graphics, mouseX, mouseY, tx, ty, good, pris);
            if (i == 0 && chosen.isEmpty())
            {
                // The whole first row: any of them does, and the arrow at its end hides no tile
                kit.anchor(Anchors.RELAIS_OBJET, tx, ty, Math.min(columns, goods.size()) * (TILE + 2) - 2, TILE + 2 + ColonyHubScreen.PRICE_ICON);
            }
        }
        y += ((goods.size() + columns - 1) / columns) * RANG + 1;
        final int max = Math.max(1, imperial.maxCrates());
        if (!chosen.isEmpty())
        {
            y = combien(kit, graphics, mouseX, mouseY, goods, x, y, width);
        }
        final String why = chosen.isEmpty() ? "Choisis ce que la caravane emporte." : stacks > max ? "Une caravane porte " + max + " piles au plus."
          : relais.complet() ? "Trop de contrats : améliore le Relais." : null;
        final List<ItemStack> load = new ArrayList<>();
        for (final RelaisStatePayload.Good good : goods)
        {
            final ItemStack pris = choisi(good.item());
            if (pris != null)
            {
                load.add(good.item().copyWithCount(pris.getCount()));
            }
        }
        final long quote = total;
        if (chosen.isEmpty())
        {
            // No price yet: a price of nothing would read « Offert »
            return kit.bigButton(graphics, mouseX, mouseY, x, y, width, "Vendre la cargaison", false, why, () -> { }) + 4;
        }
        if (why == null)
        {
            kit.anchor(Anchors.RELAIS_CARGAISON, x, y, width, 20);
        }
        y = kit.priceButton(graphics, mouseX, mouseY, x, y, width, "Vendre la cargaison", quote, quote, why, () -> {
            ClientTutorial.caravaneEnvoyee();
            refus = "";
            partie = "";
            attendDepart = true;
            connues = relais.contracts().stream().map(RelaisStatePayload.Row::id).collect(java.util.stream.Collectors.toSet());
            PacketDistributor.sendToServer(new RelaisShipPayload(relais.colony(), target.pos(), load, quote));
            chosen.clear();
        });
        if (why != null)
        {
            y = kit.note(graphics, x + 2, y, width - 4, why, Palette.RED);
        }
        return y + 4;
    }

    @Nullable
    private static ItemStack choisi(final ItemStack item)
    {
        return chosen.stream().filter(c -> ItemStack.isSameItemSameComponents(c, item)).findFirst().orElse(null);
    }

    /** How many of the good clicked last go: « -10 -1 [picture] 3 +1 +10 Tout ». */
    private static int combien(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final List<RelaisStatePayload.Good> goods, final int x,
      final int y, final int width)
    {
        final ItemStack pris = choisi(compte) == null ? chosen.getLast() : choisi(compte);
        final int stock = goods.stream().filter(g -> ItemStack.isSameItemSameComponents(g.item(), pris)).mapToInt(RelaisStatePayload.Good::count).findFirst().orElse(1);
        final boolean moins = pris.getCount() > 1;
        final boolean plus = pris.getCount() < stock;
        final String nombre = String.valueOf(pris.getCount());
        final String[] noms = {"-10", "-1", "+1", "+10", "Tout"};
        final int milieu = 16 + 3 + Math.max(24, kit.font().width(nombre)) + 4;
        int large = milieu + 3 * noms.length;
        for (final String nom : noms)
        {
            large += kit.buttonWidth(nom);
        }
        int bx = x + Math.max(0, (width - large) / 2);
        for (int i = 0; i < noms.length; i++)
        {
            if (i == 2)
            {
                graphics.renderItem(pris, bx, y - 1);
                graphics.drawString(kit.font(), nombre, bx + 19, y + 3, Palette.INK, false);
                bx += milieu;
            }
            final int de = new int[] {-10, -1, 1, 10, stock}[i];
            bx += kit.button(graphics, mouseX, mouseY, bx, y, noms[i], Ui.ButtonStyle.SECONDARY, i < 2 ? moins : plus, null,
              () -> pris.setCount((int) Math.clamp((long) pris.getCount() + de, 1, stock))) + 3;
        }
        return y + 20;
    }

    /**
     * One good of the warehouse: its icon in a frame of its rarity, how many the warehouse holds, the Empire's price of one
     * under it; green and ticked when it is on the caravan.
     */
    private static void tile(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y,
      final RelaisStatePayload.Good good, @Nullable final ItemStack pris)
    {
        final boolean on = pris != null;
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
            if (pris == null)
            {
                compte = good.item().copyWithCount(1);
                chosen.add(compte);
            }
            else if (pris != compte && chosen.size() > 1)
            {
                compte = pris;
            }
            else
            {
                chosen.remove(pris);
                compte = ItemStack.EMPTY;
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
        y = kit.hero(graphics, x, y, width, Crate.values()[0].stack(1), "CONTRATS EN COURS",
          relais.enCours().size() + " / " + relais.capacity() + (relais.contracts().stream().anyMatch(RelaisStatePayload.Row::offerte) ? " + 1 offerte" : ""), "");
        kit.anchor(Anchors.RELAIS_CONTRATS, x, heroTop, width, y - 6 - heroTop);
        Ui.label(graphics, kit.font(), "CONTRATS", x, y);
        final String map = "Carte du royaume";
        kit.anchor(Anchors.RELAIS_CARTE, x + width - kit.buttonWidth(map), y - 3, kit.buttonWidth(map), 14);
        kit.button(graphics, mouseX, mouseY, x + width - kit.buttonWidth(map), y - 3, map, Ui.ButtonStyle.SECONDARY, true,
          fr.kodistan.interregne.client.commerce.MapKey.touche() == null ? null : "Touche " + fr.kodistan.interregne.client.commerce.MapKey.touche(),
          () -> Minecraft.getInstance().setScreen(new KingdomMapScreen(Minecraft.getInstance().screen)));
        y += 12;
        if (relais.affichees().isEmpty())
        {
            return y;
        }
        for (final RelaisStatePayload.Row row : relais.affichees())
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
              "Aucun allié relié par une route : alliance et route se règlent dans l'onglet Diplomatie de l'hôtel de ville."), width - 4))
            {
                graphics.drawString(font, line, x + 2, y, Palette.MUTED, false);
                y += 10;
            }
            return y + 8;
        }
        // Labels take the room they need, the controls start after the longest one
        final int labelW = Math.max(font.width("Quantité"), Math.max(font.width("L'unité"), Math.max(font.width("Escorte"), font.width("Acheteur")))) + 6;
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

        graphics.drawString(font, "L'unité", x + 2, y + 3, Palette.INK, false);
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
        if (escort > 0)
        {
            final String escortLine = relais.tiers().get(escort - 1).swordsmen() + " épéistes et " + relais.tiers().get(escort - 1).archers() + " archers · " + escortCost
                                      + " à chaque contrat";
            y = kit.note(graphics, x + 2, y, width - 4, escortLine, relais.available() < escortCost ? Palette.RED : Palette.MUTED) + 6;
        }

        final boolean ok = stock >= quantity && !relais.complet() && relais.available() >= escortCost;
        final String why = stock < quantity ? "Pas assez de caisses à l'entrepôt." : relais.complet() ? "Trop de contrats : améliore le Relais."
          : relais.available() < escortCost ? "Il te faut " + escortCost + " pour l'escorte (Trésor et couronnes sur toi)." : null;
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
            final String status = row.unitPrice() + " l'unité, " + row.unitPrice() * row.quantity() + " au total" + (selling ? " · en attente de réponse" : "")
                                  + (row.escort() > 0 ? " · escorte palier " + row.escort() + " (" + row.soldiers() + " soldats)" : "");
            final Runnable action = selling ? () -> send(relais.colony(), RelaisActionPayload.CANCEL, 0, row.id(), 0, 0, 0, 0)
                                            : () -> send(relais.colony(), RelaisActionPayload.ACCEPT, 0, row.id(), 0, 0, 0, 0);
            return kit.actionCard(graphics, mouseX, mouseY, x, y, width, Icon.of(what.stack(1)), title, status, selling ? "Retirer" : "Accepter", true, null, action);
        }
        final String offerte = row.offerte() ? "Offerte · " : "";
        final String leg = !row.achatImperial() ? "caravane en route : " : row.phase() == Contract.RETOUR ? "retour, chargée : " : "aller, à vide : ";
        final String status = offerte + (row.state() == Contract.WAITING ? "arrivée : en attente de place à l'entrepôt" : leg + row.percent() + " %"
                                                                                                           + (row.escort() > 0 ? " · escorte " + row.soldiers() + " soldat"
                                                                                                                                 + (row.soldiers() > 1 ? "s" : "") : ""));
        // The title and the status wrap in the room the icon leaves; the card grows to hold them and the progress bar
        final int textW = width - 36;
        final int titleLines = kit.font().split(Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD), textW).size();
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
        final int titleLines = kit.font().split(Component.literal(title).withStyle(net.minecraft.ChatFormatting.BOLD), textW).size();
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
