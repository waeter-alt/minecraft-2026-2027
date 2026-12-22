package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.classes.RemiseAZero;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.puffish.skillsmod.api.Category;
import net.puffish.skillsmod.api.Skill;
import net.puffish.skillsmod.api.SkillsAPI;

import java.util.UUID;

/**
 * « Rembourser les points investis » on the skill tree: every spent point of both trees comes back, nothing is given when nothing
 * is spent, and a second click gains nothing. The Orb of Oblivion it replaces has no recipe left.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class RemiseAZeroTests
{
    private static final ResourceLocation SOURCE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "gametest");

    private RemiseAZeroTests()
    {
    }

    private static int restants(final ServerPlayer player, final ResourceLocation id)
    {
        return SkillsAPI.getCategory(id).orElseThrow().getPointsLeft(player);
    }

    @GameTest(template = "empty")
    public static void remiseAZeroRendToutUneSeuleFois(final GameTestHelper helper)
    {
        if (!RpgCompat.puffishSkills())
        {
            helper.fail("Pufferfish's Skills absent du dossier run/gametest/mods (lignes gametest de env/mods.txt, puis syncEnv)");
            return;
        }
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "arbre-zero"));
        for (final ResourceLocation id : RemiseAZero.CATEGORIES)
        {
            final Category categorie = SkillsAPI.getCategory(id).orElse(null);
            if (categorie == null)
            {
                helper.fail("catégorie " + id + " introuvable : Skill Tree RPG pas chargé ?");
                return;
            }
            categorie.unlock(player);
            categorie.addPoints(player, SOURCE, 3);
        }
        helper.assertTrue(RemiseAZero.rendre(player) == 0, "des points rendus alors que rien n'est investi");

        final int[] avant = new int[RemiseAZero.CATEGORIES.size()];
        int investis = 0;
        for (int i = 0; i < avant.length; i++)
        {
            final Category categorie = SkillsAPI.getCategory(RemiseAZero.CATEGORIES.get(i)).orElseThrow();
            avant[i] = categorie.getPointsLeft(player);
            categorie.streamSkills()
              .filter(s -> s.getState(player) == Skill.State.AFFORDABLE)
              .findFirst()
              .ifPresent(s -> s.unlock(player));
            helper.assertTrue(categorie.getSpentPoints(player) > 0, "préparation : aucun point investi dans " + categorie.getId());
            investis += categorie.getSpentPoints(player);
        }

        final int rendus = RemiseAZero.rendre(player);
        helper.assertTrue(rendus == investis, "rendus " + rendus + " pour " + investis + " investis");
        final int encore = RemiseAZero.rendre(player);
        helper.assertTrue(encore == 0, "le deuxième clic a rendu " + encore + " points");
        for (int i = 0; i < avant.length; i++)
        {
            final ResourceLocation id = RemiseAZero.CATEGORIES.get(i);
            final Category categorie = SkillsAPI.getCategory(id).orElseThrow();
            helper.assertTrue(categorie.getSpentPoints(player) == 0, id + " : des points restent investis");
            helper.assertTrue(restants(player, id) == avant[i], id + " : " + restants(player, id) + " points libres au lieu de " + avant[i]);
        }

        final ResourceLocation orbe = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "orb_of_oblivion");
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(orbe).isEmpty(), "l'Orbe d'oubli se fabrique encore");
        helper.succeed();
    }
}
