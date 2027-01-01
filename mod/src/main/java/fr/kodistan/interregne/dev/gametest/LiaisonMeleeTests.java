package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.liaison.ArmesLiees;
import fr.kodistan.interregne.rpg.liaison.CoutLiaison;
import fr.kodistan.interregne.rpg.liaison.PlacesArme;
import fr.kodistan.interregne.rpg.liaison.SortsPortes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.GameType;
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
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.item.ScrollItem;
import net.spell_engine.item.SpellEngineItems;
import net.spell_engine.spellbinding.SpellBinding;
import net.spell_engine.spellbinding.SpellBindingBlock;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.StreamSupport;

/**
 * Melee weapons at the Spell Binding table (docs/rpg-liaison.md, « Armes de mêlée ») and the end of free spells from a
 * worn scroll, still found in creative (« Pas de sort porté »), on a real server with the real Spell Engine, Rogues &amp; Warriors, Paladins and
 * Curios ({@code ./gradlew runGameTestServer}, gametest lines of env/mods.txt).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class LiaisonMeleeTests
{
    private static final BlockPos TABLE = new BlockPos(1, 1, 1);
    private static final AtomicInteger MENUS = new AtomicInteger(40_000);

    private LiaisonMeleeTests()
    {
    }

    private static boolean pret(final GameTestHelper helper)
    {
        if (!RpgCompat.spellEngine())
        {
            helper.fail("Spell Engine absent du dossier run/gametest/mods (lignes gametest de env/mods.txt, puis syncEnv)");
            return false;
        }
        return true;
    }

    private static ItemStack objet(final String id)
    {
        final Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id))
          .orElseThrow(() -> new IllegalStateException(id + " introuvable : Rogues & Warriors ou Paladins absent de run/gametest/mods ?"));
        return new ItemStack(item);
    }

    private static SpellContainer conteneur(final ItemStack stack)
    {
        return SpellContainerHelper.containerFromItemStack(stack);
    }

    private static ResourceLocation id(final Holder<Spell> sort)
    {
        return sort.unwrapKey().map(ResourceKey::location).orElseThrow();
    }

    private static Holder<Spell> sortDuVivier(final GameTestHelper helper, final String tag)
    {
        final TagKey<Spell> cle = TagKey.create(SpellRegistry.KEY, ResourceLocation.parse(tag));
        return StreamSupport.stream(SpellRegistry.from(helper.getLevel()).getTagOrEmpty(cle).spliterator(), false)
          .filter(s -> s.value().tier > 0 && s.value().learn != null)
          .findFirst()
          .orElseThrow(() -> new IllegalStateException("vivier vide : #" + tag));
    }

    private static ItemStack parchemin(final Holder<Spell> sort)
    {
        final ItemStack parchemin = new ItemStack(SpellEngineItems.SCROLL.get());
        ScrollItem.applySpell(parchemin, sort, null);
        return parchemin;
    }

    private static ServerPlayer joueur(final GameTestHelper helper, final long couronnes)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "melee"));
        final BlockPos at = helper.absolutePos(TABLE.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        Wallet.give(bourse(player), couronnes, stack -> helper.fail("la bourse de départ a débordé"));
        return player;
    }

    private static PlayerMainInvWrapper bourse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }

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
            final Holder<Spell> sort = SpellRegistry.from(helper.getLevel()).getHolder(menu.spellId[i]).orElseThrow();
            if (SpellBinding.State.of(helper.getLevel(), id(sort), menu.getSlot(0).getItem(), 0, 0, 0).state == SpellBinding.State.ApplyState.APPLICABLE)
            {
                return i;
            }
        }
        return -1;
    }

    /** The spells Spell Engine lets this player cast right now, with this item in the main hand. */
    private static List<ResourceLocation> sortsLancables(final ServerPlayer player, final ItemStack enMain)
    {
        player.setItemInHand(InteractionHand.MAIN_HAND, enMain);
        for (final SpellContainerSource.Entry source : SpellContainerSource.sources)
        {
            SpellContainerSource.setDirty(player, source);
        }
        SpellContainerSource.update(player);
        return SpellContainerSource.activeSpellsOf(player).stream().map(LiaisonMeleeTests::id).toList();
    }

    private static void attendu(final long attendu, final long obtenu, final String quoi)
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

    /**
     * One class: the table offers its pool on its weapon, without any scroll. A spell is bound, the price taken once,
     * the spell joins the weapon's fixed skill and becomes castable with the weapon in hand. The scroll slot takes
     * nothing.
     */
    private static void classe(final GameTestHelper helper, final String arme, final String vivier)
    {
        classe(helper, arme, objet(arme), vivier);
    }

    private static void classe(final GameTestHelper helper, final String arme, final ItemStack stack, final String vivier)
    {
        final SpellContainer avant = conteneur(stack);
        vrai(avant != null && avant.pool() != null && !avant.pool().isEmpty(), arme + " sans vivier de liaison : " + avant);
        final List<String> competences = List.copyOf(avant.spell_ids());
        vrai(!competences.isEmpty(), arme + " sans compétence fixe : la règle « compétence en plus » ne se vérifie pas");

        // Without a scroll, the table offers the class pool, and only it
        final TagKey<Spell> cle = TagKey.create(SpellRegistry.KEY, ResourceLocation.parse(vivier));
        final SpellBinding.OfferResult offres = SpellBinding.offersFor(helper.getLevel(), false, stack, ItemStack.EMPTY, 0);
        vrai(offres.mode() == SpellBinding.Mode.SPELL && !offres.offers().isEmpty(), arme + " sans offre : " + offres.mode());
        for (final SpellBinding.Offer offre : offres.offers())
        {
            final Holder<Spell> sort = SpellRegistry.from(helper.getLevel()).getHolder(offre.id()).orElseThrow();
            vrai(sort.is(cle), arme + " : " + id(sort) + " hors de #" + vivier);
        }

        final ServerPlayer player = joueur(helper, 5000);
        final SpellBindingScreenHandler menu = table(helper, player, stack);
        vrai(!menu.getSlot(1).mayPlace(parchemin(sortDuVivier(helper, vivier))), arme + " : l'emplacement parchemin accepte encore un parchemin");
        final int offre = premiereOffreApplicable(helper, menu);
        vrai(offre >= 0, arme + " : aucune offre applicable");
        final Holder<Spell> sort = SpellRegistry.from(helper.getLevel()).getHolder(menu.spellId[offre]).orElseThrow();
        vrai(menu.clickMenuButton(player, offre), arme + " : liaison refusée avec 5 000 couronnes");
        final ItemStack liee = menu.getSlot(0).getItem();
        final SpellContainer apres = conteneur(liee);
        vrai(apres.spell_ids().contains(id(sort).toString()), arme + " : " + id(sort) + " n'est pas lié");
        vrai(apres.spell_ids().containsAll(competences), arme + " : la compétence fixe a disparu");
        attendu(5000 - CoutLiaison.prix(sort.value().tier), Wallet.value(bourse(player)), arme + " : bourse");

        final List<ResourceLocation> lancables = sortsLancables(player, liee.copy());
        vrai(lancables.contains(id(sort)), arme + " en main : " + id(sort) + " absent des sorts lançables " + lancables);
    }

    @GameTest(template = "empty")
    public static void melee_voleur(final GameTestHelper helper)
    {
        if (pret(helper))
        {
            classe(helper, "rogues:iron_dagger", "rogues:spell_book/rogue");
            helper.succeed();
        }
    }

    @GameTest(template = "empty")
    public static void melee_guerrier(final GameTestHelper helper)
    {
        if (pret(helper))
        {
            classe(helper, "rogues:iron_double_axe", "rogues:spell_book/warrior");
            helper.succeed();
        }
    }

    @GameTest(template = "empty")
    public static void melee_paladin(final GameTestHelper helper)
    {
        if (pret(helper))
        {
            classe(helper, "paladins:iron_claymore", "paladins:spell_book/paladin");
            helper.succeed();
        }
    }

    /** Plain swords take the paladin's spells; their fixed skill stays, out of the places. */
    @GameTest(template = "empty")
    public static void melee_epee(final GameTestHelper helper)
    {
        if (pret(helper))
        {
            for (final String epee : List.of("minecraft:iron_sword", "minecolonies:iron_scimitar", "minecolonies:chiefsword", "create:cardboard_sword"))
            {
                classe(helper, epee, "paladins:spell_book/paladin");
                // Every cast wears the weapon by one
                final ItemStack usee = objet(epee);
                usee.hurtAndBreak(1, helper.getLevel(), null, item -> { });
                vrai(!usee.isEmpty(), epee + " casse au premier sort");
                vrai(objet(epee).isEnchantable(), epee + " ne s'enchante plus à la table");
            }
            // The unique one has its own spell chosen first, as every unique weapon of its kind
            final ItemStack longue = objet("arsenal:unique_longsword_sw");
            final TagKey<Spell> choix = TagKey.create(SpellRegistry.KEY, ResourceLocation.parse(longue.get(SpellDataComponents.SPELL_CHOICE).pool().replace("#", "")));
            final Holder<Spell> choisi = SpellRegistry.from(helper.getLevel()).getTagOrEmpty(choix).iterator().next();
            SpellContainerHelper.addSpell(helper.getLevel(), id(choisi), longue);
            longue.set(SpellDataComponents.SPELL_CHOICE, SpellChoice.EMPTY);
            classe(helper, "arsenal:unique_longsword_sw", longue, "paladins:spell_book/paladin");
            helper.succeed();
        }
    }

    /** No sword of the pack without a class (spears excepted, they are the archer's), and what the spell bar reads of each kind of weapon. */
    @GameTest(template = "empty")
    public static void places_de_la_barre(final GameTestHelper helper)
    {
        if (!pret(helper))
        {
            return;
        }
        final TagKey<Item> lances = TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse("rpg_series:weapon_type/spear"));
        final List<String> oubliees = BuiltInRegistries.ITEM.stream().map(ItemStack::new)
          .filter(s -> (s.is(net.minecraft.tags.ItemTags.SWORDS) || s.getItem() instanceof net.minecraft.world.item.SwordItem) && !s.is(lances) && PlacesArme.de(s).places() == 0).map(ItemStack::toString).toList();
        vrai(oubliees.isEmpty(), "épées sans classe : " + oubliees);
        final Map<String, Integer> places = Map.of("minecraft:iron_sword", 2, "minecraft:netherite_sword", 4, "minecolonies:chiefsword", 3, "rogues:flint_dagger", 1, "wizards:wand_novice", 1,
          "wizards:staff_wizard", 3, "arsenal:unique_spear_1", 0, "minecraft:bow", 0);
        for (final Map.Entry<String, Integer> e : places.entrySet())
        {
            final PlacesArme lue = PlacesArme.de(objet(e.getKey()));
            vrai(lue.arme(), e.getKey() + " n'est pas vue comme une arme");
            attendu(e.getValue(), lue.places(), e.getKey() + " : places");
        }
        vrai(PlacesArme.de(objet("wizards:staff_wizard")).choix(), "bâton de sorcier : sort propre à choisir");
        for (final String outil : List.of("minecraft:iron_axe", "minecraft:iron_pickaxe", "minecraft:stone", "minecraft:shield", "minecraft:bread"))
        {
            vrai(!PlacesArme.de(objet(outil)).arme(), outil + " est vu comme une arme");
        }
        // A bound spell without a key would leave its place looking empty
        for (final String vivier : ArmesLiees.viviers())
        {
            final TagKey<Spell> cle = TagKey.create(SpellRegistry.KEY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "liaison/" + vivier));
            SpellRegistry.from(helper.getLevel()).getTagOrEmpty(cle).forEach(s -> vrai(s.value().type == Spell.Type.ACTIVE, id(s) + " ne se lance pas"));
        }
        InterregneMod.LOGGER.info("[places] armes sans place : {}", BuiltInRegistries.ITEM.stream().map(ItemStack::new)
          .filter(s -> PlacesArme.de(s).arme() && PlacesArme.de(s).places() == 0).map(ItemStack::toString).toList());
        helper.succeed();
    }

    /** Weapons whose own spell is chosen in hand: whatever the choice and the spells bound after it, the bar finds back the chosen one. */
    @GameTest(template = "empty")
    public static void places_sort_choisi(final GameTestHelper helper)
    {
        if (!pret(helper))
        {
            return;
        }
        int essais = 0;
        final var registre = SpellRegistry.from(helper.getLevel());
        for (final ArmesLiees.Arme arme : ArmesLiees.armes().values())
        {
            final SpellChoice attente = BuiltInRegistries.ITEM.get(ResourceLocation.parse(arme.id())).components().get(SpellDataComponents.SPELL_CHOICE);
            if (attente == null || attente.isEmpty())
            {
                continue;
            }
            for (final Holder<Spell> choisi : registre.getTagOrEmpty(TagKey.create(SpellRegistry.KEY, ResourceLocation.parse(attente.pool().replace("#", "")))))
            {
                for (final Holder<Spell> lie : registre.getTagOrEmpty(TagKey.create(SpellRegistry.KEY, arme.tag())))
                {
                    if (id(lie).equals(id(choisi)))
                    {
                        continue;
                    }
                    final ItemStack stack = objet(arme.id());
                    SpellContainerHelper.addSpell(helper.getLevel(), id(choisi), stack);
                    stack.set(SpellDataComponents.SPELL_CHOICE, SpellChoice.EMPTY);
                    SpellContainerHelper.addSpell(helper.getLevel(), id(lie), stack);
                    final PlacesArme lue = PlacesArme.de(stack);
                    vrai(lue.natifs().contains(id(choisi).toString()) && !lue.natifs().contains(id(lie).toString()),
                      arme.id() + " : " + id(choisi) + " choisi, " + id(lie) + " lié, la barre lit " + lue.natifs());
                    attendu(arme.emplacements(), lue.places(), arme.id() + " : places");
                    essais++;
                }
            }
        }
        vrai(essais > 0, "aucune arme à choix essayée");
        helper.succeed();
    }

    /** Slots on top of the fixed skill: flint 1, iron 2, diamond 3, netherite 4. */
    @GameTest(template = "empty")
    public static void melee_emplacements(final GameTestHelper helper)
    {
        if (!pret(helper))
        {
            return;
        }
        final Map<String, Integer> attendus = Map.of(
          "rogues:flint_dagger", 1,
          "rogues:iron_glaive", 2,
          "paladins:diamond_mace", 3,
          "rogues:netherite_sickle", 4);
        for (final Map.Entry<String, Integer> e : attendus.entrySet())
        {
            final SpellContainer c = conteneur(objet(e.getKey()));
            attendu(e.getValue(), c.max_spell_count() - c.spell_ids().size(), e.getKey() + " : emplacements");
            attendu(e.getValue() >= 4 ? 1 : 0, c.extra_tier_binding(), e.getKey() + " : extra_tier_binding");
        }
        helper.succeed();
    }

    /** A flint dagger has one slot: the second spell is refused and costs nothing. */
    @GameTest(template = "empty")
    public static void melee_limite(final GameTestHelper helper)
    {
        if (!pret(helper))
        {
            return;
        }
        final ServerPlayer player = joueur(helper, 5000);
        final SpellBindingScreenHandler menu = table(helper, player, objet("rogues:flint_dagger"));
        final int premiere = premiereOffreApplicable(helper, menu);
        vrai(premiere >= 0, "aucune offre applicable sur la dague de silex");
        final long prix = CoutLiaison.prix(SpellRegistry.from(helper.getLevel()).getHolder(menu.spellId[premiere]).orElseThrow().value().tier);
        vrai(menu.clickMenuButton(player, premiere), "première liaison refusée");
        final SpellContainer pleine = conteneur(menu.getSlot(0).getItem());
        attendu(0, pleine.max_spell_count() - pleine.spell_ids().size(), "places libres après une liaison sur une dague à 1 emplacement");
        for (int i = 0; i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT && menu.spellId[i] >= 0; i++)
        {
            final Holder<Spell> sort = SpellRegistry.from(helper.getLevel()).getHolder(menu.spellId[i]).orElseThrow();
            if (!conteneur(menu.getSlot(0).getItem()).spell_ids().contains(id(sort).toString()))
            {
                vrai(!menu.clickMenuButton(player, i), "seconde liaison acceptée sur une dague pleine");
                vrai(!conteneur(menu.getSlot(0).getItem()).spell_ids().contains(id(sort).toString()), "second sort lié");
                break;
            }
        }
        attendu(5000 - prix, Wallet.value(bourse(player)), "bourse : seule la première liaison est payée");
        helper.succeed();
    }

    /**
     * A scroll worn in the Curios spell book slot gives no spell any more, for a rogue as for a wizard: equipped for
     * real through the Curios API (reflection: Curios is only a runtime mod), then the spells castable with a weapon
     * in hand are read from Spell Engine.
     */
    @GameTest(template = "empty")
    public static void curios_sans_sort_gratuit(final GameTestHelper helper)
    {
        if (!pret(helper))
        {
            return;
        }
        final ServerPlayer player = joueur(helper, 0);
        final Holder<Spell> voleur = sortDuVivier(helper, "rogues:spell_book/rogue");
        final Holder<Spell> mage = sortDuVivier(helper, "wizards:spell_book/arcane");
        final ItemStack parcheminVoleur = parchemin(voleur);
        vrai(SortsPortes.retire(parcheminVoleur), "le parchemin n'est pas reconnu comme à retirer : " + parcheminVoleur.getItem().getClass().getName());

        porter(player, "spell_book", parcheminVoleur);
        final List<ResourceLocation> avecDague = sortsLancables(player, objet("rogues:iron_dagger"));
        vrai(!avecDague.contains(id(voleur)), "parchemin de voleur porté : " + id(voleur) + " lançable gratuitement " + avecDague);

        porter(player, "spell_book", parchemin(mage));
        final List<ResourceLocation> avecBaguette = sortsLancables(player, objet("wizards:wand_arcane"));
        vrai(!avecBaguette.contains(id(mage)), "parchemin de mage porté : " + id(mage) + " lançable gratuitement " + avecBaguette);
        helper.succeed();
    }

    /** Puts a stack in the first slot of a Curios slot type, and checks it is really there. */
    private static void porter(final ServerPlayer player, final String type, final ItemStack stack)
    {
        try
        {
            final Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
            final Optional<?> inventaire = (Optional<?>) api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, player);
            vrai(inventaire.isPresent(), "le joueur d'essai n'a pas d'inventaire Curios");
            final Class<?> handlerType = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
            final Optional<?> emplacement = (Optional<?>) handlerType.getMethod("getStacksHandler", String.class).invoke(inventaire.get(), type);
            vrai(emplacement.isPresent(), "pas d'emplacement Curios « " + type + " »");
            final Class<?> slotsType = Class.forName("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
            final Object stacks = slotsType.getMethod("getStacks").invoke(emplacement.get());
            final Class<?> stacksType = Class.forName("top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler");
            stacksType.getMethod("setStackInSlot", int.class, ItemStack.class).invoke(stacks, 0, stack);
            final Method get = stacksType.getMethod("getStackInSlot", int.class);
            vrai(ItemStack.isSameItemSameComponents((ItemStack) get.invoke(stacks, 0), stack), "le parchemin n'est pas dans l'emplacement Curios");
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("Curios inaccessible : " + e, e);
        }
    }
}
