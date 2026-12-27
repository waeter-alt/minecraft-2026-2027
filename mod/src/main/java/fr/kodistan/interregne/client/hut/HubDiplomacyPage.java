package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.DiplomacyActionPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Diplomatie : les autres colonies du serveur et le lien avec chacune (proposer, accepter, refuser, rompre une alliance).
 * Une page du hub de colonie ({@link ColonyHubScreen}) : elle dessine dans le cadre du hub et lui emprunte son état.
 */
final class HubDiplomacyPage
{
    private final ColonyHubScreen hub;
    /**
     * Whether the colonies list was asked from the server, and the ally whose « Rompre » (or the enemy whose
     * « Abandonner ») was clicked once (a second click confirms).
     */
    boolean asked;
    private int confirmBreak = -1;
    /** The colony whose « Guerre » was clicked once (a second click declares it). */
    private int confirmWar = -1;
    /** The war just declared and when: « Abandonner » takes the place of « Confirmer », under a cursor that did not move. */
    private int declaree = -1;
    private long declareeA;
    private static final long REPIT_MS = 2000;
    /** The assault just launched and when: « Rappeler les troupes » takes the place of « Lancer l'assaut », the same way. */
    private int lance = -1;
    private long lanceA;
    /** The attacker whose « Capituler » was clicked once (a second click pays the tribute). */
    private int confirmCapitulate = -1;
    /** The attacker whose « Exiger la reddition » was clicked once (a second click ends the war). */
    private int confirmDemand = -1;

    /** « Confirmer » comes up under the click that asked for it. */
    private final fr.kodistan.interregne.client.ui.Repit confirmation = new fr.kodistan.interregne.client.ui.Repit();

    private static final int A_NONE = 0;
    private static final int A_ALLIED = 1;
    private static final int A_SENT = 2;
    private static final int A_RECEIVED = 3;
    private static final int A_WAR_OUT_NOTICE = 4;
    private static final int A_WAR_OUT = 5;
    private static final int A_WAR_IN_NOTICE = 6;
    private static final int A_WAR_IN = 7;
    /** Soldiers chosen for the next assault, by target colony: {legionnaires, archers}. */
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
        // Same rule as Alliances.mayAct: the war is paid with the colony's Influence, so any member may declare it.
        final boolean mayDeclare = fr.kodistan.interregne.politics.Membership.isMember(hub.colony, hub.minecraft().player);
        int allies = 0;
        int received = 0;
        for (final var entry : sync.entries())
        {
            allies += entry.status() == fr.kodistan.interregne.politics.Alliances.ALLIED ? 1 : 0;
            received += entry.status() == fr.kodistan.interregne.politics.Alliances.RECEIVED ? 1 : 0;
        }
        int wars = 0;
        for (final var entry : sync.entries())
        {
            wars += entry.status() >= A_WAR_OUT_NOTICE ? 1 : 0;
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
        final int[][] order = { { A_RECEIVED }, { A_ALLIED }, { A_SENT }, { A_WAR_IN_NOTICE, A_WAR_IN, A_WAR_OUT_NOTICE, A_WAR_OUT }, { A_NONE } };
        for (int section = 0; section < order.length; section++)
        {
            boolean titled = false;
            for (final var entry : sync.entries())
            {
                boolean inSection = false;
                for (final int status : order[section])
                {
                    inSection |= entry.status() == status;
                }
                if (!inSection)
                {
                    continue;
                }
                if (!titled)
                {
                    titled = true;
                    Ui.label(graphics, hub.font(), titles[section], x, y);
                    y += 11;
                }
                y = diplomacyRow(graphics, mouseX, mouseY, x, y, width, sync, entry, mayAct, mayDeclare);
            }
            if (titled)
            {
                y += 4;
            }
        }
        return y;
    }

