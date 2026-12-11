package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.liaison.CoutLiaison;
import fr.kodistan.interregne.rpg.liaison.SansLivresDeSort;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellChoice;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.api.tags.SpellEngineItemTags;
import net.spell_engine.item.ScrollItem;
import net.spell_engine.item.SpellEngineItems;
import net.spell_engine.spellbinding.SpellBinding;
import net.spell_engine.spellbinding.SpellBindingBlock;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.StreamSupport;

/**
 * Lot 1 on a real server with the real Spell Engine and Wizards (docs/rpg-liaison.md): run with
 * {@code ./gradlew runGameTestServer}, whose mods folder holds them (env/mods.txt, gametest lines).
 * <p>
 * Offers without vanilla costs, slots per weapon quality, the price in Couronnes taken once from a SURVIVAL player
 * (fake players of GameTestHelper are creative, and creative never pays: that exemption is never lifted for a test),
 * and spell books kept out of loot and recipes but still in a creative tab.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class LiaisonTests
{
    private static final BlockPos TABLE = new BlockPos(1, 1, 1);
    private static final AtomicInteger MENUS = new AtomicInteger(30_000);

    private LiaisonTests()
    {
    }

    private static boolean spellEngine(final GameTestHelper helper)
    {
        if (!RpgCompat.spellEngine())
        {
            helper.fail("Spell Engine absent du dossier run/gametest/mods (lignes gametest de env/mods.txt, puis syncEnv)");
            return false;
        }
        return true;
    }

    private static Optional<ItemStack> objet(final GameTestHelper helper, final String id)
    {
        final Optional<Item> item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id));
        if (item.isEmpty())
        {
            helper.fail(id + " introuvable : Wizards absent du dossier run/gametest/mods ?");
            return Optional.empty();
        }
        return Optional.of(new ItemStack(item.get()));
    }

    private static SpellContainer conteneur(final ItemStack stack)
    {
        return SpellContainerHelper.containerFromItemStack(stack);
    }

    private static boolean choixEnAttente(final ItemStack stack)
    {
        final SpellChoice choix = stack.get(SpellDataComponents.SPELL_CHOICE);
        return choix != null && !choix.isEmpty();
    }

    private static Optional<Holder.Reference<Spell>> sort(final GameTestHelper helper, final int rawId)
    {
        return SpellRegistry.from(helper.getLevel()).getHolder(rawId);
    }

    private static ResourceLocation id(final Holder<Spell> sort)
    {
        return sort.unwrapKey().map(ResourceKey::location).orElseThrow();
    }

    /** A player in SURVIVAL with exactly this purse, a few XP levels to see that none are spent. */
    private static ServerPlayer joueur(final GameTestHelper helper, final GameType mode, final long couronnes)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "liaison"));
        final BlockPos at = helper.absolutePos(TABLE.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setGameMode(mode);
        player.getInventory().clearContent();
        player.experienceLevel = 30;
        Wallet.give(bourse(player), couronnes, stack -> helper.fail("la bourse de départ a débordé"));
        return player;
    }

    private static PlayerMainInvWrapper bourse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }

    /** The real Spell Binding menu on a real table, open for this player, with this weapon in its first slot. */
    private static SpellBindingScreenHandler table(final GameTestHelper helper, final ServerPlayer player, final ItemStack arme)
    {
        helper.setBlock(TABLE, SpellBindingBlock.INSTANCE);
        final SpellBindingScreenHandler menu = new SpellBindingScreenHandler(MENUS.incrementAndGet(), player.getInventory(),
          ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(TABLE)));
        player.containerMenu = menu;
        menu.getSlot(0).set(arme);
        return menu;
    }

    /** Index of the first offer Spell Engine would bind right now, -1 if none. */
    private static int premiereOffreApplicable(final GameTestHelper helper, final SpellBindingScreenHandler menu)
    {
        for (int i = 0; i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT && menu.spellId[i] >= 0; i++)
        {
            final Optional<Holder.Reference<Spell>> sort = sort(helper, menu.spellId[i]);
            if (sort.isPresent()
              && SpellBinding.State.of(helper.getLevel(), id(sort.get()), menu.getSlot(0).getItem(), 0, 0, 0).state == SpellBinding.State.ApplyState.APPLICABLE)
            {
                return i;
            }
        }
        return -1;
    }

    private static long prix(final GameTestHelper helper, final SpellBindingScreenHandler menu, final int offre)
    {
        return CoutLiaison.prix(sort(helper, menu.spellId[offre]).orElseThrow().value().tier);
    }

    private static boolean lie(final GameTestHelper helper, final SpellBindingScreenHandler menu, final int offre)
    {
        final SpellContainer conteneur = conteneur(menu.getSlot(0).getItem());
        return conteneur != null && conteneur.spell_ids().contains(id(sort(helper, menu.spellId[offre]).orElseThrow()).toString());
    }

    private static void attendu(final GameTestHelper helper, final long attendu, final long obtenu, final String quoi)
    {
        if (attendu != obtenu)
        {
            throw new IllegalStateException(quoi + " : attendu " + attendu + ", obtenu " + obtenu);
        }
    }

    private static void vrai(final boolean condition, final String quoi)
    {
        if (!condition)
        {
            throw new IllegalStateException(quoi);
        }
    }

    /** An arcane wand gets the arcane pool with no level, lapis or bookshelf cost; a sword and a vanilla book get nothing. */
    @GameTest(template = "empty")
    public static void offres_baguette(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        objet(helper, "wizards:wand_arcane").ifPresent(baguette -> {
            final SpellBinding.OfferResult offres = SpellBinding.offersFor(helper.getLevel(), false, baguette, ItemStack.EMPTY, 0);
            vrai(offres.mode() == SpellBinding.Mode.SPELL, "mode " + offres.mode() + " pour une baguette");
            vrai(!offres.offers().isEmpty(), "aucune offre pour wizards:wand_arcane");
            final TagKey<Spell> arcane = TagKey.create(SpellRegistry.KEY, ResourceLocation.parse("wizards:spell_book/arcane"));
            for (final SpellBinding.Offer offre : offres.offers())
            {
                vrai(offre.levelCost() == 0 && offre.levelRequirement() == 0 && offre.lapisCost() == 0 && offre.isPowered(), "offre avec un coût vanilla : " + offre);
                final Holder.Reference<Spell> sort = sort(helper, offre.id()).orElseThrow();
                vrai(sort.is(arcane), id(sort) + " hors de #wizards:spell_book/arcane");
            }

            final SpellBinding.OfferResult epee = SpellBinding.offersFor(helper.getLevel(), false, new ItemStack(Items.DIAMOND_SWORD), ItemStack.EMPTY, 0);
            vrai(epee.offers().isEmpty(), "une épée reçoit des offres : " + epee.offers());

            final SpellBinding.OfferResult livre = SpellBinding.offersFor(helper.getLevel(), false, new ItemStack(Items.BOOK), ItemStack.EMPTY, 15);
            vrai(livre.mode() == SpellBinding.Mode.BOOK && livre.offers().isEmpty(), "la table crée encore des livres : " + livre);
            helper.succeed();
        });
    }

    /** Bound spells on top of the native ones: novice wand 1, school wand 2, staff 3, netherite or crystal 4. */
    @GameTest(template = "empty")
    public static void emplacements(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        final Map<String, Integer> attendus = Map.of(
          "wizards:wand_novice", 1,
          "wizards:wand_fire", 2,
          "wizards:staff_frost", 3,
          "wizards:wand_netherite_arcane", 4,
          "wizards:staff_crystal_arcane", 4);
        for (final Map.Entry<String, Integer> e : attendus.entrySet())
        {
            final Optional<ItemStack> stack = objet(helper, e.getKey());
            if (stack.isEmpty())
            {
                return;
            }
            final SpellContainer c = conteneur(stack.get());
            vrai(c != null && c.pool() != null, e.getKey() + " sans vivier de liaison : " + c);
            final int natifs = c.spell_ids().size() + (choixEnAttente(stack.get()) ? 1 : 0);
            attendu(helper, e.getValue(), c.max_spell_count() - natifs, e.getKey() + " : emplacements");
            attendu(helper, e.getValue() >= 4 ? 1 : 0, c.extra_tier_binding(), e.getKey() + " : extra_tier_binding");
        }

        // Staff with a spell to choose in hand: no native spell yet, the choice will take one place
        objet(helper, "wizards:staff_wizard").ifPresent(baton -> {
            vrai(choixEnAttente(baton), "wizards:staff_wizard sans choix de sort : la règle des armes à choix ne se teste pas");
            final SpellContainer avant = conteneur(baton);
            attendu(helper, 4, avant.max_spell_count(), "staff_wizard : max_spell_count");
            vrai(SpellBinding.offersFor(helper.getLevel(), false, baton, ItemStack.EMPTY, 0).offers().isEmpty(), "staff_wizard reçoit des offres avant le choix");

            // What SpellChoiceScreenHandler does when the player picks
            final ResourceLocation choisi = ResourceLocation.parse("wizards:arcane_blast");
            SpellContainerHelper.addSpell(helper.getLevel(), choisi, baton);
            baton.set(SpellDataComponents.SPELL_CHOICE, SpellChoice.EMPTY);
            final SpellContainer apres = conteneur(baton);
            attendu(helper, 3, apres.max_spell_count() - apres.spell_ids().size(), "staff_wizard : places libres après le choix");
            vrai(!SpellBinding.offersFor(helper.getLevel(), false, baton, ItemStack.EMPTY, 0).offers().isEmpty(), "staff_wizard sans offre après le choix");
            helper.succeed();
        });
    }

    /** A survival player with 1 000 Couronnes binds a spell: the exact price is taken, no XP level. */
    @GameTest(template = "empty")
    public static void paiement_survie(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        objet(helper, "wizards:wand_arcane").ifPresent(baguette -> {
            final ServerPlayer player = joueur(helper, GameType.SURVIVAL, 1000);
            vrai(!player.isCreative(), "le joueur d'essai est en créatif : il ne paierait rien");
            final SpellBindingScreenHandler menu = table(helper, player, baguette);
            final int offre = premiereOffreApplicable(helper, menu);
            vrai(offre >= 0, "aucune offre applicable sur la baguette");
            final long prix = prix(helper, menu, offre);
            vrai(prix > 0, "prix nul");
            vrai(menu.clickMenuButton(player, offre), "liaison refusée avec 1 000 couronnes");
            vrai(lie(helper, menu, offre), "le sort n'est pas lié");
            attendu(helper, 1000 - prix, Wallet.value(bourse(player)), "bourse après la liaison");
            attendu(helper, 30, player.experienceLevel, "niveaux d'XP");
            helper.succeed();
        });
    }

    /** 10 Couronnes are not enough: nothing bound, nothing taken. */
    @GameTest(template = "empty")
    public static void refus_dix_couronnes(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        objet(helper, "wizards:wand_arcane").ifPresent(baguette -> {
            final ServerPlayer player = joueur(helper, GameType.SURVIVAL, 10);
            final SpellBindingScreenHandler menu = table(helper, player, baguette);
            final int offre = premiereOffreApplicable(helper, menu);
            vrai(offre >= 0, "aucune offre applicable sur la baguette");
            vrai(!menu.clickMenuButton(player, offre), "liaison acceptée avec 10 couronnes");
            vrai(!lie(helper, menu, offre), "sort lié sans paiement");
            attendu(helper, 10, Wallet.value(bourse(player)), "bourse après le refus");
            helper.succeed();
        });
    }

    /** A novice wand has one slot: the second binding is refused and costs nothing. */
    @GameTest(template = "empty")
    public static void emplacements_pleins(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        objet(helper, "wizards:wand_novice").ifPresent(baguette -> {
            final ServerPlayer player = joueur(helper, GameType.SURVIVAL, 5000);
            final SpellBindingScreenHandler menu = table(helper, player, baguette);
            final int premiere = premiereOffreApplicable(helper, menu);
            vrai(premiere >= 0, "aucune offre applicable sur la baguette novice");
            final long prix = prix(helper, menu, premiere);
            vrai(menu.clickMenuButton(player, premiere), "première liaison refusée");
            vrai(premiereOffreApplicable(helper, menu) < 0, "encore une offre applicable sur une baguette novice pleine");
            int autre = -1;
            for (int i = 0; i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT && menu.spellId[i] >= 0; i++)
            {
                if (!lie(helper, menu, i))
                {
                    autre = i;
                    break;
                }
            }
            vrai(autre >= 0, "le vivier de la baguette novice n'a qu'un sort");
            vrai(!menu.clickMenuButton(player, autre), "seconde liaison acceptée sur une baguette pleine");
            vrai(!lie(helper, menu, autre), "second sort lié");
            attendu(helper, 5000 - prix, Wallet.value(bourse(player)), "bourse : seule la première liaison est payée");
            helper.succeed();
        });
    }

    /** With a scroll: the scroll is consumed and the price taken once. */
    @GameTest(template = "empty")
    public static void liaison_par_parchemin(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        objet(helper, "wizards:wand_arcane").ifPresent(baguette -> {
            final TagKey<Spell> arcane = TagKey.create(SpellRegistry.KEY, ResourceLocation.parse("wizards:spell_book/arcane"));
            final Holder<Spell> sort = StreamSupport.stream(SpellRegistry.from(helper.getLevel()).getTagOrEmpty(arcane).spliterator(), false)
              .filter(s -> s.value().tier > 0 && s.value().learn != null)
              .findFirst()
              .orElseThrow(() -> new IllegalStateException("vivier arcane vide"));
            final ItemStack parchemin = new ItemStack(SpellEngineItems.SCROLL.get());
            ScrollItem.applySpell(parchemin, sort, null);
            vrai(parchemin.is(SpellEngineItemTags.SPELL_BOOK_MERGEABLE), "le parchemin n'est pas dans #spell_engine:spell_book_mergeable");

            final ServerPlayer player = joueur(helper, GameType.SURVIVAL, 2000);
            final SpellBindingScreenHandler menu = table(helper, player, baguette);
            menu.getSlot(1).set(parchemin);
            vrai(menu.spellId[0] >= 0 && menu.spellId[1] < 0, "le mode parchemin devrait offrir un seul sort");
            vrai(id(sort(helper, menu.spellId[0]).orElseThrow()).equals(id(sort)), "l'offre n'est pas le sort du parchemin");
            final long prix = CoutLiaison.prix(sort.value().tier);
            vrai(menu.clickMenuButton(player, 0), "liaison par parchemin refusée");
            // The offers are recomputed once the scroll is gone (back to the weapon's pool): check the spell itself
            vrai(conteneur(menu.getSlot(0).getItem()).spell_ids().contains(id(sort).toString()), "le sort du parchemin n'est pas lié");
            vrai(menu.getSlot(1).getItem().isEmpty(), "le parchemin n'est pas consommé");
            attendu(helper, 2000 - prix, Wallet.value(bourse(player)), "bourse : prix pris une seule fois");
            attendu(helper, 0, player.getInventory().countItem(SpellEngineItems.SCROLL.get()), "parchemin rendu alors que le paiement a réussi");
            helper.succeed();
        });
    }

    /** Counter-check: the same click by a creative player binds and takes nothing. */
    @GameTest(template = "empty")
    public static void creatif_sans_debit(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        objet(helper, "wizards:wand_arcane").ifPresent(baguette -> {
            final ServerPlayer player = joueur(helper, GameType.CREATIVE, 1000);
            vrai(player.isCreative(), "le joueur d'essai n'est pas en créatif");
            final SpellBindingScreenHandler menu = table(helper, player, baguette);
            final int offre = premiereOffreApplicable(helper, menu);
            vrai(offre >= 0, "aucune offre applicable sur la baguette");
            vrai(menu.clickMenuButton(player, offre), "liaison refusée en créatif");
            vrai(lie(helper, menu, offre), "le sort n'est pas lié en créatif");
            attendu(helper, 1000, Wallet.value(bourse(player)), "bourse en créatif");
            helper.succeed();
        });
    }

    /** Spell books: removed by our global loot modifier, absent from real loot and recipes, still in a creative tab. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void livres(final GameTestHelper helper)
    {
        if (!spellEngine(helper))
        {
            return;
        }
        final Item livre = BuiltInRegistries.ITEM.getOptional(SansLivresDeSort.LIVRE).orElseThrow(() -> new IllegalStateException("spell_engine:spell_book introuvable"));
        final Vec3 origine = Vec3.atCenterOf(helper.absolutePos(BlockPos.ZERO));
        final LootParams params = new LootParams.Builder(helper.getLevel()).withParameter(LootContextParams.ORIGIN, origine).create(LootContextParamSets.CHEST);

        // The modifier as NeoForge applies it to any table: loaded from our JSON and removing the book
        final ObjectArrayList<ItemStack> butin = new ObjectArrayList<>(List.of(new ItemStack(livre), new ItemStack(Items.APPLE)));
        final ObjectArrayList<ItemStack> modifie = CommonHooks.modifyLoot(ResourceLocation.withDefaultNamespace("chests/simple_dungeon"), butin,
          new LootContext.Builder(params).create(Optional.empty()));
        vrai(modifie.stream().noneMatch(s -> s.is(livre)), "le modificateur global n'a pas retiré le livre : " + modifie);
        vrai(modifie.stream().anyMatch(s -> s.is(Items.APPLE)), "le modificateur a retiré autre chose que le livre : " + modifie);

        for (final String table : List.of("wizards:chests/village_wizard", "minecraft:chests/simple_dungeon", "minecraft:chests/stronghold_library"))
        {
            final ResourceKey<LootTable> cle = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse(table));
            final LootTable loot = helper.getLevel().getServer().reloadableRegistries().getLootTable(cle);
            vrai(loot != LootTable.EMPTY, "table de butin " + table + " introuvable");
            for (int tirage = 0; tirage < 200; tirage++)
            {
                for (final ItemStack stack : loot.getRandomItems(params))
                {
                    vrai(!stack.is(livre), "livre de sort dans " + table + " au tirage " + tirage);
                }
            }
        }

        for (final RecipeHolder<?> recette : helper.getLevel().getRecipeManager().getRecipes())
        {
            vrai(!recette.value().getResultItem(helper.getLevel().registryAccess()).is(livre), "la recette " + recette.id() + " produit un livre de sort");
        }

        CreativeModeTabs.tryRebuildTabContents(helper.getLevel().enabledFeatures(), true, helper.getLevel().registryAccess());
        boolean enCreatif = false;
        for (final CreativeModeTab onglet : BuiltInRegistries.CREATIVE_MODE_TAB)
        {
            if (onglet.getDisplayItems().stream().anyMatch(s -> s.is(livre)))
            {
                enCreatif = true;
                break;
            }
        }
        vrai(enCreatif, "aucun onglet créatif ne propose de livre de sort");
        helper.succeed();
    }
}
