package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import net.spell_engine.internals.container.SpellContainerSource;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Two paths of the class tree at once (our category.json lifts Skill Tree RPG's {@code exclusive_root}): warrior and fire
 * both open, the spells of both are on the player, two full paths (16 points each) fit under the 32 point cap, a third is refused, and the button gives
 * everything back.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class DoubleClasseTests
{
    private static final ResourceLocation CLASSE = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "class_skills");
    private static final ResourceLocation SOURCE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "gametest");
    private static final int PLAFOND = 32;

    private DoubleClasseTests()
    {
    }

    private static JsonObject lire(final GameTestHelper helper, final String fichier)
    {
        final ResourceLocation id = ResourceLocation.fromNamespaceAndPath("skill_tree_rpgs", "puffish_skills/categories/class_skills/" + fichier);
        try (Reader reader = helper.getLevel().getServer().getResourceManager().openAsReader(id))
        {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
        catch (final IOException e)
        {
            throw new IllegalStateException(id + " illisible", e);
        }
    }

    /** The nodes of the path starting at that root, nearest first. */
    private static List<String> voie(final JsonObject skills, final JsonObject connections, final String racine)
    {
        final Map<String, List<String>> voisins = new HashMap<>();
        for (final Map.Entry<String, JsonElement> sens : connections.getAsJsonObject("normal").entrySet())
        {
            for (final JsonElement paire : sens.getValue().getAsJsonArray())
            {
                final String a = paire.getAsJsonArray().get(0).getAsString();
                final String b = paire.getAsJsonArray().get(1).getAsString();
                voisins.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
                voisins.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
            }
        }
        final String depart = skills.entrySet().stream()
          .filter(e -> racine.equals(e.getValue().getAsJsonObject().get("definition").getAsString()))
          .findFirst().orElseThrow().getKey();
        final List<String> ordre = new ArrayList<>();
        final Set<String> vus = new HashSet<>(Set.of(depart));
        final ArrayDeque<String> file = new ArrayDeque<>(vus);
        while (!file.isEmpty())
        {
            final String n = file.poll();
            ordre.add(n);
            voisins.getOrDefault(n, List.of()).forEach(v -> {
                if (vus.add(v))
                {
                    file.add(v);
                }
            });
        }
        return ordre;
    }

    private static boolean prendre(final Category categorie, final ServerPlayer player, final String id)
    {
        final Skill skill = categorie.getSkill(id).orElseThrow();
        if (skill.getState(player) != Skill.State.AFFORDABLE)
        {
            return false;
        }
        skill.unlock(player);
        return true;
    }

    private static boolean sorts(final ServerPlayer player, final String nom)
    {
        return ((SpellContainerSource.Owner) player).serverSideSpellContainers().values().stream()
          .flatMap(c -> c.spell_ids().stream())
          .anyMatch(s -> s.contains(nom));
    }

    @GameTest(template = "empty")
    public static void deuxVoiesOuvertesSousLeMemePlafond(final GameTestHelper helper)
    {
        if (!RpgCompat.puffishSkills() || !RpgCompat.spellEngine())
        {
            helper.fail("Pufferfish's Skills ou Spell Engine absent du dossier run/gametest/mods (env/mods.txt, puis syncEnv)");
            return;
        }
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "double-classe"));
        final Category categorie = SkillsAPI.getCategory(CLASSE).orElseThrow();
        categorie.unlock(player);
        categorie.addPoints(player, SOURCE, 60);

        final JsonObject skills = lire(helper, "skills.json");
        final JsonObject connections = lire(helper, "connections.json");
        final List<String> guerrier = voie(skills, connections, "warrior_root");
        final List<String> feu = voie(skills, connections, "fire_root");
        helper.assertTrue(prendre(categorie, player, guerrier.get(0)), "racine du guerrier refusée");
        helper.assertTrue(prendre(categorie, player, feu.get(0)), "racine du feu fermée par celle du guerrier : notre category.json ne gagne pas");

        final List<String> givre = voie(skills, connections, "frost_root");
        helper.assertTrue(prendre(categorie, player, givre.get(0)), "racine du givre refusée avant le plafond");
        for (int i = 1; i < Math.max(guerrier.size(), Math.max(feu.size(), givre.size())); i++)
        {
            if (i < guerrier.size())
            {
                prendre(categorie, player, guerrier.get(i));
            }
            if (i < feu.size())
            {
                prendre(categorie, player, feu.get(i));
            }
            if (i < givre.size())
            {
                prendre(categorie, player, givre.get(i));
            }
        }
        helper.assertTrue(categorie.getSpentPoints(player) == PLAFOND, "points placés : " + categorie.getSpentPoints(player) + " au lieu de " + PLAFOND);
        helper.assertTrue(sorts(player, "warrior"), "aucun sort du guerrier");
        helper.assertTrue(sorts(player, "fire"), "aucun sort du feu");

        final int rendus = RemiseAZero.rendre(player);
        helper.assertTrue(rendus == PLAFOND, "rendus " + rendus + " au lieu de " + PLAFOND);
        helper.assertTrue(categorie.getSpentPoints(player) == 0, "des points restent placés");
        helper.assertTrue(!sorts(player, "warrior") && !sorts(player, "fire"), "des sorts de l'arbre restent après la remise à zéro");
        helper.succeed();
    }
}