    private int diplomacyRow(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct,
      final boolean mayDeclare)
    {
        final int status = entry.status();
        final boolean war = status >= A_WAR_OUT_NOTICE;
        final boolean campaign = entry.campaign() != fr.kodistan.interregne.network.DiplomacySyncPayload.CAMPAIGN_NONE;
        // An open war of ours with no troops out: a second line to pick the soldiers and launch the assault.
        final boolean launcher = status == A_WAR_OUT && !campaign;
        // Troops of ours out: the recall button gets that second line, so the march news stays readable.
        final boolean recall = (status == A_WAR_OUT || status == A_WAR_OUT_NOTICE) && campaign;
        // At war against us (notice or open): the tribute that ends it gets that second line.
        // The tutorial's rival takes no tribute and never surrenders: its assault is to repel.
        final boolean surrender = (status == A_WAR_IN_NOTICE || status == A_WAR_IN) && !fr.kodistan.interregne.client.tutorial.ClientTutorial.estRivale(entry);
        // An ally: the contingent kept for it (Aide de clan) gets that second line, the trade road a third one.
        final boolean aid = status == A_ALLIED;
        // « Exiger la reddition » shares the line of « Capituler » when both fit, else it gets a line of its own
        final int surrenderRoom = width - 13;
        final int capitulateW = surrender ? capitulateWidth(sync, surrenderRoom, true) : 0;
        final boolean demandStacked = surrender && capitulateW + 4 + hub.font().width(DEMAND_SHORT) + 16 > surrenderRoom;
        // A war that also pays for its road carries two prices: its button gets a line of its own
        final boolean needsRoad = entry.roadState() == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_NONE
                                    || entry.roadState() == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_IMPOSSIBLE;
        final long warRoad = status == A_NONE && needsRoad && !fr.kodistan.interregne.client.tutorial.ClientTutorial.estRivale(entry) ? sync.warRoadCost() : 0L;
        final boolean launchBelow = launcher && launchBelow(width - 13, sync);
        final int rowH = (warRoad > 0 || launchBelow ? Ui.BUTTON_H + 4 : 0) + (launcher || recall || surrender || aid ? 26 + Ui.BUTTON_H + 4 : 26) + (demandStacked || aid ? Ui.BUTTON_H + 4 : 0);
        Ui.card(graphics, x, y, width, rowH, false, false, false);
        graphics.fill(x + 1, y + 1, x + 4, y + rowH - 1, war ? Palette.RED : switch (status)
        {
            case A_ALLIED -> Palette.GREEN;
            case A_NONE -> Palette.MUTED;
            default -> Palette.AMBER;
        });

        final int id = entry.id();
        final int mine = hub.colony.getID();
        // The tutorial's rival (tutorial.Rivale): its war is free and without notice, its assault launches with no soldier
        final boolean rivale = fr.kodistan.interregne.client.tutorial.ClientTutorial.estRivale(entry);
        String primary = null;
        int primaryAction = 0;
        String secondary = null;
        int secondaryAction = 0;
        Ui.ButtonStyle primaryStyle = Ui.ButtonStyle.PRIMARY;
        Ui.ButtonStyle secondaryStyle = Ui.ButtonStyle.SECONDARY;
        boolean secondaryEnabled = mayAct;
        String secondaryLack = null;
        switch (status)
        {
            case A_ALLIED ->
            {
                primary = confirmBreak == id ? "Confirmer la rupture" : "Rompre";
                primaryAction = DiplomacyActionPayload.BREAK;
                primaryStyle = Ui.ButtonStyle.DANGER;
            }
            case A_SENT ->
            {
                primary = "Annuler";
                primaryAction = DiplomacyActionPayload.WITHDRAW;
                primaryStyle = Ui.ButtonStyle.SECONDARY;
            }
            case A_RECEIVED ->
            {
                primary = "Accepter";
                primaryAction = DiplomacyActionPayload.ACCEPT;
                secondary = "Refuser";
                secondaryAction = DiplomacyActionPayload.WITHDRAW;
            }
            case A_WAR_OUT_NOTICE, A_WAR_OUT ->
            {
                if (rivale)
                {
                    // Giving up the tutorial's war would only bring « Déclare la guerre » back
                    break;
                }
                primary = confirmBreak == id ? "Confirmer l'abandon" : "Abandonner";
                primaryAction = DiplomacyActionPayload.MAKE_PEACE;
                primaryStyle = Ui.ButtonStyle.DANGER;
            }
            case A_NONE ->
            {
                if (rivale && fr.kodistan.interregne.client.tutorial.ClientTutorial.phaseRivale() == fr.kodistan.interregne.network.RivaleSyncPayload.DETRUITE)
                {
                    break;
                }
                if (rivale)
                {
                    secondary = confirmWar == id ? "Confirmer" : "Guerre";
                    secondaryAction = DiplomacyActionPayload.DECLARE_WAR;
                    secondaryStyle = Ui.ButtonStyle.DANGER;
                    final int phase = fr.kodistan.interregne.client.tutorial.ClientTutorial.phaseRivale();
                    final boolean repoussee = phase == fr.kodistan.interregne.network.RivaleSyncPayload.VENGEANCE;
                    secondaryEnabled = mayDeclare && repoussee;
                    secondaryLack = repoussee ? null : "Repousse d'abord son assaut.";
                    break;
                }
                primary = "Proposer";
                primaryAction = DiplomacyActionPayload.PROPOSE;
                secondary = confirmWar == id ? "Confirmer · " + sync.warCost() + " ★" : "Guerre · " + sync.warCost() + " ★";
                secondaryAction = DiplomacyActionPayload.DECLARE_WAR;
                secondaryStyle = Ui.ButtonStyle.DANGER;
                // The HUD's live value for the player's own colony, the sync's for another one; the server checks again.
                final boolean own = fr.kodistan.interregne.client.hud.InterregneHud.influenceColony() == hub.colony.getID();
                final long influence = own ? fr.kodistan.interregne.client.hud.InterregneHud.influence() : sync.influence();
                secondaryEnabled = mayDeclare && influence >= sync.warCost() && money(sync) >= warRoad;
                if (mayDeclare && influence < sync.warCost())
                {
                    secondaryLack = "Il manque " + (sync.warCost() - influence) + " Influence à la ville.";
                }
            }
            default ->
            {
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
            final boolean twoClicks = status == A_ALLIED || status == A_WAR_OUT || status == A_WAR_OUT_NOTICE;
            final int action = primaryAction;
            final boolean over = Ui.inside(mouseX, mouseY, bx, by, pw, Ui.BUTTON_H);
            if (declaree == id && (!over || net.minecraft.Util.getMillis() - declareeA > REPIT_MS))
            {
                declaree = -1;
            }
            final boolean repit = declaree == id;
            hub.seatButton(graphics, mouseX, mouseY, bx, by, pw, primary, primaryStyle, mayAct && !repit, () -> {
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
            if (action == DiplomacyActionPayload.MAKE_PEACE && over && !repit)
            {
                hub.hint = "Si tu abandonnes, tu perds la guerre : l'adversaire gagne l'Influence de la victoire et un bouclier.";
            }
        }
        if (secondary != null)
        {
            final Component roadPrice = warRoad <= 0 ? null : Component.literal(money(sync) >= warRoad ? fr.kodistan.interregne.economy.Wallet.format(warRoad)
              : fr.kodistan.interregne.economy.Wallet.format(money(sync)) + "/" + fr.kodistan.interregne.economy.Wallet.format(warRoad)).withStyle(ChatFormatting.BOLD);
            final int bw = hub.font().width(secondary) + 16 + (roadPrice == null ? 0 : ColonyHubScreen.PRICE_ICON + 9 + hub.font().width(roadPrice));
            if (roadPrice == null)
            {
                bx -= bw + 4;
                reserved += bw + 4;
            }
            final int action = secondaryAction;
            final boolean declaring = action == DiplomacyActionPayload.DECLARE_WAR;
            final int sx = roadPrice == null ? bx : x + width - 4 - bw;
            final int sy = roadPrice == null ? by : y + 26;
            final Runnable press = () -> {
                if (declaring && confirmWar != id)
                {
                    confirmWar = id;
                    confirmation.armer();
                    return;
                }
                if (declaring && confirmation.retient())
                {
                    return;
                }
                confirmWar = -1;
                if (declaring)
                {
                    declaree = id;
                    declareeA = net.minecraft.Util.getMillis();
                }
                ClientDiplomacy.act(mine, action, id);
            };
            if (roadPrice == null)
            {
                hub.seatButton(graphics, mouseX, mouseY, sx, sy, bw, secondary, secondaryStyle, secondaryEnabled, press);
            }
            else
            {
                warButton(graphics, mouseX, mouseY, sx, sy, bw, secondary, roadPrice, money(sync) >= warRoad, secondaryEnabled, press);
            }
            if (secondaryLack != null && mouseX >= sx && mouseX < sx + bw && mouseY >= sy && mouseY < sy + Ui.BUTTON_H)
            {
                hub.hint = secondaryLack;
            }
            if (rivale && declaring)
            {
                fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.DIPLO_WAR, bx, by, bw, Ui.BUTTON_H, hub.viewTop,
                  hub.viewBottom);
            }
        }

        final int textRoom = width - reserved - 18;
        graphics.drawString(hub.font(), Component.literal(Ui.fit(hub.font(), entry.name(), textRoom)).withStyle(ChatFormatting.BOLD), x + 9, y + 5, Palette.INK, false);
        final double dx = entry.x() - hub.colony.getCenter().getX();
        final double dz = entry.z() - hub.colony.getCenter().getZ();
        String detail = (rivale ? "Ville rivale" : entry.owner() + " · " + entry.citizens() + " hab.") + " · à " + Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocs";
        int detailColor = Palette.MUTED;
        if (war)
        {
            final boolean attacker = status == A_WAR_OUT_NOTICE || status == A_WAR_OUT;
            final int left = Math.max(0, entry.noticeSeconds() - ClientDiplomacy.secondsSince(mine));
            final boolean notice = (status == A_WAR_OUT_NOTICE || status == A_WAR_IN_NOTICE) && left > 0;
            detail = notice ? (attacker ? "Guerre déclarée · ouverte dans " : "Te déclare la guerre · ouverte dans ") + left / 60 + ":" + String.format("%02d", left % 60)
                            : "Guerre ouverte";
            if (entry.campaign() == fr.kodistan.interregne.network.DiplomacySyncPayload.CAMPAIGN_MARCHING)
            {
                detail = attacker ? (rivale ? "Tes troupes t'attendent devant elle" : "Tes troupes marchent sur elle") : "Ses troupes marchent sur toi";
            }
            else if (entry.campaign() == fr.kodistan.interregne.network.DiplomacySyncPayload.CAMPAIGN_ASSAULTING)
            {
                detail = attacker ? "Tes troupes l'assaillent" : "Ses troupes t'assaillent";
            }
            else if (attacker && entry.roadState() != fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_READY)
            {
                // Road news replaces the longer sentence: both together get cut at GUI scale 4.
                final String road = entry.roadState() == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_BUILDING
                                      || entry.roadState() == fr.kodistan.interregne.network.DiplomacySyncPayload.ROAD_STUDYING ? "route en chantier" : "sans route";
                detail = notice ? "Ouverte dans " + left / 60 + ":" + String.format("%02d", left % 60) + " · " + road
                                : "Ouverte · " + road;
            }
            detailColor = Palette.RED;
            if (rivale && launcher)
            {
                // What the player weighs before « Lancer l'assaut » at 0/0: who joins him anyway
                final int legion = fr.kodistan.interregne.tutorial.Rivale.RENFORTS_LEGION.size();
                final int archeres = fr.kodistan.interregne.tutorial.Rivale.RENFORTS_ARCHERES.size();
                detail = longest(textRoom, "Renforts offerts : " + legion + " légionnaires, " + archeres + " archères", "Renforts : +" + legion + " lég. · +" + archeres + " arc.",
                  "+" + legion + " lég. · +" + archeres + " arc.");
                detailColor = Palette.GREEN;
            }
        }
        graphics.drawString(hub.font(), Ui.fit(hub.font(), detail, textRoom), x + 9, y + 15, detailColor, false);
        if (launcher)
        {
            assaultLine(graphics, mouseX, mouseY, x + 9, y + 26, width - 13, sync, entry, mayAct, rivale);
        }
        else if (recall)
        {
            final String label = "Rappeler les troupes";
            final int rw = hub.font().width(label) + 16;
            if (lance == id && (!Ui.inside(mouseX, mouseY, x + width - 4 - rw, y + 26, rw, Ui.BUTTON_H) || net.minecraft.Util.getMillis() - lanceA > REPIT_MS))
            {
                lance = -1;
            }
            hub.seatButton(graphics, mouseX, mouseY, x + width - 4 - rw, y + 26, rw, label, Ui.ButtonStyle.SECONDARY, mayAct && lance != id,
              () -> ClientDiplomacy.act(mine, DiplomacyActionPayload.RECALL_TROOPS, id));
        }
        else if (surrender)
        {
            final int capitulateX = surrenderButton(graphics, mouseX, mouseY, x + width - 4, y + 26, surrenderRoom, sync, id, mayAct);
            if (demandStacked)
            {
                demandButton(graphics, mouseX, mouseY, x + width - 4, y + 26 + Ui.BUTTON_H + 4, surrenderRoom, entry, mayAct);
            }
            else
            {
                demandButton(graphics, mouseX, mouseY, capitulateX - 4, y + 26, capitulateX - 4 - (x + 9), entry, mayAct);
            }
        }
        else if (aid)
        {
            aidLine(graphics, mouseX, mouseY, x + 9, x + width - 4, y + 26, sync, entry, mayAct);
            roadLine(graphics, mouseX, mouseY, x + 9, x + width - 4, y + 26 + Ui.BUTTON_H + 4, sync, entry, mayAct);
        }
        return y + rowH + 2;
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
     * « Guerre » with both prices inside: the Influence in the label, then the couronnes of the war road, grey with have/cost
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

    /**
     * « Capituler » with the tribute inside, right-aligned and ending at {@code right}: green when the regional treasury
     * pays it, grey with have/cost in red when not. One click arms it, a second one pays.
     */
    private int surrenderButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int right, final int y, final int room,
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final int id, final boolean mayAct)
    {
        final long tribute = sync.tribute();
        final long money = sync.treasury();
        final boolean payable = mayAct && money >= tribute;
        final boolean armed = confirmCapitulate == id;
        final Component price = Component.literal(money >= tribute ? fr.kodistan.interregne.economy.Wallet.format(tribute)
                                                                   : fr.kodistan.interregne.economy.Wallet.format(money) + "/" + fr.kodistan.interregne.economy.Wallet.format(tribute))
                                  .withStyle(ChatFormatting.BOLD);
        final int priceW = ColonyHubScreen.PRICE_ICON + 3 + hub.font().width(price);
        String verb = armed ? "Confirmer le tribut" : "Capituler";
        if (hub.font().width(Component.literal(verb).withStyle(ChatFormatting.BOLD)) + 10 + priceW + 16 > room)
        {
            verb = armed ? "Confirmer" : "Capituler";
        }
        final Component verbText = Component.literal(verb).withStyle(ChatFormatting.BOLD);
        final int w = Math.min(room, hub.font().width(verbText) + 10 + priceW + 16);
        final int x = right - w;
        final int h = Ui.BUTTON_H;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, w, h);
        Ui.plate(graphics, x, y, x + w, y + h, payable ? (over ? Palette.GREEN_HOVER : Palette.GREEN) : Palette.PAPER_DARK, Palette.EDGE,
          payable ? Palette.GREEN_LIGHT : Palette.PAPER_DARK);
        final int textY = y + (h - 8) / 2;
        int cx = x + (w - (hub.font().width(verbText) + 10 + priceW)) / 2;
        graphics.drawString(hub.font(), verbText, cx, textY, payable ? Palette.GREEN_TEXT : Palette.MUTED, false);
        cx += hub.font().width(verbText) + 10;
        Ui.coinTight(graphics, cx, y + (h - ColonyHubScreen.PRICE_ICON) / 2, ColonyHubScreen.PRICE_ICON);
        graphics.drawString(hub.font(), price, cx + ColonyHubScreen.PRICE_ICON + 3, textY, money >= tribute ? (payable ? Palette.GREEN_TEXT : Palette.INK) : Palette.RED, false);
        if (payable)
        {
            final int mine = hub.colony.getID();
            hub.addHit(x, y, w, h, () -> {
                if (confirmCapitulate != id)
                {
                    confirmCapitulate = id;
                    confirmation.armer();
                    return;
                }
                if (confirmation.retient())
                {
                    return;
                }
                confirmCapitulate = -1;
                ClientDiplomacy.act(mine, DiplomacyActionPayload.CAPITULATE, id);
            });
        }
        if (over)
        {
            hub.hint = money < tribute ? "Il manque " + fr.kodistan.interregne.economy.Wallet.format(tribute - money) + " Couronnes au Trésor."
                                       : "La guerre s'arrête : tu verses le tribut à l'assaillant et gagnes un bouclier.";
        }
        return x;
    }

    private static final String DEMAND_FULL = "Exiger la reddition";
    private static final String DEMAND_SHORT = "Reddition";

    /**
     * Width of the « Capituler » button as {@link #surrenderButton} lays it out, to know whether another button fits beside it.
     */
    private int capitulateWidth(final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final int room, final boolean armed)
    {
        final long tribute = sync.tribute();
        final long money = sync.treasury();
        final Component price = Component.literal(money >= tribute ? fr.kodistan.interregne.economy.Wallet.format(tribute)
                                                                   : fr.kodistan.interregne.economy.Wallet.format(money) + "/" + fr.kodistan.interregne.economy.Wallet.format(tribute))
                                  .withStyle(ChatFormatting.BOLD);
        final int priceW = ColonyHubScreen.PRICE_ICON + 3 + hub.font().width(price);
        String verb = armed ? "Confirmer le tribut" : "Capituler";
        if (hub.font().width(Component.literal(verb).withStyle(ChatFormatting.BOLD)) + 10 + priceW + 16 > room)
        {
            verb = armed ? "Confirmer" : "Capituler";
        }
        return Math.min(room, hub.font().width(Component.literal(verb).withStyle(ChatFormatting.BOLD)) + 10 + priceW + 16);
    }

    /**
     * « Exiger la reddition », right-aligned and ending at {@code right}: the defender may end the war once it repelled an
     * assault or the attacker stayed idle long enough. Grey otherwise, the hover saying what is missing and the time left.
     * One click arms it, a second one demands. The shorter wording is used when the full one does not fit {@code room}.
     */
    private void demandButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int right, final int y, final int room,
      final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct)
    {
        final int id = entry.id();
        final boolean armed = confirmDemand == id;
        final int mine = hub.colony.getID();
        final int wait = entry.surrenderSeconds() > 0 ? Math.max(0, entry.surrenderSeconds() - ClientDiplomacy.secondsSince(mine)) : entry.surrenderSeconds();
        final boolean ready = wait == 0;
        final boolean enabled = mayAct && ready;
        String label = armed ? "Confirmer" : DEMAND_FULL;
        if (hub.font().width(label) + 16 > room)
        {
            label = armed ? "Confirmer" : DEMAND_SHORT;
        }
        final int w = Math.min(room, hub.font().width(label) + 16);
        final int x = right - w;
        hub.seatButton(graphics, mouseX, mouseY, x, y, w, label, armed ? Ui.ButtonStyle.DANGER : Ui.ButtonStyle.PRIMARY, enabled, () -> {
            if (confirmDemand != id)
            {
                confirmDemand = id;
                confirmation.armer();
                return;
            }
            if (confirmation.retient())
            {
                return;
            }
            confirmDemand = -1;
            ClientDiplomacy.act(mine, DiplomacyActionPayload.DEMAND_SURRENDER, id);
        });
        if (Ui.inside(mouseX, mouseY, x, y, w, Ui.BUTTON_H))
        {
            hub.hint = ready ? "La guerre s'arrête : " + entry.name() + " te verse un tribut, tu gagnes l'Influence de la victoire, elle reçoit le bouclier."
                 : wait > 0 ? "Pas encore : " + entry.name() + " doit rester sans attaquer encore " + waitText(wait) + "."
                 : "Pas pour l'instant : la guerre n'est pas encore ouverte, ou les troupes de " + entry.name() + " sont en campagne.";
        }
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

    private static final String LAUNCH = "⚔ Lancer l'assaut";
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

    /** The full names do not fit beside « Lancer l'assaut », but do on a line of their own: the button goes under them. */
    private boolean launchBelow(final int width, final fr.kodistan.interregne.network.DiplomacySyncPayload sync)
    {
        final int full = pickerWidth(sync, 0);
        return full > width - hub.font().width(LAUNCH) - 16 - 8 && full <= width;
    }

    /**
     * Soldiers to send ({@code -}/{@code +} per kind, at most what the garrison has at home) and the button that sends
     * them. Names shrink to abbreviations only when even a line of their own is too narrow.
     */
    private void assaultLine(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width,
      final fr.kodistan.interregne.network.DiplomacySyncPayload sync, final fr.kodistan.interregne.network.DiplomacySyncPayload.Entry entry, final boolean mayAct,
      final boolean rivale)
    {
        final int id = entry.id();
        final int[] max = { sync.legionAvailable(), sync.archersAvailable() };
        final int[] pick = chosen.computeIfAbsent(id, k -> max.clone());
        pick[0] = Math.min(pick[0], max[0]);
        pick[1] = Math.min(pick[1], max[1]);
        final int lw = hub.font().width(LAUNCH) + 16;
        final int step = STEP;
        final int countW = hub.font().width("00/00") + 4;
        final boolean below = launchBelow(width, sync);
        final int naming = below || pickerWidth(sync, 0) <= width - lw - 8 ? 0 : 1;
        final int by = below ? y + Ui.BUTTON_H + 4 : y;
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
        // Another colony has this one reserved for its assaults: the button stays grey and the hover says until when
        final int lockLeft = entry.lockSeconds() > 0 ? Math.max(0, entry.lockSeconds() - ClientDiplomacy.secondsSince(mine)) : 0;
        final boolean locked = !entry.lockHolder().isEmpty() && lockLeft > 0;
        hub.seatButton(graphics, mouseX, mouseY, x + width - lw - 4, by, lw, LAUNCH, Ui.ButtonStyle.DANGER, mayAct && (pick[0] + pick[1] > 0 || rivale) && !locked, () -> {
            ClientDiplomacy.act(mine, DiplomacyActionPayload.LAUNCH_ASSAULT, id, DiplomacyActionPayload.troops(pick[0], pick[1]));
            chosen.remove(id);
            lance = id;
            lanceA = net.minecraft.Util.getMillis();
        });
        if (rivale)
        {
            fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.DIPLO_ASSAULT, x + width - lw - 4, by, lw, Ui.BUTTON_H,
              hub.viewTop, hub.viewBottom);
        }
        if (locked && Ui.inside(mouseX, mouseY, x + width - lw - 4, by, lw, Ui.BUTTON_H))
        {
            hub.hint = entry.name() + " est aux prises avec " + entry.lockHolder() + " : encore " + Math.max(1, (lockLeft + 59) / 60) + " min avant de pouvoir l'attaquer.";
        }
        else if (!rivale && max[0] == 0 && max[1] == 0 && Ui.inside(mouseX, mouseY, x + width - lw - 4, by, lw, Ui.BUTTON_H))
        {
            hub.hint = "Aucun garde : achète-en à l'Académie de combat ou à l'Archerie.";
        }
    }
}
