package fr.kodistan.interregne.client.dev.tuto;

import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.tutorial.FirstOpen;

import java.util.List;
import java.util.Optional;

/**
 * UiShot {@code tuto} targets of task E4 (chantier tutoriel-1b): skill tree (K). Only E4 writes here.
 * <p>
 * With the three of {@code UiScenarios} ({@code tuto-arbre-onglets}, {@code -classes}, {@code -points}), they cover every
 * sub-step of {@code SkillsWalk}: {@code screen=tuto:arbre} takes them all. Each opens the tree with its first-open walk
 * not yet seen; UiShot passes the explanations before the goal with « Suivant », as a player would.
 */
public final class ArbreShots
{
    private ArbreShots()
    {
    }

    public static void add(final UiScenarios.TutoTargets targets)
    {
        // 1st bubble: the tree's area lit, the bubble kept off its core
        targets.add("arbre", "zone", 40, ArbreShots::openSkillTree,
          UiScenarios.tutoSpec(UiScenarios.firstOpen(targets.colony(), FirstOpen.ARBRE), UiScenarios.lit(Anchors.SKILLS_ZONE), "zone de l'arbre"));
        // The XP sentence, without spotlight
        targets.add("arbre", "creatures", 40, ArbreShots::openSkillTree,
          new UiScenarios.Tuto(UiScenarios.firstOpen(targets.colony(), FirstOpen.ARBRE), s -> s.anchor() == null && s.text().contains("créatures"),
            "XP des créatures", List.of(), UiScenarios.Expect.BUBBLE, null, false));
        // The last sub-step, the action: the tab row lit without « Suivant »; UiShot then clicks the other tab
        targets.add("arbre", "autre", 40, ArbreShots::openSkillTree,
          UiScenarios.tutoSpec(UiScenarios.firstOpen(targets.colony(), FirstOpen.ARBRE), s -> !s.explain() && Anchors.SKILLS_TABS.equals(s.anchor()),
            "Ouvre l'autre arbre"));
    }

    /**
     * Opens Puffish Skills' tree as its key does, by reflection (not a compile dependency).
     */
    private static void openSkillTree()
    {
        try
        {
            final Class<?> mod = Class.forName("net.puffish.skillsmod.client.SkillsClientMod");
            final Object instance = mod.getMethod("getInstance").invoke(null);
            mod.getMethod("openScreen", Optional.class).invoke(instance, Optional.empty());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Puffish Skills' tree cannot be opened: " + e);
        }
    }
}
