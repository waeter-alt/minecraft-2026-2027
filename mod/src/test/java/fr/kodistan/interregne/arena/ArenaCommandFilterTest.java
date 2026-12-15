package fr.kodistan.interregne.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which command blocks of the arenas survive the import, on commands taken from the arena structures themselves.
 */
class ArenaCommandFilterTest
{
    private static final BoundingBox BOX = new BoundingBox(-56, 64, -56, 55, 116, 55);
    private static final BlockPos BLOCK = new BlockPos(0, 82, 0);

    private static ArenaCommandFilter.Verdict judge(final String command)
    {
        return ArenaCommandFilter.judge(command, BLOCK, BOX);
    }

    @Test
    void serverWideCommandsAreRemoved()
    {
        for (final String command : new String[] {"time set 18000", "gamerule doFireTick false", "difficulty normal", "weather clear",
          "setworldspawn 0 87 0", "forceload add -56 -56 55 55", "kill @e", "kill @e[distance=..70]", "say bonjour", ""})
        {
            assertFalse(judge(command).kept(), command);
        }
    }

    @Test
    void glowingIsRemovedOtherEffectsStay()
    {
        assertFalse(judge("effect give @p[distance=..9,gamemode=!spectator] minecraft:glowing 6 0").kept());
        assertTrue(judge("effect give @p[distance=..9,gamemode=!spectator] minecraft:slowness 4 1").kept());
        assertTrue(judge("effect give @a[distance=..12,gamemode=!spectator] minecraft:darkness 6 0").kept());
    }

    @Test
    void aTargetWithoutBoundsReachesTheWholeServer()
    {
        assertFalse(judge("effect give @a minecraft:slowness 4 1").kept(), "every player of every dimension");
        assertFalse(judge("effect give @p minecraft:slowness 4 1").kept(), "the nearest player may stand in another dimension");
        assertFalse(judge("tellraw @a {\"text\":\"hello\"}").kept());
        assertFalse(judge("effect give Duncan minecraft:slowness 4 1").kept());
        assertTrue(judge("tellraw @a[distance=..30] {\"text\":\"hello world\"}").kept());
    }

    @Test
    void aPortalOfLesPortesIsKeptWithItsEntry()
    {
        final ArenaCommandFilter.Verdict verdict =
          judge("execute positioned ~-12 ~5 ~7 align xyz as @a[dx=1,dy=2,dz=0,gamemode=!spectator] positioned ~-7.0 ~13 ~28.5 run tp @s ~ ~ ~ 180 0");
        assertTrue(verdict.kept(), verdict.reason());
        assertTrue(verdict.teleport());
        assertEquals(1, verdict.triggers().size());
        assertEquals(new AABB(-12, 87, 7, -10, 90, 8), verdict.triggers().getFirst());
    }

    @Test
    void movingOrPlacingOutsideTheBoxIsRemoved()
    {
        assertFalse(judge("tp @a[distance=..4] 0 87 500").kept());
        assertFalse(judge("execute in minecraft:overworld run tp @a[distance=..4] 0 87 0").kept());
        assertFalse(judge("tp @a[distance=..4] @e[type=minecraft:pig,limit=1]").kept(), "towards an entity anywhere");
        assertFalse(judge("fill ~-200 ~ ~ ~ ~ ~ minecraft:stone").kept());
        assertFalse(judge("setblock ~ ~5 ~ minecraft:command_block{Command:\"time set 0\"}").kept());
        assertFalse(judge("setblock ~ ~5 ~ minecraft:repeating_command_block").kept());
        assertTrue(judge("tp @a[distance=..4] ~-20 ~2 ~-33").kept());
    }

    @Test
    void theTrapsOfLePiegeKeepWorking()
    {
        for (final String command : new String[] {
          "execute if block ~-13 ~5 ~-20 minecraft:stone_pressure_plate[powered=true] run setblock ~-34 ~2 ~2 minecraft:redstone_block",
          "execute if score #usine usine matches 0 run fill ~32 ~7 ~-53 ~35 ~7 ~-52 create:brass_casing",
          "execute if score #usine usine matches 103 positioned ~-14 ~5 ~11 align xyz run damage @a[dx=3,dy=2,dz=1,gamemode=!spectator] 1000 minecraft:falling_anvil",
          "execute if score #usine usine matches 120.. run scoreboard players set #usine usine 0",
          "scoreboard objectives add usine dummy",
          "scoreboard players add #usine usine 1",
          "kill @e[type=item,distance=..70]",
          "execute as @a[distance=..5] at @s run summon minecraft:arrow ~ ~6 ~ {Motion:[0.0d,-0.8d,0.0d],pickup:0b}",
          "execute if block ~-12 ~5 ~-20 minecraft:stone_pressure_plate[powered=true] positioned ~-12 ~5 ~-20 run playsound minecraft:entity.wither.spawn master @a[distance=..60] ~ ~ ~ 1 0.6",
          "particle minecraft:dust{color:[0.15f,0.3f,1f],scale:1.4f} ~-20.5 ~19 ~38.0 0.55 .8 0.05 0 3"})
        {
            final ArenaCommandFilter.Verdict verdict = judge(command);
            assertTrue(verdict.kept(), command + " : " + verdict.reason());
            assertFalse(verdict.teleport(), command);
        }
        assertFalse(judge("scoreboard players set Duncan usine 0").kept(), "a real player's score is not a trap timer");
        assertFalse(judge("particle minecraft:flame ~ ~ ~ 0 0 0 0 1 force @a").kept(), "shown to the whole server");
    }
}
