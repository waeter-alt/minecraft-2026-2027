package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import fr.kodistan.interregne.network.DiplomacySyncPayload.Etat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Diplomatie : les autres colonies du serveur et le lien avec chacune (proposer, accepter, refuser, rompre une alliance).
 * Une page du hub de colonie ({@link ColonyHubScreen}) : elle dessine dans le cadre du hub et lui emprunte son état.
 */
final class HubDiplomacyPage
{
    private final ColonyHubScreen hub;
    /** Whether the colonies list was asked from the server. */
    boolean asked;
    /** The ally whose « Rompre », or the enemy whose « Se rendre », was clicked once (a second click confirms). */
    private int confirmBreak = -1;
    /** The town whose « Attaquer » was clicked once (a second click sends the troops). */
    private int confirmWar = -1;

    /** « Confirmer » comes up under the click that asked for it. */
    private final fr.kodistan.interregne.client.ui.Repit confirmation = new fr.kodistan.interregne.client.ui.Repit();

    /** Soldiers chosen for the next attack, by target colony: {legionnaires, archers}. */
    private final java.util.Map<Integer, int[]> chosen = new java.util.HashMap<>();

    HubDiplomacyPage(final ColonyHubScreen hub)
    {
        this.hub = hub;
    }

    /**
     * Every other colony of the server and the tie to each: propose, accept or refuse an alliance, break one. The list
     * is asked from the server the first time the page draws, then kept fresh by the server's own broadcasts.
     */
    int renderDiplomacy(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        if (!asked)
        {
            asked = true;
            ClientDiplomacy.refresh(hub.colony.getID());
        }
        final fr.kodistan.interregne.network.DiplomacySyncPayload sync = ClientDiplomacy.of(hub.colony.getID());
        if (sync == null)
        {
            y += Ui.banner(graphics, hub.font(), x, y, width, Ui.State.WAIT, "Diplomatie", "chargement…");
            return y + 20;
        }
        final boolean mayAct = fr.kodistan.interregne.politics.Membership.isMember(hub.colony, hub.minecraft().player);
        int allies = 0;
        int received = 0;
        for (final var entry : sync.entries())
        {
            allies += entry.etat() == Etat.ALLIEE ? 1 : 0;
            received += entry.etat() == Etat.RECUE ? 1 : 0;
        }
        int wars = 0;
        for (final var entry : sync.entries())
        {
            wars += entry.etat().guerre() ? 1 : 0;
        }
        final String allied = allies == 0 ? "" : allies + (allies > 1 ? " alliés" : " allié");
        final String pressing = wars > 0 ? wars + (wars > 1 ? " guerres" : " guerre")
          : received > 0 ? received + (received > 1 ? " propositions à examiner" : " proposition à examiner") : "";
        // Neither ally, war nor proposal: nothing to announce (« 0 allié » was lit green)
        if (!allied.isEmpty() || !pressing.isEmpty())
        {
            y += 20 + Ui.banner(graphics, hub.font(), x, y, width, wars > 0 ? Ui.State.BAD : received > 0 ? Ui.State.WAIT : Ui.State.OK,
              pressing.isEmpty() ? allied : pressing, pressing.isEmpty() ? "" : allied);
        }
        if (!mayAct)
        {
            y = Ui.wrapped(graphics, hub.font(), Component.literal("Réservé aux membres de la ville."), x + 2, y, width - 4, Palette.MUTED, 10) + 4;
        }
        if (sync.entries().isEmpty())
        {
            return Ui.wrapped(graphics, hub.font(), Component.literal("Aucune autre ville sur le serveur pour l'instant."), x + 2, y, width - 4, Palette.MUTED, 10) + 6;
        }
        final String[] titles = { "PROPOSITIONS REÇUES", "ALLIÉS", "PROPOSITIONS ENVOYÉES", "EN GUERRE", "AUTRES VILLES" };
        final Etat[][] order = { { Etat.RECUE }, { Etat.ALLIEE }, { Etat.PROPOSEE }, { Etat.MARCHE, Etat.BATAILLE }, { Etat.NEUTRE, Etat.PROTEGEE } };
        for (int section = 0; section < order.length; section++)
        {
            boolean titled = false;
            for (final var entry : sync.entries())
            {
                if (!List.of(order[section]).contains(entry.etat()))
                {
                    continue;
                }
                if (!titled)
                {
                    titled = true;
                    Ui.label(graphics, hub.font(), titles[section], x, y);
                    y += 11;
                }
                y = diplomacyRow(graphics, mouseX, mouseY, x, y, width, sync, entry, mayAct);
            }
            if (titled)
            {
                y += 4;
            }
        }
        return y;
    }

