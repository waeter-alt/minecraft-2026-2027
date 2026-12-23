package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCamps;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaKits;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.arena.entity.ArenaSmokeCloud;
import fr.kodistan.interregne.arena.entity.ArenaThrownItem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.colony;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.enter;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.leave;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.openPlain;
import static fr.kodistan.interregne.dev.gametest.ArenaSessionTests.player;

/**
 * The smoke bomb's wider cloud (retours 2, conception 2.4): one ellipsoid, {@link ArenaSmokeCloud#RADIUS} blocks around
 * and {@link ArenaSmokeCloud#HALF_HEIGHT} high, blinds whoever has their eyes in it. An enemy 6 blocks away on the same
 * floor is blinded; one 8 blocks away is not, nor one on a balcony 5 blocks up. Real mock players of two colonies in
 * Les Portes opened without its safe zones, as {@link ArenaItemTests}.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaSmokeTests
{
    private static final Map<UUID, IColony> COLONIES = new ConcurrentHashMap<>();
    private static final String KIT = """
      {"nom": "Base", "icone": "minecraft:iron_sword", "prix": 0, "ordre": 0,
       "objets": [{"case": "barre:0", "pile": {"id": "minecraft:iron_sword"}}]}""";
    private static final int RED = 9_711;
    private static final int BLUE = 9_712;
    /** A spot of its own in Les Portes, inside the arena's box, away from ArenaItemTests' first ones. */
    private static final BlockPos CENTER = new BlockPos(-16, 100, -20);

    private ArenaSmokeTests()
    {
    }

    private static ServerPlayer fighter(final GameTestHelper helper, final int id)
    {
        final ServerPlayer player = player(helper);
        final Rank officer = new Rank(IPermissions.OFFICER_RANK_ID, "Officier", false, true);
        officer.setColonyManager(true);
        COLONIES.put(player.getUUID(), colony(id, officer));
        ArenaCamps.setResolver(p -> COLONIES.get(p.getUUID()));
        enter(helper, player);
        return player;
    }

    private static void standAt(final ServerPlayer player, final ServerLevel level, final Vec3 at)
    {
        player.teleportTo(level, at.x, at.y, at.z, 0, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.removeEffect(MobEffects.BLINDNESS);
    }

    @GameTest(template = "empty", batch = "arene_fumigene_large", timeoutTicks = 400)
    public static void theWideCloudBlindsAtSixBlocksNotAtEightNorFiveAbove(final GameTestHelper helper)
    {
        helper.getLevel().getServer().setPvpAllowed(true);
        ArenaPickupTests.kit(KIT);
        openPlain(helper);
        final ServerPlayer thrower = fighter(helper, RED);
        final ServerPlayer near = fighter(helper, BLUE);
        final ServerPlayer far = fighter(helper, BLUE);
        final ServerPlayer above = fighter(helper, BLUE);
        final List<ServerPlayer> players = List.of(thrower, near, far, above);
        final ArenaDefinition portes = Arenas.get("portes");
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), portes);
        final Runnable cleanup = () -> {
            for (final Entity entity : level.getEntities((Entity) null, new AABB(CENTER).inflate(16, 8, 16), entity -> entity instanceof ArenaSmokeCloud))
            {
                entity.discard();
            }
            for (final ServerPlayer player : players)
            {
                ArenaSessions.exit(player, true);
                COLONIES.remove(player.getUUID());
                leave(player);
            }
            ArenaCamps.setResolver(null);
            ArenaKits.resetForTest();
            ArenaLayouts.override("portes", ArenaLayout.EMPTY);
            ArenaPickupTests.clear(level, CENTER.offset(-4, -1, -4), CENTER.offset(12, 4, 4));
            level.setChunkForced(CENTER.getX() >> 4, CENTER.getZ() >> 4, false);
        };
        ArenaPickupTests.whenLoaded(helper, level, CENTER, 200, () -> ArenaPickupTests.step(cleanup, () -> {
            ArenaPickupTests.floor(level, CENTER.offset(-4, -1, -4), CENTER.offset(12, -1, 4));
            final Vec3 ground = Vec3.atBottomCenterOf(CENTER);
            standAt(thrower, level, ground.add(-3, 0, 0));
            standAt(near, level, ground.add(6, 0, 0));
            standAt(far, level, ground.add(8, 0, 0));
            standAt(above, level, ground.add(0, 5, 0));
            final ArenaThrownItem thrown = ArenaThrownItem.thrownBy(thrower, ArenaThrownItem.SMOKE, new ItemStack(ArenaItemParts.SMOKE.get()));
            thrown.moveTo(ground.add(0, 1, 0));
            thrown.land(ground);
            final List<ArenaSmokeCloud> clouds = level.getEntitiesOfClass(ArenaSmokeCloud.class, new AABB(CENTER).inflate(4));
            helper.assertTrue(clouds.size() == 1, "nuages posés : " + clouds.size());
            helper.assertTrue(near.hasEffect(MobEffects.BLINDNESS), "l'ennemi à 6 blocs n'est pas aveuglé");
            helper.assertFalse(far.hasEffect(MobEffects.BLINDNESS), "l'ennemi à 8 blocs est aveuglé");
            helper.assertFalse(above.hasEffect(MobEffects.BLINDNESS), "l'ennemi 5 blocs au-dessus est aveuglé");
            helper.assertFalse(thrower.hasEffect(MobEffects.BLINDNESS), "le lanceur est aveuglé");
            cleanup.run();
            helper.succeed();
        }));
    }
}
