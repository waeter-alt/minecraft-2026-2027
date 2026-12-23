package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.region.Crate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.GameType;

import java.util.List;

/**
 * « Tests »: what an operator does to try the game as a player would: his game mode, a jump to any place, time
 * skipped, gifts to a town, its building sites finished, its tutorial replayed, and a dummy to hit.
 */
final class AdminTestsPage extends AdminPage
{
    /** The order of {@link AdminAction#MODE}'s n. */
    private static final List<String> MODES = List.of("Survie", "Créatif", "Aventure", "Spectateur");
    private static final GameType[] TYPES = {GameType.SURVIVAL, GameType.CREATIVE, GameType.ADVENTURE, GameType.SPECTATOR};

    private static final List<String> SPEEDS = List.of("×1", "×2", "×5", "×10");
    private static final int[] SPEED_N = {1, 2, 5, 10};

    private Crate crate = Crate.BOIS;

    /** The speed shown: the closest of {@link #SPEEDS} to the tick rate the server sent. */
    private static int speedIndex(final Minecraft mc)
    {
        final float rate = mc.level == null ? 20F : mc.level.tickRateManager().tickrate();
        int best = 0;
        for (int i = 1; i < SPEED_N.length; i++)
        {
            if (Math.abs(SPEED_N[i] * 20F - rate) < Math.abs(SPEED_N[best] * 20F - rate))
            {
                best = i;
            }
        }
        return best;
    }

    AdminTestsPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    void request()
    {
        ClientAdmin.request(AdminRequestPayload.VILLES, "", 0, (byte) 0);
        ClientAdmin.request(AdminRequestPayload.DONJONS, "", 0, (byte) 0);
        requestSites();
    }

