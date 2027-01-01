package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.colony.ICitizenData;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import com.minecolonies.api.entity.citizen.AbstractEntityCitizen;
import com.minecolonies.api.blocks.ModBlocks;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.minecolonies.core.colony.buildings.modules.GuardBuildingModule;
import com.minecolonies.core.entity.ai.workers.guard.AbstractEntityAIGuard;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.pvp.PaixDesVilles;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Who may hurt whom between two players' own towns (retour S16 de Duncan, 2026-12-30: « Ariuk ne pouvait pas taper mes
 * troupes »): both ways during an assault, with the hand, the bow and a spell, and nothing outside of it.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class CoupsEnGuerreTests
{
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static final int FORCE = 12;
    /** The defender's town, on its own lands: closer, they would be the attacker's, founded first. */
    private static final int LOIN = 240;

    private CoupsEnGuerreTests()
    {
    }

    @GameTest(template = "empty", batch = "coups_en_guerre", timeoutTicks = 400)
    public static void deuxVillesDeJoueursSeFrappentPendantLAssautSeulement(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final MinecraftServer server = level.getServer();
        for (final BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(LOIN - 60, 1, -20)), helper.absolutePos(new BlockPos(LOIN + 20, 1, 60))))
        {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final ServerPlayer attaquant = joueur(helper, "s16_a", new BlockPos(1, 2, 1));
        final ServerPlayer defenseur = joueur(helper, "s16_d", new BlockPos(LOIN - 2, 2, 39));
        final ServerPlayer passant = joueur(helper, "s16_p", new BlockPos(LOIN - 1, 2, 42));
        final ServerPlayer ami = joueur(helper, "s16_b", new BlockPos(3, 2, 1));
        final IColony a = AdminTests.town(helper, attaquant, "Coups A " + NEXT.get(), new BlockPos(2, 2, 2));
        final IColony d = AdminTests.town(helper, defenseur, "Coups D " + NEXT.get(), new BlockPos(LOIN, 2, 40));
        final int cx = d.getCenter().getX() >> 4;
        final int cz = d.getCenter().getZ() >> 4;
        forcer(level, cx, cz, true);
        final boolean pvp = server.isPvpAllowed();
        final Wars wars = Wars.get(server);
        final Runnable ranger = () -> {
            server.setPvpAllowed(pvp);
            for (final IColony[] pair : WarAssaults.running())
            {
                WarAssaults.recall(pair[0], pair[1].getID());
            }
            for (final IColony ville : new IColony[] {a, d})
            {
                wars.removeColony(ville.getID());
                IColonyManager.getInstance().deleteColonyByWorld(ville.getID(), false, level);
            }
            for (final ServerPlayer each : new ServerPlayer[] {attaquant, defenseur, passant, ami})
            {
                ArenaSessionTests.leave(each);
            }
            forcer(level, cx, cz, false);
        };
        final AbstractEntityCitizen[] gens = new AbstractEntityCitizen[2];
        helper.runAfterDelay(70, () -> etape(ranger, () -> {
            server.setPvpAllowed(true);
            a.getPermissions().addPlayer(ami.getUUID(), ami.getGameProfile().getName(), a.getPermissions().getRankOfficer());
            memeVille(helper, attaquant, ami, "en paix, dans leur ville");
            final BlockPos dehors = helper.absolutePos(new BlockPos(LOIN / 2 + 10, 2, 20));
            helper.assertTrue(IColonyManager.getInstance().getColonyByPosFromWorld(level, dehors) == null, "le terrain neutre est dans une ville");
            List.of(attaquant, ami, defenseur).forEach(p -> p.teleportTo(level, dehors.getX() + 0.5, dehors.getY(), dehors.getZ() + 0.5, 0, 0));
            memeVille(helper, attaquant, ami, "en paix, hors de toute ville");
            helper.assertTrue(blesse(defenseur, attaquant) && fleche(attaquant, defenseur) && sort(defenseur, attaquant), "deux villes ne se battent plus hors des villes");
            final ServerLevel arene = java.util.stream.StreamSupport.stream(server.getAllLevels().spliterator(), false).filter(ArenaDimensions::isArena).findFirst().orElse(null);
            helper.assertTrue(arene != null, "aucune arène sur ce serveur");
            helper.assertTrue(!PaixDesVilles.protege(new FakePlayer(arene, attaquant.getGameProfile()), new FakePlayer(arene, ami.getGameProfile())),
              "deux joueurs d'une même ville ne se battent plus en arène");
            final BlockPos chezLui = helper.absolutePos(new BlockPos(LOIN - 2, 2, 39));
            defenseur.teleportTo(level, chezLui.getX() + 0.5, chezLui.getY(), chezLui.getZ() + 0.5, 0, 0);
            final BlockPos devant = helper.absolutePos(new BlockPos(LOIN - 2, 2, 42));
            List.of(attaquant, ami).forEach(p -> p.teleportTo(level, devant.getX() + 0.5, devant.getY(), devant.getZ() + 0.5, 0, 0));
            for (int i = 0; i < 2; i++)
            {
                final ICitizenData data = d.getCitizenManager().createAndRegisterCivilianData();
                d.getCitizenManager().spawnOrCreateCivilian(data, level, helper.absolutePos(new BlockPos(LOIN - 4 + i, 2, 44)), true);
                if (i == 0)
                {
                    tour(helper, d).getModulesByType(GuardBuildingModule.class).get(0).assignCitizen(data);
                }
                gens[i] = data.getEntity().orElse(null);
                helper.assertTrue(gens[i] != null, "habitant " + i + " absent du monde");
            }
            final AbstractEntityCitizen garde = gens[0];
            GuerreEssai.ouvrir(server, a, d);

            helper.assertTrue(d.isCoordInColony(level, attaquant.blockPosition()), "l'attaquant n'est pas sur les terres du défenseur");
            // At war, no assault yet: nothing changes
            helper.assertTrue(refuse(attaquant, garde), "le coup sur un garde passe avant l'assaut");
            helper.assertTrue(!blesse(garde, attaquant), "le garde est blessé avant l'assaut, rang " + d.getPermissions().getRank(attaquant).getName());
            helper.assertTrue(refuse(attaquant, defenseur), "le coup entre joueurs passe avant l'assaut");
            helper.assertTrue(tirRefuse(attaquant), "l'arc de l'attaquant tire dans la ville avant l'assaut");
            helper.assertTrue(!sort(defenseur, attaquant) && !fleche(defenseur, attaquant), "un sort ou une flèche blesse un joueur dans sa ville avant l'assaut");
            helper.assertTrue(sort(attaquant, defenseur), "le défenseur ne blesse plus un visiteur chez lui");
            helper.assertTrue(!AbstractEntityAIGuard.isAttackableTarget(garde, attaquant), "le garde attaque avant l'assaut");

            final String refus = WarAssaults.launch(level, a, d, null, 1);
            helper.assertTrue(refus == null, "assaut refusé : " + refus);

            // The attacker against the town's guards: hand, arrow, spell
            helper.assertTrue(!refuse(attaquant, garde), "S16 : le coup de l'attaquant sur un garde est refusé");
            helper.assertTrue(blesse(garde, attaquant), "S16 : le coup de l'attaquant ne blesse pas le garde");
            helper.assertTrue(!tirRefuse(attaquant), "l'arc de l'attaquant ne tire pas");
            helper.assertTrue(fleche(garde, attaquant), "la flèche de l'attaquant ne blesse pas le garde");
            helper.assertTrue(sort(garde, attaquant), "le sort de l'attaquant ne blesse pas le garde");
            helper.assertTrue(AbstractEntityAIGuard.isAttackableTarget(garde, attaquant), "le garde ignore l'attaquant");

            // Both players, both ways
            helper.assertTrue(!refuse(attaquant, defenseur) && blesse(defenseur, attaquant), "l'attaquant ne frappe pas le défenseur");
            helper.assertTrue(!refuse(defenseur, attaquant) && blesse(attaquant, defenseur), "le défenseur ne frappe pas l'attaquant");
            helper.assertTrue(fleche(attaquant, defenseur) && fleche(defenseur, attaquant), "une flèche entre joueurs ne blesse pas");
            helper.assertTrue(sort(defenseur, attaquant), "le sort de l'attaquant ne blesse pas le défenseur pendant l'assaut");

            memeVille(helper, attaquant, ami, "en pleine bataille");

            // The defender against the assault's troops
            final AssaultTroop troupe = WarAssaults.troopsOf(d).get(0);
            helper.assertTrue(!refuse(defenseur, troupe), "le coup du défenseur sur une troupe est refusé");
            helper.assertTrue(!tirRefuse(defenseur), "l'arc du défenseur ne tire pas");

            // Those who stay out of it
            helper.assertTrue(refuse(attaquant, gens[1]) && !blesse(gens[1], attaquant), "l'attaquant frappe un habitant qui n'est pas garde");
            helper.assertTrue(refuse(passant, garde) && !blesse(garde, passant), "un étranger à la guerre frappe un garde");
            helper.assertTrue(refuse(passant, defenseur) && refuse(attaquant, passant), "un étranger à la guerre se bat");
            helper.assertTrue(!AbstractEntityAIGuard.isAttackableTarget(garde, defenseur), "le garde attaque son propre joueur");
        }));
        // A raider just come is invulnerable a moment (MineColonies)
        helper.runAfterDelay(200, () -> etape(ranger, () -> {
            helper.assertTrue(!WarAssaults.troopsOf(d).isEmpty(), "plus de troupe sur le terrain");
            final AssaultTroop troupe = WarAssaults.troopsOf(d).get(0);
            helper.assertTrue(blesse(troupe, defenseur), "le défenseur ne blesse pas une troupe (invulnérable : " + troupe.isInvulnerable() + ", ticks " + troupe.tickCount + ")");
            WarAssaults.recall(a, d.getID());
            helper.assertTrue(refuse(attaquant, gens[0]) && !blesse(gens[0], attaquant), "le garde se laisse frapper après l'assaut");
            helper.assertTrue(refuse(attaquant, defenseur), "le coup entre joueurs passe après l'assaut");
            ranger.run();
            helper.succeed();
        }));
    }

    /** A finished guard tower: a guard without one has no orders, and MineColonies' code fails on him. */
    private static IBuilding tour(final GameTestHelper helper, final IColony ville)
    {
        final ServerLevel level = helper.getLevel();
        final BlockPos pos = helper.absolutePos(new BlockPos(LOIN - 10, 2, 44));
        level.setBlock(pos, ModBlocks.blockHutGuardTower.defaultBlockState(), Block.UPDATE_ALL);
        final AbstractTileEntityColonyBuilding hutte = (AbstractTileEntityColonyBuilding) level.getBlockEntity(pos);
        hutte.setStructurePack(com.ldtteam.structurize.storage.StructurePacks.getStructurePack("Minecolonies Original"));
        hutte.setBlueprintPath("military/guardtower1.blueprint");
        final IBuilding tour = ville.getBuildingManager().addNewBuilding(hutte, level);
        tour.setBuildingLevel(1);
        return tour;
    }

    /** Neither the hand, nor an arrow, nor a spell, either way. */
    private static void memeVille(final GameTestHelper helper, final ServerPlayer un, final ServerPlayer deux, final String quand)
    {
        helper.assertTrue(!blesse(un, deux) && !fleche(un, deux) && !sort(un, deux) && !blesse(deux, un) && !fleche(deux, un) && !sort(deux, un),
          quand + " : deux joueurs d'une même ville se blessent");
        helper.assertTrue(PaixDesVilles.protege(un, deux) && PaixDesVilles.protege(deux, un), quand + " : un sort nuisible passe entre deux joueurs d'une même ville");
    }

    private static boolean refuse(final ServerPlayer frappeur, final Entity cible)
    {
        return NeoForge.EVENT_BUS.post(new AttackEntityEvent(frappeur, cible)).isCanceled();
    }

    private static boolean tirRefuse(final ServerPlayer tireur)
    {
        return NeoForge.EVENT_BUS.post(new ArrowLooseEvent(tireur, new ItemStack(Items.BOW), tireur.level(), 20, true)).isCanceled();
    }

    private static boolean blesse(final LivingEntity cible, final ServerPlayer par)
    {
        return touche(cible, () -> cible.hurt(par.damageSources().playerAttack(par), 3));
    }

    private static boolean fleche(final LivingEntity cible, final ServerPlayer par)
    {
        final Arrow arrow = new Arrow(par.level(), par, new ItemStack(Items.ARROW), null);
        return touche(cible, () -> cible.hurt(par.damageSources().arrow(arrow, par), 3));
    }

    /** What a spell's projectile does: magic, by the player, through something else than his hand. */
    private static boolean sort(final LivingEntity cible, final ServerPlayer par)
    {
        final Arrow arrow = new Arrow(par.level(), par, new ItemStack(Items.ARROW), null);
        return touche(cible, () -> cible.hurt(par.damageSources().indirectMagic(arrow, par), 3));
    }

    private static boolean touche(final LivingEntity cible, final Runnable coup)
    {
        if (cible instanceof ServerPlayer joueur)
        {
            ArenaSafeZoneTests.ready(joueur);
        }
        cible.invulnerableTime = 0;
        cible.setHealth(cible.getMaxHealth());
        coup.run();
        return cible.getHealth() < cible.getMaxHealth();
    }

    private static ServerPlayer joueur(final GameTestHelper helper, final String nom, final BlockPos rel)
    {
        final ServerPlayer player = ArenaSessionTests.join(helper, new GameProfile(UUID.randomUUID(), nom + NEXT.incrementAndGet()));
        final BlockPos at = helper.absolutePos(rel);
        player.teleportTo(helper.getLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void forcer(final ServerLevel level, final int cx, final int cz, final boolean oui)
    {
        for (int dx = -FORCE; dx <= FORCE; dx++)
        {
            for (int dz = -FORCE; dz <= FORCE; dz++)
            {
                level.setChunkForced(cx + dx, cz + dz, oui);
            }
        }
    }

    private static void etape(final Runnable ranger, final Runnable corps)
    {
        try
        {
            corps.run();
        }
        catch (final RuntimeException e)
        {
            ranger.run();
            throw e;
        }
    }
}
