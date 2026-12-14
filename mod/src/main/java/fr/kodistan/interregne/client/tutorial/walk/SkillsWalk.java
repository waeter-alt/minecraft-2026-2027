package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.client.tutorial.SkillsTreeProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The skill tree's walk (key K, Duncan's point 15; conception tutoriel-1b, 2.13): what the tree is, its two tabs, the
 * classes, the points and XP, then one action that matches the text, « Ouvre l'autre arbre », which ends the visit.
 * <p>
 * Every sentence is true on this branch and on {@code feature/rpg-sorts-xp}, which Duncan plays together:
 * <ul>
 * <li>the levels are the player's: Puffish keeps them per player ({@code Experience.getLevel(ServerPlayer)});</li>
 * <li>two trees, one level each: two Puffish categories, {@code class_skills} and {@code weapon_skills}, each with its
 * own {@code experience.json} and its own curve;</li>
 * <li>one class at a time: {@code "exclusive_root": true} in the class category's {@code category.json} (Skill Tree
 * RPGs' jar), the eight roots listed in {@code docs/arene-pvp-et-progression.md} §7;</li>
 * <li>creatures give XP: the {@code puffish_skills:kill_entity} source of both {@code experience.json}, on both
 * branches. No sentence says it is the only source: the other branch adds the colony's XP.</li>
 * </ul>
 * « Un point par niveau » is not said: the jar's {@code category.json} has no points-per-level field, so nothing in the
 * data states it. Puffish's own labels (« Skills », « Points left ») are not ours and stay as they are.
 * <p>
 * Explanations only advance with « Suivant », so the category cannot change under the visit: a click on a tab is refused
 * until the last sub-step asks for it. When Puffish's screen cannot be read ({@link SkillsTreeProbe#available}), the
 * bubbles stay without spotlight and the last one only says where the other tab is.
 * <p>
 * The first bubble lights the tree's centre around the start node, not its whole area ({@link Anchors#SKILLS_ZONE}): lit
 * whole, the area left the bubble no room but on the skills it presents.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SkillsWalk
{
    private static final Predicate<Screen> SKILLS = SkillsTreeProbe::isSkillsScreen;

    private SkillsWalk()
    {
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event)
    {
        Walks.register(Walks.ARBRE, context -> steps());
    }

    static List<GuideStep> steps()
    {
        final Screen screen = Minecraft.getInstance().screen;
        final boolean readable = SkillsTreeProbe.isSkillsScreen(screen) && SkillsTreeProbe.available(screen);
        final boolean tabs = readable && SkillsTreeProbe.categoryCount(screen) > 1;
        final boolean inClasses = readable && SkillsTreeProbe.CLASS_CATEGORY.equals(SkillsTreeProbe.category(screen));

        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.explain(SKILLS, readable ? Anchors.SKILLS_ZONE : null,
          "L'arbre de compétences de ton personnage. Ses niveaux sont les tiens : ce n'est ni le niveau de ta colonie ni celui de ton hôtel de ville."));
        steps.add(GuideStep.explain(SKILLS, tabs ? Anchors.SKILLS_TABS : null,
          "Deux arbres, un par onglet : les classes et les armes. Chacun a son propre niveau."));
        steps.add(GuideStep.explain(SKILLS, null, (inClasses ? "Dans cet arbre" : "Dans l'arbre des classes")
          + ", chaque racine est une classe : arcane, feu, givre, archer, paladin, prêtre, voleur, guerrier. En choisir une ferme les autres."));
        steps.add(GuideStep.explain(SKILLS, readable ? Anchors.SKILLS_POINTS : null, "Ici, tes points à dépenser et ta barre d'XP."));
        steps.add(GuideStep.explain(SKILLS, null, "Battre des créatures te rapporte de l'XP."));
        if (tabs)
        {
            steps.add(GuideStep.action(SKILLS, Anchors.SKILLS_TABS, "Ouvre l'autre arbre.", () -> {
                final Screen open = Minecraft.getInstance().screen;
                return open != null && SkillsTreeProbe.categoryChanged(open);
            }));
        }
        else
        {
            // The tab change cannot be seen: the bubble alone says where the other tree is
            steps.add(GuideStep.explain(SKILLS, null, "L'autre arbre s'ouvre par son onglet, en haut à gauche."));
        }
        return steps;
    }
}
