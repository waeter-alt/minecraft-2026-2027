package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.build.Marker;
import fr.kodistan.interregne.cite.editeur.PnjEcarts;
import fr.kodistan.interregne.cite.editeur.PnjEditPayload;
import fr.kodistan.interregne.cite.editeur.PnjEditeur;
import fr.kodistan.interregne.cite.editeur.PnjPositions;
import fr.kodistan.interregne.cite.shop.ShopEntities;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.politics.Empire;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The NPC editor on a real server ({@code ./gradlew runGameTestServer}): a city NPC moved and turned, kept through a
 * regeneration (with and without the world's data), its body still turned that way 300 ticks later beside a player, an undo
 * back to its marker, a player neither operator nor creative turned away, and no hit from a player in the editor mode.
 * The server and repository files are pointed at temporary files: a test never writes into the repository.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PnjEditeurTests
{
    private static final String CLE = "essai_editeur/aubergiste";
    private static final AtomicInteger CHANGES = new AtomicInteger();
    private static boolean listening;

    private PnjEditeurTests()
    {
    }

    private static void onChanged(final PnjPositions.Changed event)
    {
        if (CLE.equals(event.key()))
        {
            CHANGES.incrementAndGet();
        }
    }

    /**
     * A real server player with a connection that sends nothing, in no player list: {@link GameTestHelper#makeMockServerPlayerInLevel()}
     * logs a player in, and other mods (Kirri's Casino on login, Create every tick) then send it payloads its fake connection never
     * negotiated, which stops the whole test server. Not a FakePlayer: this one can be seen by the NPCs' look goal once added
     * to the level's player list ({@link ServerLevel#players()}), which is all the 300-tick check needs.
     */
    private static ServerPlayer player(final GameTestHelper helper, final boolean creative, final String name)
    {
        final CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        final ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation())
        {
            @Override
            public boolean isSpectator()
            {
                return false;
            }

            @Override
            public boolean isCreative()
            {
                return creative;
            }
        };
        final Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player, cookie)
        {
            @Override
            public void send(final Packet<?> packet, @Nullable final PacketSendListener listener)
            {
                // Mute: nothing reaches a client that does not exist
            }
        };
        return player;
    }

    private static List<ShopkeeperEntity> withKey(final ServerLevel level, final BlockPos pos)
    {
        return level.getEntitiesOfClass(ShopkeeperEntity.class, new AABB(pos).inflate(20), e -> e.isAlive() && CLE.equals(e.getPersistentData().getString(CiteSpawns.TAG)));
    }

    private static boolean near(final Vec3 a, final Vec3 b)
    {
        return a.distanceTo(b) < 1e-3;
    }

    private static boolean sameYaw(final float a, final float b)
    {
        return Math.abs(Mth.wrapDegrees(a - b)) <= 1f;
    }

    @GameTest(template = "empty", timeoutTicks = 700)
    public static void deplacerTournerSauverRegenerer(final GameTestHelper helper)
    {
        if (!listening)
        {
            listening = true;
            NeoForge.EVENT_BUS.addListener(PnjEditeurTests::onChanged);
        }
        CHANGES.set(0);
        final ServerLevel level = helper.getLevel();
        final Path serveur;
        final Path depot;
        try
        {
            serveur = Files.createTempFile("pnj-serveur", ".json");
            depot = Files.createTempFile("pnj-depot", ".json");
            Files.delete(serveur);
        }
        catch (final IOException e)
        {
            helper.fail("no temporary file: " + e);
            return;
        }
        PnjPositions.rediriger(serveur, depot, Map.of());
        // The editor is the operators' and the Intendants' (CIT-07): the one who edits here is an Intendant, in creative
        final ServerPlayer op = player(helper, true, "pnj-createur");
        final ServerPlayer passant = player(helper, false, "pnj-survie");
        final ServerPlayer createur = player(helper, true, "pnj-creatif");
        final Empire empire = Empire.get(level.getServer());
        empire.intendants().add(op.getUUID());
        final Runnable cleanup = () -> {
            PnjEditeur.handle(op, PnjEditPayload.mode(false));
            empire.intendants().remove(op.getUUID());
            level.players().remove(op);
            PnjPositions.restaurer();
            try
            {
                Files.deleteIfExists(serveur);
                Files.deleteIfExists(depot);
            }
            catch (final IOException ignored)
            {
                // A temporary file left behind is harmless
            }
        };
        try
        {
            for (int x = 0; x < 12; x++)
            {
                for (int z = 0; z < 12; z++)
                {
                    helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                    helper.setBlock(new BlockPos(x, 2, z), Blocks.AIR);
                    helper.setBlock(new BlockPos(x, 3, z), Blocks.AIR);
                }
            }
            final BlockPos pos = helper.absolutePos(new BlockPos(5, 2, 5));
            final Marker marker = Marker.vendor(0, 0, 0, Direction.NORTH, "aubergiste").withKey("essai_editeur");
            final CiteSpawns spawns = CiteSpawns.get(level.getServer());
            if (!(spawns.apply(level, marker, pos) instanceof ShopkeeperEntity first))
            {
                fail(helper, cleanup, "the NPC was not made");
                return;
            }
            final Vec3 base = Vec3.atBottomCenterOf(pos);
            final float baseYaw = Direction.NORTH.toYRot();
            if (!near(first.position(), base) || first.edited() || first.citeBase() == null || !near(first.citeBase(), base))
            {
                fail(helper, cleanup, "a fresh NPC should stand on its marker, unedited, its base known; at " + first.position() + " base " + first.citeBase());
                return;
            }
            op.moveTo(base.x + 3, base.y, base.z, 0, 0);
            passant.moveTo(base.x - 3, base.y, base.z, 0, 0);

            // 7. Neither operator nor creative: turned away, nothing moves
            if (passant.hasPermissions(2))
            {
                fail(helper, cleanup, "the survival mock player should not be an operator on the test server");
                return;
            }
            final PnjEditeur.Resultat refusEntree = PnjEditeur.handle(passant, PnjEditPayload.mode(true));
            final PnjEditeur.Resultat refus = PnjEditeur.handle(passant, new PnjEditPayload(first.getId(), PnjEditPayload.SAVE, 2, 0, -1, 90));
            if (refusEntree.ok() || refus.ok() || PnjEditeur.enEdition(passant) || !near(first.position(), base) || first.edited() || CHANGES.get() != 0)
            {
                fail(helper, cleanup, "a survival player who is not an operator must be turned away: " + refusEntree + " " + refus);
                return;
            }

            // 7 bis. Creative alone is not enough (CIT-07): a non-operator in creative would move a vendor for good
            createur.moveTo(base.x - 3, base.y, base.z, 0, 0);
            final PnjEditeur.Resultat refusCreatif = PnjEditeur.handle(createur, PnjEditPayload.mode(true));
            final PnjEditeur.Resultat refusDeplacement = PnjEditeur.handle(createur, new PnjEditPayload(first.getId(), PnjEditPayload.SAVE, 2, 0, -1, 90));
            if (refusCreatif.ok() || refusDeplacement.ok() || PnjEditeur.enEdition(createur) || !near(first.position(), base) || first.edited() || CHANGES.get() != 0)
            {
                fail(helper, cleanup, "a creative player who is neither operator nor Intendant must be turned away: " + refusCreatif + " " + refusDeplacement);
                return;
            }

            // 2. Save +2, 0, -1, yaw 90: the NPC follows
            if (!PnjEditeur.handle(op, PnjEditPayload.mode(true)).ok() || !PnjEditeur.enEdition(op))
            {
                fail(helper, cleanup, "an Intendant enters the editor");
                return;
            }
            final PnjEditeur.Resultat saved = PnjEditeur.handle(op, new PnjEditPayload(first.getId(), PnjEditPayload.SAVE, 2, 0, -1, 90));
            final Vec3 moved = base.add(2, 0, -1);
            if (!saved.ok() || !near(first.position(), moved) || !first.edited() || !sameYaw(first.lacet(), 90) || CHANGES.get() != 1)
            {
                fail(helper, cleanup, "after a save the NPC should stand at " + moved + " facing 90: " + saved + ", at " + first.position() + ", events " + CHANGES.get());
                return;
            }
            final PnjEditeur.Resultat tooFar = PnjEditeur.handle(op, new PnjEditPayload(first.getId(), PnjEditPayload.SAVE, 17, 0, 0, 0));
            if (tooFar.ok() || !near(first.position(), moved))
            {
                fail(helper, cleanup, "an offset over 16 blocks must be refused");
                return;
            }
            final String depotText = Files.readString(depot, StandardCharsets.UTF_8);
            if (!PnjEcarts.lire(depotText).containsKey(CLE) || !Files.exists(serveur) || !PnjEcarts.lire(Files.readString(serveur, StandardCharsets.UTF_8)).containsKey(CLE))
            {
                fail(helper, cleanup, "the save should be in the server file and the repository file: " + depotText);
                return;
            }

            // 8. A player in the editor mode does not hurt the NPC, even in creative
            if (first.hurt(level.damageSources().playerAttack(op), 5))
            {
                fail(helper, cleanup, "a player in the editor mode must not hurt an NPC");
                return;
            }

            // 3. Regenerated: the new NPC stands where it was saved, faces the same way, and is alone
            if (!(spawns.apply(level, marker, pos) instanceof ShopkeeperEntity second) || !near(second.position(), moved) || !sameYaw(second.lacet(), 90)
              || withKey(level, pos).size() != 1)
            {
                fail(helper, cleanup, "after a regeneration the NPC should be alone at " + moved + " facing 90; found " + withKey(level, pos).size());
                return;
            }
            // 4. 300 ticks later, a player 3 blocks to its side: the body still faces the saved yaw
            op.moveTo(moved.x + 3, moved.y, moved.z, 0, 0);
            level.players().add(op);
            helper.runAfterDelay(300, () -> {
                try
                {
                    if (!second.isAlive() || !sameYaw(second.yBodyRot, 90))
                    {
                        fail(helper, cleanup, "300 ticks later the body should still face 90, it faces " + second.yBodyRot);
                        return;
                    }
                    // 5. A regeneration in a world without this data: the server file brings the edit back
                    PnjPositions.get(level.getServer()).oublier();
                    if (!(spawns.apply(level, marker, pos) instanceof ShopkeeperEntity third) || !near(third.position(), moved) || !sameYaw(third.lacet(), 90))
                    {
                        fail(helper, cleanup, "without the world's data, the server file should still place the NPC at " + moved);
                        return;
                    }
                    // 6. Undo to "never edited": back on its marker, free to turn again, gone from the repository file
                    final PnjEditeur.Resultat undone = PnjEditeur.handle(op, new PnjEditPayload(third.getId(), PnjEditPayload.UNDO_TO, 0, 0, 0, Float.NaN));
                    if (!undone.ok() || !near(third.position(), base) || third.edited() || !sameYaw(third.getYRot(), baseYaw)
                      || PnjEcarts.lire(Files.readString(depot, StandardCharsets.UTF_8)).containsKey(CLE) || PnjPositions.lookup(level.getServer(), CLE) != null)
                    {
                        fail(helper, cleanup, "the undo should bring the NPC back to " + base + ": " + undone + ", at " + third.position());
                        return;
                    }
                    // 7. What the editor sends for "Origine" then Enter on an edited NPC: RESET drops the retouch, not a zero offset
                    final PnjEditeur.Resultat resaved = PnjEditeur.handle(op, new PnjEditPayload(third.getId(), PnjEditPayload.SAVE, 1, 0, 0, 45));
                    final PnjEditeur.Resultat reset = PnjEditeur.handle(op, new PnjEditPayload(third.getId(), PnjEditPayload.RESET, 0, 0, 0, 0));
                    if (!resaved.ok() || !reset.ok() || !near(third.position(), base) || third.edited() || !sameYaw(third.getYRot(), baseYaw)
                      || PnjEcarts.lire(Files.readString(depot, StandardCharsets.UTF_8)).containsKey(CLE) || PnjPositions.lookup(level.getServer(), CLE) != null)
                    {
                        fail(helper, cleanup, "RESET should bring the NPC back to " + base + " unedited and drop its line: " + reset + ", at " + third.position());
                        return;
                    }
                    third.discard();
                    cleanup.run();
                    helper.succeed();
                }
                catch (final GameTestAssertException e)
                {
                    throw e;
                }
                catch (final IOException | RuntimeException e)
                {
                    fail(helper, cleanup, "unexpected: " + e);
                }
            });
        }
        catch (final GameTestAssertException e)
        {
            throw e;
        }
        catch (final IOException | RuntimeException e)
        {
            fail(helper, cleanup, "unexpected: " + e);
        }
    }

    /**
     * The marker spot an NPC keeps, far from spawn, where the test structures sometimes land: once synced as a float it came
     * back -9292592.0 for -9292592.5, so an undo put the NPC half a block off its marker. Checked here on fixed coordinates,
     * not on wherever this run's structure happens to stand, through the synced data and a save and reload.
     */
    @GameTest(template = "empty")
    public static void baseExacteLoinDuSpawn(final GameTestHelper helper)
    {
        final Vec3[] spots = {
          new Vec3(-9292592.5, 64, 29999998.5),
          new Vec3(29999999.5, -60, -29999999.5),
          new Vec3(-16384.73, 120.25, 16384.31),
          new Vec3(0.5, 0, -0.5)
        };
        for (final Vec3 spot : spots)
        {
            final ShopkeeperEntity keeper = ShopEntities.VENDEUR.get().create(helper.getLevel());
            final ShopkeeperEntity reloaded = ShopEntities.VENDEUR.get().create(helper.getLevel());
            if (keeper == null || reloaded == null)
            {
                helper.fail("no NPC made");
                return;
            }
            keeper.setCite(CLE, spot.x, spot.y, spot.z, 90);
            final Vec3 synced = keeper.citeBase();
            final CompoundTag tag = new CompoundTag();
            keeper.addAdditionalSaveData(tag);
            reloaded.readAdditionalSaveData(tag);
            final Vec3 read = reloaded.citeBase();
            if (synced == null || synced.distanceTo(spot) > 1e-6 || read == null || read.distanceTo(spot) > 1e-6)
            {
                helper.fail("the base " + spot + " should come back exact: synced " + synced + ", after a save " + read);
                return;
            }
        }
        helper.succeed();
    }

    /**
     * A city already standing: an NPC nobody moved takes the shipped place on its first tick, once; one put back on its
     * marker in this world stays there. In its own batch: the sources redirected here are shared by every test.
     */
    @GameTest(template = "empty", batch = "pnj_place_livree")
    public static void placeLivreeAuChargement(final GameTestHelper helper) throws IOException
    {
        final ServerLevel level = helper.getLevel();
        final Path serveur = Files.createTempFile("pnj-serveur", ".json");
        Files.delete(serveur);
        PnjPositions.rediriger(serveur, null, Map.of(CLE, PnjEcarts.Ecart.of(-0.5, 0, 3, 90)));
        final PnjPositions monde = PnjPositions.get(level.getServer());
        try
        {
            monde.oublier();
            final Vec3 base = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 5)));
            final ShopkeeperEntity livre = charge(level, base);
            if (!near(livre.position(), base.add(-0.5, 0, 3)) || !livre.edited() || !sameYaw(livre.lacet(), 90))
            {
                helper.fail("an NPC never moved should take the shipped place: at " + livre.position() + ", marker " + base);
                return;
            }
            monde.put(CLE, PnjEcarts.Ecart.ORIGINE);
            final ShopkeeperEntity remis = charge(level, base);
            if (!near(remis.position(), base) || remis.edited())
            {
                helper.fail("an NPC put back on its marker in this world should stay there: at " + remis.position());
                return;
            }
        }
        finally
        {
            monde.oublier();
            PnjPositions.restaurer();
            Files.deleteIfExists(serveur);
        }
        helper.succeed();
    }

    /** An unmoved NPC on its marker, after its first tick in the world. */
    private static ShopkeeperEntity charge(final ServerLevel level, final Vec3 base)
    {
        final ShopkeeperEntity keeper = ShopEntities.VENDEUR.get().create(level);
        keeper.setCite(CLE, base.x, base.y, base.z, 0);
        keeper.moveTo(base.x, base.y, base.z, 0, 0);
        keeper.setNoGravity(true);
        keeper.tickCount = 1;
        keeper.tick();
        return keeper;
    }

    private static void fail(final GameTestHelper helper, final Runnable cleanup, final String message)
    {
        cleanup.run();
        helper.fail(message);
    }
}
