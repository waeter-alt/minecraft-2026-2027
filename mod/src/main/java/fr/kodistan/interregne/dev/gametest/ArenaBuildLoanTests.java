package fr.kodistan.interregne.dev.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDeath;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.build.ArenaBuild;
import fr.kodistan.interregne.arena.build.ArenaBuildEffects;
import fr.kodistan.interregne.arena.build.ArenaBuildLoan;
import fr.kodistan.interregne.arena.build.ArenaBuilds;
import fr.kodistan.interregne.rpg.classes.RemiseAZero;
import fr.kodistan.interregne.rpg.liaison.PlacesArme;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.puffish.skillsmod.api.Category;
import net.puffish.skillsmod.api.Skill;
import net.puffish.skillsmod.api.SkillsAPI;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.internals.target.SpellTarget;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * A lent build with the real RPG mods: its spells, bonuses and modifiers are the only ones at work, the player's skill tree
 * comes back untouched, a change leaves nothing behind, and the bonus of a kill works in an arena that cancels deaths.
 * Mock players (ArenaSessionTests) are ticked by hand: Spell Engine reads its containers in the player's tick.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaBuildLoanTests
{
    private static final String BATCH = "arene_builds_pret";
    private static final ResourceLocation SOURCE = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "gametest");
    private static final String FRENESIE = "skill_tree_rpgs:warrior_tier_1_passive_1";

    private ArenaBuildLoanTests()
    {
    }

    private static ArenaBuild build(final String id)
    {
        final ArenaBuild build = ArenaBuilds.get(id);
        if (build == null)
        {
            throw new GameTestAssertException("build absent : " + id);
        }
        return build;
    }

    private static SpellContainerSource.Owner owner(final Player player)
    {
        return (SpellContainerSource.Owner) player;
    }

    private static List<String> ids(final List<Holder<Spell>> spells)
    {
        return spells.stream().map(Holder::getRegisteredName).sorted().toList();
    }

    private static Holder<Spell> spell(final ServerPlayer player, final String id)
    {
        return SpellRegistry.from(player.level()).getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new GameTestAssertException("sort absent : " + id));
    }

    private static Holder<MobEffect> effect(final String id)
    {
        return BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(id)).orElseThrow(() -> new GameTestAssertException("effet absent : " + id));
    }

    /** The ids of the modifiers the skill tree put on the player's attributes, effects aside. */
    private static Set<String> treeAttributes(final ServerPlayer player)
    {
        final Set<String> found = new TreeSet<>();
        for (final Holder<Attribute> attribute : BuiltInRegistries.ATTRIBUTE.holders().toList())
        {
            final AttributeInstance instance = player.getAttributes().hasAttribute(attribute) ? player.getAttribute(attribute) : null;
            if (instance != null)
            {
                for (final AttributeModifier modifier : instance.getModifiers())
                {
                    if (Set.of("puffish_skills", "skill_tree_rpgs").contains(modifier.id().getNamespace()) && !BuiltInRegistries.MOB_EFFECT.containsKey(modifier.id()))
                    {
                        found.add(attribute.getRegisteredName() + " " + modifier.id() + " " + modifier.amount() + " " + modifier.operation());
                    }
                }
            }
        }
        return found;
    }

    private static List<?> conditionals(final ServerPlayer player)
    {
        try
        {
            return (List<?>) Class.forName("net.skill_tree_rpgs.attributes.ConditionalAttributeHolder").getMethod("getConditionalModifiers").invoke(player);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    /** All the skill tree does to a player now, order aside. */
    private record Tree(Map<String, SpellContainer> spells, Set<String> attributes, Set<String> conditionals, List<Integer> spent)
    {
        static Tree of(final ServerPlayer player)
        {
            return new Tree(new TreeMap<>(owner(player).serverSideSpellContainers()), treeAttributes(player),
              ArenaBuildLoanTests.conditionals(player).stream().map(Object::toString).collect(Collectors.toCollection(TreeSet::new)),
              RemiseAZero.CATEGORIES.stream().map(id -> SkillsAPI.getCategory(id).orElseThrow().getSpentPoints(player)).toList());
        }
    }

    /** Spends one point in this tree, if any node can be bought; false otherwise. */
    private static boolean spend(final ServerPlayer player, final ResourceLocation tree)
    {
        final Category category = SkillsAPI.getCategory(tree).orElseThrow();
        category.addPoints(player, SOURCE, 1);
        final Skill next = category.streamSkills().filter(skill -> skill.getState(player) == Skill.State.AFFORDABLE).findFirst().orElse(null);
        if (next != null)
        {
            next.unlock(player);
        }
        return next != null;
    }

    private static void isolated(final GameTestHelper helper, final ServerPlayer player, final String when)
    {
        helper.assertTrue(owner(player).serverSideSpellContainers().keySet().equals(Set.of(ArenaBuildLoan.CLE)),
          when + " : sorts de l'arbre encore là " + owner(player).serverSideSpellContainers().keySet());
        helper.assertTrue(treeAttributes(player).isEmpty(), when + " : attributs de l'arbre encore là " + treeAttributes(player));
        helper.assertTrue(conditionals(player).isEmpty(), when + " : bonus conditionnels encore là");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What is lent

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void everyBuildWorksWithItsSpellsAndItsBonusesOnly(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        final List<String> faults = new ArrayList<>();
        for (final ArenaBuild build : ArenaBuilds.all())
        {
            for (int niveau = 1; niveau <= ArenaBuild.NIVEAU_MAX; niveau++)
            {
                ArenaBuildLoan.apply(player, build, niveau);
                player.doTick();
                final String what = build.id() + " niveau " + niveau;
                final SpellContainerSource.Result worn = SpellContainerSource.getSpellsOf(player);
                final PlacesArme places = PlacesArme.de(player.getMainHandItem());
                final List<String> shown = new ArrayList<>(places.natifs());
                shown.addAll(places.lies());
                if (places.natifs().size() > 1 || !shown.equals(build.sorts()) || !ids(worn.actives()).equals(build.sorts().stream().sorted().toList()))
                {
                    faults.add(what + " : sorts " + ids(worn.actives()) + ", barre " + places);
                }
                final List<String> lent = new ArrayList<>(ids(worn.passives()));
                lent.addAll(ids(worn.modifiers()));
                final List<String> expected = build.prets(niveau).stream().sorted().toList();
                if (!lent.stream().sorted().toList().equals(expected))
                {
                    faults.add(what + " : bonus et améliorations " + lent + " au lieu de " + expected);
                }
                for (final Map.Entry<String, String> copy : build.bonusNiveau2().entrySet())
                {
                    if (niveau == 2 ? lent.contains(copy.getKey()) || !lent.contains(copy.getValue()) : lent.contains(copy.getValue()) || !lent.contains(copy.getKey()))
                    {
                        faults.add(what + " : original et copie de " + copy.getKey() + " mélangés");
                    }
                }
            }
        }
        ArenaBuildLoan.clear(player);
        player.doTick();
        final SpellContainerSource.Result after = SpellContainerSource.getSpellsOf(player);
        leave(player);
        helper.assertTrue(faults.isEmpty(), String.join("\n", faults));
        helper.assertTrue(after.actives().isEmpty() && after.passives().isEmpty() && after.modifiers().isEmpty(), "sorts restés après le retrait : " + after);
        helper.succeed();
    }

    /**
     * Each copy is its original but for one value, and never fires a stash of its own: the stashes hang on the effect, for
     * every player of the server, so a copy that fired too would double the original's damage, out of the arena as well.
     */
    @GameTest(template = "empty", batch = BATCH)
    public static void theSecondLevelCopiesOnlyChangeTheirValue(final GameTestHelper helper)
    {
        final Set<String> allowed = Set.of("chance", "duration", "amplifier", "effect_id", "time_to_live_seconds", "ricochet", "health_percent_below");
        final Map<String, String> copies = new TreeMap<>();
        for (final ArenaBuild build : ArenaBuilds.all())
        {
            build.bonusNiveau2().forEach((original, copy) -> copies.put(copy, original));
            if (build.bonusAjoute().startsWith("interregne:"))
            {
                copies.put(build.bonusAjoute(), "skill_tree_rpgs:" + build.bonusAjoute().replace("interregne:arene/", "").replace("_n2", ""));
            }
        }
        final List<String> faults = new ArrayList<>();
        copies.forEach((copy, original) -> {
            final List<String> changes = new ArrayList<>();
            final JsonElement ours = file(helper, copy);
            compare("", file(helper, original), ours, changes);
            InterregneMod.LOGGER.info("Bonus de niveau 2 {} : {}", copy, changes);
            changes.removeIf(change -> change.startsWith("/deliver/stash_effect/triggers"));
            final Set<String> fields = changes.stream().map(change -> change.substring(change.lastIndexOf('/', change.indexOf(' ')) + 1, change.indexOf(' ')))
              .collect(Collectors.toSet());
            if (fields.size() != 1 || !allowed.containsAll(fields))
            {
                faults.add(copy + " : " + changes);
            }
            final JsonElement deliver = ours.getAsJsonObject().get("deliver");
            if (deliver != null && deliver.getAsJsonObject().has("stash_effect"))
            {
                for (final JsonElement trigger : deliver.getAsJsonObject().getAsJsonObject("stash_effect").getAsJsonArray("triggers"))
                {
                    if (trigger.getAsJsonObject().get("chance").getAsFloat() >= 0)
                    {
                        faults.add(copy + " : sa réserve se déclenche en plus de celle de l'original");
                    }
                }
            }
        });
        // The bonus that refills the rogue's spells names a list the rogue mod does not have: our level 1 only puts that right
        final List<String> repair = new ArrayList<>();
        compare("", file(helper, "skill_tree_rpgs:rogue_tier_3_passive_2"), file(helper, "interregne:arene/rogue_tier_3_passive_2_n1"), repair);
        helper.assertTrue(repair.size() == 1 && repair.getFirst().contains("#rogues:spell_book/rogue"), "Préparation : " + repair);
        // Same for the archer's: its condition is a name the skill tree never registers
        repair.clear();
        compare("", file(helper, "skill_tree_rpgs:archer_tier_1_passive_2"), file(helper, "interregne:arene/archer_tier_1_passive_2_n1"), repair);
        helper.assertTrue(!repair.isEmpty() && repair.stream().allMatch(ligne -> ligne.contains("entity_predicate")), "Rythme : " + repair);
        helper.assertTrue(copies.size() == 32, copies.size() + " copies au lieu de 32");
        helper.assertTrue(faults.isEmpty(), String.join("\n", faults));
        helper.succeed();
    }

    private static JsonElement file(final GameTestHelper helper, final String id)
    {
        final ResourceLocation spell = ResourceLocation.parse(id);
        try (Reader reader = helper.getLevel().getServer().getResourceManager().openAsReader(spell.withPath("spell/" + spell.getPath() + ".json")))
        {
            return JsonParser.parseReader(reader);
        }
        catch (final IOException e)
        {
            throw new GameTestAssertException(id + " illisible : " + e);
        }
    }

    private static void compare(final String path, final JsonElement before, final JsonElement after, final List<String> changes)
    {
        if (before != null && after != null && before.isJsonObject() && after.isJsonObject())
        {
            final Set<String> keys = new TreeSet<>(before.getAsJsonObject().keySet());
            keys.addAll(after.getAsJsonObject().keySet());
            keys.forEach(key -> compare(path + "/" + key, before.getAsJsonObject().get(key), after.getAsJsonObject().get(key), changes));
        }
        else if (before != null && after != null && before.isJsonArray() && after.isJsonArray() && before.getAsJsonArray().size() == after.getAsJsonArray().size())
        {
            for (int i = 0; i < before.getAsJsonArray().size(); i++)
            {
                compare(path, before.getAsJsonArray().get(i), after.getAsJsonArray().get(i), changes);
            }
        }
        else if (before == null || !before.equals(after))
        {
            changes.add(path + " " + before + " -> " + after);
        }
    }

    /** The four bonuses whose strength is the effect's own: ours is given, at our value, and never the original with it. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theFourStrongerEffectsGiveTheirValue(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        stronger(helper, player, "archer_precision", "archer_tier_1_passive_2", "rhythm", ArenaBuildEffects.RYTHME, "ranged_weapon:haste", 0.08);
        stronger(helper, player, "archer_precision", "archer_tier_2_passive_1", "rhythm", ArenaBuildEffects.RYTHME, "ranged_weapon:haste", 0.08);
        stronger(helper, player, "paladin_justicier", "paladin_tier_1_passive_2", "vengeance", ArenaBuildEffects.VENGEANCE, "minecraft:generic.attack_damage", 0.08);
        stronger(helper, player, "pretre_soigneur", "priest_tier_1_passive_1", "healing_focus", ArenaBuildEffects.CONCENTRATION_DE_SOIN, "spell_engine:healing_taken", 0.08);
        stronger(helper, player, "guerrier_berserker", "warrior_tier_1_passive_1", "killing_spree", ArenaBuildEffects.FRENESIE_MEURTRIERE, "minecraft:generic.attack_damage", 0.15);
        stronger(helper, player, "guerrier_gladiateur", "warrior_tier_1_passive_1", "killing_spree", ArenaBuildEffects.FRENESIE_MEURTRIERE, "minecraft:generic.attack_damage", 0.15);
        leave(player);
        helper.succeed();
    }

    private static void stronger(final GameTestHelper helper, final ServerPlayer player, final String build, final String bonus, final String original,
      final Holder<MobEffect> ours, final String attribute, final double value)
    {
        ArenaBuildLoan.apply(player, build(build), 2);
        // The bonus may have just fired for the build before: a second of cooldown of its own
        for (int i = 0; i < 25; i++)
        {
            player.doTick();
        }
        final Holder<Spell> copy = spell(player, "interregne:arene/" + bonus + "_n2");
        SpellExecution.performSpell(player.level(), player, copy, SpellTarget.SearchResult.of(player), SpellCast.Action.TRIGGER, 1);
        final String what = build + ", " + bonus;
        helper.assertTrue(player.hasEffect(ours), what + " : notre effet n'est pas donné");
        helper.assertFalse(player.hasEffect(effect("skill_tree_rpgs:" + original)), what + " : l'effet d'origine est donné aussi");
        final Holder<Attribute> holder = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(attribute)).orElseThrow();
        final AttributeModifier one = player.getAttribute(holder).getModifier(ResourceLocation.parse(ours.getRegisteredName()));
        helper.assertTrue(one != null && Math.abs(one.amount() - value) < 1e-6, what + " : " + one + " au lieu de " + value);
        helper.assertTrue(ours.value().getDescriptionId().equals("effect.skill_tree_rpgs." + original), what + " : nom " + ours.value().getDescriptionId());
        ArenaBuildLoan.tick(player.server);
        helper.assertTrue(player.getAttribute(holder).getModifier(one.id()) != null, what + " : ôté avec l'arbre");
        ArenaBuildLoan.clear(player);
        helper.assertFalse(player.hasEffect(ours), what + " : reste après le retrait");
        helper.assertTrue(player.getAttribute(holder).getModifier(one.id()) == null, what + " : son attribut reste après le retrait");
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The player's own skill tree

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void theSkillTreeComesBackAsItWas(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        final List<ResourceLocation> trees = RemiseAZero.CATEGORIES;
        trees.forEach(id -> SkillsAPI.getCategory(id).orElseThrow().unlock(player));
        // Nodes of both trees, until one of each kind of reward is there: the match needs some left to buy
        for (int i = 0; i < 60 && (conditionals(player).isEmpty() || treeAttributes(player).isEmpty() || owner(player).serverSideSpellContainers().isEmpty()); i++)
        {
            trees.forEach(id -> spend(player, id));
        }
        helper.assertFalse(conditionals(player).isEmpty(), "préparation : aucun nœud conditionnel acquis");
        final ItemStack weapon = matching(player);
        helper.assertFalse(weapon.isEmpty(), "préparation : aucune arme n'active le nœud conditionnel");
        player.doTick();
        final Tree before = Tree.of(player);
        helper.assertTrue(!before.spells().isEmpty() && before.attributes().stream().anyMatch(id -> id.contains(" puffish_skills:"))
          && before.attributes().stream().anyMatch(id -> id.contains(" skill_tree_rpgs:")), "préparation : il manque une sorte de récompense : " + before);

        ArenaBuildLoan.apply(player, build("feu_meteore"), 1);
        isolated(helper, player, "au prêt");
        player.doTick();
        isolated(helper, player, "un tick après");

        // A point spent in the middle of a match: back at once, gone at the next tick, still spent in the saved tree
        int spent = 0;
        for (int i = 0; i < 12; i++)
        {
            for (final ResourceLocation id : trees)
            {
                spent += spend(player, id) ? 1 : 0;
            }
        }
        final int bought = spent;
        helper.assertTrue(bought > 0, "aucun point dépensé en match");
        final boolean back = owner(player).serverSideSpellContainers().size() > 1 || !treeAttributes(player).isEmpty() || !conditionals(player).isEmpty();
        helper.assertTrue(back, "puffish ne remet rien : le balayage n'est pas éprouvé");
        helper.runAfterDelay(2, () -> {
            isolated(helper, player, "après un point dépensé");
            player.doTick();
            // Everything given again at once, as a level or a reload does
            SkillsAPI.updateRewards(player, reward -> true);
            helper.runAfterDelay(2, () -> {
                isolated(helper, player, "après toutes les récompenses redonnées");
                // The points of the match taken out of the comparison: the same tree, given anew
                ArenaBuildLoan.clear(player);
                player.getInventory().clearContent();
                player.setItemInHand(InteractionHand.MAIN_HAND, weapon.copy());
                player.doTick();
                final Tree after = Tree.of(player);
                SkillsAPI.updateRewards(player, reward -> true);
                player.doTick();
                helper.assertTrue(after.equals(Tree.of(player)), "l'arbre rendu n'est pas entier :\n" + after + "\nau lieu de\n" + Tree.of(player));
                helper.assertTrue(after.spells().entrySet().containsAll(before.spells().entrySet()) && after.attributes().containsAll(before.attributes())
                  && after.conditionals().containsAll(before.conditionals()), "l'arbre a perdu quelque chose :\n" + after + "\navant :\n" + before);
                helper.assertTrue(after.spent().stream().mapToInt(Integer::intValue).sum() == before.spent().stream().mapToInt(Integer::intValue).sum() + bought,
                  "points investis : " + after.spent() + " après " + before.spent());

                // Without a point spent meanwhile: exactly the same, twice over
                for (int i = 0; i < 2; i++)
                {
                    ArenaBuildLoan.apply(player, build("guerrier_berserker"), 2);
                    player.doTick();
                    isolated(helper, player, "au deuxième prêt");
                    ArenaBuildLoan.clear(player);
                    ArenaBuildLoan.clear(player);
                    player.getInventory().clearContent();
                    player.setItemInHand(InteractionHand.MAIN_HAND, weapon.copy());
                    player.doTick();
                    helper.assertTrue(Tree.of(player).equals(after), "arbre différent après :\n" + Tree.of(player) + "\navant :\n" + after);
                }
                leave(player);
                helper.succeed();
            });
        });
    }

    /** Puts in the player's hand the first item that wakes a conditional node, and returns it. */
    private static ItemStack matching(final ServerPlayer player)
    {
        for (final net.minecraft.world.item.Item item : BuiltInRegistries.ITEM)
        {
            final ItemStack stack = new ItemStack(item);
            if (stack.getMaxStackSize() != 1)
            {
                continue;
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            player.doTick();
            if (treeAttributes(player).stream().anyMatch(id -> id.contains(" skill_tree_rpgs:")))
            {
                // A copy: the loan puts the one in hand away in the bag, which empties that stack
                return stack.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    /** What the sweep of each tick costs for a full arena: written in the log, read in the report. */
    @GameTest(template = "empty", batch = "arene_builds_pret_cout", timeoutTicks = 100)
    public static void theSweepOfTwentyPlayersIsCheap(final GameTestHelper helper)
    {
        final List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 20; i++)
        {
            final ServerPlayer player = player(helper);
            ArenaBuildLoan.apply(player, ArenaBuilds.all().get(i % 16), 2);
            player.doTick();
            players.add(player);
        }
        for (int i = 0; i < 2000; i++)
        {
            ArenaBuildLoan.tick(helper.getLevel().getServer());
        }
        final int rounds = 500;
        final long start = System.nanoTime();
        for (int i = 0; i < rounds; i++)
        {
            ArenaBuildLoan.tick(helper.getLevel().getServer());
        }
        final double ms = (System.nanoTime() - start) / 1e6 / rounds;
        InterregneMod.LOGGER.info("Builds prêtés : balayage de 20 joueurs en {} ms par tick", String.format(java.util.Locale.ROOT, "%.4f", ms));
        for (final ServerPlayer player : players)
        {
            ArenaBuildLoan.clear(player);
            leave(player);
        }
        // Wide of the 0.1 ms aimed at: a busy machine must not fail the suite
        helper.assertTrue(ms < 1, "balayage de 20 joueurs : " + ms + " ms par tick");
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // A change leaves nothing

    private static void cast(final GameTestHelper helper, final ServerPlayer player, final String id)
    {
        final Holder<Spell> spell = spell(player, id);
        SpellExecution.performSpell(player.level(), player, spell, SpellTarget.SearchResult.of(player), SpellCast.Action.RELEASE, 1);
        helper.assertTrue(((SpellCaster.Player) player).getCooldownManager().isCoolingDown(spell), id + " n'est pas parti");
    }

    /** Everything around that is neither a player nor an item, by type. */
    private static List<String> around(final ServerPlayer player)
    {
        return player.level().getEntitiesOfClass(Entity.class, new AABB(player.blockPosition()).inflate(12), entity -> !(entity instanceof Player) && !(entity instanceof ItemEntity))
                 .stream().map(entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()).sorted().toList();
    }

    @GameTest(template = "empty", batch = "arene_builds_pret_menage", timeoutTicks = 200)
    public static void aChangeOfBuildLeavesNoShieldBannerNorWolf(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        for (final BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-5, -1, -5), player.blockPosition().offset(5, -1, 5)))
        {
            player.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        final List<String> empty = around(player);
        final Set<String> unseen = new HashSet<>(List.of("archers:spirit_wolf", "paladins:battle_banner", "paladins:barrier", "rogues:bear_trap",
          "wizards:fire_hydra", "wizards:frost_elemental", "wizards:arcane_emitter", "paladins:lightwell", "spell_engine:spell_area_effect"));

        // What the arena gives, and what an enemy did: neither is the build's
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 1));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 1));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 600, 1));
        player.addEffect(new MobEffectInstance(effect("rogues:shatter"), 600, 0));

        ArenaBuildLoan.apply(player, build("givre_controle"), 2);
        player.doTick();
        cast(helper, player, "wizards:frost_shield");
        helper.assertTrue(player.hasEffect(effect("wizards:frost_shield")), "bouclier de givre pas posé");

        ArenaBuildLoan.apply(player, build("paladin_gardien"), 2);
        helper.assertFalse(player.hasEffect(effect("wizards:frost_shield")), "le bouclier de givre suit le joueur dans le build suivant");
        player.doTick();
        cast(helper, player, "paladins:divine_protection");
        cast(helper, player, "paladins:battle_banner");
        player.addEffect(new MobEffectInstance(effect("paladins:battle_banner"), 600, 0));
        final List<String[]> others = List.of(new String[] {"archer_meute", "archers:spirit_wolf", "archers:entangling_roots"},
          new String[] {"pretre_chatiment", "paladins:barrier"}, new String[] {"pretre_soigneur", "paladins:lightwell"}, new String[] {"voleur_piegeur", "rogues:bear_trap"},
          new String[] {"feu_meteore", "wizards:fire_hydra"}, new String[] {"feu_brasier", "wizards:fire_wall"}, new String[] {"givre_ricochet", "wizards:frost_elemental"},
          new String[] {"arcane_artillerie", "wizards:arcane_barrage"});
        next(helper, player, others, 0, empty, unseen);
    }

    /** What the last build put down stands a few ticks later; the next build is taken, and it is gone. */
    private static void next(final GameTestHelper helper, final ServerPlayer player, final List<String[]> others, final int index, final List<String> empty,
      final Set<String> unseen)
    {
        helper.runAfterDelay(6, () -> {
            final List<String> placed = new ArrayList<>(around(player));
            empty.forEach(placed::remove);
            helper.assertFalse(placed.isEmpty(), "rien de posé avant le changement n° " + index);
            unseen.removeAll(placed);
            if (index == others.size())
            {
                ArenaBuildLoan.clear(player);
            }
            else
            {
                ArenaBuildLoan.apply(player, build(others.get(index)[0]), 2);
            }
            helper.assertTrue(around(player).equals(empty), "restent après le changement n° " + index + " : " + around(player) + ", posés : " + placed);
            for (final String id : List.of("paladins:divine_protection", "paladins:battle_banner", "wizards:frost_shield"))
            {
                helper.assertFalse(player.hasEffect(effect(id)), id + " reste après le changement");
            }
            helper.assertTrue(player.hasEffect(MobEffects.DAMAGE_RESISTANCE) && player.hasEffect(MobEffects.MOVEMENT_SPEED), "bonus de l'arène retiré");
            helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && player.hasEffect(effect("rogues:shatter")), "changer de build soigne");
            if (index == others.size())
            {
                helper.assertTrue(((SpellCaster.Player) player).getCooldownManager().isCoolingDown(spell(player, "archers:spirit_wolf")), "recharges remises à zéro");
                leave(player);
                helper.assertTrue(unseen.isEmpty(), "jamais posés, donc pas éprouvés : " + unseen);
                helper.succeed();
                return;
            }
            player.doTick();
            for (int i = 1; i < others.get(index).length; i++)
            {
                cast(helper, player, others.get(index)[i]);
            }
            next(helper, player, others, index + 1, empty, unseen);
        });
    }

    /**
     * Under « Mon équipement » no build is worn, and the player casts their own spells: what they left must go at the
     * counter too, or they would leave with it on top of the build.
     */
    @GameTest(template = "empty", batch = "arene_builds_pret_perso", timeoutTicks = 200)
    public static void takingABuildLeavesNothingOfTheOwnEquipment(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        for (final BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-5, -1, -5), player.blockPosition().offset(5, -1, 5)))
        {
            player.level().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        final List<String> empty = around(player);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 1));
        player.addEffect(new MobEffectInstance(effect("rogues:shatter"), 600, 0));
        helper.assertTrue(ArenaBuildLoan.worn(player) == null, "préparation : un build est déjà porté");
        final List<String> first = List.of("paladins:battle_banner", "archers:spirit_wolf");
        ownSpells(helper, player, first);
        cast(helper, player, "wizards:frost_shield");
        helper.assertTrue(player.hasEffect(effect("wizards:frost_shield")), "bouclier de givre pas posé");
        helper.runAfterDelay(6, () -> {
            standing(helper, player, empty, first);
            final SpellCaster.Player caster = (SpellCaster.Player) player;
            caster.getInteractor().setProcess(new SpellCast.Process(player, spell(player, "wizards:arcane_evocation"), player.getMainHandItem().getItem(), 1, 100,
              player.level().getGameTime()));
            helper.assertTrue(caster.isCastingSpell(), "préparation : pas d'incantation");
            ArenaBuildLoan.apply(player, build("paladin_gardien"), 1);
            helper.assertFalse(caster.isCastingSpell(), "l'incantation de son équipement continue dans le build");
            helper.assertFalse(player.hasEffect(effect("wizards:frost_shield")), "le bouclier de givre suit le joueur dans le build");
            gone(helper, player, empty, "en prenant un build");
            isolated(helper, player, "après « Mon équipement »");
            ArenaBuildLoan.clear(player);

            // And when the equipment itself is taken back, at the exit. Other spells: the cooldowns are kept
            final List<String> second = List.of("rogues:bear_trap", "paladins:barrier");
            ownSpells(helper, player, second);
            helper.runAfterDelay(6, () -> {
                standing(helper, player, empty, second);
                ArenaBuildLoan.clear(player);
                gone(helper, player, empty, "au retrait de son équipement");
                leave(player);
                helper.succeed();
            });
        });
    }

    /** The last three come from no build: only the player's own skill tree or weapons give them. */
    private static final List<String> OWN_EFFECTS = List.of("paladins:battle_banner", "skill_tree_rpgs:frost_shield_speed",
      "skill_tree_rpgs:recklessness", "arsenal:unyielding");

    /** The player knows these spells by themselves, as their own skill tree would teach them, and casts them. */
    private static void ownSpells(final GameTestHelper helper, final ServerPlayer player, final List<String> spells)
    {
        final List<String> known = new ArrayList<>(spells);
        known.add("wizards:frost_shield");
        owner(player).serverSideSpellContainers().put("essai", new SpellContainer(SpellContainer.ContentType.NONE, "", "", 0, known));
        SpellContainerSource.setDirtyServerSide(player);
        player.doTick();
        spells.forEach(id -> cast(helper, player, id));
        OWN_EFFECTS.forEach(id -> player.addEffect(new MobEffectInstance(effect(id), 600, 0)));
    }

    private static void standing(final GameTestHelper helper, final ServerPlayer player, final List<String> empty, final List<String> expected)
    {
        final List<String> placed = new ArrayList<>(around(player));
        empty.forEach(placed::remove);
        helper.assertTrue(placed.containsAll(expected), "préparation : pas tout posé, seulement " + placed);
        OWN_EFFECTS.forEach(id -> helper.assertTrue(player.hasEffect(effect(id)), "préparation : " + id + " absent"));
    }

    private static void gone(final GameTestHelper helper, final ServerPlayer player, final List<String> empty, final String when)
    {
        helper.assertTrue(around(player).equals(empty), "restent " + when + " : " + around(player));
        OWN_EFFECTS.forEach(id -> helper.assertFalse(player.hasEffect(effect(id)), id + " reste " + when));
        helper.assertTrue(player.hasEffect(MobEffects.DAMAGE_RESISTANCE), "bonus de l'arène retiré " + when);
        helper.assertTrue(player.hasEffect(effect("rogues:shatter")), "soigné " + when);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aChangeStopsTheCastInProgress(final GameTestHelper helper)
    {
        final ServerPlayer player = player(helper);
        ArenaBuildLoan.apply(player, build("arcane_artillerie"), 1);
        player.doTick();
        final SpellCaster.Player caster = (SpellCaster.Player) player;
        final Holder<Spell> evocation = spell(player, "wizards:arcane_evocation");
        caster.getInteractor().setProcess(new SpellCast.Process(player, evocation, player.getMainHandItem().getItem(), 1, 100, player.level().getGameTime()));
        player.addEffect(new MobEffectInstance(effect("wizards:arcane_charge"), 600, 2));
        helper.assertTrue(caster.isCastingSpell(), "préparation : pas d'incantation");
        ArenaBuildLoan.apply(player, build("arcane_mobile"), 1);
        helper.assertFalse(caster.isCastingSpell(), "l'incantation continue dans le build suivant");
        helper.assertFalse(player.hasEffect(effect("wizards:arcane_charge")), "les charges arcaniques suivent");
        ArenaBuildLoan.clear(player);
        leave(player);
        helper.succeed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The bonus of a kill, in an arena that cancels deaths

    private static void kill(final GameTestHelper helper, final ServerPlayer killer, final ServerPlayer victim)
    {
        for (final ServerPlayer player : List.of(killer, victim))
        {
            try
            {
                final java.lang.reflect.Field field = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
                field.setAccessible(true);
                field.setInt(player, 0);
            }
            catch (final ReflectiveOperationException e)
            {
                throw new IllegalStateException(e);
            }
        }
        victim.invulnerableTime = 0;
        victim.setHealth(0.5F);
        killer.attack(victim);
        helper.assertTrue(ArenaDeath.isDead(victim), "le coup n'a pas tué");
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 200)
    public static void aKillFiresTheKillingSpree(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        openPlain(helper);
        ArenaCamps.setResolver(player -> null);
        final List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 5; i++)
        {
            final ServerPlayer player = player(helper);
            enter(helper, player);
            players.add(player);
        }
        final ServerPlayer killer = players.getFirst();
        final Holder<MobEffect> spree = effect("skill_tree_rpgs:killing_spree");

        // The bonus alone, without our loan: the reason why the kill credit fires it. If this ever passes, drop onKill
        ArenaBuildLoan.clear(killer);
        owner(killer).serverSideSpellContainers().put("essai", new SpellContainer(SpellContainer.ContentType.NONE, "", "", 0, List.of(FRENESIE)));
        SpellContainerSource.setDirtyServerSide(killer);
        killer.doTick();
        helper.assertTrue(ids(SpellContainerSource.passiveSpellsOf(killer)).contains(FRENESIE), "préparation : bonus pas porté");
        kill(helper, killer, players.get(1));
        helper.assertFalse(killer.hasEffect(spree), "l'arène laisse maintenant partir le bonus seul");
        owner(killer).serverSideSpellContainers().remove("essai");

        ArenaBuildLoan.apply(killer, build("guerrier_berserker"), 1);
        killer.doTick();
        final double before = killer.getAttributeValue(Attributes.ATTACK_DAMAGE);
        kill(helper, killer, players.get(2));
        helper.assertTrue(killer.hasEffect(spree) && killer.getEffect(spree).getAmplifier() == 0, "Frénésie meurtrière pas donnée : " + killer.getActiveEffects());
        helper.assertTrue(killer.getEffect(spree).getDuration() == 160, "durée " + killer.getEffect(spree).getDuration());
        helper.assertTrue(killer.getAttributeValue(Attributes.ATTACK_DAMAGE) > before, "aucun dégât de plus");
        for (int i = 0; i < 25; i++)
        {
            killer.doTick();
        }
        kill(helper, killer, players.get(3));
        helper.assertTrue(killer.hasEffect(spree) && killer.getEffect(spree).getAmplifier() == 1, "pas de deuxième charge : " + killer.getActiveEffects());

        ArenaBuildLoan.apply(killer, build("guerrier_gladiateur"), 2);
        killer.doTick();
        kill(helper, killer, players.get(4));
        helper.assertTrue(killer.hasEffect(ArenaBuildEffects.FRENESIE_MEURTRIERE) && !killer.hasEffect(spree), "niveau 2 : " + killer.getActiveEffects());

        // And the exit takes the whole loan
        ArenaSessions.exit(killer, true);
        helper.assertTrue(ArenaBuildLoan.worn(killer) == null && !owner(killer).serverSideSpellContainers().containsKey(ArenaBuildLoan.CLE)
          && !killer.hasEffect(ArenaBuildEffects.FRENESIE_MEURTRIERE), "le build suit le joueur hors de l'arène");
        for (final ServerPlayer player : players)
        {
            ArenaSessions.exit(player, true);
            leave(player);
        }
        helper.succeed();
    }
}