    private int diplomacyRow(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct)
    {
        final Etat etat = entry.etat();
        final boolean war = etat.guerre();
        // The tutorial's rival (tutorial.Rivale): attacked for free, with no soldier if need be; it takes no surrender
        final boolean rivale = fr.kodistan.interregne.client.tutorial.ClientTutorial.estRivale(entry);
        final boolean detruite = rivale
          && fr.kodistan.interregne.client.tutorial.ClientTutorial.phaseRivale() == fr.kodistan.interregne.network.RivaleSyncPayload.DETRUITE;
        // A second line to pick the soldiers and attack
        final boolean attack = (etat == Etat.NEUTRE || etat == Etat.PROTEGEE) && !detruite;
        // An ally: the contingent kept for it (Aide de clan) gets that second line, the trade road a third one
        final boolean aid = etat == Etat.ALLIEE;
        final boolean below = attack && attackBelow(width - 13, sync, entry);
        final int rowH = 26 + (attack || aid ? Ui.BUTTON_H + 4 : 0) + (below || aid ? Ui.BUTTON_H + 4 : 0);
        Ui.card(graphics, x, y, width, rowH, false, false, false);
        graphics.fill(x + 1, y + 1, x + 4, y + rowH - 1, war ? Palette.RED : switch (etat)
        {
            case ALLIEE -> Palette.GREEN;
            case NEUTRE, PROTEGEE -> Palette.MUTED;
            default -> Palette.AMBER;
        });

        final int id = entry.id();
        final int mine = hub.colony.getID();
        final boolean armed = confirmBreak == id;
        String primary = null;
        int primaryAction = 0;
        String secondary = null;
        Ui.ButtonStyle primaryStyle = Ui.ButtonStyle.PRIMARY;
        switch (etat)
        {
            case ALLIEE ->
            {
                primary = armed ? "Confirmer la rupture" : "Rompre";
                primaryAction = DiplomacyActionPayload.BREAK;
                primaryStyle = Ui.ButtonStyle.DANGER;
            }
            case PROPOSEE -> primary = "Proposée";
            case RECUE ->
            {
                primary = "Accepter";
                primaryAction = DiplomacyActionPayload.ACCEPT;
                secondary = "Refuser";
            }
            case MARCHE, BATAILLE ->
            {
                if (!rivale || entry.attaquante())
                {
                    primary = armed ? "Confirmer" : "Se rendre";
                    primaryAction = DiplomacyActionPayload.SE_RENDRE;
                    primaryStyle = Ui.ButtonStyle.DANGER;
                }
            }
            case NEUTRE, PROTEGEE ->
            {
                if (!rivale)
                {
                    primary = "S'allier";
                    primaryAction = DiplomacyActionPayload.PROPOSE;
                }
            }
        }
        final int by = y + (26 - Ui.BUTTON_H) / 2;
        int bx = x + width - 4;
        int reserved = 0;
        if (primary != null)
        {
            final int pw = hub.font().width(primary) + 16;
            bx -= pw;
            reserved += pw;
            final int action = primaryAction;
            final boolean twoClicks = action == DiplomacyActionPayload.BREAK || action == DiplomacyActionPayload.SE_RENDRE;
            hub.seatButton(graphics, mouseX, mouseY, bx, by, pw, primary, primaryStyle, mayAct && etat != Etat.PROPOSEE, () -> {
                if (twoClicks && confirmBreak != id)
                {
                    confirmBreak = id;
                    confirmation.armer();
                    return;
                }
                if (twoClicks && confirmation.retient())
                {
                    return;
                }
                confirmBreak = -1;
                ClientDiplomacy.act(mine, action, id);
            });
            if (action == DiplomacyActionPayload.SE_RENDRE && Ui.inside(mouseX, mouseY, bx, by, pw, Ui.BUTTON_H))
            {
                hub.hint = rivale ? "Tu ne perds rien : tu pourras l'attaquer de nouveau."
                  : "Tu perds la guerre" + (entry.tributSiPerdu() > 0 ? " et " + fr.kodistan.interregne.economy.Wallet.couronnes(entry.tributSiPerdu(), null) : "") + ".";
            }
        }
        if (secondary != null)
        {
            final int bw = hub.font().width(secondary) + 16;
            bx -= bw + 4;
            reserved += bw + 4;
            hub.seatButton(graphics, mouseX, mouseY, bx, by, bw, secondary, Ui.ButtonStyle.SECONDARY, mayAct,
              () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.REFUSE, id));
        }

