package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.client.hut.guerre.AttaquerScreen;
import fr.kodistan.interregne.client.hut.guerre.Drapeau;
import fr.kodistan.interregne.client.hut.guerre.MarcheScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload.Entry;
import fr.kodistan.interregne.network.DiplomacySyncPayload.Etat;
import fr.kodistan.interregne.network.RivaleSyncPayload;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Comparator;

/**
 * Diplomatie : une carte par autre ville, son état et ce qu'on peut faire avec elle (s'allier, répondre, rompre, attaquer, voir la guerre en cours).
 * Une page du hub de colonie ({@link ColonyHubScreen}) : elle dessine dans le cadre du hub et lui emprunte son état. L'attaque
 * et la guerre ont leurs propres écrans ({@link AttaquerScreen}, {@link MarcheScreen}).
 */
final class HubDiplomacyPage
{
    private static final int CARTE_H = 32;
    private static final int DRAPEAU_W = 11;
    private static final int TEXTE_X = 26;

    private final ColonyHubScreen hub;
    /** Whether the colonies list was asked from the server. */
    boolean asked;
    /** The ally whose « Rompre » was clicked once (a second click confirms). */
    int confirmBreak = -1;

    /** « Confirmer » comes up under the click that asked for it. */
    private final fr.kodistan.interregne.client.ui.Repit confirmation = new fr.kodistan.interregne.client.ui.Repit();

    HubDiplomacyPage(final ColonyHubScreen hub)
    {
        this.hub = hub;
    }

    /**
     * Every other town and the tie to each, what presses first. The list is asked from the server the first time the page
     * draws, then kept fresh by the server's own broadcasts.
     */
    int renderDiplomacy(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final int mine = hub.colony.getID();
        if (!asked)
        {
            asked = true;
            ClientDiplomacy.refresh(mine);
        }
        final DiplomacySyncPayload sync = ClientDiplomacy.of(mine);
        if (sync == null)
        {
            return Ui.wrapped(graphics, hub.font(), Component.literal("Chargement…"), x + 2, y, width - 4, Palette.MUTED, 10) + 6;
        }
        ClientDiplomacy.rafraichirSiEcheance(mine);
        final boolean mayAct = Membership.isMember(hub.colony, hub.minecraft().player);
        if (!mayAct)
        {
            y = Ui.wrapped(graphics, hub.font(), Component.literal("Réservé aux membres de la ville."), x + 2, y, width - 4, Palette.MUTED, 10) + 4;
        }
        if (sync.entries().isEmpty())
        {
            return Ui.wrapped(graphics, hub.font(), Component.literal("Aucune autre ville sur le serveur pour l'instant."), x + 2, y, width - 4, Palette.MUTED, 10) + 6;
        }
        for (final Entry entry : sync.entries().stream().sorted(Comparator.comparingInt(HubDiplomacyPage::rang)).toList())
        {
            y = carte(graphics, mouseX, mouseY, x, y, width, sync, entry, mayAct);
        }
        return y;
    }

    /** What presses first: a war, a proposal to answer, a town to strike; then the others, the allies and the protected ones last. */
    private static int rang(final Entry entry)
    {
        return switch (entry.etat())
        {
            case MARCHE, BATAILLE -> 0;
            case RECUE -> 1;
            case NEUTRE, PROPOSEE -> ClientTutorial.estRivale(entry) || entry.revancheSecondes() > 0 ? 2 : 3;
            case ALLIEE -> 4;
            case PROTEGEE -> 5;
        };
    }

