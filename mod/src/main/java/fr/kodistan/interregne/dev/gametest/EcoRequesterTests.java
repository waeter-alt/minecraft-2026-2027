package fr.kodistan.interregne.dev.gametest;

import com.ldtteam.structurize.api.RotationMirror;
import com.ldtteam.structurize.blueprints.v1.Blueprint;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.workorders.IWorkManager;
import com.minecolonies.api.colony.workorders.WorkOrderType;
import com.minecolonies.core.network.messages.server.DecorationBuildRequestMessage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.colony.BuildContext;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** The player who sent a build request is never billed for a later one. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoRequesterTests
{
    private EcoRequesterTests()
    {
    }

    /**
     * A build request that throws half way leaves no requester behind: the next order without a player is not
     * charged to the one who clicked before.
     */
    @GameTest(template = "empty", batch = "ecoDemandeur")
    public static void aRequesterNeverOutlivesItsTick(final GameTestHelper helper)
    {
        fr.kodistan.interregne.colony.BuildContext.begin(EcoTests.survivor(helper, EcoTests.FRIEND, "eco-ami"));
        // onExecute threw: its RETURN injection, which calls end(), never ran
        helper.runAfterDelay(2, () -> {
            EcoTests.check(helper, fr.kodistan.interregne.colony.BuildContext.requester() == null, "the requester outlived the request");
            fr.kodistan.interregne.colony.BuildContext.end();
            helper.succeed();
        });
    }

    /**
     * A decoration ordered by a player (quarry pit, wall, fountain...) is his to pay: MineColonies creates its order once
     * the plan is loaded, after the request was handled, and it reached the instant builder without anyone to charge.
     */
    @GameTest(template = "empty", batch = "ecoDemandeurDecor")
    public static void aDecorationIsOrderedByWhoAskedForIt(final GameTestHelper helper) throws ReflectiveOperationException
    {
        StructurePacks.waitUntilFinishedLoading();
        final String pack = "Minecolonies Original";
        final String path = "infrastructure/mineshafts/mediumquarryshaft1.blueprint";
        final Blueprint plan = StructurePacks.getBlueprint(pack, path, helper.getLevel().registryAccess());
        EcoTests.check(helper, plan != null, "set-up: the pit's plan is readable");
        final ServerPlayer friend = EcoTests.survivor(helper, EcoTests.FRIEND, "eco-ami");
        final ServerPlayer[] payer = new ServerPlayer[1];
        final int[] orders = {0};
        final IWorkManager work = (IWorkManager) Proxy.newProxyInstance(EcoTests.class.getClassLoader(), new Class<?>[] {IWorkManager.class}, (proxy, method, args) -> {
            if (method.getName().equals("addWorkOrder"))
            {
                orders[0]++;
                payer[0] = BuildContext.requester();
            }
            return EcoBuildOrderTests.lenient(method.getReturnType());
        });
        final IColony colony = (IColony) Proxy.newProxyInstance(EcoTests.class.getClassLoader(), new Class<?>[] {IColony.class}, (proxy, method, args) ->
          switch (method.getName())
          {
              case "getWorkManager" -> work;
              case "getWorld" -> helper.getLevel();
              default -> EcoBuildOrderTests.lenient(method.getReturnType());
          });

        final DecorationBuildRequestMessage message = new DecorationBuildRequestMessage(WorkOrderType.BUILD, helper.absolutePos(new BlockPos(3, 2, 3)), pack, path,
          Level.OVERWORLD, RotationMirror.NONE, BlockPos.ZERO);
        final Method received = DecorationBuildRequestMessage.class.getDeclaredMethod("onExecute", IPayloadContext.class, ServerPlayer.class);
        received.setAccessible(true);
        received.invoke(message, null, friend);
        // What Structurize calls back with the plan, a few ticks later
        final Method loaded = DecorationBuildRequestMessage.class.getDeclaredMethod("lambda$onExecute$2", IColony.class, Blueprint.class);
        loaded.setAccessible(true);
        loaded.invoke(message, colony, plan);

        EcoTests.expect(helper, 1, orders[0], "orders created");
        EcoTests.check(helper, payer[0] == friend, "the decoration's order reached the builder without the player who asked for it: nobody pays");
        EcoTests.check(helper, BuildContext.requester() == null, "the requester outlived the order");
        helper.succeed();
    }
}
