package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaBatParts;
import fr.kodistan.interregne.arena.ArenaReinforcementParts;
import fr.kodistan.interregne.arena.entity.ArenaArcher;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.client.dev.UiScenarios;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;

import java.util.List;

/**
 * UiShot capture of the reinforcements (T11): {@code arene-renforts}, the three soldiers and their banner put in the
 * world a few blocks in front of the player, facing them, to check the GeckoLib look (level 3 légionnaires and archer);
 * a banner item lies on the ground before the soldiers.
 * Put without an owner and outside {@code ArenaReinforcements}: they fight nobody and are not timed; never saved, they
 * go with the world. {@code arene-renforts-objet}: the banner item alone, through its real item renderer, as the
 * inventory draws it (16, 32 and 64 px) and as it is held in first and third person and lies on the ground;
 * {@code arene-batte-objet}: the same for the bat (T10).
 */
public final class ReinforcementShots
{
    private ReinforcementShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if ("arene-renforts-objet".equals(spec) || "arene-batte-objet".equals(spec))
        {
            targets.add(new UiScenarios.Target(spec, 20, () -> {
                final Minecraft mc = Minecraft.getInstance();
                mc.options.pauseOnLostFocus = false;
                final ItemStack stack = "arene-batte-objet".equals(spec) ? new ItemStack(ArenaBatParts.BAT.get())
                  : new ItemStack(ArenaReinforcementParts.BANNER_ITEM.get());
                mc.setScreen(new ItemView(spec, stack));
            }));
            return true;
        }
        if (!"arene-renforts".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-renforts", 60, ReinforcementShots::troops));
        return true;
    }

    private static void troops()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        final MinecraftServer server = minecraft.getSingleplayerServer();
        minecraft.setScreen(null);
        if (player == null || server == null)
        {
            return;
        }
        player.setXRot(15F);
        final float yaw = player.getYRot();
        final double x = player.getX();
        final double y = player.getY();
        final double z = player.getZ();
        final var dimension = player.level().dimension();
        server.execute(() -> {
            final ServerLevel level = server.getLevel(dimension);
            if (level == null)
            {
                return;
            }
            final double sin = Math.sin(Math.toRadians(yaw));
            final double cos = Math.cos(Math.toRadians(yaw));
            // (side, ahead) from the player: the banner in the middle, two légionnaires before it, the archer at its side
            put(level, new ArenaBannerEntity(ArenaReinforcementParts.BANNER.get(), level), x, y, z, sin, cos, 0.0, 6.0, yaw + 180);
            put(level, new ArenaSoldier(ArenaReinforcementParts.SOLDIER.get(), level), x, y, z, sin, cos, -1.4, 4.0, yaw + 180);
            put(level, new ArenaSoldier(ArenaReinforcementParts.SOLDIER.get(), level), x, y, z, sin, cos, 1.4, 4.0, yaw + 180);
            put(level, new ArenaArcher(ArenaReinforcementParts.ARCHER.get(), level), x, y, z, sin, cos, 2.6, 6.0, yaw + 160);
            final ItemEntity dropped = new ItemEntity(EntityType.ITEM, level);
            dropped.setItem(new ItemStack(ArenaReinforcementParts.BANNER_ITEM.get()));
            dropped.setNeverPickUp();
            dropped.setUnlimitedLifetime();
            dropped.setDeltaMovement(0, 0, 0);
            put(level, dropped, x, y, z, sin, cos, -0.8, 2.5, yaw);
        });
    }

    private static void put(final ServerLevel level, final Entity entity, final double x, final double y, final double z, final double sin,
      final double cos, final double side, final double ahead, final float facing)
    {
        // Minecraft's yaw: ahead is (-sin, cos), the player's right is (-cos, -sin)
        entity.moveTo(x - ahead * sin - side * cos, y, z + ahead * cos - side * sin, facing, 0);
        entity.setYHeadRot(facing);
        if (entity instanceof ArenaSoldier soldier)
        {
            soldier.setYBodyRot(facing);
        }
        level.addFreshEntity(entity);
    }

    /** An item (the banner, or the bat) in each place it is drawn, each panel labelled. */
    private static final class ItemView extends Screen
    {
        private static final ItemDisplayContext[] CONTEXTS = {ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
          ItemDisplayContext.GROUND};
        private static final String[] LABELS = {"main (1re pers.)", "main (3e pers.)", "au sol"};

        private final ItemStack stack;

        ItemView(final String name, final ItemStack stack)
        {
            super(Component.literal(name));
            this.stack = stack;
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            super.render(graphics, mouseX, mouseY, partialTick);
            final PoseStack pose = graphics.pose();
            // Inventory: the slot as drawn, then twice and four times larger
            int x = 10;
            graphics.drawString(font, "inventaire", 10, 10, 0xFFFFFF);
            for (final int scale : new int[] {1, 2, 4})
            {
                graphics.fill(x - 1, 23, x + 16 * scale + 1, 25 + 16 * scale, 0xFF8B8B8B);
                pose.pushPose();
                pose.translate(x, 24, 0);
                pose.scale(scale, scale, 1);
                graphics.renderItem(stack, 0, 0);
                pose.popPose();
                x += 16 * scale + 12;
            }
            final int panel = Math.min((width - 40) / 3, height - 120);
            for (int i = 0; i < CONTEXTS.length; i++)
            {
                final int left = 10 + i * (panel + 10);
                final int top = 100;
                graphics.fill(left, top, left + panel, top + panel, 0xFF3A5A40);
                graphics.drawString(font, LABELS[i], left + 3, top + 3, 0xFFFFFF);
                pose.pushPose();
                pose.translate(left + panel / 2F, top + panel * 0.6F, 100);
                pose.scale(panel * 0.6F, -panel * 0.6F, panel * 0.6F);
                pose.mulPose(Axis.YP.rotationDegrees(i == 2 ? 30 : 0));
                Lighting.setupFor3DItems();
                Minecraft.getInstance().getItemRenderer().renderStatic(stack, CONTEXTS[i], LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose,
                  graphics.bufferSource(), Minecraft.getInstance().level, 0);
                graphics.flush();
                pose.popPose();
            }
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }
    }
}
