package fr.kodistan.interregne.dev.gametest;

import com.minecolonies.api.items.ModItems;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.production.Workshops;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Sifter meshes are no free source of meshes. */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class EcoMeshTests
{
    private EcoMeshTests()
    {
    }

    private static int slotOf(final IItemHandler racks, final net.minecraft.world.item.Item item)
    {
        for (int slot = 0; slot < racks.getSlots(); slot++)
        {
            if (racks.getStackInSlot(slot).is(item))
            {
                return slot;
            }
        }
        return -1;
    }

    /**
     * Sifter meshes: one taken out of the warehouse with life left is not given again for free; one worn out by the
     * sifting is replaced.
     */
    @GameTest(template = "empty")
    public static void aSifterMeshTakenOutIsNotGivenAgain(final GameTestHelper helper)
    {
        final ItemStackHandler racks = new ItemStackHandler(9);
        final String sifter = "test|9661";
        final int uses = 5;
        Workshops.supplyMeshes(racks, 4, sifter, uses, 0);
        EcoTests.check(helper, slotOf(racks, ModItems.sifterMeshDiamond) >= 0 && slotOf(racks, ModItems.sifterMeshIron) >= 0, "set-up: the sifter gets its meshes");
        final ItemStack iron = racks.getStackInSlot(slotOf(racks, ModItems.sifterMeshIron));
        iron.setDamageValue(iron.getMaxDamage() - 2);
        Workshops.noteMeshes(racks, 4, sifter);

        final ItemStack taken = racks.extractItem(slotOf(racks, ModItems.sifterMeshDiamond), 1, false);
        EcoTests.check(helper, !taken.isEmpty(), "set-up: the player takes the diamond mesh");
        racks.extractItem(slotOf(racks, ModItems.sifterMeshIron), 1, false);
        Workshops.supplyMeshes(racks, 4, sifter, uses, 100);

        EcoTests.check(helper, slotOf(racks, ModItems.sifterMeshDiamond) < 0, "a diamond mesh taken out with all its life must not come back for free");
        EcoTests.check(helper, slotOf(racks, ModItems.sifterMeshIron) >= 0, "an iron mesh worn out by the sifting is replaced");
        Workshops.supplyMeshes(racks, 4, sifter, uses, 200);
        EcoTests.check(helper, slotOf(racks, ModItems.sifterMeshDiamond) < 0, "still none a moment later");
        Workshops.supplyMeshes(racks, 4, sifter, uses, 100 + 24_000);
        EcoTests.check(helper, slotOf(racks, ModItems.sifterMeshDiamond) >= 0, "a day later, the sifter gets one again (a worker may have worn it out)");
        helper.succeed();
    }
}
