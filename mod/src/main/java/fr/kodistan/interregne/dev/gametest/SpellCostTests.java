package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainers;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.internals.SpellExecution;
import net.spell_engine.internals.casting.SpellCast;
import net.spell_engine.internals.casting.SpellCaster;
import net.spell_engine.internals.casting.SpellCasting;
import net.spell_engine.internals.container.SpellContainerSource;
import net.spell_engine.internals.target.SpellTarget;

import java.util.List;
import java.util.UUID;

/**
 * Casting a spell costs no rune (Duncan, 2026-12-11): the repo's Spell Engine rules ({@code spell_cost_item_allowed: false}
 * in env/config/spell_engine/server.json5, copied into run/gametest before the run) let a survival player with no rune
 * cast a Wizards fireball, whose data still asks for a fire stone, and a player who does carry runes keeps them all.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SpellCostTests
{
    private static final ResourceLocation FIREBALL = ResourceLocation.fromNamespaceAndPath("wizards", "fireball");
    private static final ResourceLocation WAND     = ResourceLocation.fromNamespaceAndPath("wizards", "wand_fire");
    private static final ResourceLocation FIRE_RUNE = ResourceLocation.fromNamespaceAndPath("runes", "fire_stone");

    private SpellCostTests()
    {
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "sorts")
    public static void spellCastWithoutAnyRune(final GameTestHelper helper)
    {
        castAndCheck(helper, 0);
    }

    @GameTest(template = "empty", timeoutTicks = 60, batch = "sorts")
    public static void spellCastLeavesCarriedRunesAlone(final GameTestHelper helper)
    {
        castAndCheck(helper, 5);
    }

    private static void castAndCheck(final GameTestHelper helper, final int runesCarried)
    {
        final Holder<Spell> spell = SpellRegistry.from(helper.getLevel()).getHolder(FIREBALL).orElse(null);
        if (spell == null || !BuiltInRegistries.ITEM.containsKey(WAND) || !BuiltInRegistries.ITEM.containsKey(FIRE_RUNE))
        {
            helper.fail("Wizards / Runes / Spell Engine missing from the GameTest server (env/mods.txt, ./gradlew syncEnv)");
            return;
        }
        if (spell.value().cost == null || spell.value().cost.item == null)
        {
            helper.fail(FIREBALL + " no longer asks for an item: this test proves nothing any more, pick another spell");
            return;
        }

        // A NeoForge fake player, not makeMockServerPlayerInLevel: the mock's login sends mod payloads (Kirri's Casino) its
        // fake connection refuses
        final ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
          new GameProfile(UUID.nameUUIDFromBytes(("sort-sans-rune-" + runesCarried).getBytes()), "sort_sans_rune_" + runesCarried));
        player.setGameMode(GameType.SURVIVAL);
        // Aimed straight up: a fireball flying level lands in a neighbouring test's room and sets it alight
        final Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(at.x, at.y, at.z, 0F, -90F);
        player.getInventory().clearContent();

        final Item wandItem = BuiltInRegistries.ITEM.get(WAND);
        final ItemStack wand = new ItemStack(wandItem);
        final SpellContainer container = SpellContainers.forWeapon(SpellContainer.ContentType.MAGIC, List.of(FIREBALL));
        wand.set(SpellDataComponents.SPELL_CONTAINER, container);
        player.setItemInHand(InteractionHand.MAIN_HAND, wand);
        final Item rune = BuiltInRegistries.ITEM.get(FIRE_RUNE);
        if (runesCarried > 0)
        {
            player.getInventory().add(new ItemStack(rune, runesCarried));
        }
        SpellContainerSource.setDirtyServerSide(player);
        SpellContainerSource.update(player);

        final SpellCast.Attempt attempt = SpellCasting.attempt(player, wand, FIREBALL);
        if (!attempt.isSuccess())
        {
            helper.fail("the fireball is refused (" + attempt.result() + ", missing " + attempt.missingItem()
              + "): spell_cost_item_allowed is not false in the server's spell_engine/server.json5");
            return;
        }

        final int entitiesBefore = projectilesNear(helper, player);
        SpellExecution.performSpell(helper.getLevel(), player, spell, SpellTarget.SearchResult.empty(), SpellCast.Action.RELEASE, 1F);

        final boolean cast = projectilesNear(helper, player) > entitiesBefore
          || ((SpellCaster.Player) player).getCooldownManager().isCoolingDown(spell);
        spellEntitiesNear(helper, player).forEach(Entity::discard);
        if (!cast)
        {
            helper.fail("the fireball was not cast: no projectile and no cooldown after performSpell");
            return;
        }
        final int left = player.getInventory().countItem(rune);
        if (left != runesCarried)
        {
            helper.fail("casting took runes: " + runesCarried + " carried, " + left + " left");
            return;
        }
        helper.succeed();
    }

    private static int projectilesNear(final GameTestHelper helper, final ServerPlayer player)
    {
        return spellEntitiesNear(helper, player).size();
    }

    private static List<Entity> spellEntitiesNear(final GameTestHelper helper, final ServerPlayer player)
    {
        return helper.getLevel().getEntities(player, player.getBoundingBox().inflate(16),
          e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("spell_engine"));
    }
}
