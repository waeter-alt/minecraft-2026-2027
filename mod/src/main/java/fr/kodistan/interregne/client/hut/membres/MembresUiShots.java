package fr.kodistan.interregne.client.hut.membres;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.network.MembresEtatPayload;
import fr.kodistan.interregne.network.MembresJoueursPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.DefaultPlayerSkin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * UiShot targets {@code membres-*}: each moment of the mock-up that happens in the town hall, with a state set by hand
 * (the mock-up's Bourg-Épine, Duncan and Luca), nothing asked of the server. {@code membres} or {@code membres-all}
 * takes them all, {@code membres-<moment>} one.
 * <p>
 * Moments: membres, liste, envoye, complet, guerre, renvoi-1/-2, preavis (Duncan's side), preavis-parti (Luca's side),
 * quitter-1/-2 (Luca), dernier-1/-2/-3 ; envoye-membres (« Invitation envoyée : Luca »).
 */
public final class MembresUiShots
{
    private static final String VILLE = "Bourg-Épine";
    /** A full day, minus a little: reads « 23 h 59 » for the minute the capture takes. */
    private static final long JOUR = 86_399_000L;

    private MembresUiShots()
    {
    }

    /** A UUID whose default skin is this one of Minecraft's (steve, alex, kai…), so the heads look like the mock-up's. */
    static UUID peau(final String nom, final int graine)
    {
        for (long i = 0; i < 100_000; i++)
        {
            final UUID id = new UUID(0x4B6F6469L + graine, i);
            if (DefaultPlayerSkin.get(id).texture().getPath().endsWith("/" + nom + ".png"))
            {
                return id;
            }
        }
        return new UUID(graine, 0);
    }

    private record Moment(String nom, boolean liste, @Nullable String modale, int etape, float tenu, Supplier<MembresEtatPayload> etat)
    {
    }

    public static void targets(final List<UiScenarios.Target> targets, final String spec, final IColonyView colony)
    {
        final String arg = spec.length() > "membres".length() ? spec.substring("membres".length() + 1) : "all";
        final UUID moi = Minecraft.getInstance().player.getUUID();
        final UUID luca = peau("alex", 1);
        final UUID duncan = peau("steve", 2);
        // Seen from Duncan (the player): Luca is the other one
        final MembresEtatPayload.Membre d = new MembresEtatPayload.Membre(moi, "Duncan", true, "", "");
        final MembresEtatPayload.Membre l = new MembresEtatPayload.Membre(luca, "Luca", true, "", "");
        // Seen from Luca (the player): Duncan is the other one
        final MembresEtatPayload.Membre lMoi = new MembresEtatPayload.Membre(moi, "Luca", true, "", "");
        final MembresEtatPayload.Membre dAutre = new MembresEtatPayload.Membre(duncan, "Duncan", true, "", "");
        final int id = colony.getID();

        final Supplier<MembresEtatPayload> seul = () -> etat(id, List.of(d), List.of(), null, false);
        final Supplier<MembresEtatPayload> envoye = () -> etat(id, List.of(d), List.of(new MembresEtatPayload.Sortie(luca, "Luca", JOUR, "", "")), null, false);
        final Supplier<MembresEtatPayload> adeux = () -> etat(id, List.of(d, l), List.of(), null, false);
        final Supplier<MembresEtatPayload> guerre = () -> etat(id, List.of(d, l), List.of(), null, true);
        final Supplier<MembresEtatPayload> preavis = () -> etat(id, List.of(d, l), List.of(), luca, false);
        final Supplier<MembresEtatPayload> lucaVue = () -> etat(id, List.of(dAutre, lMoi), List.of(), null, false);
        final Supplier<MembresEtatPayload> lucaPart = () -> etat(id, List.of(dAutre, lMoi), List.of(), moi, false);

        final List<Moment> moments = List.of(
          new Moment("membres", false, null, 0, 0, seul),
          new Moment("liste", true, null, 0, 0, seul),
          new Moment("envoye", true, null, 0, 0, envoye),
          new Moment("envoye-membres", false, null, 0, 0, envoye),
          new Moment("complet", false, null, 0, 0, adeux),
          new Moment("guerre", false, null, 0, 0, guerre),
          new Moment("renvoi-1", false, "renvoi", 0, 0, adeux),
          new Moment("renvoi-2", false, "renvoi", 1, 0.45F, adeux),
          new Moment("preavis", false, null, 0, 0, preavis),
          new Moment("preavis-parti", false, null, 0, 0, lucaPart),
          new Moment("quitter-1", false, "quitter", 0, 0, lucaVue),
          new Moment("quitter-2", false, "quitter", 1, 0.7F, lucaVue),
          new Moment("dernier-1", false, "dernier", 0, 0, seul),
          new Moment("dernier-2", false, "dernier", 1, 0, seul),
          new Moment("dernier-3", false, "dernier", 2, 0.3F, seul));

        for (final Moment m : moments)
        {
            if (!arg.equals("all") && !arg.equals(m.nom()))
            {
                continue;
            }
            targets.add(new UiScenarios.Target("membres-" + m.nom(), 10, () -> ouvrir(colony, m, luca)));
        }
    }

    private static MembresEtatPayload etat(final int id, final List<MembresEtatPayload.Membre> membres, final List<MembresEtatPayload.Sortie> sorties,
      @Nullable final UUID preavis, final boolean guerre)
    {
        return new MembresEtatPayload(id, VILLE, membres, sorties, preavis, preavis == null ? 0 : JOUR, guerre, 0, false, 2);
    }

    private static List<MembresJoueursPayload.Joueur> joueurs(final UUID luca, final boolean lucaInvite)
    {
        final List<MembresJoueursPayload.Joueur> j = new ArrayList<>();
        j.add(new MembresJoueursPayload.Joueur(luca, "Luca", true, "", lucaInvite, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("ari", 3), "Ysoria", true, "", false, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("kai", 4), "Ariuk", true, "Fort-aux-Saules", false, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("efe", 5), "Tomaque", true, "Haute-Brume", false, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("sunny", 6), "Corvin", false, "", false, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("noor", 7), "Nilo", false, "", false, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("makena", 8), "Brunelle", false, "Haute-Brume", false, "", ""));
        j.add(new MembresJoueursPayload.Joueur(peau("zuri", 9), "Perrine", false, "", false, "", ""));
        return j;
    }

    private static void ouvrir(final IColonyView colony, final Moment m, final UUID luca)
    {
        final MembresEtatPayload e = m.etat().get();
        ClientMembres.forcer(e, joueurs(luca, !e.sorties().isEmpty()), List.of());
        final IBuildingView townHall = colony.getTownHall();
        ColonyHubScreen.open(townHall);
        final Minecraft mc = Minecraft.getInstance();
        final Confirmation modale = m.modale() == null ? null : MembresScreen.confirmationDev(townHall, m.modale()).figer(m.etape(), m.tenu());
        MembresScreen.openDev(townHall, mc.screen, m.liste(), modale);
    }
}
