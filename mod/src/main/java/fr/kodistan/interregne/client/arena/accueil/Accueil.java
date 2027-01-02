package fr.kodistan.interregne.client.arena.accueil;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.HudPart;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.network.ArenaAccueilPayload;
import fr.kodistan.interregne.network.ArenaAccueilVuPayload;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The arena's welcome on the player's client: waits until the arena is there to be seen, films it, and gives the hand
 * back. Whatever goes wrong, the player is never held: a shot that fails ends the film.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Accueil
{
    /** For the captures: without the whole arena after this long, the film goes on with what is there. */
    private static final long ATTENTE_MS = 8_000;
    /** Never in an arena after this long: the order is dropped. */
    private static final long PERIME_MS = 60_000;

    @Nullable
    private static ArenaAccueilPayload demande;
    private static long demandeAt;
    private static long pretAt;
    /** The order's shots, read once the player is there. */
    @Nullable
    private static Plans prets;
    @Nullable
    private static AccueilScreen film;
    @Nullable
    private static ClientLevel monde;

    private Accueil()
    {
    }

    /** From the server: this player has never seen the welcome (or a dev asks for it). */
    public static void onDemande(final ArenaAccueilPayload payload)
    {
        if (film != null)
        {
            if (payload.plan() > 0 && film.plans().arene.equals(payload.arena()))
            {
                film.figer(payload.plan(), payload.instant());
            }
            return;
        }
        demande = payload;
        demandeAt = Util.getMillis();
        pretAt = 0;
        prets = null;
    }

    /** What the clerk's bubble draws, for the arena's HUD. */
    public static HudPart bulle()
    {
        return new GuichetGuide.Bulle();
    }

    /** UiShot: the clerk's arrow and bubble in that room, as after the welcome; the player must stand in it. */
    public static void demoGuichet(final String arene, final String cote)
    {
        final Plans plans = Plans.lire(arene, cote, Minecraft.getInstance().player);
        if (plans != null)
        {
            GuichetGuide.montrer(plans);
        }
    }

    public static boolean enCours()
    {
        return film != null;
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (film != null && (minecraft.screen != film || minecraft.level != monde || !ClientArena.inArena()))
        {
            // Another screen, another world, out of the arena: nothing of the film may stay
            final AccueilScreen ancien = film;
            fermer();
            if (minecraft.screen == ancien)
            {
                minecraft.setScreen(null);
            }
        }
        if (demande != null)
        {
            attendre(minecraft);
        }
    }

    private static void attendre(final Minecraft minecraft)
    {
        final ArenaAccueilPayload ordre = demande;
        final long now = Util.getMillis();
        if (now - demandeAt > PERIME_MS || ClientArena.inArena() && !ClientArena.arena().arena().equals(ordre.arena()))
        {
            demande = null;
            return;
        }
        if (minecraft.level == null || minecraft.player == null || !ClientArena.inArena() || ClientArena.isDead() || minecraft.screen != null
              || CameraArene.active()
              || !minecraft.level.dimension().location().getPath().equals("arene_" + ordre.arena()))
        {
            return;
        }
        if (pretAt == 0)
        {
            pretAt = now;
            prets = Plans.lire(ordre.arena(), ordre.cote(), minecraft.player);
        }
        final Plans plans = prets;
        if (plans == null || ordre.plan() == 0 && !plans.salle.contains(minecraft.player.position()))
        {
            // Already out in the fight: the server offers it again at the next appearance
            demande = null;
            return;
        }
        // The player's own film opens at once and waits in the dark: still free, they would walk out of the room meanwhile
        if (ordre.plan() > 0 && now - pretAt < ATTENTE_MS && !toutCharge(plans))
        {
            return;
        }
        demande = null;
        prets = null;
        final AccueilScreen ecran = new AccueilScreen(plans);
        if (ordre.plan() > 0)
        {
            ecran.figer(ordre.plan(), ordre.instant());
        }
        film = ecran;
        monde = minecraft.level;
        try
        {
            plans.eclairer();
            minecraft.setScreen(ecran);
            CameraArene.tourner(Accueil::image);
        }
        catch (final RuntimeException e)
        {
            echec(e);
        }
    }

    private static boolean toutCharge(final Plans plans)
    {
        for (int plan = Plans.SURVOL; plan <= Plans.SOCLE; plan++)
        {
            if (!plans.charge(plan))
            {
                return false;
            }
        }
        return true;
    }

    @Nullable
    private static CameraArene.Vue image()
    {
        if (film == null)
        {
            return null;
        }
        try
        {
            return film.image();
        }
        catch (final RuntimeException e)
        {
            echec(e);
            return null;
        }
    }

    /** The film cannot be shown: the player gets the hand back at once, and the counter's arrow all the same. */
    private static void echec(final RuntimeException e)
    {
        InterregneMod.LOGGER.error("Accueil de l'arène interrompu par une erreur", e);
        final AccueilScreen ecran = film;
        if (ecran == null)
        {
            return;
        }
        // Not in the middle of a frame: the camera is read again after this
        Minecraft.getInstance().tell(() -> {
            if (film == ecran)
            {
                finir(false);
            }
        });
    }

    /** The end, or Escape: never again for this player, and the counter's arrow comes. */
    static void finir(final boolean regarder)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final AccueilScreen ecran = film;
        if (ecran == null)
        {
            return;
        }
        fermer();
        if (minecraft.screen == ecran)
        {
            minecraft.setScreen(null);
        }
        if (minecraft.player == null)
        {
            return;
        }
        if (regarder)
        {
            minecraft.player.setYRot(ecran.plans().sortie());
            minecraft.player.setXRot(0);
            minecraft.player.setYHeadRot(ecran.plans().sortie());
            minecraft.player.setOldPosAndRot();
        }
        if (!ecran.fige())
        {
            PacketDistributor.sendToServer(new ArenaAccueilVuPayload());
        }
        GuichetGuide.montrer(ecran.plans());
    }

    /** The camera, the arena's display and the characters given back. Harmless twice. */
    private static void fermer()
    {
        final AccueilScreen ecran = film;
        film = null;
        monde = null;
        if (ecran == null)
        {
            return;
        }
        // Before the death's film takes it, when a death closes this one (ArenaDeathCamera.start)
        CameraArene.couper();
        ecran.plans().rendre();
    }

    /** The screen closed by something else than the player. */
    static void ferme(final AccueilScreen ecran)
    {
        if (film == ecran)
        {
            fermer();
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        demande = null;
        prets = null;
        fermer();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The picture

    @SubscribeEvent
    public static void onRenderLevel(final RenderLevelStageEvent event)
    {
        if (film == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES
              && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES)
        {
            return;
        }
        try
        {
            final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES)
            {
                film.plans().dessiner(event.getPoseStack(), buffers, event.getCamera().getPosition(), film.temps());
            }
            else
            {
                film.plans().eclairs(event.getPoseStack(), buffers, event.getCamera().getPosition());
            }
            buffers.endBatch();
        }
        catch (final RuntimeException e)
        {
            echec(e);
        }
    }

    /** The players and soldiers around, oneself included, would walk through the shots. The clerk stays. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderLiving(final RenderLivingEvent.Pre<?, ?> event)
    {
        if (film != null && !(event.getEntity() instanceof Figurant) && !(event.getEntity() instanceof ArenaVendor))
        {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onNameTag(final RenderNameTagEvent event)
    {
        if (film != null)
        {
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent
    public static void onRenderGui(final RenderGuiEvent.Pre event)
    {
        if (film != null)
        {
            event.setCanceled(true);
        }
    }

    /** Under the Abysses' water one sees 20 blocks: the film needs the whole basin. */
    @SubscribeEvent
    public static void onFog(final ViewportEvent.RenderFog event)
    {
        if (film != null && event.getType() == FogType.WATER)
        {
            event.setNearPlaneDistance(30);
            event.setFarPlaneDistance(170);
            event.setCanceled(true);
        }
    }
}
