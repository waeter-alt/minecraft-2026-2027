package fr.kodistan.interregne.routes;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A road saved before plans were kept: reading its line at a player's login crashed, and he was turned away (ColoniesV2). */
class RouteSansPlanTest
{
    @Test
    void uneRouteSansPlanGardeSonTrajet()
    {
        final CompoundTag route = new CompoundTag();
        // A tunnel between x = 2 and x = 6: its cells were not kept
        route.putIntArray("x", new int[] {0, 1, 2, 6, 7});
        route.putIntArray("y", new int[] {64, 64, 64, 68, 68});
        route.putIntArray("z", new int[] {0, 0, 0, 0, 0});
        route.putInt("colonyA", 1);
        route.putInt("colonyB", 2);
        final ListTag routes = new ListTag();
        routes.add(route);
        final CompoundTag tag = new CompoundTag();
        tag.put("roads", routes);
        RouteRegistry registre = RouteRegistry.load(tag, null);
        for (int tour = 0; tour < 2; tour++)
        {
            final BlockPos[] cells = registre.pathBetween(1, 2);
            assertEquals(8, cells.length);
            for (int i = 0; i < cells.length; i++)
            {
                assertEquals(i, cells[i].getX());
            }
            assertEquals(66, cells[4].getY());
            assertEquals(8, registre.ligne(0).length());
            assertNull(registre.plan(0), "sans plan, elle s'habille sur place");
            registre = RouteRegistry.load(registre.save(new CompoundTag(), null), null);
        }
    }
}
