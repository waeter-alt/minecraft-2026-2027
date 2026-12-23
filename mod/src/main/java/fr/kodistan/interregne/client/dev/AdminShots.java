package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.client.admin.AdminScreen;

import java.util.List;

/**
 * UiShot {@code admin:<page|all>} targets: the operators' window on made-up data. For each page {@code admin-<page>}
 * (long lists) and {@code admin-<page>-vide}; then the states that matter: {@code -bas} scrolled down, {@code -confirmer}
 * an irreversible button armed, {@code admin-tests-erreur} a refused action, {@code admin-tests-liste} the town picker
 * open, {@code admin-serveur-pause} and {@code admin-pause-hud} the pause, {@code admin-serveur-annonce} an announcement
 * typed.
 */
public final class AdminShots
{
    private static final String[] PAGES = {"tests", "arene", "guerres", "donjons", "villes", "joueurs", "economie", "journal", "serveur"};

    private AdminShots()
    {
    }

    public static void add(final List<UiScenarios.Target> targets, final String arg)
    {
        final boolean all = arg.isEmpty() || arg.equals("all");
        for (final String page : PAGES)
        {
            if (all || arg.equals(page))
            {
                shot(targets, page, "plein");
                shot(targets, page, "vide");
            }
        }
        if (all || arg.equals("tests"))
        {
            shot(targets, "tests", "bas");
            shot(targets, "tests", "confirmer");
            shot(targets, "tests", "confirmer-don");
            shot(targets, "tests", "erreur");
            shot(targets, "tests", "liste");
        }
        if (all || arg.equals("arene"))
        {
            shot(targets, "arene", "bas");
            shot(targets, "arene", "confirmer");
        }
        if (all || arg.equals("guerres"))
        {
            shot(targets, "guerres", "bas");
            shot(targets, "guerres", "confirmer");
            shot(targets, "guerres", "liste");
        }
        if (all || arg.equals("joueurs"))
        {
            shot(targets, "joueurs", "liste");
            shot(targets, "joueurs", "bas");
        }
        if (all || arg.equals("donjons"))
        {
            shot(targets, "donjons", "confirmer");
        }
        if (all || arg.equals("villes"))
        {
            shot(targets, "villes", "bas");
            shot(targets, "villes", "liste");
        }
        if (all || arg.equals("journal"))
        {
            shot(targets, "journal", "bas");
        }
        if (all || arg.equals("serveur"))
        {
            shot(targets, "serveur", "bas");
            shot(targets, "serveur", "confirmer");
            shot(targets, "serveur", "pause");
            shot(targets, "serveur", "annonce");
        }
        if (all || arg.equals("hud"))
        {
            targets.add(new UiScenarios.Target("admin-pause-hud", 0, () -> AdminScreen.openForUiShot("serveur", "hud"), java.util.Objects::isNull));
        }
    }

    private static void shot(final List<UiScenarios.Target> targets, final String page, final String variant)
    {
        final String name = "admin-" + page + ("plein".equals(variant) ? "" : "-" + variant);
        targets.add(new UiScenarios.Target(name, 5, () -> AdminScreen.openForUiShot(page, variant), AdminScreen::isOpen));
    }
}
