package fr.kodistan.interregne.client.arena.giant;

import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaBonuses;
import fr.kodistan.interregne.arena.giant.ArenaGiant;
import fr.kodistan.interregne.arena.giant.GiantNumbers;
import fr.kodistan.interregne.network.ArenaGiantDevPayload;
import fr.kodistan.interregne.network.ArenaGiantPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The giant puppet of the RouteShot captures ({@code /arene dev geant}, docs/oneshot/arenes-geant-conception.md 4.8):
 * the camera of RouteShot is the local player's, who cannot film himself from the front. A client-only player is added to
 * the level with the Rage's scale modifier put locally, so it is drawn by the real path ({@code PlayerRenderer},
 * {@code RenderPlayerEvent.Pre}, {@link GiantRenderer}); its state is played by feeding {@link GiantClientParts} the
 * payloads the server would send.
 * <p>
 * Its skin is the control skin ({@code textures/entity/geant/skin_controle.png}, ours): each face of the 64x64 a plain
 * colour with a letter (D/G for the character's right and left, A/R for front and back) and a black mark on the
 * character's right, so that a face mapped wrong, mirrored or upside down shows at once. A {@code RemotePlayer} without
 * {@code PlayerInfo} would draw the default skin of its UUID, maybe a symmetric Steve that hides such faults. Other
 * skins on demand ({@link #skinOf}): the local player's, our test skins with both layers and wide or slim arms, the
 * game's default skins.
 * <p>
 * One puppet per block: a new one on the same block replaces it, {@code retirer} removes them all. Gone with the level
 * (dimension change) and on leaving the world. Dev code: only ever reached by the dev command.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GiantPuppet extends RemotePlayer
{
    private static final ResourceLocation CONTROL_SKIN = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID,
      "textures/entity/geant/skin_controle.png");
    private static final PlayerSkin CONTROL = new PlayerSkin(CONTROL_SKIN, null, null, null, PlayerSkin.Model.WIDE, false);
    /** Suffix of a skin name drawn on the wide-arm model even when the skin has slim arms: {@code efe-fin-ancien}. */
    private static final String OLD_MODEL = "-ancien";
    /** The Rage's size when the server config cannot be read here. */
    private static final double DEFAULT_RAGE_SCALE = 2.25;

    /** Held charge of each charge state, as a share of the full charge: white, yellow, red (held past full). */
    private static final double CHARGE_WHITE = 0.3;
    private static final double CHARGE_YELLOW = 0.75;
    private static final double CHARGE_RED = 1.2;
    /**
     * onde: a red slam and its breath, again and again, with no charge in between. The period is a little shorter than a
     * wave (the farthest column rises 10 ticks after the slam, for 12 ticks), so that a capture taken at any moment
     * finds blocks in the air; with the charge, the wave took a third of the loop and most captures missed it.
     */
    private static final int WAVE_PERIOD = 20;
    /** balayage: one arm, then the other. */
    private static final int SWEEP_PERIOD = 16;
    /** marche: the legs' swing, as a player walking. */
    private static final float WALK_SPEED = 0.7F;

    private static final Map<BlockPos, GiantPuppet> PUPPETS = new ConcurrentHashMap<>();
    /** Client-only ids, far under anything the server hands out. */
    private static int nextId = -424_242;

    private final String state;
    private final float yaw;
    private final String skin;
    private int age;

    private GiantPuppet(final ClientLevel level, final String state, final float yaw, final String skin)
    {
        super(level, new GameProfile(UUID.randomUUID(), "Pantin"));
        this.state = state;
        this.yaw = yaw;
        this.skin = skin;
    }

    public static void onDev(final ArenaGiantDevPayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        final ClientLevel level = mc.level;
        if (level == null)
        {
            return;
        }
        if (payload.state().equals("retirer"))
        {
            removeAll();
            return;
        }
        final BlockPos block = BlockPos.containing(payload.x(), payload.y(), payload.z());
        final GiantPuppet old = PUPPETS.remove(block);
        if (old != null)
        {
            old.leave();
        }
        final GiantPuppet puppet = new GiantPuppet(level, payload.state(), payload.yaw(), payload.skin());
        puppet.setId(nextId--);
        puppet.moveTo(payload.x(), payload.y(), payload.z(), payload.yaw(), 0F);
        puppet.face();
        if (!payload.state().equals("normal"))
        {
            final AttributeInstance scale = puppet.getAttribute(Attributes.SCALE);
            if (scale != null)
            {
                scale.addOrUpdateTransientModifier(new AttributeModifier(ArenaBonuses.RAGE_SIZE, rageScale() - 1, AttributeModifier.Operation.ADD_VALUE));
            }
            puppet.refreshDimensions();
        }
        level.addEntity(puppet);
        PUPPETS.put(block, puppet);
        InterregneMod.LOGGER.info("Géant : pantin « {} » posé en {} {} {} (id {})", payload.state(), payload.x(), payload.y(), payload.z(), puppet.getId());
    }

    /** Leaving the world ({@link GiantClientParts#reset}). */
    static void reset()
    {
        removeAll();
    }

    private static void removeAll()
    {
        for (final GiantPuppet puppet : PUPPETS.values())
        {
            puppet.leave();
        }
        PUPPETS.clear();
    }

    private static double rageScale()
    {
        try
        {
            return Config.ARENA_RAGE_SCALE.get();
        }
        catch (final IllegalStateException e)
        {
            // The server config is only there once a world is open; a capture still wants the Rage's look
            return DEFAULT_RAGE_SCALE;
        }
    }

    @SubscribeEvent
    public static void onClientTick(final ClientTickEvent.Post event)
    {
        if (PUPPETS.isEmpty())
        {
            return;
        }
        final ClientLevel level = Minecraft.getInstance().level;
        for (final Iterator<GiantPuppet> it = PUPPETS.values().iterator(); it.hasNext(); )
        {
            final GiantPuppet puppet = it.next();
            // Another level (dimension change, new world): the old one took its entities with it
            if (puppet.level() != level || puppet.isRemoved())
            {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        removeAll();
    }

    private void leave()
    {
        if (level() == Minecraft.getInstance().level && !isRemoved())
        {
            ((ClientLevel) level()).removeEntity(getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    @Override
    public PlayerSkin getSkin()
    {
        final Minecraft mc = Minecraft.getInstance();
        final String name = skin.endsWith(OLD_MODEL) ? skin.substring(0, skin.length() - OLD_MODEL.length()) : skin;
        if (name.equals("local"))
        {
            return mc.player != null ? mc.player.getSkin() : CONTROL;
        }
        return skinOf(name);
    }

    /** A skin name ending in {@link #OLD_MODEL}: the wide-arm model whatever the skin, as before 2026-12-14 (to show the old fault). */
    public boolean wideModel()
    {
        return skin.endsWith(OLD_MODEL);
    }

    /**
     * {@code test-large} / {@code test-fin}: our test skins (mod/tools/skins_test_geant.py), every part and layer its own
     * colour; {@code <name>-large} / {@code <name>-fin}: that default skin of the game, wide or slim arms; anything else,
     * the control skin.
     */
    private static PlayerSkin skinOf(final String name)
    {
        final int dash = name.lastIndexOf('-');
        if (dash <= 0)
        {
            return CONTROL;
        }
        final String base = name.substring(0, dash);
        final String arms = name.substring(dash + 1);
        if (!arms.equals("large") && !arms.equals("fin") || !base.matches("[a-z]+"))
        {
            return CONTROL;
        }
        final PlayerSkin.Model model = arms.equals("fin") ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
        final ResourceLocation texture = base.equals("test")
          ? ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/geant/skin_test_" + arms + ".png")
          : ResourceLocation.withDefaultNamespace("textures/entity/player/" + (arms.equals("fin") ? "slim/" : "wide/") + base + ".png");
        return new PlayerSkin(texture, null, null, null, model, false);
    }

    @Override
    public void tick()
    {
        super.tick();
        face();
        play();
        age++;
    }

    /** Looking the way it was asked, body and head, whatever the vanilla head turn did this tick. */
    private void face()
    {
        setYRot(yaw);
        yRotO = yaw;
        setXRot(0F);
        xRotO = 0F;
        yBodyRot = yaw;
        yBodyRotO = yaw;
        yHeadRot = yaw;
        yHeadRotO = yaw;
    }

    /** The state, as the payloads of a real giant would make it. */
    private void play()
    {
        final int id = getId();
        switch (state)
        {
            case "marche" ->
            {
                walkAnimation.update(WALK_SPEED, 1F);
                // GeckoLib also reads the motion to tell walking from standing; a remote player never applies it
                final double rad = Math.toRadians(yaw);
                setDeltaMovement(new Vec3(-Math.sin(rad) * 0.1, 0, Math.cos(rad) * 0.1));
            }
            case "charge-blanc" -> holdCharge((int) (ArenaGiant.chargeTicks() * CHARGE_WHITE));
            case "charge-jaune" -> holdCharge((int) (ArenaGiant.chargeTicks() * CHARGE_YELLOW));
            case "charge-rouge" -> holdCharge((int) (ArenaGiant.chargeTicks() * CHARGE_RED));
            case "souffle" ->
            {
                final GiantClientParts.GiantView view = GiantClientParts.view(id);
                if (view == null || !view.breathing() || view.breathUntil - GiantClientParts.now() < 2)
                {
                    GiantClientParts.onGiant(ArenaGiantPayload.of(id, ArenaGiantPayload.BREATH));
                }
            }
            case "balayage" ->
            {
                if (age % SWEEP_PERIOD == 0)
                {
                    sweep(age / SWEEP_PERIOD);
                }
            }
            case "onde" -> slamCycle(age % WAVE_PERIOD);
            default ->
            {
                // repos, normal: nothing to play
            }
        }
    }

    /** The charge held at that many ticks: its start moved along with the clock. */
    private void holdCharge(final int ticks)
    {
        GiantClientParts.GiantView view = GiantClientParts.view(getId());
        if (view == null || !view.charging())
        {
            GiantClientParts.onGiant(ArenaGiantPayload.of(getId(), ArenaGiantPayload.CHARGE));
            view = GiantClientParts.view(getId());
        }
        if (view != null)
        {
            view.chargeStart = GiantClientParts.now() - ticks;
        }
    }

    /** At the start of each loop, a full slam and its breath, as the server sends them. */
    private void slamCycle(final int t)
    {
        if (t == 0)
        {
            GiantClientParts.onGiant(new ArenaGiantPayload(getId(), ArenaGiantPayload.SLAM, 0, 0, GiantNumbers.Tier.RED.ordinal(), 1F, getX(), getY(),
              getZ(), yaw));
            GiantClientParts.onGiant(ArenaGiantPayload.of(getId(), ArenaGiantPayload.BREATH));
        }
    }

    /** Right arm on even counts, left on odd ones; the variant changes every two sweeps. */
    private void sweep(final int count)
    {
        final int side = count % 2 == 0 ? GiantNumbers.SIDE_RIGHT : GiantNumbers.SIDE_LEFT;
        GiantClientParts.onGiant(new ArenaGiantPayload(getId(), ArenaGiantPayload.SWEEP, side, (count / 2) % 2, 0, 0, getX(), getY(), getZ(), yaw));
    }
}