    private void requestSites()
    {
        if (ClientAdmin.ville >= 0)
        {
            ClientAdmin.request(AdminRequestPayload.TESTS, String.valueOf(ClientAdmin.ville), 0, (byte) 0);
        }
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminOpenPayload header = ClientAdmin.header;

        // Game mode
        y = s.section(g, x, y, width, "Mode de jeu");
        final Minecraft mc = Minecraft.getInstance();
        int current = 0;
        if (mc.gameMode != null)
        {
            for (int i = 0; i < TYPES.length; i++)
            {
                if (TYPES[i] == mc.gameMode.getPlayerMode())
                {
                    current = i;
                }
            }
        }
        s.segmented(g, mx, my, x, y, MODES, current, i -> ClientAdmin.act(AdminAction.MODE, "", "", i));
        y += AdminScreen.BH + 3;
        y = s.note(g, "En créatif, les chantiers sont gratuits : repasse en survie pour tester les prix.", x, y, width) + 6;

        // Teleports
        y = s.section(g, x, y, width, "Aller à");
        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        s.button(g, mx, my, flow.place(s.buttonW("Cité")), flow.y(), "Cité", Ui.ButtonStyle.SECONDARY, true,
          header != null && header.arriveeCite() ? "L'arrivée de la cité réglée dans l'onglet Serveur." : "Pas d'arrivée réglée : le point d'apparition du monde.",
          () -> ClientAdmin.act(AdminAction.TP_CITE));
        final AdminVillesPayload.VilleRow ville = ClientAdmin.villeChoisie();
        s.button(g, mx, my, flow.place(s.buttonW("Ville choisie")), flow.y(), "Ville choisie", Ui.ButtonStyle.SECONDARY, ville != null,
          ville == null ? "Aucune ville sur ce serveur." : "Vers l'hôtel de ville de " + ville.nom() + ".",
          () -> ClientAdmin.act(AdminAction.TP_VILLE, String.valueOf(ClientAdmin.ville), "", 0));
        final boolean arena = header != null && !header.arenaOpen().isEmpty();
        s.button(g, mx, my, flow.place(s.buttonW("Arène ouverte")), flow.y(), "Arène ouverte", Ui.ButtonStyle.SECONDARY, arena,
          arena ? "Tu y vas en spectateur, sans entrer en partie." : "Aucune arène ouverte : ouvre-en une dans l'onglet Arène.",
          () -> ClientAdmin.act(AdminAction.TP_ARENE, header.arenaOpen(), "", 0));
        if (ClientAdmin.donjons != null)
        {
            for (final AdminDonjonsPayload.DonjonRow donjon : ClientAdmin.donjons.donjons())
            {
                final boolean set = !donjon.destination().isEmpty();
                s.button(g, mx, my, flow.place(s.buttonW(donjon.nom())), flow.y(), donjon.nom(), Ui.ButtonStyle.SECONDARY, set,
                  set ? "Vers " + donjon.destination() + "." : "Destination non réglée : ce donjon n'est branché sur aucun monde.",
                  () -> ClientAdmin.act(AdminAction.TP_DONJON, donjon.defId(), "", 0));
            }
        }
        y = flow.bottom() + 3;
        y = s.note(g, "Pour rejoindre un joueur : onglet Joueurs, bouton Y aller.", x, y, width) + 6;

        // Time
        y = s.section(g, x, y, width, "Temps");
        final AdminScreen.Flow time = new AdminScreen.Flow(x, y, width);
        s.button(g, mx, my, time.place(s.buttonW("Jour suivant")), time.y(), "Jour suivant", Ui.ButtonStyle.SECONDARY, true,
          "Passe au matin suivant.", () -> ClientAdmin.act(AdminAction.JOUR_SUIVANT));
        if (header != null && header.dimeEnCours())
        {
            final int late = header.dimeDefaut();
            final String label = "Régler la dîme · " + late + " en défaut";
            final String armed = "Confirmer · " + late + (late > 1 ? " villes pénalisées" : " ville pénalisée");
            s.confirm(g, mx, my, time.place(s.confirmW(label, armed)), time.y(), "dime", label, armed, Ui.ButtonStyle.DANGER, true,
              "Règle la dîme en cours tout de suite : les villes qui n'ont pas livré perdent de l'Influence, puis la suivante commence.",
              () -> ClientAdmin.act(AdminAction.DIME));
        }
        else
        {
            s.button(g, mx, my, time.place(s.buttonW("Lancer une dîme")), time.y(), "Lancer une dîme", Ui.ButtonStyle.SECONDARY, header != null,
              "Aucune dîme en cours : en lance une maintenant.", () -> ClientAdmin.act(AdminAction.DIME));
        }
        y = time.bottom() + 3;
        y = s.note(g, "Le jour suivant n'avance que le soleil : guerres, boucliers et dîme gardent leurs échéances, l'arène suit le calendrier réel.",
          x, y, width) + 4;
        final String lead = "Vitesse du serveur";
        final int speedW = s.segmentedW(SPEEDS);
        final int speed = speedIndex(mc);
        g.drawString(s.font(), s.fitText(lead, width - speedW - 6), x, y + 3, Palette.MUTED, false);
        s.segmented(g, mx, my, x + width - speedW, y, SPEEDS, speed, i -> ClientAdmin.act(AdminAction.VITESSE, "", "", SPEED_N[i]));
        y += AdminScreen.BH + 3;
        y = s.note(g, "Tout accélère : villes, chantiers, préavis, assauts. Un serveur chargé ne suit pas toujours. Retour à ×1 à chaque redémarrage.",
          x, y, width) + 6;

        // One town
        y = s.section(g, x, y, width, "Une ville");
        y = s.villePicker(g, mx, my, x, y, width, this::requestSites);
        if (ville == null)
        {
            y = s.note(g, "Fonde une ville pour essayer les dons, les chantiers et le tuto.", x, y, width) + 6;
        }
        else
        {
            y = gifts(g, mx, my, x, y, width);
            y = sites(g, mx, my, x, y, width);
            g.drawString(s.font(), "Tuto de la ville", x, y, Palette.MUTED, false);
            y += 12;
            final AdminScreen.Flow tuto = new AdminScreen.Flow(x, y, width);
            final String replay = "Rejouer (sans nouvelle récompense)";
            s.confirm(g, mx, my, tuto.place(s.confirmW(replay, "Confirmer · rejouer")), tuto.y(), "tuto-rejouer", replay, "Confirmer · rejouer",
              Ui.ButtonStyle.SECONDARY, true, "Recommence le tuto de cette ville pour ses membres. Les récompenses déjà payées ne reviennent pas.",
              () -> ClientAdmin.act(AdminAction.TUTO_REJOUER, String.valueOf(ville.id()), "", 0));
            s.confirm(g, mx, my, tuto.place(s.confirmW("Passer", "Confirmer · passer")), tuto.y(), "tuto-passer", "Passer", "Confirmer · passer",
              Ui.ButtonStyle.SECONDARY, true, "Marque le tuto de cette ville comme fini.", () -> ClientAdmin.act(AdminAction.TUTO_PASSER, String.valueOf(ville.id()), "", 0));
            y = tuto.bottom() + 8;
        }

        // Dummy
        y = s.section(g, x, y, width, "Mannequin");
        final AdminScreen.Flow dummy = new AdminScreen.Flow(x, y, width);
        s.button(g, mx, my, dummy.place(s.buttonW("Mannequin")), dummy.y(), "Mannequin", Ui.ButtonStyle.SECONDARY, true,
          "Une cible qui ne se défend pas.", () -> ClientAdmin.act(AdminAction.MANNEQUIN, "", "", 0));
        s.button(g, mx, my, dummy.place(s.buttonW("Mannequin hostile")), dummy.y(), "Mannequin hostile", Ui.ButtonStyle.DANGER, true,
          "Il attaque.", () -> ClientAdmin.act(AdminAction.MANNEQUIN, "", "", 1));
        y = dummy.bottom() + 3;
        return s.note(g, "Il apparaît 3 blocs devant toi et reste jusqu'à sa mort.", x, y, width) + 4;
    }

