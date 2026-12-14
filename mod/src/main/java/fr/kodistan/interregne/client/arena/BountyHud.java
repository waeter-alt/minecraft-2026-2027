package fr.kodistan.interregne.client.arena;

import com.mojang.math.Axis;
import fr.kodistan.interregne.arena.ArenaCommonParts;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * The bounty on the HUD (mod/docs/arenes-gameplay.md, 5, item 3 and 12), in two parts:
 * <ul>
 *   <li>{@link Arrow}: for everyone but the leader and their allies, a gold arrow at the edge of the screen pointing
 *   at the leader, with their name and the distance;</li>
 *   <li>{@link Banner}: at the top centre, « Prime sur X » for 3 s when it is put, « Ta tête est mise à prix » for the
 *   leader all along, and « PRIME ! » in big when the leader falls.</li>
 * </ul>
 */
public final class BountyHud
{
    private static final int GOLD = 0xFFFFC940;
    private static final int DARK = 0xD0120C08;
    private static final int RED = 0xFFFF5A4A;
    private static final long NEW_MS = 3000;
    private static final long CLAIM_MS = 2600;

    /** Who had the bounty at the last frame, and since when: the « Prime sur X » shows for a while after a change. */
    private static UUID lastHolder = ArenaEventPayload.NOBODY;
    private static long holderSince;

    private BountyHud()
    {
    }

