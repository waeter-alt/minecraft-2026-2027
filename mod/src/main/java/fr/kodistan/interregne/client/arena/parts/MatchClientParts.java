package fr.kodistan.interregne.client.arena.parts;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.match.AnnonceHud;
import fr.kodistan.interregne.client.arena.match.PanneauObjectif;
import fr.kodistan.interregne.client.arena.match.PlaqueInfluence;
import fr.kodistan.interregne.client.arena.match.PlaquesBonus;
import fr.kodistan.interregne.client.arena.match.Reperes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Client side of the match screen (docs/oneshot/arenes-combat-conception.md, 8.2), registered once. */
public final class MatchClientParts
{
    private MatchClientParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        GimmickHudLayer.add(new PanneauObjectif());
        GimmickHudLayer.add(new AnnonceHud());
        GimmickHudLayer.add(new PlaqueInfluence());
        GimmickHudLayer.add(new PlaquesBonus());
        GimmickHudLayer.add(new Reperes());
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, Reperes::onRender);
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerBelow(VanillaGuiLayers.CROSSHAIR,
          ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_bords"), AnnonceHud::bords));
    }
}