    /** The amount, then a gift button per kind, the amount inside each. */
    private int gifts(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminVillesPayload.VilleRow ville = ClientAdmin.villeChoisie();
        final String target = String.valueOf(ville.id());
        final String lead = "Donner à la ville :";
        g.drawString(s.font(), lead, x, y + 2, Palette.MUTED, false);
        final int fieldX = x + s.font().width(lead) + 6;
        s.place(g, s.amount, fieldX, y, Math.min(70, x + width - fieldX), mx, my);
        y += 12 + AdminScreen.GAP + 2;

        long n;
        try
        {
            n = Long.parseLong(s.amount.getValue().trim());
        }
        catch (final NumberFormatException e)
        {
            n = 0;
        }
        final long amount = n;
        final String figure = amount > 0 ? Wallet.format(amount) : "—";
        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        s.priced(g, mx, my, flow.place(s.pricedW("Donner", figure)), flow.y(), "don-couronnes", "Donner", AdminScreen.COIN, figure,
          ok(AdminAction.DON_COURONNES, amount), why(AdminAction.DON_COURONNES, amount,
            "Au trésor de la ville. Ce qui dépasse la place du coffre est refusé."),
          () -> ClientAdmin.act(AdminAction.DON_COURONNES, target, "", amount));
        s.priced(g, mx, my, flow.place(s.pricedW("Donner", figure)), flow.y(), "don-influence", "Donner", AdminScreen.STAR, figure,
          ok(AdminAction.DON_INFLUENCE, amount), why(AdminAction.DON_INFLUENCE, amount, "Influence de la ville, notée au journal."),
          () -> ClientAdmin.act(AdminAction.DON_INFLUENCE, target, "", amount));
        s.priced(g, mx, my, flow.place(s.pricedW("Retirer", figure)), flow.y(), "retrait-influence", "Retirer", AdminScreen.STAR, figure,
          ok(AdminAction.RETRAIT_INFLUENCE, amount) && ville.influence() > 0, ville.influence() <= 0 ? "La ville n'a pas d'Influence."
            : why(AdminAction.RETRAIT_INFLUENCE, amount, "Jamais sous zéro. Noté au journal."),
          () -> ClientAdmin.act(AdminAction.RETRAIT_INFLUENCE, target, "", amount));
        y = flow.bottom() + AdminScreen.GAP;

        // The kind of crate: its item, the chosen one framed in gold, then its button
        int cx = x;
        for (final Crate c : Crate.values())
        {
            final boolean on = c == crate;
            final boolean over = s.over(mx, my, cx, y - 1, 16, 16);
            if (on || over)
            {
                Ui.plate(g, cx - 1, y - 1, cx + 17, y + 15, on ? Palette.PAPER_LIGHT : Palette.CARD_HOVER, on ? Palette.SELECTED : Palette.RULE, Palette.PAPER_LIGHT);
            }
            Icon.of(c.stack(1)).draw(g, cx, y - 1, 16);
            fr.kodistan.interregne.client.dev.PlayDriver.seen("caisse " + c.id(), cx - 1, y - 1, 18, 16, !on);
            s.addHit(cx - 1, y - 1, 18, 16, () -> crate = c);
            if (over)
            {
                s.hint = c.displayName();
            }
            cx += 19;
        }
        final Crate chosen = crate;
        final AdminScreen.Glyph glyph = (gg, gx, gy) -> Icon.of(chosen.stack(1)).draw(gg, gx, gy - 1, 10);
        final int bw = s.pricedW("Donner", figure);
        final int bx = cx + 4 + bw <= x + width ? cx + 4 : x;
        final int by = bx == x ? y + 18 : y;
        s.priced(g, mx, my, bx, by, "don-caisses", "Donner", glyph, figure, ok(AdminAction.DON_CAISSES, amount),
          why(AdminAction.DON_CAISSES, amount, chosen.displayName() + " à l'entrepôt de la ville ; sans entrepôt, rien n'est rangé."),
          () -> ClientAdmin.act(AdminAction.DON_CAISSES, target, chosen.id(), amount));
        return by + AdminScreen.BH + 8;
    }

