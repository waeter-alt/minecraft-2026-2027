package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.CampsPayload;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Diplomacy;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.Camps;
import fr.kodistan.interregne.war.CampsSync;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Allies blue, enemies red (R47): one assault seen by each side gives opposite lists, an ally sees what the town he helps
 * sees, a neutral and an ally of both towns see nothing, and everyone's lists are emptied once it is over.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CampsTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    /** Chunks kept loaded around the defending town, in each direction: its troops spawn on a ring around it. */
    private static final int FORCE = 12;

    private CampsTests()
    {
    }

    @GameTest(template = "empty", batch = "camps_assaut", timeoutTicks = 300)
    public static void unAssautVuDesDeuxCamps(final GameTestHelper helper)
    {
        final MinecraftServer server = helper.getLevel().getServer();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(-20, 1, -20)), helper.absolutePos(new BlockPos(60, 1, 60))))
        {
            helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer pa = player(helper, "camp_a_", new BlockPos(1, 2, 1));
        final ServerPlayer pd = player(helper, "camp_d_", new BlockPos(39, 2, 39));
        final ServerPlayer pc = player(helper, "camp_c_", new BlockPos(39, 2, 1));
        final ServerPlayer neutre = player(helper, "camp_n_", new BlockPos(1, 2, 39));
        final IColony a = AdminTests.town(helper, pa, "Camp attaque", new BlockPos(2, 2, 2));
        final IColony d = AdminTests.town(helper, pd, "Camp défense", new BlockPos(40, 2, 40));
        final IColony c = AdminTests.town(helper, pc, "Camp allié", new BlockPos(40, 2, 2));
        final Wars wars = Wars.get(server);
        final Alliances alliances = Alliances.get(server);
        wars.declare(a.getID(), d.getID(), server.overworld().getGameTime() - Diplomacy.noticeTicks() - 1);
        final int ccx = d.getCenter().getX() >> 4;
        final int ccz = d.getCenter().getZ() >> 4;
        forcer(helper, ccx, ccz, true);
        final Runnable clean = () -> {
            for (final IColony[] pair : WarAssaults.running())
            {
                WarAssaults.recall(pair[0], pair[1].getID());
            }
            alliances.doBreak(c.getID(), a.getID());
            alliances.doBreak(c.getID(), d.getID());
            for (final IColony town : new IColony[] {a, d, c})
            {
                wars.removeColony(town.getID());
                IColonyManager.getInstance().deleteColonyByWorld(town.getID(), false, helper.getLevel());
            }
            for (final ServerPlayer player : new ServerPlayer[] {pa, pd, pc, neutre})
            {
                ArenaSessionTests.leave(player);
            }
            forcer(helper, ccx, ccz, false);
        };
        helper.runAfterDelay(70, () -> step(clean, () -> {
            helper.assertTrue(CampsSync.vue(pa).vide(), "des camps avant l'assaut");
            final String refus = WarAssaults.launch(helper.getLevel(), a, d, null, 2);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);
            final List<AssaultTroop> troupes = WarAssaults.troopsOf(d);
            helper.assertTrue(!troupes.isEmpty(), "aucune troupe sur le terrain");

            final CampsPayload attaque = CampsSync.vue(pa);
            final CampsPayload defense = CampsSync.vue(pd);
            for (final AssaultTroop troupe : troupes)
            {
                helper.assertTrue(attaque.allies().contains(troupe.getId()) && !attaque.ennemis().contains(troupe.getId()), "l'attaquant ne voit pas sa troupe en bleu");
                helper.assertTrue(defense.ennemis().contains(troupe.getId()) && !defense.allies().contains(troupe.getId()), "le défenseur ne voit pas la troupe en rouge");
            }
            helper.assertTrue(attaque.ennemis().contains(pd.getId()) && defense.ennemis().contains(pa.getId()), "les deux joueurs ne se voient pas ennemis");
            helper.assertTrue(!attaque.allies().contains(pa.getId()) && !attaque.ennemis().contains(pa.getId()), "l'attaquant est dans sa propre liste");
            helper.assertTrue(attaque.etendards().get(d.getID()) == Camps.Etendard.TIEN, "l'étendard de l'attaquant n'est pas le sien");
            helper.assertTrue(defense.etendards().get(d.getID()) == Camps.Etendard.ENNEMI, "l'étendard n'est pas ennemi pour le défenseur");
            helper.assertTrue(CampsSync.vue(neutre).vide() && CampsSync.vue(pc).vide(), "un neutre a un camp");
            helper.assertTrue(!attaque.allies().contains(neutre.getId()) && !attaque.ennemis().contains(neutre.getId()), "un neutre est coloré");

            // Two crossed proposals make an alliance
            alliances.doPropose(c.getID(), d.getID());
            alliances.doPropose(d.getID(), c.getID());
            helper.assertTrue(alliances.areAllied(c.getID(), d.getID()), "alliance de test non signée");
            helper.assertTrue(CampsSync.vue(pc).ennemis().contains(troupes.get(0).getId()) && CampsSync.vue(pc).allies().contains(pd.getId()),
              "l'allié du défenseur ne voit pas ce que voit le défenseur");
            helper.assertTrue(CampsSync.vue(pd).allies().contains(pc.getId()) && CampsSync.vue(pa).ennemis().contains(pc.getId()), "l'allié du défenseur n'est pas de son camp");
            alliances.doPropose(c.getID(), a.getID());
            alliances.doPropose(a.getID(), c.getID());
            helper.assertTrue(CampsSync.vue(pc).vide() && !CampsSync.vue(pa).allies().contains(pc.getId()) && !CampsSync.vue(pd).allies().contains(pc.getId()),
              "l'allié des deux villes a pris un camp");
            alliances.doBreak(c.getID(), d.getID());
            helper.assertTrue(CampsSync.vue(pc).allies().contains(pa.getId()) && CampsSync.vue(pc).etendards().get(d.getID()) == Camps.Etendard.ALLIE,
              "l'allié de l'attaquant ne voit pas ce que voit l'attaquant");
        }));
        helper.runAfterDelay(84, () -> step(clean, () -> {
            helper.assertTrue(WarAssaults.hasAssault(d), "l'assaut s'est arrêté tout seul");
            helper.assertTrue(!CampsSync.envoye(pa).vide() && !CampsSync.envoye(pd).vide(), "les camps n'ont pas été envoyés aux joueurs");
            helper.assertTrue(CampsSync.envoye(neutre).vide(), "les camps ont été envoyés à un neutre");
            WarAssaults.recall(a, d.getID());
            helper.assertTrue(CampsSync.vue(pa).vide() && CampsSync.vue(pd).vide(), "des camps après l'assaut");
        }));
        helper.runAfterDelay(98, () -> step(clean, () -> {
            helper.assertTrue(CampsSync.envoye(pa).vide() && CampsSync.envoye(pd).vide(), "les camps restent chez les joueurs après l'assaut");
            clean.run();
            helper.succeed();
        }));
    }

    private static void forcer(final GameTestHelper helper, final int ccx, final int ccz, final boolean force)
    {
        for (int dx = -FORCE; dx <= FORCE; dx++)
        {
            for (int dz = -FORCE; dz <= FORCE; dz++)
            {
                helper.getLevel().setChunkForced(ccx + dx, ccz + dz, force);
            }
        }
    }

    private static void step(final Runnable clean, final Runnable body)
    {
        try
        {
            body.run();
        }
        catch (final RuntimeException e)
        {
            clean.run();
            throw e;
        }
    }

    private static ServerPlayer player(final GameTestHelper helper, final String name, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), name + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        return player;
    }
}
