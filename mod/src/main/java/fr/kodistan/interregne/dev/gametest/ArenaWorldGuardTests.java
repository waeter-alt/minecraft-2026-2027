package fr.kodistan.interregne.dev.gametest;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCommandFilter;
import fr.kodistan.interregne.mixin.PlayerListAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The guards of an arena dimension (mod/docs/mode-pvp.md, 3.2): no monster, no spreading fire, no block broken by an
 * explosion. Each check runs in the Portes dimension, far from the arena, and once in the overworld to prove the
 * check itself would see the difference.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class ArenaWorldGuardTests
{
    /** Far from the arena box (and from the overworld test structures). */
    private static final BlockPos SPOT = new BlockPos(3000, 150, 3000);

    private ArenaWorldGuardTests()
    {
    }

    private static ServerLevel arena(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel().getServer()
          .getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arene_portes")));
        if (level == null)
        {
            throw new GameTestAssertException("dimension interregne:arene_portes absente");
        }
        return level;
    }

    @GameTest(template = "empty")
    public static void noMonsterAppears(final GameTestHelper helper)
    {
        final ServerLevel arena = arena(helper);
        for (final MobSpawnType type : new MobSpawnType[] {MobSpawnType.NATURAL, MobSpawnType.SPAWNER, MobSpawnType.REINFORCEMENT})
        {
            helper.assertTrue(EntityType.ZOMBIE.spawn(arena, SPOT, type) == null, "un zombie est apparu dans l'arène (" + type + ")");
            helper.assertTrue(EntityType.CREEPER.spawn(arena, SPOT, type) == null, "un creeper est apparu dans l'arène (" + type + ")");
        }
        helper.assertFalse(SpawnPlacements.checkSpawnRules(EntityType.ZOMBIE, arena, MobSpawnType.NATURAL, SPOT, arena.getRandom()),
          "l'apparition naturelle d'un zombie est permise dans l'arène");

        final Entity cow = EntityType.COW.spawn(arena, SPOT, MobSpawnType.NATURAL);
        helper.assertTrue(cow != null, "seuls les monstres sont refusés");
        cow.discard();
        final Entity control = EntityType.ZOMBIE.spawn(helper.getLevel(), SPOT, MobSpawnType.NATURAL);
        helper.assertTrue(control != null, "témoin : un zombie doit pouvoir apparaître hors de l'arène");
        control.discard();
        helper.succeed();
    }

    /**
     * Fire on planks next to wool, ticked 200 times. The test server turns doFireTick off for everyone; it is turned on
     * for the duration of the check, which runs within one tick.
     */
    @GameTest(template = "empty")
    public static void fireDoesNotSpread(final GameTestHelper helper)
    {
        final GameRules.BooleanValue rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        final boolean before = rule.get();
        rule.set(true, helper.getLevel().getServer());
        try
        {
            final BlockState arenaFire = burn(arena(helper));
            helper.assertTrue(arenaFire.is(Blocks.FIRE) && arenaFire.getValue(FireBlock.AGE) == 0, "le feu a vieilli ou s'est éteint dans l'arène : " + arenaFire);
            helper.assertTrue(arena(helper).getBlockState(SPOT.below()).is(Blocks.OAK_PLANKS), "les planches ont brûlé dans l'arène");
            helper.assertTrue(arena(helper).getBlockState(SPOT.east()).is(Blocks.WHITE_WOOL), "la laine a brûlé dans l'arène");
            helper.assertFalse(lavaLights(arena(helper)), "la lave a allumé un feu dans l'arène");

            final BlockState control = burn(helper.getLevel());
            helper.assertFalse(control.is(Blocks.FIRE) && control.getValue(FireBlock.AGE) == 0, "témoin : hors de l'arène le feu aurait dû vivre");
            helper.assertTrue(lavaLights(helper.getLevel()), "témoin : hors de l'arène la lave aurait dû allumer un feu");
        }
        finally
        {
            rule.set(before, helper.getLevel().getServer());
        }
        helper.succeed();
    }

    private static BlockState burn(final ServerLevel level)
    {
        level.setBlockAndUpdate(SPOT.below(), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(SPOT.east(), Blocks.WHITE_WOOL.defaultBlockState());
        level.setBlockAndUpdate(SPOT.west(), Blocks.WHITE_WOOL.defaultBlockState());
        level.setBlockAndUpdate(SPOT, Blocks.FIRE.defaultBlockState());
        for (int i = 0; i < 200 && level.getBlockState(SPOT).is(Blocks.FIRE); i++)
        {
            level.getBlockState(SPOT).tick(level, SPOT, level.getRandom());
        }
        return level.getBlockState(SPOT);
    }

    /** Lava under a 3x3 pocket of air roofed with planks, random-ticked 300 times: does any fire appear? */
    private static boolean lavaLights(final ServerLevel level)
    {
        final BlockPos lava = SPOT.offset(10, 0, 0);
        for (int x = -2; x <= 2; x++)
        {
            for (int z = -2; z <= 2; z++)
            {
                level.setBlockAndUpdate(lava.offset(x, 1, z), Math.abs(x) == 2 || Math.abs(z) == 2 ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(lava.offset(x, 2, z), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        for (int i = 0; i < 300; i++)
        {
            level.getFluidState(lava).randomTick(level, lava, level.getRandom());
        }
        for (int x = -1; x <= 1; x++)
        {
            for (int z = -1; z <= 1; z++)
            {
                if (level.getBlockState(lava.offset(x, 1, z)).is(Blocks.FIRE))
                {
                    return true;
                }
            }
        }
        return false;
    }

    @GameTest(template = "empty")
    public static void anExplosionBreaksNoBlock(final GameTestHelper helper)
    {
        helper.assertTrue(brokenBy(arena(helper)) == 0, "l'explosion a cassé des blocs dans l'arène");
        helper.assertTrue(brokenBy(helper.getLevel()) > 0, "témoin : hors de l'arène l'explosion aurait dû casser des blocs");
        helper.succeed();
    }

    private static int brokenBy(final ServerLevel level)
    {
        final BlockPos centre = SPOT.offset(-20, 0, 0);
        for (final BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1)))
        {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(centre, Blocks.AIR.defaultBlockState());
        level.explode(null, centre.getX() + 0.5, centre.getY() + 0.5, centre.getZ() + 0.5, 4, Level.ExplosionInteraction.TNT);
        int broken = 0;
        for (final BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1)))
        {
            if (!pos.equals(centre) && !level.getBlockState(pos).is(Blocks.STONE))
            {
                broken++;
            }
        }
        return broken;
    }

    /**
     * A kept particle block of Les Portes, run once with an operator online: nothing may reach the operator (the server
     * keeps commandBlockOutput on, the import removed the arena's own gamerule). The control block in the overworld
     * proves the operator would have heard it.
     */
    @GameTest(template = "empty")
    public static void aKeptCommandBlockStaysSilent(final GameTestHelper helper)
    {
        final String command = "particle minecraft:dust{color:[0.15f,0.3f,1f],scale:1.4f} ~ ~1 ~ 0.55 .8 0.05 0 3";
        final BlockPos at = SPOT.offset(0, 0, 20);
        helper.assertTrue(ArenaCommandFilter.judge(command, at, new BoundingBox(at).inflatedBy(16)).kept(), "le bloc de particules n'est plus gardé à l'import");

        final GameRules rules = helper.getLevel().getGameRules();
        final boolean output = rules.getBoolean(GameRules.RULE_COMMANDBLOCKOUTPUT);
        final boolean feedback = rules.getBoolean(GameRules.RULE_SENDCOMMANDFEEDBACK);
        rules.getRule(GameRules.RULE_COMMANDBLOCKOUTPUT).set(true, helper.getLevel().getServer());
        rules.getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(true, helper.getLevel().getServer());
        try
        {
            helper.assertTrue(heardByOperator(arena(helper), at, command).isEmpty(), "un bloc de commande de l'arène écrit aux opérateurs");
            helper.assertFalse(heardByOperator(helper.getLevel(), at, command).isEmpty(), "témoin : hors de l'arène l'opérateur aurait dû lire le bloc");
        }
        finally
        {
            rules.getRule(GameRules.RULE_COMMANDBLOCKOUTPUT).set(output, helper.getLevel().getServer());
            rules.getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(feedback, helper.getLevel().getServer());
        }
        helper.succeed();
    }

    /** Runs a command block with an operator standing next to it, and returns what the operator received. */
    private static List<Component> heardByOperator(final ServerLevel level, final BlockPos at, final String command)
    {
        final List<Component> heard = new ArrayList<>();
        final FakePlayer operator = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "op_arene"))
        {
            @Override
            public void sendSystemMessage(final Component message, final boolean bypassHiddenChat)
            {
                heard.add(message);
            }
        };
        operator.setPos(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5);
        final PlayerList players = level.getServer().getPlayerList();
        final boolean allOps = players.isAllowCommandsForAllPlayers();
        level.setBlockAndUpdate(at, Blocks.COMMAND_BLOCK.defaultBlockState());
        final CommandBlockEntity block = (CommandBlockEntity) level.getBlockEntity(at);
        block.getCommandBlock().setCommand(command);
        ((PlayerListAccessor) players).interregne$players().add(operator);
        players.setAllowCommandsForAllPlayers(true);
        try
        {
            block.getCommandBlock().performCommand(level);
            if (block.getCommandBlock().getSuccessCount() == 0)
            {
                throw new GameTestAssertException("la commande a échoué, le test ne prouve rien : " + block.getCommandBlock().getLastOutput().getString());
            }
        }
        finally
        {
            players.setAllowCommandsForAllPlayers(allOps);
            ((PlayerListAccessor) players).interregne$players().remove(operator);
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        }
        return heard;
    }
}