    private int carte(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final DiplomacySyncPayload sync,
      final Entry entry, final boolean mayAct)
    {
        final Etat etat = entry.etat();
        final int mine = hub.colony.getID();
        final int id = entry.id();
        final boolean rivale = ClientTutorial.estRivale(entry);
        final boolean alliee = etat == Etat.ALLIEE;
        final int bouclier = rivale || alliee || etat.guerre() ? 0 : ClientDiplomacy.bouclier(mine, entry);
        final int revanche = etat == Etat.NEUTRE || etat == Etat.PROPOSEE ? ClientDiplomacy.revanche(mine, entry) : 0;

        final int carteH = CARTE_H + (alliee ? 2 * (Ui.BUTTON_H + 4) : 0);
        Ui.card(graphics, x, y, width, carteH, false, false, false);
        if (etat == Etat.RECUE)
        {
            graphics.fill(x + 1, y + 1, x + width - 1, y + carteH - 1, 0xFFEEF3D2);
        }
        graphics.fill(x + 1, y + 1, x + 4, y + carteH - 1, etat.guerre() ? Palette.RED : alliee || etat == Etat.RECUE ? Palette.GREEN : bouclier > 0 ? 0xFF7D8FA8 : 0xFFA88A58);
        Drapeau.petit(graphics, ClientDiplomacy.drapeau(id), x + 9, y + (CARTE_H - 2 * DRAPEAU_W) / 2, DRAPEAU_W);

        // The buttons from the right edge, the main one last
        final int by = y + (CARTE_H - Ui.BUTTON_H) / 2;
        int bx = x + width - 5;
        int dessous = 0;
        if (etat.guerre())
        {
            bx = rouge(graphics, mouseX, mouseY, bx, by, "Voir", true, () -> MarcheScreen.ouvrir(hub.colony, entry, hub));
        }
        else if (etat == Etat.RECUE)
        {
            bx = bouton(graphics, mouseX, mouseY, bx, by, "Refuser", Ui.ButtonStyle.SECONDARY, mayAct, () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.REFUSE, id));
            bx = bouton(graphics, mouseX, mouseY, bx, by, "Accepter", Ui.ButtonStyle.PRIMARY, mayAct, () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.ACCEPT, id));
        }
        else if (alliee)
        {
            final boolean armed = confirmBreak == id;
            bx = bouton(graphics, mouseX, mouseY, bx, by, armed ? "Confirmer la rupture" : "Rompre", armed ? Ui.ButtonStyle.DANGER : Ui.ButtonStyle.SECONDARY, mayAct, () -> {
                if (!armed)
                {
                    confirmBreak = id;
                    confirmation.armer();
                }
                else if (!confirmation.retient())
                {
                    confirmBreak = -1;
                    ClientDiplomacy.act(mine, DiplomacyActionPayload.BREAK, id);
                }
            });
        }
        else if (!rivale || ClientTutorial.phaseRivale() != RivaleSyncPayload.DETRUITE)
        {
            final int ay = revanche > 0 ? y + 2 : by;
            final int droite = bx;
            final boolean attaquable = mayAct && bouclier == 0 && (!rivale || ClientTutorial.phaseRivale() == RivaleSyncPayload.VENGEANCE);
            bx = rouge(graphics, mouseX, mouseY, bx, ay, "Attaquer", attaquable, () -> AttaquerScreen.ouvrir(hub.colony, entry, hub));
            if (rivale)
            {
                Anchors.mark(Anchors.DIPLO_ATTAQUER, bx + GAP, ay, droite - bx - GAP, Ui.BUTTON_H, hub.viewTop, hub.viewBottom);
            }
            if (revanche > 0)
            {
                // A road to build is still paid
                final String gratuit = (entry.prixRoute() > 0 ? "Sans Influence : " : "Gratuit : ") + ClientDiplomacy.duree(revanche);
                dessous = hub.font().width(gratuit);
                graphics.drawString(hub.font(), gratuit, droite - dessous, y + CARTE_H - 10, Palette.RED, false);
            }
            if (!rivale)
            {
                final boolean proposee = etat == Etat.PROPOSEE;
                bx = bouton(graphics, mouseX, mouseY, bx, ay, proposee ? "Proposée" : "S'allier", Ui.ButtonStyle.SECONDARY, mayAct && !proposee,
                  () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.PROPOSE, id));
            }
        }

        final int place = bx - x - TEXTE_X;
        final Component nom = Component.literal(entry.name()).withStyle(ChatFormatting.BOLD);
        graphics.drawString(hub.font(), hub.font().width(nom) <= place ? nom
          : Component.literal(Ui.fitBold(hub.font(), entry.name(), place)).withStyle(ChatFormatting.BOLD), x + TEXTE_X, y + 6, Palette.INK, false);
        final int placeEtat = Math.min(place, x + width - 5 - dessous - 4 - x - TEXTE_X);
        final String texte = switch (etat)
        {
            case MARCHE -> marche(entry, placeEtat);
            case BATAILLE -> longest(placeEtat, entry.attaquante() ? "Tes troupes l'attaquent" : "Ses troupes t'attaquent", "En bataille");
            case RECUE -> longest(placeEtat, "Te propose une alliance", "Veut s'allier");
            case ALLIEE -> "Alliée";
            default -> bouclier > 0 ? longest(placeEtat, "Protégée encore " + ClientDiplomacy.duree(bouclier), "Protégée : " + ClientDiplomacy.duree(bouclier))
                         : revanche > 0 ? longest(placeEtat, "A pillé ta caravane", "T'a pillé") : !rivale ? "Neutre"
                         : ClientTutorial.phaseRivale() == RivaleSyncPayload.VENGEANCE || ClientTutorial.phaseRivale() == RivaleSyncPayload.DETRUITE ? "Ville rivale"
                         : longest(placeEtat, "Repousse d'abord son attaque", "Repousse-la d'abord");
        };
        graphics.drawString(hub.font(), Ui.fit(hub.font(), texte, placeEtat), x + TEXTE_X, y + 18,
          etat.guerre() || revanche > 0 && bouclier == 0 ? Palette.RED : alliee || etat == Etat.RECUE ? Palette.GREEN : Palette.MUTED, false);
        if (alliee)
        {
            aidLine(graphics, mouseX, mouseY, x + 9, x + width - 5, y + CARTE_H, sync, entry, mayAct);
            roadLine(graphics, mouseX, mouseY, x + 9, x + width - 5, y + CARTE_H + Ui.BUTTON_H + 4, sync, entry, mayAct);
        }
        return y + carteH + 3;
    }

    private String marche(final Entry entry, final int place)
    {
        if (entry.arrivee() == DiplomacySyncPayload.ATTEND_LE_JOUEUR)
        {
            return entry.attaquante() ? longest(place, "Tes troupes t'attendent devant elle", "Tes troupes t'attendent", "Troupes sur place") : longest(place, "Ses troupes approchent",
              "Elle approche");
        }
        final int reste = ClientDiplomacy.avantArrivee(hub.colony.getID(), entry);
        final String horloge = reste / 60 + ":" + String.format("%02d", reste % 60);
        return entry.attaquante() ? longest(place, "Tes troupes arrivent dans " + horloge, "Arrivée dans " + horloge)
                 : longest(place, "T'attaque : ses troupes arrivent dans " + horloge, "T'attaque dans " + horloge, "Attaque : " + horloge);
    }

    private static final int GAP = 4;

    /** A button ending at {@code droite}; returns where the next one, on its left, must end. */
    private int bouton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int droite, final int y, final String texte, final Ui.ButtonStyle style,
      final boolean actif, final Runnable action)
    {
        final int w = hub.font().width(texte) + 14;
        hub.seatButton(graphics, mouseX, mouseY, droite - w, y, w, texte, style, actif, action);
        return droite - w - GAP;
    }

    /** The same, in the plain red of the war. */
    private int rouge(final GuiGraphics graphics, final int mouseX, final int mouseY, final int droite, final int y, final String texte, final boolean actif, final Runnable action)
    {
        if (!actif)
        {
            return bouton(graphics, mouseX, mouseY, droite, y, texte, Ui.ButtonStyle.DANGER, false, action);
        }
        final int w = hub.font().width(texte) + 14;
        Ui.solidButton(graphics, hub.font(), droite - w, y, w, Ui.BUTTON_H, texte, Ui.State.BAD, Ui.inside(mouseX, mouseY, droite - w, y, w, Ui.BUTTON_H));
        hub.addHit(droite - w, y, w, Ui.BUTTON_H, action);
        return droite - w - GAP;
    }

    /**
     * Aide de clan, on an ally's row: the contingent this colony keeps for it ({@code n/max}, or how many still stand
     * while it fights there), the reinforcements that ally keeps for us, and « Remplir » with the price inside while
     * the contingent is home and not full.
     */
    private void aidLine(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int right, final int y,
      final DiplomacySyncPayload sync, final Entry entry, final boolean mayAct)
    {
        final int max = sync.aidMax();
        final boolean out = entry.engagedOut() >= 0;
        int buttonX = right;
        if (!out && entry.aidOut() < max)
        {
            final long cost = (long) (max - entry.aidOut()) * sync.aidPrice();
            buttonX = refillButton(graphics, mouseX, mouseY, right, y, right - left, cost, ClientDiplomacy.argent(sync), mayAct, entry);
        }
        // Longest wording that fits beside the button, so nothing is cut at GUI scale 4; the hint says it all anyway
        final String mine = out ? "Contingent engagé : " + entry.engagedOut() + " debout" : "Contingent : " + entry.aidOut() + "/" + max;
        final String mineShort = out ? "Engagé : " + entry.engagedOut() : entry.aidOut() + "/" + max;
        final boolean theirsHere = entry.engagedIn() >= 0;
        final int theirs = theirsHere ? entry.engagedIn() : entry.aidIn();
        final String[] wordings = theirsHere || theirs > 0
          ? new String[] {mine + " · " + (theirsHere ? "Leurs renforts ici : " : "Renforts réservés : ") + theirs, mine + " · Renforts : " + theirs,
                          mineShort + " · Renforts : " + theirs, mineShort + " · Renf. " + theirs}
          : new String[] {mine, mineShort};
        final int room = buttonX - left - 6;
        String text = wordings[wordings.length - 1];
        for (final String wording : wordings)
        {
            if (hub.font().width(wording) <= room)
            {
                text = wording;
                break;
            }
        }
        final String shown = Ui.fit(hub.font(), text, room);
        graphics.drawString(hub.font(), shown, left, y + (Ui.BUTTON_H - 8) / 2, out ? Palette.AMBER_TEXT : Palette.INK, false);
        if (Ui.inside(mouseX, mouseY, left, y, Math.min(room, hub.font().width(shown)), Ui.BUTTON_H))
        {
            final String renforts = theirsHere ? "Ses renforts chez toi : " + theirs + " debout." : theirs > 0 ? "Renforts qu'elle garde pour toi : " + theirs + "." : "";
            if (out)
            {
                hub.hint = "Les survivants reviennent dans la réserve à la fin de la guerre." + (renforts.isEmpty() ? "" : " " + renforts);
            }
            else if (!renforts.isEmpty())
            {
                hub.hint = renforts;
            }
        }
    }

    /**
     * The trade road to an ally, on its row: its level once built, the study or the site under way, or « Tracer la route »
     * with the price inside when there is none (« Réessayer » after a failed attempt, nothing when the ally is out of reach).
     * The wording shrinks to fit beside the button, the hover says it all.
     */
    private void roadLine(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int right, final int y,
      final DiplomacySyncPayload sync, final Entry entry, final boolean mayAct)
    {
        final int state = entry.roadState();
        final boolean tooFar = state == DiplomacySyncPayload.ROAD_IMPOSSIBLE
                                 && entry.roadWhy() == fr.kodistan.interregne.routes.AllianceRoad.WHY_TOO_FAR;
        final boolean retry = state == DiplomacySyncPayload.ROAD_IMPOSSIBLE && !tooFar;
        int buttonX = right;
        if (state == DiplomacySyncPayload.ROAD_NONE || retry)
        {
            buttonX = traceButton(graphics, mouseX, mouseY, right, y, right - left, retry, sync.roadCost(), ClientDiplomacy.argent(sync), mayAct, entry);
        }
        final String[] wordings;
        final int color;
        final String hint;
        switch (state)
        {
            case DiplomacySyncPayload.ROAD_READY ->
            {
                wordings = new String[] {"Route commerciale niveau " + entry.roadLevel(), "Route niveau " + entry.roadLevel(), "Route niv. " + entry.roadLevel(),
                                         "Niv. " + entry.roadLevel()};
                color = Palette.GREEN;
                hint = "Pour l'améliorer, pose un Poste commercial à côté d'elle et clique-le.";
            }
            case DiplomacySyncPayload.ROAD_STUDYING ->
            {
                wordings = new String[] {"Route : étude du tracé…", "Étude du tracé…", "Étude…"};
                color = Palette.AMBER_TEXT;
                hint = null;
            }
            case DiplomacySyncPayload.ROAD_BUILDING ->
            {
                wordings = new String[] {"Route en chantier", "Chantier"};
                color = Palette.AMBER_TEXT;
                hint = null;
            }
            case DiplomacySyncPayload.ROAD_IMPOSSIBLE ->
            {
                wordings = tooFar ? new String[] {"Route impossible : trop loin", "Trop loin pour une route", "Trop loin"}
                                  : new String[] {"Route impossible : aucun tracé", "Aucun tracé trouvé", "Sans tracé"};
                color = Palette.RED;
                hint = tooFar ? "Une route ne dépasse pas " + fr.kodistan.interregne.routes.RoutePlanning.MAX_DISTANCE + " blocs à vol d'oiseau."
                              : "Relief, eau, autres villes ou terres de la cité impériale barrent le passage.";
            }
            default ->
            {
                wordings = new String[] {"Sans route : pas de contrats", "Sans route"};
                color = Palette.MUTED;
                hint = "Sans route, pas de contrats avec " + entry.name() + ".";
            }
        }
        final int room = buttonX - left - 6;
        String text = wordings[wordings.length - 1];
        for (final String wording : wordings)
        {
            if (hub.font().width(wording) <= room)
            {
                text = wording;
                break;
            }
        }
        final String shown = Ui.fit(hub.font(), text, room);
        graphics.drawString(hub.font(), shown, left, y + (Ui.BUTTON_H - 8) / 2, color, false);
        if (hint != null && Ui.inside(mouseX, mouseY, left, y, Math.min(room, hub.font().width(shown)), Ui.BUTTON_H))
        {
            hub.hint = hint;
        }
    }

    /**
     * « Tracer la route » (« Réessayer » after a failed attempt) with the price inside, right-aligned and ending at
     * {@code right}: green when the treasury and the player's coins pay it, grey with have/cost in red when not. Returns its left edge.
     */
    private int traceButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int right, final int y, final int room, final boolean retry,
      final long cost, final long money, final boolean mayAct, final Entry entry)
    {
        final boolean payable = mayAct && money >= cost;
        final Component price = Component.literal(money >= cost ? fr.kodistan.interregne.economy.Wallet.format(cost)
                                                                : fr.kodistan.interregne.economy.Wallet.format(money) + "/" + fr.kodistan.interregne.economy.Wallet.format(cost))
                                  .withStyle(ChatFormatting.BOLD);
        final int priceW = ColonyHubScreen.PRICE_ICON + 3 + hub.font().width(price);
        // The full verb leaves room for the road's state on its left; the short one is for narrow rows
        Component verb = Component.literal(retry ? "Réessayer" : "Tracer la route").withStyle(ChatFormatting.BOLD);
        if (hub.font().width(verb) + 10 + priceW + 16 > room / 2)
        {
            verb = Component.literal(retry ? "Réessayer" : "Tracer").withStyle(ChatFormatting.BOLD);
        }
        final int w = Math.min(room, hub.font().width(verb) + 10 + priceW + 16);
        final int x = right - w;
        final int h = Ui.BUTTON_H;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, w, h);
        Ui.plate(graphics, x, y, x + w, y + h, payable ? (over ? Palette.GREEN_HOVER : Palette.GREEN) : Palette.PAPER_DARK, Palette.EDGE,
          payable ? Palette.GREEN_LIGHT : Palette.PAPER_DARK);
        final int textY = y + (h - 8) / 2;
        int cx = x + (w - (hub.font().width(verb) + 10 + priceW)) / 2;
        graphics.drawString(hub.font(), verb, cx, textY, payable ? Palette.GREEN_TEXT : Palette.MUTED, false);
        cx += hub.font().width(verb) + 10;
        Ui.coinTight(graphics, cx, y + (h - ColonyHubScreen.PRICE_ICON) / 2, ColonyHubScreen.PRICE_ICON);
        graphics.drawString(hub.font(), price, cx + ColonyHubScreen.PRICE_ICON + 3, textY, money >= cost ? (payable ? Palette.GREEN_TEXT : Palette.INK) : Palette.RED, false);
        if (payable)
        {
            final int mine = hub.colony.getID();
            final int id = entry.id();
            hub.addHit(x, y, w, h, () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.TRACE_ROAD, id));
        }
        if (over)
        {
            hub.hint = money < cost ? "Il manque " + fr.kodistan.interregne.economy.Wallet.couronnes(cost - money, null) + " (Trésor et couronnes sur toi)."
                     : !mayAct ? "Réservé aux membres de la ville."
                     : "Payée avec le Trésor d'abord, puis les couronnes sur toi. Prix rendu si aucun tracé n'est possible.";
        }
        return x;
    }

    /**
     * « Remplir » with the price inside, right-aligned and ending at {@code right}: green when the town hall treasury
     * and the player's coins pay it, grey with have/cost in red when not. Returns the button's left edge.
     */
    private int refillButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int right, final int y, final int room, final long cost,
      final long money, final boolean mayAct, final Entry entry)
    {
        final boolean payable = mayAct && money >= cost;
        final Component price = Component.literal(money >= cost ? fr.kodistan.interregne.economy.Wallet.format(cost)
                                                                : fr.kodistan.interregne.economy.Wallet.format(money) + "/" + fr.kodistan.interregne.economy.Wallet.format(cost))
                                  .withStyle(ChatFormatting.BOLD);
        final int priceW = ColonyHubScreen.PRICE_ICON + 3 + hub.font().width(price);
        final Component verb = Component.literal("Remplir").withStyle(ChatFormatting.BOLD);
        final int w = Math.min(room, hub.font().width(verb) + 10 + priceW + 16);
        final int x = right - w;
        final int h = Ui.BUTTON_H;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, w, h);
        Ui.plate(graphics, x, y, x + w, y + h, payable ? (over ? Palette.GREEN_HOVER : Palette.GREEN) : Palette.PAPER_DARK, Palette.EDGE,
          payable ? Palette.GREEN_LIGHT : Palette.PAPER_DARK);
        final int textY = y + (h - 8) / 2;
        int cx = x + (w - (hub.font().width(verb) + 10 + priceW)) / 2;
        graphics.drawString(hub.font(), verb, cx, textY, payable ? Palette.GREEN_TEXT : Palette.MUTED, false);
        cx += hub.font().width(verb) + 10;
        Ui.coinTight(graphics, cx, y + (h - ColonyHubScreen.PRICE_ICON) / 2, ColonyHubScreen.PRICE_ICON);
        graphics.drawString(hub.font(), price, cx + ColonyHubScreen.PRICE_ICON + 3, textY, money >= cost ? (payable ? Palette.GREEN_TEXT : Palette.INK) : Palette.RED, false);
        if (payable)
        {
            final int mine = hub.colony.getID();
            final int id = entry.id();
            hub.addHit(x, y, w, h, () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.REFILL_AID, id));
        }
        if (over)
        {
            hub.hint = money < cost ? "Il manque " + fr.kodistan.interregne.economy.Wallet.couronnes(cost - money, null) + " (Trésor et couronnes sur toi)."
                                    : "Payé avec le Trésor d'abord, puis les couronnes sur toi. Les soldats apparaissent chez " + entry.name() + " à la première attaque qu'elle subit.";
        }
        return x;
    }

    /** The first wording that fits {@code room}, else the last one. */
    private String longest(final int room, final String... wordings)
    {
        for (final String wording : wordings)
        {
            if (hub.font().width(wording) <= room)
            {
                return wording;
            }
        }
        return wordings[wordings.length - 1];
    }
}