    @Nullable
    static ArenaGimmickPayload.Bounty bounty()
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        if (state == null || !state.bounty().present())
        {
            lastHolder = ArenaEventPayload.NOBODY;
            return null;
        }
        if (!state.bounty().player().equals(lastHolder))
        {
            lastHolder = state.bounty().player();
            holderSince = System.currentTimeMillis();
        }
        return state.bounty();
    }

    /** UiShot: the bounty shown as just put, or put long ago. */
    public static void demoSince(final long msAgo)
    {
        final ArenaGimmickPayload state = GimmickHudLayer.state();
        lastHolder = state == null ? ArenaEventPayload.NOBODY : state.bounty().player();
        holderSince = System.currentTimeMillis() - msAgo;
    }

    /** The leader's position now: the entity when this client sees it, else the last one the server sent. */
    static Vec3 where(final ArenaGimmickPayload.Bounty bounty, final float partial)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Player entity = mc.level == null ? null : mc.level.getPlayerByUUID(bounty.player());
        return entity != null ? entity.getPosition(partial) : bounty.pos();
    }

    static boolean isSelf(final ArenaGimmickPayload.Bounty bounty)
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getUUID().equals(bounty.player());
    }

    /** An ally of this client (outlined in the colony's colour) needs no arrow towards them. */
    static boolean isAlly(final ArenaGimmickPayload.Bounty bounty)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Player entity = mc.level == null ? null : mc.level.getPlayerByUUID(bounty.player());
        return entity != null && ClientArena.glows(entity);
    }

    // ---------------------------------------------------------------------------------------------------------------

    /** The arrow at the edge of the screen. */
    public static final class Arrow implements HudPart
    {
        @Override
        public Anchor anchor()
        {
            return Anchor.FREE;
        }

        @Override
        public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
        {
            final ArenaGimmickPayload.Bounty bounty = bounty();
            final Minecraft mc = Minecraft.getInstance();
            if (bounty == null || mc.player == null || isSelf(bounty) || isAlly(bounty))
            {
                return 0;
            }
            final float partial = delta.getGameTimeDeltaPartialTick(false);
            final Vec3 eye = mc.player.getEyePosition(partial);
            final Vec3 target = where(bounty, partial);
            final double dx = target.x - eye.x;
            final double dz = target.z - eye.z;
            final int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz + Math.pow(target.y - eye.y, 2)));
            // The direction relative to where the player looks: 0 ahead, positive to the right
            final float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            final float relative = (float) Math.toRadians(Mth.wrapDegrees(targetYaw - mc.player.getViewYRot(partial)));
            final float scale = HitMarkerHud.scale(mc);
            final int w = graphics.guiWidth();
            final int h = graphics.guiHeight();
            final float rx = w / 2F - 34 * scale;
            // Behind: the arrow stays above the hotbar, the health and the food
            final float ry = Mth.cos(relative) >= 0 ? h / 2F - 30 * scale : h / 2F - GimmickHudLayer.ABOVE_HOTBAR - 16;
            final float x = w / 2F + Mth.sin(relative) * rx;
            final float yy = h / 2F - Mth.cos(relative) * ry;

            final float pulse = 0.75F + 0.25F * Mth.sin(System.currentTimeMillis() / 140F);
            graphics.pose().pushPose();
            graphics.pose().translate(x, yy, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.pose().pushPose();
            graphics.pose().mulPose(Axis.ZP.rotation(relative));
            triangle(graphics, (int) (0xFF * pulse) << 24 | (GOLD & 0xFFFFFF));
            graphics.pose().popPose();
            // The crown, the name and the distance on a plate beside the arrow, kept inside the screen
            final Font font = mc.font;
            final String text = bounty.name() + " · " + distance + " m";
            final int plate = font.width(text) + 16;
            final float leftLimit = (4 - x) / scale;
            final float rightLimit = (w - 4 - x) / scale;
            int px = (int) Math.max(leftLimit, Math.min(rightLimit - plate, -plate / 2F));
            int ty = yy < h / 2F ? 6 : -22;
            // Beside what the HUD shows there (announcement, kill feed...) rather than over it
            final int[] at = GimmickHudLayer.place(x + (px - 1) * scale, yy + (ty - 1) * scale, (plate + 2) * scale, 13 * scale, 0,
              h - GimmickHudLayer.ABOVE_HOTBAR + 13 * scale);
            if (at != null)
            {
                px = Math.round((at[0] - x) / scale) + 1;
                ty = Math.round((at[1] - yy) / scale) + 1;
            }
            else if (GimmickHudLayer.announcing())
            {
                // No clear place while an announcement crowds a short screen: the arrow alone for its few seconds
                graphics.pose().popPose();
                return 0;
            }
            graphics.fill(px - 1, ty - 1, px + plate + 1, ty + 12, 0xFF000000);
            graphics.fill(px, ty, px + plate, ty + 11, DARK);
            graphics.pose().pushPose();
            graphics.pose().translate(px + 1, ty, 0);
            graphics.pose().scale(0.65F, 0.65F, 1);
            graphics.renderItem(new ItemStack(ArenaCommonParts.CROWN_ITEM.get()), 0, 0);
            graphics.pose().popPose();
            graphics.drawString(font, text, px + 13, ty + 2, GOLD, true);
            graphics.pose().popPose();
            return 0;
        }

        /** A filled triangle pointing up (outwards once turned), 9 pixels high. */
        private static void triangle(final GuiGraphics graphics, final int color)
        {
            final int edge = 0xC0000000;
            for (int row = 0; row < 9; row++)
            {
                final int half = row / 2 + 1;
                graphics.fill(-half - 1, -9 + row, half + 1, -8 + row, edge);
            }
            for (int row = 0; row < 8; row++)
            {
                final int half = row / 2;
                graphics.fill(-half, -8 + row, half + 1, -7 + row, color);
            }
        }
    }

    /** The lines at the top centre; on a short screen, under the announcement when the top is full. */
    public static final class Banner implements HudPart
    {
        private static float shownHalf;

        @Override
        public Anchor anchor()
        {
            return Anchor.TOP_CENTER;
        }

        @Override
        public int order()
        {
            return 20;
        }

        @Override
        public boolean movable()
        {
            return true;
        }

        @Override
        public int render(final GuiGraphics graphics, final DeltaTracker delta, final int y)
        {
            final Minecraft mc = Minecraft.getInstance();
            final Font font = mc.font;
            final long now = System.currentTimeMillis();
            final float scale = HitMarkerHud.scale(mc);
            int used = 0;
            shownHalf = 0;

            final ArenaEventPayload claim = lastClaim(now);
            if (claim != null)
            {
                final String big = Component.translatableWithFallback("interregne.arena.announce.bounty", "PRIME !").getString();
                final String who = Component.translatableWithFallback("interregne.arena.bounty.claimed", "%s abat %s : prime !", claim.killerName(),
                  claim.victimName()).getString();
                used += bigLine(graphics, font, y + used, scale, big, who);
            }

            final ArenaGimmickPayload.Bounty bounty = bounty();
            if (bounty != null)
            {
                if (isSelf(bounty))
                {
                    final float pulse = 0.7F + 0.3F * Mth.sin(now / 200F);
                    used += line(graphics, font, y + used, scale,
                      Component.translatableWithFallback("interregne.arena.bounty.you", "Ta tête est mise à prix").getString(),
                      ((int) (255 * pulse) << 24) | (RED & 0xFFFFFF));
                }
                else if (now - holderSince < NEW_MS)
                {
                    used += line(graphics, font, y + used, scale,
                      Component.translatableWithFallback("interregne.arena.bounty.on", "Prime sur %s", bounty.name()).getString(), GOLD);
                }
            }
            return used;
        }

        @Nullable
        private static ArenaEventPayload lastClaim(final long now)
        {
            final List<ClientArena.Received> events = ClientArena.events();
            for (int i = events.size() - 1; i >= 0; i--)
            {
                final ClientArena.Received received = events.get(i);
                if (now - received.atMillis() > CLAIM_MS)
                {
                    return null;
                }
                if (received.event().kind() == ArenaEventPayload.Kind.BOUNTY)
                {
                    return received.event();
                }
            }
            return null;
        }

        private static int line(final GuiGraphics graphics, final Font font, final int y, final float scale, final String text, final int color)
        {
            final int tw = font.width(text);
            final float fit = Math.min(scale, graphics.guiWidth() * 0.44F / (tw + 10));
            if (GimmickHudLayer.measuring())
            {
                return Math.round(19 * fit);
            }
            graphics.pose().pushPose();
            graphics.pose().translate(graphics.guiWidth() / 2F, y, 0);
            graphics.pose().scale(fit, fit, 1);
            // Crown icon on the left of the plate
            final int width = tw + 10 + 12;
            final int x0 = -width / 2;
            graphics.fill(x0 - 1, -1, x0 + width + 1, 15, 0xFF000000);
            graphics.fill(x0, 0, x0 + width, 14, DARK);
            graphics.pose().pushPose();
            graphics.pose().translate(x0 + 2, 1, 0);
            graphics.pose().scale(0.75F, 0.75F, 1);
            graphics.renderItem(new ItemStack(ArenaCommonParts.CROWN_ITEM.get()), 0, 0);
            graphics.pose().popPose();
            graphics.drawString(font, text, x0 + 17, 3, color, true);
            graphics.pose().popPose();
            widen(graphics, (width / 2F + 1) * fit);
            return Math.round(19 * fit);
        }

        private static int bigLine(final GuiGraphics graphics, final Font font, final int y, final float scale, final String big, final String under)
        {
            final float bigScale = 2.4F;
            final int bw = (int) Math.ceil(font.width(big) * bigScale);
            final int uw = font.width(under);
            final int width = Math.max(bw, uw) + 12;
            final float fit = Math.min(scale, graphics.guiWidth() * 0.44F / width);
            final int under0 = (int) Math.ceil(8 * bigScale) + 2;
            if (GimmickHudLayer.measuring())
            {
                return Math.round((under0 + 14) * fit);
            }
            graphics.pose().pushPose();
            graphics.pose().translate(graphics.guiWidth() / 2F, y, 0);
            graphics.pose().scale(fit, fit, 1);
            graphics.pose().pushPose();
            graphics.pose().scale(bigScale, bigScale, 1);
            graphics.drawString(font, big, -font.width(big) / 2, 0, GOLD, true);
            graphics.pose().popPose();
            graphics.fill(-uw / 2 - 3, under0 - 2, uw / 2 + 3, under0 + 10, DARK);
            graphics.drawString(font, under, -uw / 2, under0, 0xFFFFFFFF, true);
            graphics.pose().popPose();
            widen(graphics, Math.max(bw / 2F, uw / 2F + 3) * fit);
            return Math.round((under0 + 14) * fit);
        }

        /** The claim and the line can both show: the part's box is the wider of the two. */
        private static void widen(final GuiGraphics graphics, final float half)
        {
            shownHalf = Math.max(shownHalf, half);
            GimmickHudLayer.span(graphics.guiWidth() / 2F - shownHalf, graphics.guiWidth() / 2F + shownHalf);
        }
    }
}
