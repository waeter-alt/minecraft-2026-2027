package fr.kodistan.interregne.client.rarete;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.rarete.Rarete;
import fr.kodistan.interregne.rarete.Raretes;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/**
 * Cadre de 1 px de la couleur de rareté dans chaque case où le jeu dessine les décorations d'un objet : tous les
 * conteneurs (vanilla et mods), la barre d'action, nos grilles. Rien pour un objet commun ; le légendaire scintille.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RareteDecorator implements IItemDecorator {
    private static final RareteDecorator INSTANCE = new RareteDecorator();

    // Le nombre de la pile est dessiné à z+200 avant les décorateurs : à z+190, le test de profondeur le laisse devant.
    private static final float Z = 190;
    private static final long PERIODE_MS = 1500;
    private static final int TOUR = 60; // pixels du pourtour d'une case de 16

    private RareteDecorator() {
    }

    @SubscribeEvent
    static void register(RegisterItemDecorationsEvent event) {
        for (final var item : BuiltInRegistries.ITEM) {
            event.register(item, INSTANCE);
        }
    }

    @Override
    public boolean render(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
        final Rarete rarete = Raretes.of(stack);
        if (!rarete.aCadre()) return false;
        int alpha = 0xFF;
        int phase = 0;
        if (rarete.scintille()) {
            final long t = Util.getMillis() % PERIODE_MS;
            final double s = 0.5 - 0.5 * Math.cos(2 * Math.PI * t / PERIODE_MS);
            alpha = (int) Math.round(255 * (0.6 + 0.4 * s));
            phase = (int) (t * TOUR / PERIODE_MS);
        }
        final int couleur = (alpha << 24) | rarete.cadre();
        g.pose().pushPose();
        g.pose().translate(0, 0, Z);
        g.fill(x, y, x + 16, y + 1, couleur);
        g.fill(x, y + 15, x + 16, y + 16, couleur);
        g.fill(x, y + 1, x + 1, y + 15, couleur);
        g.fill(x + 15, y + 1, x + 16, y + 15, couleur);
        if (rarete.scintille()) {
            final int[] p = pourtour(phase);
            g.fill(x + p[0], y + p[1], x + p[0] + 1, y + p[1] + 1, 0xFFFFF4C8);
        }
        g.pose().popPose();
        return false;
    }

    /** Position (dx, dy) du i-ème pixel du pourtour, dans le sens horaire depuis le coin haut gauche. */
    static int[] pourtour(int i) {
        i = Math.floorMod(i, TOUR);
        if (i < 15) return new int[]{i, 0};
        if (i < 30) return new int[]{15, i - 15};
        if (i < 45) return new int[]{15 - (i - 30), 15};
        return new int[]{0, 15 - (i - 45)};
    }
}