    private static boolean ok(final AdminAction action, final long n)
    {
        return action.accepts(n);
    }

    private static String why(final AdminAction action, final long n, final String what)
    {
        if (n < action.min())
        {
            return "Écris un montant d'au moins " + action.min() + ".";
        }
        if (n > action.max())
        {
            return "Au plus " + Wallet.format(action.max()) + " d'un coup.";
        }
        return what;
    }

    /** The town's building sites, each with its bar and « Finir ». */
    private int sites(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        g.drawString(s.font(), "Chantiers en cours", x, y, Palette.MUTED, false);
        y += 12;
        final AdminChantiersPayload payload = ClientAdmin.chantiers;
        if (payload == null || payload.ville() != ClientAdmin.ville || payload.chantiers().isEmpty())
        {
            return s.note(g, payload == null || payload.ville() != ClientAdmin.ville ? "…" : "Aucun chantier en cours.", x, y, width) + 6;
        }
        final String town = String.valueOf(ClientAdmin.ville);
        for (final AdminChantiersPayload.ChantierRow row : payload.chantiers())
        {
            final int bw = s.confirmW("Finir", "Confirmer");
            Ui.card(g, x, y, width, 26, false, false, false);
            final int textW = width - bw - 16;
            final String nom = net.minecraft.client.resources.language.I18n.exists(row.nom()) ? net.minecraft.client.resources.language.I18n.get(row.nom()) : row.nom();
            g.drawString(s.font(), s.fitText(nom, textW), x + 5, y + 4, Palette.INK, false);
            final int badge = Ui.levelBadge(g, s.font(), x + 5, y + 13, "Niv. " + row.niveauVise(), row.niveauVise());
            final String pct = row.avancement() + " %";
            final int barX = x + 5 + badge + 5;
            final int barW = Math.max(10, textW - badge - 10 - s.font().width(pct));
            Ui.progressBar(g, barX, y + 17, barW, 4, row.avancement() / 100F, Ui.State.WAIT);
            g.drawString(s.font(), pct, barX + barW + 4, y + 15, Palette.MUTED, false);
            final long pos = row.pos();
            s.confirm(g, mx, my, x + width - 5 - bw, y + 6, "chantier-" + pos, "Finir", "Confirmer", Ui.ButtonStyle.SECONDARY, row.finissable(),
              row.finissable() ? "Termine ce chantier tout de suite, comme s'il avait fini seul (le paiement a déjà été pris)."
                               : "Muraille, route ou démolition : seuls les chantiers de bâtiment se finissent d'ici.",
              () -> ClientAdmin.act(AdminAction.FINIR_CHANTIER, town, "", pos));
            y += 26 + 3;
        }
        return y + 5;
    }
}
