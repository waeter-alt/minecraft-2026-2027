package fr.kodistan.interregne.client.hut.membres;

import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.MembresAvisPayload;
import fr.kodistan.interregne.politics.membres.AbandonPaquets;
import fr.kodistan.interregne.politics.membres.Regles;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Objects;

/**
 * UiShot targets {@code abandon-*} (lot 4 of tuto-suite), made-up data, nothing sent to the server: {@code abandon} or
 * {@code abandon-all} takes them all; libre (claimable), ville (the visitor already has a town), attente (his 24 h),
 * refuse (the server said no after the click), long (a long name, a big treasury), avis (the « est abandonnée » notice).
 */
public final class AbandonUiShots
{
    private AbandonUiShots()
    {
    }

    public static void targets(final List<UiScenarios.Target> targets, final String spec)
    {
        final String arg = spec.length() > "abandon".length() ? spec.substring("abandon".length() + 1) : "all";
        ecran(targets, arg, "libre", new AbandonPaquets.Ouvrir(-1, "Bourg-Épine", 2, 11, 1250, ""), "");
        ecran(targets, arg, "ville", new AbandonPaquets.Ouvrir(-1, "Bourg-Épine", 2, 11, 1250, Regles.DEJA_MEMBRE), "");
        ecran(targets, arg, "attente", new AbandonPaquets.Ouvrir(-1, "Bourg-Épine", 1, 4, 0, Regles.attente(23 * 3_600_000L + 59 * 60_000L)), "");
        ecran(targets, arg, "refuse", new AbandonPaquets.Ouvrir(-1, "Bourg-Épine", 2, 11, 1250, ""), "Cette ville n'est plus abandonnée.");
        ecran(targets, arg, "long", new AbandonPaquets.Ouvrir(-1, "Fort-aux-Saules-du-Vieux-Moulin", 5, 48, 1_234_567, ""), "");
        if (arg.equals("all") || arg.equals("avis"))
        {
            targets.add(new UiScenarios.Target("abandon-avis", 0, () -> {
                Minecraft.getInstance().setScreen(null);
                Avis.figer(new MembresAvisPayload(MembresAvisPayload.T_QUITTE, null, "", "Bourg-Épine est abandonnée",
                  "Dans 24 h, tu pourras fonder ou rejoindre une ville.", false, "", ""), 1.0, 0);
            }, Objects::isNull));
        }
    }

    private static void ecran(final List<UiScenarios.Target> targets, final String arg, final String moment, final AbandonPaquets.Ouvrir data, final String refusServeur)
    {
        if (arg.equals("all") || arg.equals(moment))
        {
            targets.add(new UiScenarios.Target("abandon-" + moment, 0, () -> {
                final VilleAbandonneeScreen ecran = new VilleAbandonneeScreen(data);
                if (!refusServeur.isEmpty())
                {
                    ecran.reponse(new AbandonPaquets.Reponse(false, refusServeur));
                }
                Minecraft.getInstance().setScreen(ecran);
            }, s -> s instanceof VilleAbandonneeScreen));
        }
    }
}
