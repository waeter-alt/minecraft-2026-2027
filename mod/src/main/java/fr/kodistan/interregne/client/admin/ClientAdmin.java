package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminActionPayload;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.admin.net.AdminChantiersPayload;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.admin.net.AdminResultPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.admin.net.PauseSyncPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What the admin screen last heard from the server, page by page, and the way back to it. Every action and every request
 * goes through here, so a capture with made-up data ({@link #fake}) never asks the server and is never overwritten by it.
 */
public final class ClientAdmin
{
    /** How long the status line keeps an answer. */
    static final long RESULT_MS = 4000;

    @Nullable
    static AdminOpenPayload header;
    @Nullable
    static AdminVillesPayload villes;
    static fr.kodistan.interregne.admin.net.AdminEconomiePayload economie;
    @Nullable
    static AdminJoueursPayload joueurs;
    @Nullable
    static AdminGuerresPayload guerres;
    @Nullable
    static AdminArenePayload arene;
    @Nullable
    static AdminDonjonsPayload donjons;
    @Nullable
    static AdminChantiersPayload chantiers;
    @Nullable
    static AdminJournalPayload journal;
    /** When the war and dungeon pages arrived: their countdowns run on from there. */
    static long guerresAt;
    static long donjonsAt;
    static boolean paused;

    @Nullable
    static AdminResultPayload result;
    static long resultAt;

    /** The town the Tests page acts on; -1 before one is chosen. */
    static int ville = -1;
    /** The second town of the Guerres page (the defender, the other ally); -1 before one is chosen. */
    static int villeB = -1;
    /** The player the Joueurs page acts on; null before one is chosen. */
    @Nullable
    static UUID joueur;

    /** Made-up data for a capture: nothing is sent, nothing received replaces it. */
    static boolean fake;

    private ClientAdmin()
    {
    }

    public static boolean paused()
    {
        return paused;
    }

    // --- From the server ---

    static void onOpen(final AdminOpenPayload p)
    {
        if (fake)
        {
            return;
        }
        header = p;
        paused = p.paused();
        // Only /admin opens the window: an answer to a request or an action never reopens one just closed
        if (!p.ouvrir())
        {
            return;
        }
        final Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof AdminScreen))
        {
            mc.setScreen(new AdminScreen());
        }
    }

    static void onResult(final AdminResultPayload p)
    {
        if (fake)
        {
            return;
        }
        result = p;
        resultAt = Util.getMillis();
        fr.kodistan.interregne.client.dev.PlayDriver.note("[admin] " + (p.ok() ? "ok" : "refus") + " : " + p.message());
    }

    static void onVilles(final AdminVillesPayload p)
    {
        if (!fake)
        {
            villes = p;
        }
    }

    static void onEconomie(final fr.kodistan.interregne.admin.net.AdminEconomiePayload p)
    {
        if (!fake)
        {
            economie = p;
        }
    }

    static void onJoueurs(final AdminJoueursPayload p)
    {
        if (!fake)
        {
            joueurs = p;
        }
    }

    static void onGuerres(final AdminGuerresPayload p)
    {
        if (!fake)
        {
            guerres = p;
            guerresAt = Util.getMillis();
        }
    }

    static void onArene(final AdminArenePayload p)
    {
        if (!fake)
        {
            arene = p;
        }
    }

    static void onDonjons(final AdminDonjonsPayload p)
    {
        if (!fake)
        {
            donjons = p;
            donjonsAt = Util.getMillis();
        }
    }

    static void onChantiers(final AdminChantiersPayload p)
    {
        if (!fake)
        {
            chantiers = p;
        }
    }

    static void onJournal(final AdminJournalPayload p)
    {
        if (!fake)
        {
            journal = p;
        }
    }

    static void onPause(final PauseSyncPayload p)
    {
        if (!fake)
        {
            paused = p.paused();
        }
    }

    static void clear()
    {
        header = null;
        villes = null;
        economie = null;
        joueurs = null;
        guerres = null;
        arene = null;
        donjons = null;
        chantiers = null;
        journal = null;
        result = null;
        paused = false;
        ville = -1;
        villeB = -1;
        joueur = null;
        fake = false;
    }

    // --- To the server ---

    static void request(final byte page, final String arg, final int pageJournal, final byte filtre)
    {
        if (fake || Minecraft.getInstance().getConnection() == null)
        {
            return;
        }
        PacketDistributor.sendToServer(new AdminRequestPayload(page, arg, pageJournal, filtre));
    }

    static void act(final AdminAction action, final String cible, final String arg, final long n)
    {
        if (fake)
        {
            result = new AdminResultPayload(action.id(), true, "Capture : rien n'a été envoyé au serveur.");
            resultAt = Util.getMillis();
            return;
        }
        PacketDistributor.sendToServer(AdminActionPayload.of(action, cible, arg, n));
    }

    static void act(final AdminAction action)
    {
        act(action, "", "", 0);
    }

    // --- Reading ---

    @Nullable
    static AdminResultPayload shownResult()
    {
        return result != null && Util.getMillis() - resultAt < RESULT_MS ? result : null;
    }

    @Nullable
    static AdminVillesPayload.VilleRow villeChoisie()
    {
        if (villes == null || villes.villes().isEmpty())
        {
            return null;
        }
        for (final AdminVillesPayload.VilleRow row : villes.villes())
        {
            if (row.id() == ville)
            {
                return row;
            }
        }
        // None chosen yet: his own town when he has one, otherwise the first
        final int own = fr.kodistan.interregne.client.hud.InterregneHud.influenceColony();
        for (final AdminVillesPayload.VilleRow row : villes.villes())
        {
            if (row.id() == own)
            {
                ville = own;
                return row;
            }
        }
        ville = villes.villes().get(0).id();
        return villes.villes().get(0);
    }

    /** The second town of the Guerres page: never the first one. */
    @Nullable
    static AdminVillesPayload.VilleRow villeAutre()
    {
        final AdminVillesPayload.VilleRow first = villeChoisie();
        if (first == null)
        {
            return null;
        }
        AdminVillesPayload.VilleRow fallback = null;
        for (final AdminVillesPayload.VilleRow row : villes.villes())
        {
            if (row.id() == first.id())
            {
                continue;
            }
            if (row.id() == villeB)
            {
                return row;
            }
            if (fallback == null)
            {
                fallback = row;
            }
        }
        villeB = fallback == null ? -1 : fallback.id();
        return fallback;
    }

    /** The player of the Joueurs page: the one chosen, otherwise the first online. */
    @Nullable
    static AdminJoueursPayload.JoueurRow joueurChoisi()
    {
        if (joueurs == null || joueurs.joueurs().isEmpty())
        {
            return null;
        }
        for (final AdminJoueursPayload.JoueurRow row : joueurs.joueurs())
        {
            if (row.uuid().equals(joueur))
            {
                return row;
            }
        }
        final AdminJoueursPayload.JoueurRow first = joueurs.joueurs().stream().filter(AdminJoueursPayload.JoueurRow::enLigne).findFirst()
          .orElse(joueurs.joueurs().get(0));
        joueur = first.uuid();
        return first;
    }

    /** Seconds left of a countdown the server gave at {@code since}, never below zero. */
    static long left(final long seconds, final long since)
    {
        return Math.max(0, seconds - (Util.getMillis() - since) / 1000);
    }

    // --- Captures ---

    /**
     * Made-up data, deliberately long (a 28-letter town name, 40 towns, 60 players, three wars one of them in an
     * assault, a full journal page), so a capture shows the worst a server could send.
     */
    static void fake(final boolean empty)
    {
        clear();
        fake = true;
        final long now = System.currentTimeMillis();
        guerresAt = Util.getMillis();
        donjonsAt = Util.getMillis();
        if (empty)
        {
            header = new AdminOpenPayload(false, "", "", AdminArenePayload.MODE_AUTO, 0, 1, false, false, false, false, 0, false, -1, -1);
            villes = new AdminVillesPayload(List.of());
            economie = new fr.kodistan.interregne.admin.net.AdminEconomiePayload(0, "2026-12-21", 0, 0, 0, 0, 0, List.of(), 0, 80, List.of());
            joueurs = new AdminJoueursPayload(List.of());
            guerres = new AdminGuerresPayload(List.of(), List.of(), List.of());
            arene = new AdminArenePayload(AdminArenePayload.MODE_FERMEE, "", "", AdminArenePayload.STATUT_FERMEE, false, List.of(), List.of());
            donjons = new AdminDonjonsPayload(List.of(
              new AdminDonjonsPayload.DonjonRow("donjon_1", "Donjon 1", "", false, List.of(), List.of()),
              new AdminDonjonsPayload.DonjonRow("donjon_2", "Donjon 2", "", false, List.of(), List.of()),
              new AdminDonjonsPayload.DonjonRow("donjon_3", "Donjon 3", "", false, List.of(), List.of()),
              new AdminDonjonsPayload.DonjonRow("donjon_4", "Donjon 4", "", false, List.of(), List.of())));
            chantiers = new AdminChantiersPayload(-1, List.of());
            journal = new AdminJournalPayload(0, 0, AdminJournalPayload.FILTRE_TOUT, List.of());
            return;
        }
        header = new AdminOpenPayload(false, "", "jungle", AdminArenePayload.MODE_FORCEE, 3, 12, false, false, true, true, 4, false, 18, -1);

        final String[] names = {"Les Tanneurs de Haute-Brume", "Bourg-Épine", "Valcendre", "Port-aux-Saules", "Mornegarde", "Clairefontaine",
          "Roche-Aiguë", "Les Hauts-de-Lys", "Fontbrune", "Gué-Morel"};
        final List<AdminVillesPayload.VilleRow> towns = new ArrayList<>();
        for (int i = 0; i < 40; i++)
        {
            final String name = i < names.length ? names[i] : names[i % names.length] + " " + (i / names.length + 1);
            towns.add(new AdminVillesPayload.VilleRow(i + 1, name, i == 0 ? "Bartholomew_1987" : "Joueur" + i, 1 + i % 5, 1240L * (i % 7) + 35,
              125_000L / (i + 1), 150_000L / (1 + i % 3), 1 + i % 4, 8 + i * 3 % 40, i < 4, i == 5 ? 7200 : 0, i % 3, i == 0 ? 3 : 2, i % 3,
              i % 4 == 1 ? 2 : 0, i == 0 ? List.of(new AdminVillesPayload.Membre(new UUID(0, 0), "Bartholomew_1987"),
                new AdminVillesPayload.Membre(new UUID(0, 40), "Joueur_40")) : List.of(new AdminVillesPayload.Membre(new UUID(0, 100 + i), "Joueur" + i))));
        }
        villes = new AdminVillesPayload(towns);
        ville = 1;
        villeB = 2;
        economie = new fr.kodistan.interregne.admin.net.AdminEconomiePayload(48_620, "2026-12-21", 1_284, 6_930, 312, 9_870, 3_640,
          List.of(new fr.kodistan.interregne.admin.net.AdminEconomiePayload.CaravaneRow(names[0], 214, 1_076, 35, 412),
            new fr.kodistan.interregne.admin.net.AdminEconomiePayload.CaravaneRow("Bourg-Épine", 64, 128, 88, 37)),
          63, 80, List.of(new fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow("minecraft:elytra", "Élytres", 1, 640),
            new fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow("minecraft:totem_of_undying", "Totem d'immortalité", 2, 240),
            new fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow("minecraft:diamond_sword", "Épée en diamant", 3, 76),
            new fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow("minecraft:diamond", "Diamant", 41, 32),
            new fr.kodistan.interregne.admin.net.AdminEconomiePayload.LotRow("minecraft:emerald", "Émeraude", 120, 13)));

        final String[] places = {"Cité", "Ville : Bourg-Épine", "Arène : Jungle", "Donjon 2", "Nature"};
        final List<AdminJoueursPayload.JoueurRow> players = new ArrayList<>();
        for (int i = 0; i < 60; i++)
        {
            final boolean online = i < 12;
            players.add(new AdminJoueursPayload.JoueurRow(new UUID(0, i), i == 0 ? "Bartholomew_1987" : "Joueur_" + i,
              i % 9 == 8 ? "" : towns.get(i % towns.size()).nom(), online, online ? 1_388L * (i + 1) : -1, 25_000L * (i % 5), i < 2,
              online ? places[i % places.length] : "", i == 8 ? 51_300 : 0));
        }
        joueurs = new AdminJoueursPayload(players);
        joueur = new UUID(0, 8);

        guerres = new AdminGuerresPayload(List.of(
          new AdminGuerresPayload.GuerreRow(1, 2, towns.get(0).nom(), towns.get(1).nom(), true, 0, true, 252, 35, false),
          new AdminGuerresPayload.GuerreRow(3, 4, towns.get(2).nom(), towns.get(3).nom(), true, 0, false, 0, 0, true),
          new AdminGuerresPayload.GuerreRow(7, 2, towns.get(6).nom(), towns.get(1).nom(), false, 1500, false, 0, 0, false)),
          List.of(new AdminGuerresPayload.BouclierRow(6, towns.get(5).nom(), 7200), new AdminGuerresPayload.BouclierRow(9, towns.get(8).nom(), 86_000)),
          List.of(new AdminGuerresPayload.AllianceRow(1, 5, towns.get(0).nom(), towns.get(4).nom()),
            new AdminGuerresPayload.AllianceRow(9, 10, towns.get(8).nom(), towns.get(9).nom())));

        arene = new AdminArenePayload(AdminArenePayload.MODE_FORCEE, "jungle", "jungle", AdminArenePayload.STATUT_OUVERTE, true, List.of(
          new AdminArenePayload.ArenaRow("jungle", "Jungle", true, 3),
          new AdminArenePayload.ArenaRow("volcan", "Volcan", true, 0),
          new AdminArenePayload.ArenaRow("glacier", "Glacier", true, 0),
          new AdminArenePayload.ArenaRow("desert", "Désert", false, 0),
          new AdminArenePayload.ArenaRow("ruines", "Ruines englouties", true, 0),
          new AdminArenePayload.ArenaRow("colisee", "Colisée", true, 0),
          new AdminArenePayload.ArenaRow("marais", "Marais", false, 0)), List.of(
          new AdminArenePayload.EventRow("pluie_de_fleches", "Pluie de flèches", "IDLE"),
          new AdminArenePayload.EventRow("crue", "Crue du fleuve", "WARNING"),
          new AdminArenePayload.EventRow("brouillard", "Brouillard", "ACTIVE")));

        donjons = new AdminDonjonsPayload(List.of(
          new AdminDonjonsPayload.DonjonRow("donjon_1", "Donjon 1", "interregne:donjon_1 · 0 80 0", true,
            List.of(new AdminDonjonsPayload.FileRow("Joueur_3", 95), new AdminDonjonsPayload.FileRow("Joueur_4", 40),
              new AdminDonjonsPayload.FileRow("Bartholomew_1987", 12)), List.of("Joueur_5", "Joueur_6", "Joueur_7")),
          new AdminDonjonsPayload.DonjonRow("donjon_2", "Donjon 2", "minecraft:overworld · 1200 64 -300", false, List.of(), List.of()),
          new AdminDonjonsPayload.DonjonRow("donjon_3", "Donjon 3", "", false, List.of(), List.of()),
          new AdminDonjonsPayload.DonjonRow("donjon_4", "Donjon 4", "", false, List.of(), List.of())));

        chantiers = new AdminChantiersPayload(1, List.of(
          new AdminChantiersPayload.ChantierRow(0L, AdminChantiersPayload.BATIMENT, "Hôtel de ville", 3, 42, true),
          new AdminChantiersPayload.ChantierRow(1L, AdminChantiersPayload.BATIMENT, "Résidence des Tanneurs du Levant", 2, 88, true),
          new AdminChantiersPayload.ChantierRow(2L, AdminChantiersPayload.MURAILLE, "Muraille", 1, 10, false)));

        final String[] texts = {"Les Tanneurs de Haute-Brume +3 ★ (présence)", "Bourg-Épine déclare la guerre à Valcendre",
          "Joueur_4 a tué Joueur_9 près de Mornegarde", "Bartholomew_1987 : don de 500 couronnes à Bourg-Épine",
          "Alliance signée entre Fontbrune et Gué-Morel", "Joueur_2 a éliminé Joueur_7 dans l'arène Jungle",
          "La guerre entre Roche-Aiguë et Clairefontaine est close par l'Intendance (sans vainqueur)"};
        final byte[] types = {AdminJournalPayload.INFLUENCE, AdminJournalPayload.GUERRE_DECLAREE, AdminJournalPayload.MORT_JCJ,
          AdminJournalPayload.ADMIN, AdminJournalPayload.ALLIANCE, AdminJournalPayload.MORT_ARENE, AdminJournalPayload.GUERRE_FINIE};
        final List<AdminJournalPayload.Entry> entries = new ArrayList<>();
        for (int i = 0; i < AdminJournalPayload.PAR_PAGE; i++)
        {
            entries.add(new AdminJournalPayload.Entry(now - i * 23L * 60_000L, 41 - i / 30, types[i % types.length], texts[i % texts.length]));
        }
        journal = new AdminJournalPayload(0, 1000, AdminJournalPayload.FILTRE_TOUT, entries);
    }

    /** A capture's state: the pause on, by someone. */
    static void fakePause()
    {
        header = new AdminOpenPayload(true, "Bartholomew_1987", header == null ? "" : header.arenaOpen(), header == null ? 0 : header.arenaMode(),
          3, 12, false, false, true, true, 4, false, 18, 11);
        paused = true;
    }

    /** A capture's state: the last action refused. */
    static void fakeError()
    {
        result = new AdminResultPayload(AdminAction.DON_COURONNES.id(), false,
          "500 versées, 200 refusées : le coffre de Les Tanneurs de Haute-Brume est plein. Construis ou améliore sa banque régionale pour en mettre plus.");
        resultAt = Util.getMillis() + 600_000;
    }
}
