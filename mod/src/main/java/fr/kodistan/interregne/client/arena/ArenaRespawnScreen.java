package fr.kodistan.interregne.client.arena;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.reapparition.EcranMort;
import fr.kodistan.interregne.client.arena.reapparition.FilmReapparition;
import fr.kodistan.interregne.client.arena.reapparition.PlanArene;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import fr.kodistan.interregne.network.ArenaSpawnChoicePayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Dead in the arena: who did it over the place of death, then the camera goes behind the room preselected by the server
 * and turns round the arena to the one the player picks (left and right keys, arrows, or a click on its mark). The server
 * ends the countdown: its word that the player is back closes the screen.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArenaRespawnScreen extends Screen
{
    private final FilmReapparition film;
    private final EcranMort ecran;
    /** Keys down since before the screen or already answered: holding one does not spin the camera. */
    private final Set<Integer> tenues = new HashSet<>();

    ArenaRespawnScreen(final FilmReapparition film)
    {
        super(Component.literal("Éliminé"));
        this.film = film;
        this.ecran = new EcranMort(film);
        final Minecraft minecraft = Minecraft.getInstance();
        for (final int touche : new int[] {InputConstants.KEY_LEFT, InputConstants.KEY_RIGHT, clavier(minecraft.options.keyLeft), clavier(minecraft.options.keyRight)})
        {
            if (touche > 0 && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), touche))
            {
                tenues.add(touche);
            }
        }
    }

    private static int clavier(final KeyMapping touche)
    {
        return touche.getKey().getType() == InputConstants.Type.KEYSYM ? touche.getKey().getValue() : -1;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // UiShot

    /**
     * The screen held at one moment of a death in the arena the player is in; nothing is sent to the server.
     *
     * @param secondes since the death
     * @param tour     seconds since the player turned from the room on the left, negative when they did not
     */
    public static void openDemo(final Vec3 mort, final String tueur, final int salle, final double secondes, final double tour)
    {
        final PlanArene plan = PlanArene.courant();
        final List<BlockPos> salles = plan == null ? List.of() : plan.salles().stream().map(s -> s.zone().getCenter()).toList();
        final FilmReapparition film = ArenaDeathCamera.start(new ArenaDeathPayload(true, 100, mort, salles, salle, tueur));
        film.figer(secondes, salle);
        if (!tueur.isEmpty())
        {
            film.figurerTueur();
        }
        if (plan != null && tour >= 0)
        {
            film.figerTour(plan.voisine(salle, -1), tour);
        }
    }

    /** The flash of the respawn over the player's own view, held at this moment. */
    public static void retourDemo(final int salle, final double secondes)
    {
        final PlanArene plan = PlanArene.courant();
        if (plan != null)
        {
            ArenaDeathCamera.montrerRetour(plan.salles().get(salle).couleur().rgb(), secondes, true);
        }
    }

    public static void finDemo()
    {
        ArenaDeathCamera.stop();
        ArenaDeathCamera.oublierRetour();
    }

    @Override
    public void removed()
    {
        if (film.fige() && ArenaDeathCamera.film() == film)
        {
            ArenaDeathCamera.stop();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** The player's HUD stays off behind this screen. */
    @SubscribeEvent
    public static void onRenderGui(final RenderGuiEvent.Pre event)
    {
        if (Minecraft.getInstance().screen instanceof ArenaRespawnScreen)
        {
            event.setCanceled(true);
        }
    }

    @Override
    public void tick()
    {
        // Never left open over a living player, whatever closed the death without a word to this screen
        if (!film.fige() && !ClientArena.isDead())
        {
            minecraft.setScreen(null);
        }
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        final double echelle = minecraft.getWindow().getGuiScale();
        ecran.dessiner(graphics, font, mouseX * echelle, mouseY * echelle);
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        final boolean gauche = keyCode == InputConstants.KEY_LEFT || minecraft.options.keyLeft.matches(keyCode, scanCode);
        final boolean droite = keyCode == InputConstants.KEY_RIGHT || minecraft.options.keyRight.matches(keyCode, scanCode);
        if (gauche || droite)
        {
            if (tenues.add(keyCode))
            {
                tourner(droite ? 1 : -1);
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(final int keyCode, final int scanCode, final int modifiers)
    {
        tenues.remove(keyCode);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (minecraft.options.keyLeft.matchesMouse(button) || minecraft.options.keyRight.matchesMouse(button))
        {
            tourner(minecraft.options.keyRight.matchesMouse(button) ? 1 : -1);
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT)
        {
            return false;
        }
        final double echelle = minecraft.getWindow().getGuiScale();
        final int sous = ecran.sous(mouseX * echelle, mouseY * echelle);
        switch (sous)
        {
            case EcranMort.RIEN ->
            {
                return false;
            }
            case EcranMort.GAUCHE -> tourner(-1);
            case EcranMort.DROITE -> tourner(1);
            default -> choisir(sous, 1);
        }
        return true;
    }

    private void tourner(final int sens)
    {
        if (film.plan() != null)
        {
            choisir(film.plan().voisine(film.choisie(), sens), film.plan().cadrage().dedans() ? sens : -sens);
        }
    }

    private void choisir(final int salle, final int sens)
    {
        if (!film.choisir(salle, sens))
        {
            return;
        }
        ArenaDeathCamera.sonDeChoix();
        if (!film.fige())
        {
            PacketDistributor.sendToServer(new ArenaSpawnChoicePayload(salle));
        }
    }

    /** Escape opens the pause menu, from which the player can leave; closing it gives this screen back. */
    @Override
    public void onClose()
    {
        minecraft.setScreen(new PauseScreen(true));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
