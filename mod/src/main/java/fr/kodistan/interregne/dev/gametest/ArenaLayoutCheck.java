package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaLayouts;
import fr.kodistan.interregne.arena.ArenaVerifier;
import fr.kodistan.interregne.arena.Arenas;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * The shared step of the « arena placed » GameTests (mod/docs/arenes-gameplay.md, 7.1 and 14): each arena's test class
 * has its own {@code layoutIsValid}, in the batch {@link #BATCH}, which calls {@link #importAndVerify}. It places the
 * real arena in its dimension, then runs {@code /arene verifier} on it: the test fails with every problem listed.
 */
public final class ArenaLayoutCheck
{
    /** One batch for the seven placings, to keep the GameTests' length bounded. */
    public static final String BATCH = "arene_pose";
    /** Ticks a placing may take: the timeout of the tests that call this. */
    public static final int IMPORT_TICKS = ArenaImportTests.IMPORT_TICKS;

    private ArenaLayoutCheck()
    {
    }

    /** Places the arena {@code id} and checks it; the test succeeds when no problem is found. */
    public static void importAndVerify(final GameTestHelper helper, final String id)
    {
        importAndVerify(helper, id, (level, arena) -> {
        });
    }

    /**
     * Places the arena {@code id}, checks it, then runs {@code more} on the placed arena (witness blocks of the build),
     * which throws {@link GameTestAssertException} to fail.
     */
    public static void importAndVerify(final GameTestHelper helper, final String id, final BiConsumer<ServerLevel, ArenaDefinition> more)
    {
        final ArenaDefinition arena = Arenas.get(id);
        if (arena == null)
        {
            throw new GameTestAssertException("arène " + id + " non chargée (data/interregne/arene/" + id + ".json)");
        }
        final ServerLevel level = ArenaImporter.level(helper.getLevel().getServer(), arena);
        if (level == null)
        {
            throw new GameTestAssertException("dimension " + arena.dimension() + " absente");
        }
        // The file's layout, not one a test left behind (ArenaSessionTests.openPlain leaves a plain Portes)
        ArenaLayouts.clearOverride(id);
        final ArenaImporter.Job job = ArenaImporter.start(level.getServer(), arena, null);
        helper.startSequence().thenWaitUntil(() -> {
            if (!job.done())
            {
                throw new GameTestAssertException("pose en cours");
            }
        }).thenExecute(() -> {
            final ArenaImporter.Result result = job.result();
            if (!result.success())
            {
                throw new GameTestAssertException(id + " : pose échouée : " + result.message());
            }
            final List<String> problems = ArenaVerifier.check(level, arena);
            if (!problems.isEmpty())
            {
                throw new GameTestAssertException(id + " : " + problems.size() + " problème(s) au vérificateur : " + String.join(" ; ", problems));
            }
            more.accept(level, arena);
        }).thenSucceed();
    }
}
