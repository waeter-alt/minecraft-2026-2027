package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresInvitationsPayload;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * UiShot targets {@code invitation-*}: the letter, the celebration and the notices, each moment of the mock-up with
 * made-up data (Bourg-Épine, Duncan, Luca, Ariuk), frozen at one instant; nothing is sent to the server.
 * {@code invitation} or {@code invitation-all} takes them all, {@code invitation-<moment>} one:
 * recoit-0.4 (the letter falling), recoit-0.8 (shaking, sealed), recoit (open), deux (two invitations), refuse (the
 * server's no in the letter), accepte (the celebration), and the notices rejoint, refus, renvoye, parti, garde.
 */
public final class InvitationUiShots
{
    private static final long JOUR = 86_399_000L;
    /** Flags as the server sends them (BannerPatternLayers as JSON), so the letter shows a real coat of arms. */
    private static final String BOURG = "[{\"pattern\":\"minecraft:base\",\"color\":\"red\"},{\"pattern\":\"minecraft:cross\",\"color\":\"yellow\"},"
      + "{\"pattern\":\"minecraft:border\",\"color\":\"black\"}]";
    private static final String FORT = "[{\"pattern\":\"minecraft:base\",\"color\":\"green\"},{\"pattern\":\"minecraft:half_horizontal\",\"color\":\"white\"},"
      + "{\"pattern\":\"minecraft:circle\",\"color\":\"yellow\"}]";

    private InvitationUiShots()
    {
    }

    public static void targets(final List<UiScenarios.Target> targets, final String spec)
    {
        final String arg = spec.length() > "invitation".length() ? spec.substring("invitation".length() + 1) : "all";
        final UUID duncan = MembresUiShots.peau("steve", 2);
        final UUID ariuk = MembresUiShots.peau("kai", 3);
        final UUID luca = MembresUiShots.peau("alex", 1);
        final MembresInvitationsPayload.Invitation bourg = new MembresInvitationsPayload.Invitation(1, 1, "Bourg-Épine", "Duncan", duncan, 1, 4, JOUR, 0xFFA32D2D, BOURG, "", "");
        final MembresInvitationsPayload.Invitation fort = new MembresInvitationsPayload.Invitation(2, 2, "Fort-aux-Saules", "Ariuk", ariuk, 2, 11,
          9 * 3_600_000L + 12 * 60_000L + 30_000L, 0xFF3B6D11, FORT, "", "");
        final Predicate<net.minecraft.client.gui.screens.Screen> lettre = s -> s instanceof LettreInvitation;

        lettre(targets, arg, "recoit-0.4", List.of(bourg), 0.4, null, lettre);
        lettre(targets, arg, "recoit-0.8", List.of(bourg), 0.8, null, lettre);
        lettre(targets, arg, "recoit", List.of(bourg), 2.0, null, lettre);
        lettre(targets, arg, "deux", List.of(bourg, fort), 2.0, null, lettre);
        lettre(targets, arg, "refuse", List.of(bourg), 2.0, "Bourg-Épine est déjà complète : deux membres au maximum.", lettre);
        if (veut(arg, "accepte"))
        {
            targets.add(new UiScenarios.Target("invitation-accepte", 0, () -> {
                ClientMembres.forcer(new MembresEtatPayload(1, "Bourg-Épine", List.of(new MembresEtatPayload.Membre(duncan, "Duncan", true, "", ""),
                  new MembresEtatPayload.Membre(Minecraft.getInstance().player.getUUID(), "Luca", true, "", "")), List.of(), null, 0, false, 0, false), List.of(), List.of());
                Minecraft.getInstance().setScreen(Fete.figee("Bourg-Épine", "Duncan", duncan, Banniere.de(BOURG, 0xFFA32D2D), 2.5));
            }, s -> s instanceof Fete));
        }
        avis(targets, arg, "rejoint", new MembresAvisPayload(MembresAvisPayload.T_REJOINT, luca, "Luca", "Luca a rejoint ta ville", "Vous la dirigez à deux.", true, "", ""));
        avis(targets, arg, "refus", new MembresAvisPayload(MembresAvisPayload.T_DECLINE, luca, "Luca", "Luca a décliné l'invitation", "Invite un autre joueur quand tu veux.", false,
          "", ""));
        avis(targets, arg, "renvoye", new MembresAvisPayload(MembresAvisPayload.T_QUITTE_BIENTOT, duncan, "Duncan", "Tu quittes Bourg-Épine dans 24 h",
          "Duncan met fin à votre binôme. Ensuite, tu pourras rejoindre une autre ville sans attendre.", false, "", ""));
        avis(targets, arg, "parti", new MembresAvisPayload(MembresAvisPayload.T_PARTI, luca, "Luca", "Luca a quitté la ville", "Une place est libre dans ta ville.", false, "", ""));
        avis(targets, arg, "garde", new MembresAvisPayload(MembresAvisPayload.T_GARDEE, null, "", "Invitation gardée",
          "Elle revient à ta prochaine connexion, jusqu'à son expiration.", false, "", ""));
    }

    private static boolean veut(final String arg, final String moment)
    {
        return arg.equals("all") || arg.equals(moment);
    }

    private static void lettre(final List<UiScenarios.Target> targets, final String arg, final String moment, final List<MembresInvitationsPayload.Invitation> invitations,
      final double t, final String refus, final Predicate<net.minecraft.client.gui.screens.Screen> attendu)
    {
        if (veut(arg, moment))
        {
            targets.add(new UiScenarios.Target("invitation-" + moment, 0,
              () -> Minecraft.getInstance().setScreen(LettreInvitation.figee(invitations, 0, t, refus)), attendu));
        }
    }

    /** A notice in game, 1 s in (slid in, the burst of a good one still flying). */
    private static void avis(final List<UiScenarios.Target> targets, final String arg, final String moment, final MembresAvisPayload avis)
    {
        if (veut(arg, moment))
        {
            targets.add(new UiScenarios.Target("invitation-" + moment, 0, () -> {
                Minecraft.getInstance().setScreen(null);
                Avis.figer(avis, 1.0, 0);
            }, Objects::isNull));
        }
    }
}