        final int textRoom = width - reserved - 18;
        graphics.drawString(hub.font(), Component.literal(Ui.fit(hub.font(), entry.name(), textRoom)).withStyle(ChatFormatting.BOLD), x + 9, y + 5, Palette.INK, false);
        final double dx = entry.x() - hub.colony.getCenter().getX();
        final double dz = entry.z() - hub.colony.getCenter().getZ();
        String detail = (rivale ? "Ville rivale" : entry.owner() + " · " + entry.citizens() + " hab.") + " · à " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocs";
        int detailColor = Palette.MUTED;
        if (war)
        {
            detailColor = Palette.RED;
            final int left = Math.max(0, entry.arrivee() - ClientDiplomacy.secondsSince(mine));
            final String clock = left / 60 + ":" + String.format("%02d", left % 60);
            if (etat == Etat.BATAILLE)
            {
                detail = entry.attaquante() ? "Tes troupes l'assaillent" : "Ses troupes t'assaillent";
            }
            else if (entry.arrivee() == fr.kodistan.interregne.network.DiplomacySyncPayload.ATTEND_LE_JOUEUR)
            {
                detail = entry.attaquante() ? "Tes troupes t'attendent devant elle" : "Ses troupes approchent";
            }
            else
            {
                detail = longest(textRoom, entry.attaquante() ? "Tes troupes arrivent dans " + clock : "Ses troupes arrivent dans " + clock, "Arrivée dans " + clock);
            }
        }
        else if (etat == Etat.PROTEGEE && !rivale)
        {
            detail = "Protégée encore " + waitText(Math.max(0, entry.bouclierSecondes() - ClientDiplomacy.secondsSince(mine)));
        }
        else if (rivale && attack && repoussee())
        {
            // What the player weighs before « Attaquer » at 0/0: who joins him anyway
            final int legion = fr.kodistan.interregne.tutorial.Rivale.RENFORTS_LEGION.size();
            final int archeres = fr.kodistan.interregne.tutorial.Rivale.RENFORTS_ARCHERES.size();
            detail = longest(textRoom, "Renforts offerts : " + legion + " légionnaires, " + archeres + " archères", "Renforts : +" + legion + " lég. · +" + archeres + " arc.",
              "+" + legion + " lég. · +" + archeres + " arc.");
            detailColor = Palette.GREEN;
        }
        graphics.drawString(hub.font(), Ui.fit(hub.font(), detail, textRoom), x + 9, y + 15, detailColor, false);
        if (attack)
        {
            attackLine(graphics, mouseX, mouseY, x + 9, y + 26, width - 13, sync, entry, mayAct, rivale);
        }
        else if (aid)
        {
            aidLine(graphics, mouseX, mouseY, x + 9, x + width - 4, y + 26, sync, entry, mayAct);
            roadLine(graphics, mouseX, mouseY, x + 9, x + width - 4, y + 26 + Ui.BUTTON_H + 4, sync, entry, mayAct);
        }
        return y + rowH + 2;
    }

    /** The rival's assault was repelled: the player's turn. */
    private static boolean repoussee()
    {
        return fr.kodistan.interregne.client.tutorial.ClientTutorial.phaseRivale() == fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE;
    }

    /** What the server lets this player spend for the town: its treasury, then the coins they carry ({@code TreasuryPayment}). */
    private static long money(final fr.kodistan.interregne.network.DiplomacySyncPayload sync)
    {
        final Long fake = fr.kodistan.interregne.client.dev.DevOverrides.purse;
        final var player = net.minecraft.client.Minecraft.getInstance().player;
        return sync.treasury() + (fake != null ? fake : player == null ? 0
          : fr.kodistan.interregne.economy.Wallet.value(new net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper(player.getInventory())));
    }

    /**
     * « Attaquer » with both prices inside: the Influence in the label, then the couronnes of the war road, grey with have/cost
     * in red when the treasury and the player's coins fall short.
     */
    private void warButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w, final String label,
      final Component price, final boolean afford, final boolean enabled, final Runnable press)
    {
        final int h = Ui.BUTTON_H;
        if (enabled)
        {
            hub.seatButton(graphics, mouseX, mouseY, x, y, w, "", Ui.ButtonStyle.DANGER, true, press);
        }
        else
        {
            Ui.plate(graphics, x, y, x + w, y + h, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final int textY = y + (h - 8) / 2;
        int cx = x + 8;
        graphics.drawString(hub.font(), label, cx, textY, enabled ? Palette.RED : Palette.MUTED, false);
        cx += hub.font().width(label) + 6;
        Ui.coinTight(graphics, cx, y + (h - ColonyHubScreen.PRICE_ICON) / 2, ColonyHubScreen.PRICE_ICON);
        graphics.drawString(hub.font(), price, cx + ColonyHubScreen.PRICE_ICON + 3, textY, !afford || enabled ? Palette.RED : Palette.MUTED, false);
    }

    /**
     * Aide de clan, on an ally's row: the contingent this colony keeps for it ({@code n/max}, or how many still stand
     * while it fights there), the reinforcements that ally keeps for us, and « Remplir » with the price inside while
     * the contingent is home and not full.
     */
    private void aidLine(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int right, final int y,
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct)
    {
        final int max = sync.aidMax();
        final boolean out = entry.engagedOut() >= 0;
        int buttonX = right;
        if (!out && entry.aidOut() < max)
        {
            final long cost = (long) (max - entry.aidOut()) * sync.aidPrice();
            buttonX = refillButton(graphics, mouseX, mouseY, right, y, right - left, cost, money(sync), mayAct, entry);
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
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct)
    {
        final int state = entry.roadState();
        final boolean tooFar = state == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE
                                 && entry.roadWhy() == fr.kodistan.interregne.routes.AllianceRoad.WHY_TOO_FAR;
        final boolean retry = state == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE && !tooFar;
        int buttonX = right;
        if (state == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_NONE || retry)
        {
            buttonX = traceButton(graphics, mouseX, mouseY, right, y, right - left, retry, sync.roadCost(), money(sync), mayAct, entry);
        }
        final String[] wordings;
        final int color;
        final String hint;
        switch (state)
        {
            case fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_READY ->
            {
                wordings = new String[] {"Route commerciale niveau " + entry.roadLevel(), "Route niveau " + entry.roadLevel(), "Route niv. " + entry.roadLevel(),
                                         "Niv. " + entry.roadLevel()};
                color = Palette.GREEN;
                hint = "Pour l'améliorer, pose un Poste commercial à côté d'elle et clique-le.";
            }
            case fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_STUDYING ->
            {
                wordings = new String[] {"Route : étude du tracé…", "Étude du tracé…", "Étude…"};
                color = Palette.AMBER_TEXT;
                hint = null;
            }
            case fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_BUILDING ->
            {
                wordings = new String[] {"Route en chantier", "Chantier"};
                color = Palette.AMBER_TEXT;
                hint = null;
            }
            case fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE ->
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
      final long cost, final long money, final boolean mayAct, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry)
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
      final long money, final boolean mayAct, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry)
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
                                    : "Payé avec le Trésor d'abord, puis les couronnes sur toi. Les soldats apparaissent chez " + entry.name() + " au premier assaut qu'elle subit.";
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

    /**
     * « 5 h 12 min », « 12 min », « 45 s ».
     */
    private static String waitText(final int seconds)
    {
        final int hours = seconds / 3600;
        final int minutes = seconds % 3600 / 60;
        if (hours > 0)
        {
            return minutes > 0 ? hours + " h " + minutes + " min" : hours + " h";
        }
        return minutes > 0 ? minutes + " min" : seconds + " s";
    }

    private static final int STEP = 14;
    private static final String[][] TROOPS = { { "Légionnaires", "Lég." }, { "Archères", "Arc." } };

    /** The width of the soldiers' picker: only the kinds the garrison has at home, both when it has none. */
    private int pickerWidth(final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final int naming)
    {
        int out = -8;
        for (int kind = 0; kind < 2; kind++)
        {
            out += picked(sync, kind) ? hub.font().width(TROOPS[kind][naming]) + 3 + 2 * STEP + hub.font().width("00/00") + 4 + 8 : 0;
        }
        return out;
    }

    private static boolean picked(final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final int kind)
    {
        return (kind == 0 ? sync.legionAvailable() : sync.archersAvailable()) > 0 || sync.legionAvailable() + sync.archersAvailable() == 0;
    }

    private static String attackLabel(final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean armed)
    {
        return (armed ? "Confirmer" : "⚔ Attaquer") + (entry.prixInfluence() > 0 ? " · " + entry.prixInfluence() + " ★" : "");
    }

    /** The couronnes of the road an attack lays, have/cost when they are short; null without one. */
    @org.jetbrains.annotations.Nullable
    private static Component roadPrice(final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry)
    {
        final long cost = entry.prixRoute();
        return cost <= 0 ? null : Component.literal(money(sync) >= cost ? fr.kodistan.interregne.economy.Wallet.format(cost)
          : fr.kodistan.interregne.economy.Wallet.format(money(sync)) + "/" + fr.kodistan.interregne.economy.Wallet.format(cost)).withStyle(ChatFormatting.BOLD);
    }

    /** One width for « Attaquer » and « Confirmer »: the button does not move under the cursor. */
    private int attackWidth(final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry)
    {
        final Component road = roadPrice(sync, entry);
        return Math.max(hub.font().width(attackLabel(entry, false)), hub.font().width(attackLabel(entry, true))) + 16
                 + (road == null ? 0 : ColonyHubScreen.PRICE_ICON + 9 + hub.font().width(road));
    }

    /** The soldiers' full names do not fit beside « Attaquer »: the button goes under them. */
    private boolean attackBelow(final int width, final fr.kodistan.interregne.network.DiplomacySyncPayload sync,
      final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry)
    {
        return pickerWidth(sync, 0) > width - attackWidth(sync, entry) - 8;
    }

    /**
     * Soldiers to send ({@code -}/{@code +} per kind, at most what the garrison has at home) and the button that attacks
     * with them, its whole price inside. Names shrink to abbreviations only when even a line of their own is too narrow.
     */
    private void attackLine(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct,
      final boolean rivale)
    {
        final int id = entry.id();
        final int[] max = { sync.legionAvailable(), sync.archersAvailable() };
        final int[] pick = chosen.computeIfAbsent(id, k -> max.clone());
        pick[0] = Math.min(pick[0], max[0]);
        pick[1] = Math.min(pick[1], max[1]);
        final int step = STEP;
        final int countW = hub.font().width("00/00") + 4;
        final boolean below = attackBelow(width, sync, entry);
        final int naming = pickerWidth(sync, 0) <= width ? 0 : 1;
        final int ty = y + (Ui.BUTTON_H - 8) / 2;
        int cx = x;
        for (int kind = 0; kind < 2; kind++)
        {
            final int k = kind;
            if (!picked(sync, k))
            {
                continue;
            }
            final String name = TROOPS[k][naming];
            graphics.drawString(hub.font(), name, cx, ty, Palette.INK, false);
            cx += hub.font().width(name) + 3;
            hub.seatButton(graphics, mouseX, mouseY, cx, y, step, "-", Ui.ButtonStyle.SECONDARY, mayAct && pick[k] > 0, () -> pick[k]--);
            cx += step;
            final String count = pick[k] + "/" + max[k];
            graphics.drawString(hub.font(), count, cx + (countW - hub.font().width(count)) / 2, ty, max[k] == 0 ? Palette.MUTED : Palette.INK, false);
            cx += countW;
            hub.seatButton(graphics, mouseX, mouseY, cx, y, step, "+", Ui.ButtonStyle.SECONDARY, mayAct && pick[k] < max[k], () -> pick[k]++);
            cx += step + 8;
        }

        final int mine = hub.colony.getID();
        // The HUD's live value for the player's own colony, the sync's for another one; the server checks again.
        final boolean own = fr.kodistan.interregne.client.hud.InterregneHud.influenceColony() == mine;
        final long influence = own ? fr.kodistan.interregne.client.hud.InterregneHud.influence() : sync.influence();
        final boolean afford = money(sync) >= entry.prixRoute();
        final int shield = rivale || entry.etat() != Etat.PROTEGEE ? 0 : Math.max(0, entry.bouclierSecondes() - ClientDiplomacy.secondsSince(mine));
        final String lack = !mayAct ? "Réservé aux membres de la ville."
          : rivale && !repoussee() ? "Repousse d'abord son assaut."
          : shield > 0 ? "Protégée encore " + waitText(shield) + "."
          : !rivale && max[0] + max[1] == 0 ? "Aucun garde : achète-en à l'Académie de combat ou à l'Archerie."
          : !rivale && pick[0] + pick[1] == 0 ? "Choisis au moins un soldat."
          : influence < entry.prixInfluence() ? "Il manque " + (entry.prixInfluence() - influence) + " Influence à la ville."
          : !afford ? "Il manque " + fr.kodistan.interregne.economy.Wallet.couronnes(entry.prixRoute() - money(sync), null) + " (Trésor et couronnes sur toi)."
          : null;
        final int bw = attackWidth(sync, entry);
        final int bx = x + width - bw;
        final int by = below ? y + Ui.BUTTON_H + 4 : y;
        final boolean armed = confirmWar == id;
        final String label = attackLabel(entry, armed);
        final Runnable press = () -> {
            if (confirmWar != id)
            {
                confirmWar = id;
                confirmation.armer();
                return;
            }
            if (confirmation.retient())
            {
                return;
            }
            confirmWar = -1;
            ClientDiplomacy.attaquer(mine, entry, pick[0], pick[1]);
            chosen.remove(id);
        };
        final Component road = roadPrice(sync, entry);
        if (road == null)
        {
            hub.seatButton(graphics, mouseX, mouseY, bx, by, bw, label, Ui.ButtonStyle.DANGER, lack == null, press);
        }
        else
        {
            warButton(graphics, mouseX, mouseY, bx, by, bw, label, road, afford, lack == null, press);
        }
        if (Ui.inside(mouseX, mouseY, bx, by, bw, Ui.BUTTON_H))
        {
            hub.hint = lack != null ? lack
              : entry.tributSiPerdu() > 0 ? "Si tu perds : -" + fr.kodistan.interregne.economy.Wallet.couronnes(entry.tributSiPerdu(), null) + "." : hub.hint;
        }
        if (rivale)
        {
            fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.DIPLO_WAR, bx, by, bw, Ui.BUTTON_H, hub.viewTop, hub.viewBottom);
            fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.DIPLO_ASSAULT, bx, by, bw, Ui.BUTTON_H, hub.viewTop,
              hub.viewBottom);
        }
    }
}
