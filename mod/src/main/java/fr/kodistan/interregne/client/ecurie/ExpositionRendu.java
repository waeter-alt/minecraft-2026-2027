package fr.kodistan.interregne.client.ecurie;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.ecurie.EcurieExpositionPayload;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.ecurie.Race;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The player's own horses standing in the boxes of their town's Écurie, as the server last sent them
 * ({@link ExpositionClient}): drawn by the client only, never an entity of the level, each one the exact model of the real
 * horse (breed, coat, blood, every gear slot, armour, banner, name: {@link Chevaux#habiller(AbstractHorse, CompoundTag)}).
 * <p>
 * One fake horse per box, key {@code "box:" + rank}, kept apart from the windows' ({@link Chevaux#vider} never touches
 * these): made again only when the breed changes, dressed again only when its look changes. They are looked at again
 * only when a new exhibition arrives, so a frame costs the drawing alone. Drawn after the entities, in the same dimension,
 * within {@value #LOIN} blocks, chunk loaded, in the frustum; the name shows when the crosshair is on the horse, as on a
 * real named one.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ExpositionRendu
{
    /** Off: nothing drawn (EcurieBench measures the frame with and without). */
    public static boolean actif = true;

    private static final double LOIN = 64;
    /** How far the crosshair reaches a horse's name, as for a real entity in survival. */
    private static final double NOM  = 5;

    private record Place(EcurieExpositionPayload.Box box, Faux faux)
    {
    }

    private static final class Faux
    {
        final AbstractHorse horse;
        final Race          race;
        @Nullable
        CompoundTag         tag;

        Faux(final AbstractHorse horse, final Race race)
        {
            this.horse = horse;
            this.race = race;
        }
    }

    private static final Map<String, Faux> FAUX   = new HashMap<>();
    private static final List<Place>       PLACES = new ArrayList<>();
    /** The exhibition the fake horses were last matched to; -1: match again. */
    private static       int               vu     = -1;
    @Nullable
    private static       Level             niveau;
    private static       int               dessines;

    private ExpositionRendu()
    {
    }

    /** Horses drawn on the last frame. */
    public static int dessines()
    {
        return dessines;
    }

    /** Fake horses kept (one per box with its horse in), drawn or not. */
    public static int faux()
    {
        return FAUX.size();
    }

    /** Forgets the fake horses (not the exhibition): Better Horses keeps a stride per entity id, let go too. */
    public static void vider()
    {
        FAUX.values().forEach(f -> Chevaux.oublier(f.horse));
        FAUX.clear();
        PLACES.clear();
        vu = -1;
        niveau = null;
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        vider();
    }

    /** Respawn and change of dimension: a new level, the fake horses of the old one go. */
    @SubscribeEvent
    public static void onClone(final ClientPlayerNetworkEvent.Clone event)
    {
        vider();
    }

    /** One fake horse per box that holds one, dressed as it was sent; the others forgotten. */
    private static void assortir(final Minecraft mc, @Nullable final EcurieExpositionPayload expo)
    {
        if (niveau != mc.level)
        {
            vider();
            niveau = mc.level;
        }
        PLACES.clear();
        final Set<String> gardes = new HashSet<>();
        if (expo != null)
        {
            for (final EcurieExpositionPayload.Box box : expo.boxes())
            {
                final Optional<EcurieExpositionPayload.Apparence> cheval = box.cheval();
                if (cheval.isEmpty())
                {
                    continue;
                }
                final String cle = "box:" + box.rang();
                final Faux faux = faux(cle, cheval.get());
                if (faux != null)
                {
                    gardes.add(cle);
                    PLACES.add(new Place(box, faux));
                }
            }
        }
        FAUX.entrySet().removeIf(e -> {
            if (gardes.contains(e.getKey()))
            {
                return false;
            }
            Chevaux.oublier(e.getValue().horse);
            return true;
        });
    }

    @Nullable
    private static Faux faux(final String cle, final EcurieExpositionPayload.Apparence apparence)
    {
        Faux faux = FAUX.get(cle);
        if (faux != null && faux.race != apparence.race())
        {
            Chevaux.oublier(faux.horse);
            FAUX.remove(cle);
            faux = null;
        }
        if (faux == null)
        {
            final AbstractHorse horse = Chevaux.nouveau(apparence.race());
            if (horse == null)
            {
                return null;
            }
            faux = new Faux(horse, apparence.race());
            FAUX.put(cle, faux);
        }
        if (!apparence.tag().equals(faux.tag))
        {
            Chevaux.habiller(faux.horse, apparence.tag());
            faux.tag = apparence.tag().copy();
        }
        return faux;
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES)
        {
            return;
        }
        dessines = 0;
        final Minecraft mc = Minecraft.getInstance();
        if (!actif || mc.level == null || !Montures.disponible())
        {
            return;
        }
        final EcurieExpositionPayload expo = ExpositionClient.ecurie();
        if (vu != ExpositionClient.version() || niveau != mc.level)
        {
            assortir(mc, expo);
            vu = ExpositionClient.version();
        }
        if (expo == null || PLACES.isEmpty() || !expo.dimension().equals(mc.level.dimension()))
        {
            return;
        }

        final Camera camera = event.getCamera();
        final Vec3 cam = camera.getPosition();
        final Frustum frustum = event.getFrustum();
        final float partiel = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final int tics = (int) mc.level.getGameTime();
        final List<Place> vus = new ArrayList<>(PLACES.size());
        for (final Place place : PLACES)
        {
            final EcurieExpositionPayload.Box box = place.box();
            if (Mth.lengthSquared(box.x() - cam.x, box.y() + 1 - cam.y, box.z() - cam.z) > LOIN * LOIN
                  || !mc.level.hasChunk(SectionPos.blockToSectionCoord(box.x()), SectionPos.blockToSectionCoord(box.z())))
            {
                continue;
            }
            final AbstractHorse horse = place.faux().horse;
            horse.setPos(box.x(), box.y(), box.z());
            if (frustum.isVisible(horse.getBoundingBox()))
            {
                vus.add(place);
            }
        }
        if (vus.isEmpty())
        {
            return;
        }

        final AbstractHorse vise = vise(mc, camera, vus);
        final PoseStack pose = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        final MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        final EntityRenderDispatcher rendu = mc.getEntityRenderDispatcher();
        for (final Place place : vus)
        {
            final EcurieExpositionPayload.Box box = place.box();
            final AbstractHorse horse = place.faux().horse;
            final float lacet = box.lacet();
            horse.setYRot(lacet);
            horse.yRotO = lacet;
            horse.yBodyRot = lacet;
            horse.yBodyRotO = lacet;
            horse.yHeadRot = lacet;
            horse.yHeadRotO = lacet;
            horse.setXRot(0);
            horse.xRotO = 0;
            // The breath follows the clock; no stride: it stands
            horse.tickCount = tics;
            horse.setCustomNameVisible(horse == vise);
            final int lumiere = LevelRenderer.getLightColor(mc.level, BlockPos.containing(horse.getEyePosition()));
            rendu.render(horse, box.x() - cam.x, box.y() - cam.y, box.z() - cam.z, lacet, partiel, pose, buffers, lumiere);
            horse.setCustomNameVisible(false);
            dessines++;
        }
        buffers.endBatch();
    }

    /** The horse the crosshair is on: nearer than the block or entity it hits, within reach. */
    @Nullable
    private static AbstractHorse vise(final Minecraft mc, final Camera camera, final List<Place> vus)
    {
        final Vec3 oeil = camera.getPosition();
        double portee = NOM;
        final HitResult touche = mc.hitResult;
        if (touche != null && touche.getType() != HitResult.Type.MISS)
        {
            portee = Math.min(portee, touche.getLocation().distanceTo(oeil));
        }
        final Vec3 bout = oeil.add(new Vec3(camera.getLookVector()).scale(portee));
        AbstractHorse vise = null;
        double meilleur = Double.MAX_VALUE;
        for (final Place place : vus)
        {
            final AbstractHorse horse = place.faux().horse;
            if (!horse.hasCustomName())
            {
                continue;
            }
            final AABB boite = horse.getBoundingBox();
            final Optional<Vec3> point = boite.clip(oeil, bout);
            final double d = point.map(p -> p.distanceToSqr(oeil)).orElse(Double.MAX_VALUE);
            if (d < meilleur)
            {
                meilleur = d;
                vise = horse;
            }
        }
        return vise;
    }
}
