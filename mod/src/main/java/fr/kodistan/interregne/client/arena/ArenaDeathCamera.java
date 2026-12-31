package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.arena.reapparition.Corps;
import fr.kodistan.interregne.client.arena.reapparition.FilmReapparition;
import fr.kodistan.interregne.client.arena.reapparition.Trajet;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

/**
 * The death under way on this client: keeps its film running and the camera on it, then gives the player their eyes back
 * with a flash of the room's colour. The player themselves waits far away at the arena's death view point, invisible.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArenaDeathCamera
{
    private static final double ECLAT = 0.35;
    private static final double RECADRAGE = 0.6;
    /** The view opens this much wider at the respawn, then settles. */
    private static final double OUVERTURE = 1.55 / 1.2 - 1;

    @Nullable
    private static FilmReapparition film;
    private static long image;
    private static int dernierBip;

    private static int eclatRgb;
    /** Seconds since the respawn, negative when none is being shown. */
    private static double retour = -1;
    private static boolean retourFige;

    /** Lent to the player for the film of a cave, on this client alone. */
    @Nullable
    private static MobEffectInstance clarte;

    private ArenaDeathCamera()
    {
    }

    /** The film of this death and its screen, from its first second. */
    static FilmReapparition start(final ArenaDeathPayload mort)
    {
        film = new FilmReapparition(mort);
        image = Util.getMillis();
        dernierBip = 4;
        retour = -1;
        // The screen first: the one it closes (the welcome film) lets go of the camera as it leaves
        Minecraft.getInstance().setScreen(new ArenaRespawnScreen(film));
        tourner();
        return film;
    }

    public static void stop()
    {
        final FilmReapparition fini = film;
        film = null;
        eteindre();
        if (fini == null)
        {
            return;
        }
        CameraArene.couper();
        // Not for a player taken out of the arena in the middle of the countdown
        if (fini.tournable() && !fini.fige() && fini.reste() < 1)
        {
            montrerRetour(fini.plan().salles().get(fini.choisie()).couleur().rgb(), 0, false);
            note(392, 0.35F, 0);
            note(523, 0.35F, 1);
            note(784, 0.35F, 3);
            souffle();
        }
    }

    /** Dead, whatever the camera is doing. */
    public static boolean active()
    {
        return film != null;
    }

    @Nullable
    static FilmReapparition film()
    {
        return film;
    }

    /** The flash of the respawn; held at this moment for UiShot. */
    static void montrerRetour(final int rgb, final double secondes, final boolean fige)
    {
        eclatRgb = rgb;
        retour = secondes;
        retourFige = fige;
        image = Util.getMillis();
    }

    static void oublierRetour()
    {
        retour = -1;
        retourFige = false;
    }

    /** The cave of the Ténèbres would show nothing: seen as with night vision. */
    private static void eclairer()
    {
        final LocalPlayer joueur = Minecraft.getInstance().player;
        if (film != null && film.tournable() && film.plan().cadrage().dedans() && joueur != null && !joueur.hasEffect(MobEffects.NIGHT_VISION))
        {
            clarte = new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false);
            joueur.forceAddEffect(clarte, null);
        }
    }

    private static void eteindre()
    {
        final LocalPlayer joueur = Minecraft.getInstance().player;
        // Not one the server gave meanwhile
        if (clarte != null && joueur != null && joueur.getEffect(MobEffects.NIGHT_VISION) == clarte)
        {
            joueur.removeEffectNoUpdate(MobEffects.NIGHT_VISION);
        }
        clarte = null;
    }

    private static void tourner()
    {
        eclairer();
        if (film != null && film.tournable() && !CameraArene.active())
        {
            CameraArene.tourner(film);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onFrame(final RenderFrameEvent.Pre event)
    {
        if (film == null && retour < 0)
        {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final long maintenant = Util.getMillis();
        final double secondes = minecraft.isPaused() ? 0 : (maintenant - image) / 1000.0;
        image = maintenant;
        if (film != null)
        {
            film.avancer(secondes);
            biper();
        }
        else if (!retourFige)
        {
            retour += secondes;
            if (retour > RECADRAGE)
            {
                retour = -1;
            }
        }
    }

    private static void biper()
    {
        final int reste = (int) Math.ceil(film.reste());
        if (film.fige() || reste < 1 || reste >= dernierBip || film.temps() < Trajet.MORTE + Trajet.VOL)
        {
            return;
        }
        dernierBip = reste;
        note(reste == 1 ? 880 : 660, 0.4F, 0);
    }

    /** Something else took the camera while the player is still dead (spectating, another film): it comes back. */
    @SubscribeEvent
    public static void onClientTick(final ClientTickEvent.Post event)
    {
        tourner();
    }

    @SubscribeEvent
    public static void onRenderLevel(final RenderLevelStageEvent event)
    {
        if (film == null || !film.tournable() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES)
        {
            return;
        }
        try
        {
            final MultiBufferSource.BufferSource tampons = Minecraft.getInstance().renderBuffers().bufferSource();
            film.dessiner(event.getPoseStack(), tampons, event.getCamera().getPosition());
            tampons.endBatch();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Réapparition : le corps ne se dessine pas", e);
            film.sansCorps();
        }
    }

    @SubscribeEvent
    public static void onNameTag(final RenderNameTagEvent event)
    {
        if (event.getEntity() instanceof Corps)
        {
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void onFov(final ViewportEvent.ComputeFov event)
    {
        if (film == null && retour >= 0 && event.usedConfiguredFov())
        {
            event.setFOV(event.getFOV() * (1 + OUVERTURE * (1 - Trajet.lisse(0, RECADRAGE, retour))));
        }
    }

    @SubscribeEvent
    public static void onGui(final RenderGuiEvent.Post event)
    {
        if (film != null || retour < 0)
        {
            return;
        }
        final double alpha = 0.7 * (1 - Trajet.lisse(0, ECLAT, retour));
        if (alpha > 0.01)
        {
            event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), (int) (alpha * 255) << 24 | eclatRgb);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Sounds

    static void sonDeChoix()
    {
        souffle();
        note(520, 0.3F, 0);
        note(780, 0.3F, 1);
    }

    private static void souffle()
    {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PHANTOM_FLAP, 0.8F, 0.35F));
    }

    /** The mockup's notes, a third lower: the game's note block stops at 740 Hz and the last beep is the highest. */
    private static void note(final double hertz, final float volume, final int apresTicks)
    {
        final SimpleSoundInstance son = SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), (float) Math.min(2, hertz / 440), volume);
        if (apresTicks == 0)
        {
            Minecraft.getInstance().getSoundManager().play(son);
        }
        else
        {
            Minecraft.getInstance().getSoundManager().playDelayed(son, apresTicks);
        }
    }
}
