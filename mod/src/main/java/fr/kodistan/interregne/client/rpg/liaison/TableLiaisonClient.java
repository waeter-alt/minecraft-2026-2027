package fr.kodistan.interregne.client.rpg.liaison;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.spell_engine.spellbinding.SpellBindingScreen;

/**
 * Client side of the Spell Binding Table: our screen with the price in the button (docs/rpg-liaison.md). Only wired when Spell Engine is loaded.
 * <p>
 * Spell Engine's screen is swapped for ours as it opens, on the same menu: re-registering the menu type's screen is
 * not allowed (vanilla refuses duplicates), and the menu, its slots and its data stay Spell Engine's.
 */
public final class TableLiaisonClient
{
    /** UiShot only: lets Spell Engine's own screen open, to compare ours with it. */
    static boolean garderOrigine;

    private TableLiaisonClient()
    {
    }

    public static void register(final IEventBus modBus)
    {
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Opening.class, TableLiaisonClient::opening);
    }

    private static void opening(final ScreenEvent.Opening event)
    {
        if (!garderOrigine && event.getNewScreen() instanceof SpellBindingScreen original && Minecraft.getInstance().player != null)
        {
            event.setNewScreen(new TableLiaisonScreen(original.getMenu(), Minecraft.getInstance().player.getInventory(), TableLiaisonScreen.TITRE));
        }
    }
}
