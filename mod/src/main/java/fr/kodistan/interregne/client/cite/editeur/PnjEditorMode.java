package fr.kodistan.interregne.client.cite.editeur;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.editeur.PnjEcarts;
import fr.kodistan.interregne.cite.editeur.PnjEditPayload;
import fr.kodistan.interregne.cite.editeur.PnjEditStatePayload;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The NPC editor on the client: F7 enters and leaves the mode (the server says yes or no), a left click selects the city
 * NPC under the crosshair, a right click lets it go. The selected NPC gets a ghost at the pending place, moved with the
 * arrows (relative to the camera), Page Up/Down, the wheel (yaw), End (to the crosshair) and Home (back to its marker);
 * Enter saves, Ctrl+Z undoes the last save of the session. Nothing moves before Enter.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PnjEditorMode
{
    public static final double VISEE = 24;
    public static final double LISTE = 64;
    private static final double PAS = 0.5;
    private static final float PAS_LACET = 15f;

    /**
     * One saved edit, to undo: the NPC and how it was before (NaN yaw = never edited).
     */
    record Undo(int entity, String name, double dx, double dy, double dz, float yaw)
    {
    }

    /**
     * What the HUD shows, read from the live state or, for UiShot, from a fake one.
     */
    public record Vue(boolean actif, @Nullable String selection, @Nullable String cle, boolean modifie, double dx, double dy, double dz, float lacet,
                      boolean enAttente, @Nullable String survol, @Nullable String survolCle, boolean survolModifie, @Nullable String message, boolean messageOk,
                      int annulations)
    {
    }

    private static boolean actif;
    private static int selection = -1;
    private static double px;
    private static double py;
    private static double pz;
    private static float pyaw;
    private static int survol = -1;
    private static final Deque<Undo> PILE = new ArrayDeque<>();
    @Nullable
    private static String message;
    private static boolean messageOk;
    private static long messageJusqua;
    private static long horloge;

    @Nullable
    private static Vue factice;
    private static long faciceJusqua;

    private PnjEditorMode()
    {
    }

    public static boolean actif()
    {
        return actif;
    }

    @Nullable
    public static ShopkeeperEntity selection()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level != null && selection >= 0 && mc.level.getEntity(selection) instanceof ShopkeeperEntity k && k.isAlive() ? k : null;
    }

    @Nullable
    public static ShopkeeperEntity survol()
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level != null && survol >= 0 && mc.level.getEntity(survol) instanceof ShopkeeperEntity k && k.isAlive() ? k : null;
    }

    /**
     * The marker's place of an NPC, or where it stands for one made before the editor.
     */
    public static Vec3 base(final ShopkeeperEntity keeper)
    {
        final Vec3 base = keeper.citeBase();
        return base != null ? base : keeper.position();
    }

    public static float baseYaw(final ShopkeeperEntity keeper)
    {
        final float yaw = keeper.citeBaseYaw();
        return Float.isNaN(yaw) ? keeper.getYRot() : yaw;
    }

    /**
     * Where the ghost stands (absolute) and its yaw.
     */
    public static Vec3 pending(final ShopkeeperEntity keeper)
    {
        return base(keeper).add(px, py, pz);
    }

    public static float pendingYaw()
    {
        return pyaw;
    }

    public static boolean enAttente(final ShopkeeperEntity keeper)
    {
        final Vec3 now = keeper.position().subtract(base(keeper));
        final float yaw = keeper.edited() ? keeper.lacet() : baseYaw(keeper);
        return Math.abs(now.x - px) > 1e-3 || Math.abs(now.y - py) > 1e-3 || Math.abs(now.z - pz) > 1e-3 || Math.abs(PnjEcarts.normalise(yaw - pyaw)) > 0.05f;
    }

    public static String nom(final Entity entity)
    {
        return entity.getCustomName() != null ? entity.getCustomName().getString() : entity.getName().getString();
    }

    /**
     * The key's last part: "boutiques/forge/forgeron" reads "forgeron".
     */
    public static String cleCourte(final ShopkeeperEntity keeper)
    {
        final String key = keeper.citeKey().isEmpty() ? keeper.vendor() : keeper.citeKey();
        final int slash = key.lastIndexOf('/');
        return slash < 0 ? key : key.substring(slash + 1);
    }

    public static Vue vue()
    {
        if (factice != null && horloge <= faciceJusqua)
        {
            return factice;
        }
        final ShopkeeperEntity sel = selection();
        final ShopkeeperEntity hov = survol();
        final String msg = message != null && horloge <= messageJusqua ? message : null;
        return new Vue(actif, sel == null ? null : nom(sel), sel == null ? null : cleCourte(sel), sel != null && sel.edited(), px, py, pz, pyaw,
          sel != null && enAttente(sel), hov == null ? null : nom(hov), hov == null ? null : cleCourte(hov), hov != null && hov.edited(), msg, messageOk, PILE.size());
    }

    /**
     * For UiShot: the HUD as it is with this state, for a few seconds (long enough for every size of the capture).
     */
    public static void fakeForUiShot(final Vue vue)
    {
        factice = vue;
        faciceJusqua = horloge + 200;
    }

    public static void select(final ShopkeeperEntity keeper)
    {
        selection = keeper.getId();
        final Vec3 off = keeper.position().subtract(base(keeper));
        px = PnjEcarts.snap(off.x);
        py = PnjEcarts.snap(off.y);
        pz = PnjEcarts.snap(off.z);
        pyaw = keeper.edited() ? keeper.lacet() : baseYaw(keeper);
    }

    private static void say(final String text, final boolean ok)
    {
        message = text;
        messageOk = ok;
        messageJusqua = horloge + 80;
    }

    public static void receive(final PnjEditStatePayload state)
    {
        actif = state.actif();
        if (!actif)
        {
            selection = -1;
            survol = -1;
        }
        say(state.message(), state.ok());
    }

    private static void send(final PnjEditPayload payload)
    {
        PacketDistributor.sendToServer(payload);
    }

    /**
     * The city NPC under the crosshair, within reach and not behind a wall.
     */
    @Nullable
    private static ShopkeeperEntity pick(final Minecraft mc, final double reach)
    {
        final Player player = mc.player;
        final Vec3 eye = player.getEyePosition();
        final Vec3 look = player.getViewVector(1f);
        double max = reach;
        final HitResult block = player.pick(reach, 1f, false);
        if (block.getType() == HitResult.Type.BLOCK)
        {
            max = block.getLocation().distanceTo(eye);
        }
        final Vec3 end = eye.add(look.scale(max));
        final AABB box = player.getBoundingBox().expandTowards(look.scale(max)).inflate(1);
        final EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box, e -> e instanceof ShopkeeperEntity && e.isAlive(), max * max);
        return hit != null && hit.getEntity() instanceof ShopkeeperEntity keeper ? keeper : null;
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        horloge++;
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null)
        {
            return;
        }
        final boolean enJeu = mc.screen == null;
        while (PnjEditorKeys.BASCULE.consumeClick())
        {
            if (enJeu)
            {
                send(PnjEditPayload.mode(!actif));
            }
        }
        if (!actif)
        {
            for (final KeyMapping key : PnjEditorKeys.ALL)
            {
                while (key.consumeClick())
                {
                    // Not editing: these keys do nothing, and no press waits for the next time the mode opens
                }
            }
            return;
        }
        final ShopkeeperEntity hov = enJeu ? pick(mc, VISEE) : null;
        survol = hov == null ? -1 : hov.getId();
        if (selection >= 0 && selection() == null)
        {
            // Gone (regenerated, unloaded): let it go
            selection = -1;
        }
        final ShopkeeperEntity sel = selection();
        final boolean fin = Screen.hasShiftDown();
        final double step = fin ? PnjEcarts.PAS : PAS;
        final Direction avant = Direction.fromYRot(mc.player.getYRot());
        while (PnjEditorKeys.AVANT.consumeClick())
        {
            move(sel, avant, step);
        }
        while (PnjEditorKeys.ARRIERE.consumeClick())
        {
            move(sel, avant.getOpposite(), step);
        }
        while (PnjEditorKeys.GAUCHE.consumeClick())
        {
            move(sel, avant.getCounterClockWise(), step);
        }
        while (PnjEditorKeys.DROITE.consumeClick())
        {
            move(sel, avant.getClockWise(), step);
        }
        while (PnjEditorKeys.MONTER.consumeClick())
        {
            move(sel, Direction.UP, step);
        }
        while (PnjEditorKeys.DESCENDRE.consumeClick())
        {
            move(sel, Direction.DOWN, step);
        }
        while (PnjEditorKeys.RETICULE.consumeClick())
        {
            if (sel != null && enJeu)
            {
                toCrosshair(mc, sel);
            }
        }
        while (PnjEditorKeys.ORIGINE.consumeClick())
        {
            if (sel != null)
            {
                px = 0;
                py = 0;
                pz = 0;
                pyaw = baseYaw(sel);
            }
        }
        while (PnjEditorKeys.ENREGISTRER.consumeClick())
        {
            if (sel != null && enJeu)
            {
                save(sel);
            }
        }
        while (PnjEditorKeys.ANNULER.consumeClick())
        {
            if (enJeu)
            {
                undo();
            }
        }
        while (PnjEditorKeys.LISTE.consumeClick())
        {
            if (enJeu)
            {
                mc.setScreen(new PnjListScreen(PnjListScreen.rows(mc)));
            }
        }
    }

    private static void move(@Nullable final ShopkeeperEntity sel, final Direction direction, final double step)
    {
        if (sel == null)
        {
            return;
        }
        px = clamp(PnjEcarts.snap(px + direction.getStepX() * step));
        py = clamp(PnjEcarts.snap(py + direction.getStepY() * step));
        pz = clamp(PnjEcarts.snap(pz + direction.getStepZ() * step));
    }

    private static double clamp(final double v)
    {
        return Math.max(-PnjEcarts.MAX, Math.min(PnjEcarts.MAX, v));
    }

    private static void toCrosshair(final Minecraft mc, final ShopkeeperEntity sel)
    {
        final HitResult hit = mc.player.pick(48, 1f, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK)
        {
            say("Visez un bloc pour y placer le PNJ.", false);
            return;
        }
        final Vec3 target = block.getDirection() == Direction.UP ? block.getLocation() : Vec3.atBottomCenterOf(block.getBlockPos().relative(block.getDirection()));
        final Vec3 off = target.subtract(base(sel));
        if (!PnjEcarts.dansLesBornes(off.x, off.y, off.z))
        {
            say("Trop loin de sa place d'origine (16 blocs au plus).", false);
            return;
        }
        px = PnjEcarts.snap(off.x);
        py = PnjEcarts.snap(off.y);
        pz = PnjEcarts.snap(off.z);
    }

    private static void save(final ShopkeeperEntity sel)
    {
        // The plan's place and yaw is no retouch: RESET drops the line instead of saving a zero offset that would lock the body
        final boolean origine = Math.abs(px) < 1e-3 && Math.abs(py) < 1e-3 && Math.abs(pz) < 1e-3 && Math.abs(PnjEcarts.normalise(baseYaw(sel) - pyaw)) <= 0.05f;
        if (origine && !sel.edited())
        {
            say("Déjà à sa place d'origine : rien à enregistrer.", false);
            return;
        }
        final Vec3 now = sel.position().subtract(base(sel));
        PILE.push(new Undo(sel.getId(), nom(sel), PnjEcarts.snap(now.x), PnjEcarts.snap(now.y), PnjEcarts.snap(now.z), sel.edited() ? sel.lacet() : Float.NaN));
        send(new PnjEditPayload(sel.getId(), origine ? PnjEditPayload.RESET : PnjEditPayload.SAVE, px, py, pz, pyaw));
    }

    private static void undo()
    {
        final Undo last = PILE.poll();
        if (last == null)
        {
            say("Rien à annuler.", false);
            return;
        }
        send(new PnjEditPayload(last.entity(), PnjEditPayload.UNDO_TO, last.dx(), last.dy(), last.dz(), last.yaw()));
        if (last.entity() == selection)
        {
            px = last.dx();
            py = last.dy();
            pz = last.dz();
            final ShopkeeperEntity sel = selection();
            pyaw = !Float.isNaN(last.yaw()) ? last.yaw() : sel != null ? baseYaw(sel) : pyaw;
        }
    }

    /**
     * The wheel turns the selected NPC (15°, 1° with Shift) instead of scrolling the hotbar.
     */
    @SubscribeEvent
    public static void onScroll(final InputEvent.MouseScrollingEvent event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!actif || mc.screen != null || selection() == null || event.getScrollDeltaY() == 0)
        {
            return;
        }
        event.setCanceled(true);
        final float step = Screen.hasShiftDown() ? 1f : PAS_LACET;
        pyaw = PnjEcarts.normalise(Math.round((pyaw + Math.signum((float) event.getScrollDeltaY()) * step) / step) * step);
    }

    /**
     * Left click selects, right click lets go; neither reaches the game (no hit, no broken block, no shop opening).
     */
    @SubscribeEvent
    public static void onClick(final InputEvent.InteractionKeyMappingTriggered event)
    {
        if (!actif || Minecraft.getInstance().screen != null || !(event.isAttack() || event.isUseItem()))
        {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isAttack())
        {
            final ShopkeeperEntity hov = survol();
            if (hov != null)
            {
                select(hov);
            }
            else
            {
                say("Visez un PNJ de la cité, ou ouvrez la liste.", false);
            }
        }
        else
        {
            selection = -1;
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        actif = false;
        selection = -1;
        survol = -1;
        PILE.clear();
        message = null;
        factice = null;
    }
}
