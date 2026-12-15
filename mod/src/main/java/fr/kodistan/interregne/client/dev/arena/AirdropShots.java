package fr.kodistan.interregne.client.dev.arena;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.AirdropReveal;
import fr.kodistan.interregne.arena.ArenaAirdropParts;
import fr.kodistan.interregne.arena.ArenaRewards;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.parts.AirdropClientParts;
import fr.kodistan.interregne.client.arena.parts.AirdropRevealScreen;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaCrateOpenedPayload;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * UiShot captures of the airdrops (T12).
 * <ul>
 *   <li>{@code arene-hud-annonce-largage}: « LARGAGE » shown in the middle, what it means under it, in an open arena.
 *   ({@code arene-hud-annonce} is the kill announcements' target, in HudShots.)</li>
 *   <li>{@code arene-coffre-largage}: the crate's renderer alone, seen three-quarters from above, to check its texture.</li>
 *   <li>{@code arene-largage-revelation}: the reveal frozen at its start, mid-wheel, the lock and the reward
 *   ({@code -depart}, {@code -roue}, {@code -verrou}, {@code -recompense}), then {@code -mesure}: a real one played
 *   through, its duration logged when it closes, the capture taken after it, the game back.</li>
 * </ul>
 */
public final class AirdropShots
{
    private AirdropShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if ("arene-largage-revelation".equals(spec))
        {
            reveal(targets, "-depart", 0);
            reveal(targets, "-roue", 8);
            reveal(targets, "-verrou", AirdropReveal.LOCK_TICKS + 0.2);
            reveal(targets, "-recompense", AirdropReveal.TOTAL_TICKS - 2);
            targets.add(new UiScenarios.Target("arene-largage-revelation-mesure", 40, () -> {
                final Minecraft mc = Minecraft.getInstance();
                mc.options.pauseOnLostFocus = false;
                mc.setScreen(null);
                AirdropClientParts.onOpened(new ArenaCrateOpenedPayload(ArenaRewards.get("batte"), decoys()));
            }));
            return true;
        }
        if ("arene-coffre-largage".equals(spec))
        {
            targets.add(new UiScenarios.Target("arene-coffre-largage", 0, () -> {
                final Minecraft mc = Minecraft.getInstance();
                mc.options.pauseOnLostFocus = false;
                mc.setScreen(new CrateView(new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), mc.level)));
            }));
            return true;
        }
        if (!"arene-hud-annonce-largage".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-hud-annonce-largage", 0, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            // The capture window is rarely the focused one: without this, the pause menu comes back over the HUD
            mc.options.pauseOnLostFocus = false;
            mc.player.getActiveEffectsMap().clear();
            ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "ouverte"),
              new ArenaStatePayload("minecraft:arrow", 14, 20, false, 0, 12, List.of(), 0, 0, "base"), 60_000);
            Announcer.demo(Announcer.airdrop(false), 900, List.of());
        }));
        return true;
    }

    private static void reveal(final List<UiScenarios.Target> targets, final String suffix, final double ticks)
    {
        targets.add(new UiScenarios.Target("arene-largage-revelation" + suffix, 0, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.options.pauseOnLostFocus = false;
            mc.setScreen(AirdropRevealScreen.frozenAt(ArenaRewards.get("batte"), decoys(), ticks));
        }));
    }

    private static List<ItemStack> decoys()
    {
        return List.of(ArenaRewards.get("banniere"), ArenaRewards.get("batte"));
    }

    /** Draws the crate through its real renderer, the way the inventory draws the player. */
    private static final class CrateView extends Screen
    {
        private final ArenaCrateEntity crate;

        CrateView(final ArenaCrateEntity crate)
        {
            super(Component.literal("arene-coffre-largage"));
            this.crate = crate;
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            super.render(graphics, mouseX, mouseY, partialTick);
            final float size = Math.min(width, height) / 3.5F;
            final PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(width / 2F, height / 2F + size * 0.55F, 50);
            pose.scale(size, size, -size);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotationDegrees(-25));
            pose.mulPose(Axis.YP.rotationDegrees(215));
            Lighting.setupForEntityInInventory();
            final EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            RenderSystem.runAsFancy(() -> dispatcher.render(crate, 0, 0, 0, 0, 1, pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT));
            graphics.flush();
            dispatcher.setRenderShadow(true);
            pose.popPose();
            Lighting.setupFor3DItems();
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }
    }
}
