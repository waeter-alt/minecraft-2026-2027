package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Shared tools of the lot A sabotage tests (bank, throne, crate market, stables, clan aid): real players that can die,
 * log out and come back ({@link ArenaSessionTests#join}), the packet context a handler is given, coins and items counted
 * wherever they may have gone, and a SavedData written then read back the way a restart does.
 */
final class SabotageA
{
    private SabotageA()
    {
    }

    /** The packet context the network hands a server handler, reduced to who sent it. */
    static IPayloadContext from(final ServerPlayer player)
    {
        return (IPayloadContext) Proxy.newProxyInstance(SabotageA.class.getClassLoader(), new Class<?>[] {IPayloadContext.class}, (proxy, method, args) -> {
            if (method.getName().equals("player"))
            {
                return player;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }

    /** Puts the player on a block of the test, in the Overworld. */
    static void place(final GameTestHelper helper, final ServerPlayer player, final BlockPos rel)
    {
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    static long purse(final ServerPlayer player)
    {
        return Wallet.value(new PlayerMainInvWrapper(player.getInventory()));
    }

    static void fund(final ServerPlayer player, final long money)
    {
        Wallet.give(new PlayerMainInvWrapper(player.getInventory()), money, stack -> {
            throw new GameTestAssertException("the starting purse overflowed");
        });
    }

    /** Coins lying on the ground around the test. */
    static long coinsOnGround(final GameTestHelper helper)
    {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper)).stream().mapToLong(e -> Wallet.value(e.getItem())).sum();
    }

    /** Items of this kind lying on the ground around the test. */
    static int onGround(final GameTestHelper helper, final Item item)
    {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    static int carried(final ServerPlayer player, final Item item)
    {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++)
        {
            if (player.getInventory().getItem(slot).is(item))
            {
                count += player.getInventory().getItem(slot).getCount();
            }
        }
        return count;
    }

    static void clearGround(final GameTestHelper helper)
    {
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, area(helper)).forEach(Entity::discard);
    }

    static AABB area(final GameTestHelper helper)
    {
        return new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(16);
    }

    static void expect(final long expected, final long actual, final String what)
    {
        if (expected != actual)
        {
            throw new GameTestAssertException(what + " : attendu " + expected + ", obtenu " + actual);
        }
    }

    static void check(final boolean condition, final String what)
    {
        if (!condition)
        {
            throw new GameTestAssertException(what);
        }
    }

    /**
     * What a restart does to this SavedData: written to a tag, then read back by the class's own static
     * {@code load(CompoundTag, HolderLookup.Provider)} (private in most of them, hence the reflection, which keeps the
     * game classes free of test hooks).
     */
    @SuppressWarnings("unchecked")
    static <T extends SavedData> T reload(final ServerLevel level, final T data)
    {
        try
        {
            final CompoundTag tag = data.save(new CompoundTag(), level.registryAccess());
            final Method load = data.getClass().getDeclaredMethod("load", CompoundTag.class, net.minecraft.core.HolderLookup.Provider.class);
            load.setAccessible(true);
            return (T) load.invoke(null, tag, level.registryAccess());
        }
        catch (final ReflectiveOperationException e)
        {
            throw new GameTestAssertException("rechargement impossible de " + data.getClass().getSimpleName() + " : " + e);
        }
    }
}
