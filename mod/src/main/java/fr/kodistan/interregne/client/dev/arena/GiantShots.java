package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.giant.StunClient;
import fr.kodistan.interregne.client.arena.giant.StunScreen;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import fr.kodistan.interregne.network.ArenaStunPayload;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * UiShot captures of the giant (docs/oneshot/arenes-geant-conception.md, 9):
 * <ul>
 *   <li>{@code arene-geant-vue}: the local player a giant, looking ahead: the view goes to the third person by itself
 *   ({@code GiantCamera}), no hand in first person.</li>
 *   <li>{@code arene-geant-vue-bas}, {@code -demitour}: the same looking down (where the hunched back would cover the
 *   crosshair first) and turned around; {@code arene-geant-vue-face}: the front view (F5), left as it is.</li>
 *   <li>{@code arene-geant-barre}: the greyed hotbar, selected slot empty, items in the others and in the off hand.</li>
 *   <li>{@code arene-etourdi}: what a stunned victim sees, at full strength.</li>
 *   <li>{@code arene-etourdi-fin}: the same fading out, at the end of the stun.</li>
 *   <li>{@code arene-etourdi-couche}: a red hammer's victim, lying, eyes near the ground.</li>
 * </ul>
 * {@code arene-geant} as a spec adds all five. Everything here is on this client only, the server never hears of it;
 * {@link #reset} (from {@link ArenaShots}) takes it all back before the next target.
 */
public final class GiantShots
{
    private static final int TOTAL = 600;
    /** Intensity of the stun screen in its last ticks, for {@code arene-etourdi-fin}. */
    private static final float FADING = 0.35F;
    /** Long enough to outlast the capture. */
    private static final int STUN_TICKS = 6000;
    /** The Rage's size when the server config cannot be read here. */
    private static final double DEFAULT_RAGE_SCALE = 2.25;
    /** Halving the gap each time, enough for the eye height to land within a hair of the new pose's. */
    private static final int CAMERA_SETTLE_TICKS = 20;
    /** Looking a little down, so the ground near the feet shows how high the eyes are. */
    private static final float STUN_PITCH = 15F;

    /** Where a stun target took the player from, to give it back in {@link #reset}; null when it was not moved. */
    @Nullable
    private static Vec3 airborne;
    /** The heading a turned target took the player from, given back in {@link #reset}; null when not turned. */
    @Nullable
    private static Float heading;

    private GiantShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-geant" ->
            {
                targets.add(giant("arene-geant-vue"));
                targets.add(giant("arene-geant-vue-bas", 35F, 0F, false));
                targets.add(giant("arene-geant-vue-demitour", 10F, 180F, false));
                targets.add(giant("arene-geant-vue-face", 10F, 0F, true));
                targets.add(giant("arene-geant-barre"));
                targets.add(stun("arene-etourdi", 1F, false));
                targets.add(stun("arene-etourdi-fin", FADING, false));
                targets.add(stun("arene-etourdi-couche", 1F, true));
            }
            case "arene-geant-vue", "arene-geant-barre" -> targets.add(giant(spec));
            case "arene-geant-vue-bas" -> targets.add(giant(spec, 35F, 0F, false));
            case "arene-geant-vue-demitour" -> targets.add(giant(spec, 10F, 180F, false));
            case "arene-geant-vue-face" -> targets.add(giant(spec, 10F, 0F, true));
            case "arene-etourdi" -> targets.add(stun(spec, 1F, false));
            case "arene-etourdi-fin" -> targets.add(stun(spec, FADING, false));
            case "arene-etourdi-couche" -> targets.add(stun(spec, 1F, true));
            default ->
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The local player under the Rage, as the server's synced modifier would make it. The settle time lets the camera
     * class swap to the third person and the hotbar take its veil.
     */
    private static UiScenarios.Target giant(final String name)
    {
        return giant(name, 10F, 0F, false);
    }

    /** {@code turn} added to the player's heading (given back in {@link #reset}); {@code front}: the F5 front view. */
    private static UiScenarios.Target giant(final String name, final float pitch, final float turn, final boolean front)
    {
        return new UiScenarios.Target(name, 20, () -> {
            final Minecraft mc = Minecraft.getInstance();
            final LocalPlayer player = mc.player;
            arena(mc);
            if (front)
            {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            if (turn != 0F)
            {
                if (heading == null)
                {
                    heading = player.getYRot();
                }
                player.setYRot(heading + turn);
                player.yRotO = player.getYRot();
            }
            // Selected slot empty, as the Rage leaves it; items elsewhere and in the off hand, to be greyed
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, ItemStack.EMPTY);
            player.getInventory().setItem(1, new ItemStack(Items.IRON_SWORD));
            player.getInventory().setItem(2, new ItemStack(Items.BOW));
            player.getInventory().setItem(3, new ItemStack(Items.ARROW, 24));
            player.getInventory().setItem(4, new ItemStack(Items.GOLDEN_APPLE, 3));
            player.getInventory().setItem(5, ItemStack.EMPTY);
            player.getInventory().setItem(6, new ItemStack(Items.COOKED_BEEF, 12));
            player.getInventory().offhand.set(0, new ItemStack(Items.SHIELD));
            final AttributeInstance scale = player.getAttribute(Attributes.SCALE);
            if (scale != null)
            {
                scale.addOrUpdateTransientModifier(new AttributeModifier(ArenaBonuses.RAGE_SIZE, rageScale() - 1, AttributeModifier.Operation.ADD_VALUE));
            }
            player.refreshDimensions();
            player.setXRot(pitch);
            player.xRotO = player.getXRot();
        });
    }

    /** The victim's screen, forced to that intensity; lying, the red stun's forced pose too (eyes at the ground). */
    private static UiScenarios.Target stun(final String name, final float intensity, final boolean lying)
    {
        return new UiScenarios.Target(name, 20, () -> {
            final Minecraft mc = Minecraft.getInstance();
            final LocalPlayer player = mc.player;
            arena(mc);
            toGround(player);
            player.setXRot(STUN_PITCH);
            player.xRotO = STUN_PITCH;
            if (lying)
            {
                StunClient.onStun(new ArenaStunPayload(player.getId(), STUN_TICKS, GiantNumbers.Tier.RED.ordinal(), true));
            }
            settleCamera(mc);
            StunScreen.demo(intensity);
        });
    }

    /**
     * The test world's player flies high above the ground, where eyes at 0.4 or 1.62 block see the same picture: the stun
     * targets stand it on the ground below, so the lying view is told from the standing one. {@link #reset} puts it back.
     */
    private static void toGround(final LocalPlayer player)
    {
        if (airborne == null)
        {
            airborne = player.position();
        }
        final int ground = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ());
        player.getAbilities().flying = false;
        player.setDeltaMovement(Vec3.ZERO);
        player.setPos(player.getX(), ground, player.getZ());
        player.setOldPosAndRot();
    }

    private static void arena(final Minecraft mc)
    {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "fermee"),
          new ArenaStatePayload("", 0, 0, true, 2, 12, List.of(), 400, TOTAL, "guerrier"), 60_000);
    }

    /** Before every arena target: no giant, no stun, no screen effect left by a previous capture. */
    static void reset()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        StunScreen.demo(-1F);
        if (player == null)
        {
            return;
        }
        StunClient.onStun(new ArenaStunPayload(player.getId(), 0, 0, false));
        player.setForcedPose(null);
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        if (airborne != null)
        {
            player.setPos(airborne);
            player.setOldPosAndRot();
            player.getAbilities().flying = player.getAbilities().mayfly;
            airborne = null;
        }
        if (heading != null)
        {
            player.setYRot(heading);
            player.yRotO = heading;
            heading = null;
        }
        settleCamera(Minecraft.getInstance());
        final AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale != null && scale.getModifier(ArenaBonuses.RAGE_SIZE) != null)
        {
            scale.removeModifier(ArenaBonuses.RAGE_SIZE);
            player.refreshDimensions();
        }
    }

    /**
     * The camera eases its eye height by half the gap per {@code Camera.tick}, which a paused capture world never runs: the
     * pose just changed would otherwise be shot at the old height.
     */
    private static void settleCamera(final Minecraft mc)
    {
        final Camera camera = mc.gameRenderer.getMainCamera();
        if (camera.getEntity() == null)
        {
            return;
        }
        for (int i = 0; i < CAMERA_SETTLE_TICKS; i++)
        {
            camera.tick();
        }
    }

    private static double rageScale()
    {
        try
        {
            return fr.kodistan.interregne.Config.ARENA_RAGE_SCALE.get();
        }
        catch (final IllegalStateException e)
        {
            return DEFAULT_RAGE_SCALE;
        }
    }
}
