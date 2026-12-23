package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rpg.RpgCompat;
import fr.kodistan.interregne.rpg.liaison.CoutLiaison;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.spellbinding.SpellBinding;
import net.spell_engine.spellbinding.SpellBindingBlock;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sabotage, lot C (pretest-complet): the Spell Binding Table at the worst moment. A click sent twice, in the same tick
 * or a tick apart (a double click, the second one leaving before the client heard of the first), must bind and charge
 * once and leave the spell bound (SAB-C01: Spell Engine unbound it for free, the price was lost); a deliberate unbinding
 * later still works and stays free. A player who logs out with a weapon on the table finds it again. Same real table,
 * menu and Spell Engine as LiaisonTests, a SURVIVAL player (creative never pays).
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageCLiaisonTests
{
    private static final BlockPos TABLE = new BlockPos(1, 1, 1);
    private static final AtomicInteger MENUS = new AtomicInteger(40_000);
    private static final String WAND = "wizards:wand_arcane";

    private SabotageCLiaisonTests()
    {
    }

    private static boolean ready(final GameTestHelper helper)
    {
        if (!RpgCompat.spellEngine())
        {
            helper.fail("Spell Engine absent du dossier run/gametest/mods (lignes gametest de env/mods.txt, puis syncEnv)");
            return false;
        }
        if (BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(WAND)).isEmpty())
        {
            helper.fail(WAND + " introuvable : Wizards absent du dossier run/gametest/mods ?");
            return false;
        }
        return true;
    }

    private static ItemStack wand()
    {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(WAND)));
    }

    private static PlayerMainInvWrapper purse(final ServerPlayer player)
    {
        return new PlayerMainInvWrapper(player.getInventory());
    }

    private static ServerPlayer survivor(final GameTestHelper helper, final long couronnes)
    {
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "sab-c-liaison"));
        final BlockPos at = helper.absolutePos(TABLE.east(2));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        Wallet.give(purse(player), couronnes, stack -> helper.fail("la bourse de départ a débordé"));
        return player;
    }

    private static SpellBindingScreenHandler table(final GameTestHelper helper, final ServerPlayer player, final ItemStack weapon)
    {
        helper.setBlock(TABLE, SpellBindingBlock.INSTANCE);
        final SpellBindingScreenHandler menu = new SpellBindingScreenHandler(MENUS.incrementAndGet(), player.getInventory(),
          ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(TABLE)));
        player.containerMenu = menu;
        menu.getSlot(0).set(weapon);
        return menu;
    }

    private static Optional<Holder.Reference<Spell>> spell(final GameTestHelper helper, final int rawId)
    {
        return SpellRegistry.from(helper.getLevel()).getHolder(rawId);
    }

    private static ResourceLocation id(final Holder<Spell> spell)
    {
        return spell.unwrapKey().map(ResourceKey::location).orElseThrow();
    }

    private static int firstApplicable(final GameTestHelper helper, final SpellBindingScreenHandler menu)
    {
        for (int i = 0; i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT && menu.spellId[i] >= 0; i++)
        {
            final Optional<Holder.Reference<Spell>> spell = spell(helper, menu.spellId[i]);
            if (spell.isPresent()
              && SpellBinding.State.of(helper.getLevel(), id(spell.get()), menu.getSlot(0).getItem(), 0, 0, 0).state == SpellBinding.State.ApplyState.APPLICABLE)
            {
                return i;
            }
        }
        return -1;
    }

    /** The button of this spell in the menu as it stands now (the offers are worked out again after each binding). */
    private static int button(final GameTestHelper helper, final SpellBindingScreenHandler menu, final ResourceLocation spellId)
    {
        for (int i = 0; i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT && menu.spellId[i] >= 0; i++)
        {
            if (spell(helper, menu.spellId[i]).map(s -> id(s).equals(spellId)).orElse(false))
            {
                return i;
            }
        }
        throw new IllegalStateException(spellId + " n'est plus proposé par la table");
    }

    private static boolean bound(final SpellBindingScreenHandler menu, final ResourceLocation spellId)
    {
        final SpellContainer container = SpellContainerHelper.containerFromItemStack(menu.getSlot(0).getItem());
        return container != null && container.spell_ids().contains(spellId.toString());
    }

    private static void expect(final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            throw new IllegalStateException(what + " : attendu " + expected + ", obtenu " + actual);
        }
    }

    private static void check(final boolean ok, final String what)
    {
        if (!ok)
        {
            throw new IllegalStateException(what);
        }
    }

    /** The same click twice in one tick: bound once, paid once, still bound. */
    @GameTest(template = "empty", batch = "sabotage_c_liaison_meme_tick", timeoutTicks = 100)
    public static void aDoubleClickInOneTickBindsAndChargesOnce(final GameTestHelper helper)
    {
        if (!ready(helper))
        {
            return;
        }
        final ServerPlayer player = survivor(helper, 1000);
        final SpellBindingScreenHandler menu = table(helper, player, wand());
        final int offer = firstApplicable(helper, menu);
        check(offer >= 0, "aucune offre applicable sur la baguette");
        final Holder.Reference<Spell> spell = spell(helper, menu.spellId[offer]).orElseThrow();
        final ResourceLocation spellId = id(spell);
        final long price = CoutLiaison.prix(spell.value().tier);
        check(price > 0, "prix nul : le test ne prouverait rien");

        check(menu.clickMenuButton(player, offer), "première liaison refusée");
        menu.clickMenuButton(player, button(helper, menu, spellId));
        check(bound(menu, spellId), "le second clic du même tick a délié le sort payé");
        expect(1000 - price, Wallet.value(purse(player)), "bourse après un double clic");
        player.containerMenu = player.inventoryMenu;
        helper.succeed();
    }

    /**
     * The second click a tick later (the client had not heard of the first yet): still bound and paid once. Past the
     * echo, a deliberate unbinding goes through, free; the player can bind again, and pays again.
     */
    @GameTest(template = "empty", batch = "sabotage_c_liaison_un_tick", timeoutTicks = 100)
    public static void aDoubleClickATickApartBindsAndChargesOnce(final GameTestHelper helper)
    {
        if (!ready(helper))
        {
            return;
        }
        final ServerPlayer player = survivor(helper, 3000);
        final SpellBindingScreenHandler menu = table(helper, player, wand());
        final int offer = firstApplicable(helper, menu);
        check(offer >= 0, "aucune offre applicable sur la baguette");
        final Holder.Reference<Spell> spell = spell(helper, menu.spellId[offer]).orElseThrow();
        final ResourceLocation spellId = id(spell);
        final long price = CoutLiaison.prix(spell.value().tier);
        check(menu.clickMenuButton(player, offer), "première liaison refusée");
        helper.runAfterDelay(1, () -> {
            menu.clickMenuButton(player, button(helper, menu, spellId));
            check(bound(menu, spellId), "le clic arrivé un tick plus tard a délié le sort payé");
            expect(3000 - price, Wallet.value(purse(player)), "bourse après un double clic à un tick d'écart");
        });
        helper.runAfterDelay(40, () -> {
            check(menu.clickMenuButton(player, button(helper, menu, spellId)), "déliaison voulue refusée bien après la liaison");
            check(!bound(menu, spellId), "sort encore lié après une déliaison voulue");
            expect(3000 - price, Wallet.value(purse(player)), "bourse après une déliaison (gratuite)");
            check(menu.clickMenuButton(player, button(helper, menu, spellId)), "nouvelle liaison refusée");
            check(bound(menu, spellId), "sort pas relié");
            expect(3000 - 2 * price, Wallet.value(purse(player)), "bourse après la seconde liaison");
            player.containerMenu = player.inventoryMenu;
            helper.succeed();
        });
    }

    /**
     * A player who logs out with their weapon on the table: the table gives it back (at their feet, as vanilla does for
     * any table at a log-out); one wand in all, neither lost nor doubled, found again after the log-in.
     */
    @GameTest(template = "empty", batch = "sabotage_c_liaison_deconnexion", timeoutTicks = 100)
    public static void aWeaponLeftOnTheTableAtALogoutIsNotLost(final GameTestHelper helper)
    {
        if (!ready(helper))
        {
            return;
        }
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer player = ArenaSessionTests.join(helper, profile);
        final BlockPos at = helper.absolutePos(TABLE.east(2));
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        final Item wandItem = wand().getItem();
        table(helper, player, wand());
        check(player.getInventory().countItem(wandItem) == 0, "la baguette est encore dans l'inventaire : le test ne prouverait rien");
        // What a real connection does when it drops (ServerGamePacketListenerImpl.removePlayerFromWorld)
        player.disconnect();
        ArenaSessionTests.leave(player);

        final AABB around = new AABB(helper.absolutePos(TABLE)).inflate(8);
        final int onGround = helper.getLevel().getEntitiesOfClass(ItemEntity.class, around, e -> e.getItem().is(wandItem)).stream()
          .mapToInt(e -> e.getItem().getCount()).sum();
        final ServerPlayer back = ArenaSessionTests.join(helper, profile);
        try
        {
            final int carried = back.getInventory().countItem(wandItem);
            expect(1, onGround + carried, "baguettes après la déconnexion (" + onGround + " au sol, " + carried + " portée)");
            helper.succeed();
        }
        finally
        {
            helper.getLevel().getEntitiesOfClass(ItemEntity.class, around, e -> e.getItem().is(wandItem)).forEach(ItemEntity::discard);
            ArenaSessionTests.leave(back);
        }
    }
}
