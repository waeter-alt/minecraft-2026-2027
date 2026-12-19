package fr.kodistan.interregne.client.rpg.classes;

import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.rpg.classes.ClasseRpg;

import java.util.List;

/**
 * UiShot targets of the class screen, name starting with {@code classes} (delegated from UiScenarios). Each opens
 * {@link EcranClasses} in one state at one frozen instant with fake data; nothing is sent to the server.
 * <ul>
 * <li>{@code classes}: every target below.</li>
 * <li>{@code classes-galerie}, {@code classes-galerie-survol} (Guerrier hovered), {@code classes-galerie-recu}
 * (Paladin received: « Les classes », « Offert »).</li>
 * <li>{@code classes-fiche-<id>}: each class's card, nothing received yet ({@code classes-fiche} = all eight).</li>
 * <li>{@code classes-deja}: another class's card once the Paladin was received (price at the city);
 * {@code classes-deja-offert}: the received class's own card (« ÉQUIPEMENT REÇU »).</li>
 * <li>{@code classes-confirme}, {@code classes-refus} (refusal banner in the card).</li>
 * <li>{@code classes-cadeau-<seconds>}: the gift at that instant ({@code classes-cadeau} = 0.9, 1.9, 2.75, 3.1, 4.5).</li>
 * </ul>
 */
public final class ClassesUiShots
{
    public static final String PREFIXE = "classes";
    private static final String[] INSTANTS = {"0.9", "1.9", "2.75", "3.1", "4.5"};

    private ClassesUiShots()
    {
    }

    public static void targets(final List<UiScenarios.Target> targets, final String spec)
    {
        final String arg = spec.length() > PREFIXE.length() ? spec.substring(PREFIXE.length() + 1) : "";
        final boolean tout = arg.isEmpty() || arg.equals("all");
        if (tout || arg.equals("galerie"))
        {
            cible(targets, "classes-galerie", EcranClasses.Etat.GALERIE, ClasseRpg.GUERRIER, null, 4, null, -1);
        }
        if (tout || arg.equals("galerie-survol"))
        {
            cible(targets, "classes-galerie-survol", EcranClasses.Etat.GALERIE, ClasseRpg.GUERRIER, null, 4, null, ClasseRpg.GUERRIER.ordinal());
        }
        if (tout || arg.equals("galerie-recu"))
        {
            cible(targets, "classes-galerie-recu", EcranClasses.Etat.GALERIE, ClasseRpg.PALADIN, ClasseRpg.PALADIN, 4, null, -1);
        }
        for (final ClasseRpg c : ClasseRpg.values())
        {
            if (tout || arg.equals("fiche") || arg.equals("fiche-" + c.id))
            {
                cible(targets, "classes-fiche-" + c.id, EcranClasses.Etat.FICHE, c, null, 2, null, -1);
            }
        }
        if (tout || arg.equals("deja"))
        {
            cible(targets, "classes-deja", EcranClasses.Etat.FICHE, ClasseRpg.ARCANE, ClasseRpg.PALADIN, 2, null, -1);
        }
        if (tout || arg.equals("deja-offert"))
        {
            cible(targets, "classes-deja-offert", EcranClasses.Etat.FICHE, ClasseRpg.PALADIN, ClasseRpg.PALADIN, 2, null, -1);
        }
        if (tout || arg.equals("confirme"))
        {
            cible(targets, "classes-confirme", EcranClasses.Etat.CONFIRME, ClasseRpg.VOLEUR, null, 2, null, -1);
        }
        if (tout || arg.equals("refus"))
        {
            cible(targets, "classes-refus", EcranClasses.Etat.FICHE, ClasseRpg.ARCHER, null, 2,
              fr.kodistan.interregne.rpg.classes.ClassesServeur.REFUS_ARENE, -1);
        }
        if (tout || arg.equals("cadeau"))
        {
            for (final String instant : INSTANTS)
            {
                cadeau(targets, instant);
            }
        }
        else if (arg.startsWith("cadeau-"))
        {
            cadeau(targets, arg.substring("cadeau-".length()));
        }
    }

    private static void cadeau(final List<UiScenarios.Target> targets, final String secondes)
    {
        final double t;
        try
        {
            t = Double.parseDouble(secondes);
        }
        catch (final NumberFormatException e)
        {
            return;
        }
        cible(targets, "classes-cadeau-" + secondes, EcranClasses.Etat.CADEAU, ClasseRpg.ARCANE, ClasseRpg.ARCANE, t, null, -1);
    }

    private static void cible(final List<UiScenarios.Target> targets, final String nom, final EcranClasses.Etat etat, final ClasseRpg classe,
      final ClasseRpg recue, final double secondes, final String refus, final int survol)
    {
        // A few ticks for the armour models and item textures to load
        targets.add(new UiScenarios.Target(nom, 4, () -> EcranClasses.figer(etat, classe, recue, 0, secondes, refus, survol),
          s -> s instanceof EcranClasses));
    }
}
