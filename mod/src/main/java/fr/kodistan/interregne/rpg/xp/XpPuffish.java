package fr.kodistan.interregne.rpg.xp;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.puffish.skillsmod.api.SkillsAPI;

import java.util.List;

/**
 * The only place colony XP touches Pufferfish's Skills. Loaded only from {@link XpColonie} after it checked the mod is
 * there, so no Puffish type leaks into a signature.
 * <p>
 * Like the combat XP (our experience.json, PR #149), every gain goes to both Skill Tree categories; a category the player
 * has not unlocked is skipped.
 */
public final class XpPuffish
{
    public static final List<ResourceLocation> CATEGORIES = List.of(
      ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills"),
      ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "weapon_skills"));

    private XpPuffish()
    {
    }

    /** Adds {@code xp} to each unlocked category of {@code joueur}; returns in how many it landed. */
    public static int donner(final ServerPlayer joueur, final int xp, final String raison)
    {
        if (joueur == null || xp <= 0)
        {
            return 0;
        }
        int categories = 0;
        for (final ResourceLocation id : CATEGORIES)
        {
            final var categorie = SkillsAPI.getCategory(id);
            if (categorie.isEmpty() || !categorie.get().isUnlocked(joueur))
            {
                continue;
            }
            final var experience = categorie.get().getExperience();
            if (experience.isPresent())
            {
                experience.get().addTotal(joueur, xp);
                categories++;
            }
        }
        InterregneMod.LOGGER.info("XP de colonie : +{} pour {} ({}), {} arbre(s)", xp, joueur.getGameProfile().getName(), raison, categories);
        return categories;
    }
}
