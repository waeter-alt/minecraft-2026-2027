package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.eglise.GroupBoardData;
import fr.kodistan.interregne.cite.eglise.GroupBoardService;
import fr.kodistan.interregne.cite.eglise.GroupPosts;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import fr.kodistan.interregne.cite.eglise.PortalService;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lot B of the pretest sabotage: the dungeon lines of the portal hall and the group board at the worst moment. The sign-up
 * sent twice, a disconnection in the line and a reconnection, the dungeon opening afterwards; the board's post sent twice,
 * withdrawn twice, saved and loaded back. Real players (same UUID at the reconnection), the real handlers.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class SabotageBCiteTests
{
    private static final PortalDefs.Def DONJON_1 = PortalDefs.byId("donjon_1");
    private static final String D1 = "donjon_1";

    private SabotageBCiteTests()
    {
    }

    private static void leaveIfOnline(final ServerPlayer player)
    {
        if (player != null && player.server.getPlayerList().getPlayer(player.getUUID()) == player)
        {
            ArenaSessionTests.leave(player);
        }
    }

    /**
     * The sign-up sent twice in a tick and once more a tick later: one place. A disconnection takes the player out of the
     * line; back with the same UUID he signs up again at place 1 and the opening dungeon sends him once, the one who
     * stayed offline never.
     */
    @GameTest(template = "empty", batch = "sabotage_b_file_donjon", timeoutTicks = 100)
    public static void laFileDuDonjonApresDoubleInscriptionEtReconnexion(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        final GameProfile profile = ArenaSessionTests.profile();
        final ServerPlayer first = ArenaSessionTests.player(helper);
        final ServerPlayer gone = ArenaSessionTests.player(helper);
        final ServerPlayer[] back = new ServerPlayer[2];
        back[0] = ArenaSessionTests.join(helper, profile);
        final List<UUID> moved = new ArrayList<>();
        final PortalService.Mover mover = (p, level, d) -> moved.add(p.getUUID());
        final Runnable cleanup = () -> {
            PortalConfig.put(Map.of());
            PortalService.QUEUES.clear();
            leaveIfOnline(first);
            leaveIfOnline(gone);
            leaveIfOnline(back[0]);
            leaveIfOnline(back[1]);
        };
        EgliseTests.donjon1EnPreparation(server);
        PortalService.QUEUES.clear();
        ArenaPickupTests.step(cleanup, () -> {
            PortalService.use(first, DONJON_1, false, null, mover);
            PortalService.use(back[0], DONJON_1, false, null, mover);
            PortalService.use(back[0], DONJON_1, false, null, mover);
            PortalService.use(gone, DONJON_1, false, null, mover);
            EcoTests.expect(helper, 3, PortalService.QUEUES.size(D1), "three players, three places, after a double sign-up");
            EcoTests.expect(helper, 2, PortalService.QUEUES.position(D1, back[0].getUUID()), "the double sign-up keeps its place");
            helper.runAfterDelay(1, () -> ArenaPickupTests.step(cleanup, () -> {
                PortalService.use(back[0], DONJON_1, false, null, mover);
                EcoTests.expect(helper, 3, PortalService.QUEUES.size(D1), "a sign-up a tick later adds nobody");
                ArenaSessionTests.leave(back[0]);
                ArenaSessionTests.leave(gone);
                EcoTests.expect(helper, 0, PortalService.QUEUES.position(D1, profile.getId()), "a disconnection leaves the line");
                EcoTests.expect(helper, 1, PortalService.QUEUES.size(D1), "only the one who stayed");
                back[1] = ArenaSessionTests.join(helper, profile);
                PortalService.use(back[1], DONJON_1, false, null, mover);
                EcoTests.expect(helper, 2, PortalService.QUEUES.position(D1, profile.getId()), "back in the line, behind the one who stayed");
                PortalConfig.put(Map.of(D1, new PortalConfig.Entry("Donjon test",
                  new PortalConfig.Destination(ResourceLocation.parse("minecraft:overworld"), 1.5, 70, -2.5, 90f))));
                PortalService.release(server, id -> server.getPlayerList().getPlayer(id), mover);
                PortalService.release(server, id -> server.getPlayerList().getPlayer(id), mover);
                EcoTests.check(helper, moved.equals(List.of(first.getUUID(), profile.getId())), "sent once each, in order, the offline one never: " + moved);
                EcoTests.expect(helper, 0, PortalService.QUEUES.size(D1), "the line is empty");
                cleanup.run();
                helper.succeed();
            }));
        });
    }

    private static GroupBoardData load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        try
        {
            final Method method = GroupBoardData.class.getDeclaredMethod("load", CompoundTag.class, HolderLookup.Provider.class);
            method.setAccessible(true);
            return (GroupBoardData) method.invoke(null, tag, registries);
        }
        catch (final ReflectiveOperationException e)
        {
            throw new IllegalStateException("GroupBoardData.load not reachable", e);
        }
    }

    /**
     * The post sent twice in a tick: one announcement. Withdrawn twice: the second says there is none. Saved and loaded back
     * (a restart): every live post is still there with its own expiry, the expired one is gone, and the player can post
     * again.
     */
    @GameTest(template = "empty", batch = "sabotage_b_tableau", timeoutTicks = 100)
    public static void leTableauApresDoublePaquetEtRechargement(final GameTestHelper helper)
    {
        final ServerPlayer a = ArenaSessionTests.player(helper);
        final ServerPlayer b = ArenaSessionTests.player(helper);
        final ServerPlayer old = ArenaSessionTests.player(helper);
        final GroupBoardData data = GroupBoardData.get(helper.getLevel().getServer());
        final Runnable cleanup = () -> {
            for (final ServerPlayer p : new ServerPlayer[] {a, b, old})
            {
                data.posts().withdraw(p.getUUID());
                leaveIfOnline(p);
            }
        };
        ArenaPickupTests.step(cleanup, () -> {
            final long now = helper.getLevel().getServer().overworld().getGameTime();
            final int before = data.posts().size();
            EcoTests.check(helper, GroupBoardService.post(a, true, 2, "Donjon 2 ce soir").ok(), "first post");
            EcoTests.check(helper, GroupBoardService.post(a, true, 2, "Donjon 2 ce soir").ok(), "the same post again replaces it");
            EcoTests.check(helper, GroupBoardService.post(b, false, 0, "N'importe").ok(), "another player's post");
            EcoTests.expect(helper, before + 2, data.posts().size(), "one post per player after a double packet");
            EcoTests.check(helper, GroupBoardService.withdraw(b).ok(), "withdrawn");
            EcoTests.check(helper, !GroupBoardService.withdraw(b).ok(), "a second withdrawal finds nothing");
            data.posts().post(new GroupPosts.Post(old.getUUID(), "ancien", false, 1, "", now - GroupPosts.LIFETIME + 1), now - GroupPosts.LIFETIME + 1);

            final CompoundTag saved = data.save(new CompoundTag(), helper.getLevel().registryAccess());
            final GroupBoardData reloaded = load(saved, helper.getLevel().registryAccess());
            final GroupPosts.Post mine = reloaded.posts().of(a.getUUID());
            EcoTests.check(helper, mine != null && mine.dungeon() && mine.target() == 2 && "Donjon 2 ce soir".equals(mine.note()), "the post after the reload: " + mine);
            EcoTests.expect(helper, data.posts().of(a.getUUID()).expires(), mine.expires(), "its expiry is kept");
            EcoTests.check(helper, reloaded.posts().of(b.getUUID()) == null, "a withdrawn post stays withdrawn");
            EcoTests.check(helper, reloaded.posts().list(now + 2).stream().noneMatch(p -> p.player().equals(old.getUUID())), "an expired post is gone after the reload");
            EcoTests.check(helper, GroupBoardService.post(b, false, 4, "Arène").ok(), "the player who withdrew can post again");
            cleanup.run();
            helper.succeed();
        });
    }
}
