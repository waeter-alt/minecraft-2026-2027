package fr.kodistan.interregne.client.dev.arena;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaAirdropParts;
import fr.kodistan.interregne.arena.ArenaKitParts;
import fr.kodistan.interregne.arena.ArenaReinforcementParts;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * UiShot captures of the Blockbench models (T13), {@code arene-objets} as a spec adds them all:
 * <ul>
 *   <li>{@code arene-objets-<nom>}: the object in hand, first person; {@code -3e}: seen from the front in third person
 *   (the objects one carries: bat, banner, relic, Flame);</li>
 *   <li>{@code arene-objets-inventaire}: every object in the inventory;</li>
 *   <li>{@code arene-objets-planche}: every object drawn big with its name, the clerk and the airdrop crate (falling and
 *   landed) through their real GeckoLib renderers, animated;</li>
 *   <li>{@code arene-objets-sol*}: the blocks placed, the objects lying on the ground, the clerk and a landed crate, out in the world at 4000 4000
 *   (the console twice, ready and recharging, and a planted reinforcement banner; the request moves the player there: {@code commands=gamemode survival @a;spreadplayers 4000 4000 0 1 false @a}),
 *   seen from four places.</li>
 * </ul>
 * The objects are only put in the hand on this client; the blocks and the ground objects are placed by the integrated
 * server, never in an arena.
 */
public final class ModelShots
{
    /** Name in the capture, item id (without the namespace). */
    private static final String[][] OBJECTS = {
      {"batte", "arena_bat"}, {"cristal-petit", "arena_crystal_small"}, {"cristal-gros", "arena_crystal_large"},
      {"banniere", "arena_banner"}, {"relique", "arena_relic"}, {"flamme", "arena_flame"}, {"eclat", "arena_life_shard"},
      {"couronne", "arena_crown"}, {"bombe", "arena_lava_bomb"}, {"tremplin", "arena_launchpad"}, {"console", "arena_console"},
      {"brasero", "arena_brazier"}, {"porte-doree", "arena_golden_door"},
      {"grenade", "arena_grenade"}, {"fumigene", "arena_smoke_bomb"}, {"fiole-foudre", "arena_lightning_flask"},
      {"perle-saut", "arena_jump_pearl"}, {"totem", "arena_last_chance_totem"}
    };
    private static final List<String> CARRIED = List.of("batte", "banniere", "relique", "flamme");

    /** Where the player stood when the ground scene was built: the four views are placed from it. */
    @Nullable
    private static Vec3 anchor;

    private ModelShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if ("arene-objets".equals(spec))
        {
            for (final String[] object : OBJECTS)
            {
                targets.add(hand(object, false));
                if (CARRIED.contains(object[0]))
                {
                    targets.add(hand(object, true));
                }
            }
            targets.add(inventory());
            targets.add(board());
            addGround(targets);
            return true;
        }
        for (final String[] object : OBJECTS)
        {
            if (spec.equals("arene-objets-" + object[0]))
            {
                targets.add(hand(object, false));
                return true;
            }
            if (spec.equals("arene-objets-" + object[0] + "-3e"))
            {
                targets.add(hand(object, true));
                return true;
            }
        }
        switch (spec)
        {
            case "arene-objets-inventaire" -> targets.add(inventory());
            case "arene-objets-planche" -> targets.add(board());
            case "arene-objets-sol" -> addGround(targets);
            default ->
            {
                return false;
            }
        }
        return true;
    }

    private static ItemStack stack(final String id)
    {
        final ResourceLocation key = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, id);
        return BuiltInRegistries.ITEM.getOptional(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private static UiScenarios.Target hand(final String[] object, final boolean third)
    {
        final String name = "arene-objets-" + object[0] + (third ? "-3e" : "");
        return new UiScenarios.Target(name, 20, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            final LocalPlayer player = mc.player;
            player.getActiveEffectsMap().clear();
            player.getInventory().setItem(player.getInventory().selected, stack(object[1]));
            mc.options.setCameraType(third ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            player.setXRot(third ? 10F : 0F);
            player.xRotO = player.getXRot();
        });
    }

    private static UiScenarios.Target inventory()
    {
        return new UiScenarios.Target("arene-objets-inventaire", 10, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.options.pauseOnLostFocus = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            final LocalPlayer player = mc.player;
            for (int i = 0; i < OBJECTS.length; i++)
            {
                player.getInventory().setItem(i, stack(OBJECTS[i][1]));
            }
            mc.setScreen(new InventoryScreen(player));
        });
    }

    private static UiScenarios.Target board()
    {
        return new UiScenarios.Target("arene-objets-planche", 30, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.options.pauseOnLostFocus = false;
            mc.setScreen(new Board());
        });
    }

    /** The scene is built by the first view; the others only move the camera (spectator, so nothing is picked up). */
    private static void addGround(final List<UiScenarios.Target> targets)
    {
        targets.add(new UiScenarios.Target("arene-objets-sol", 60, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            // Set once: this setup runs again for each capture size, after the view below has moved the player
            if (anchor == null)
            {
                anchor = mc.player.position();
            }
            final MinecraftServer server = mc.getSingleplayerServer();
            if (server != null)
            {
                final List<String> run = scene();
                final Vec3 at = anchor;
                final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension = mc.level.dimension();
                server.execute(() -> {
                    run.forEach(c -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c));
                    fixtures(server.getLevel(dimension), at);
                });
            }
            view(mc, 0, 0.4, 0, 0, 22);
        }));
        targets.add(new UiScenarios.Target("arene-objets-sol-objets", 20, () -> view(Minecraft.getInstance(), 0, -0.2, 1.2, 0, 52)));
        targets.add(new UiScenarios.Target("arene-objets-sol-blocs", 20, () -> view(Minecraft.getInstance(), -2, -0.3, 2.6, 0, 26)));
        targets.add(new UiScenarios.Target("arene-objets-sol-guichetier", 20, () -> view(Minecraft.getInstance(), -0.5, 0.2, 6.4, 0, 12)));
        targets.add(new UiScenarios.Target("arene-objets-sol-console", 20, () -> view(Minecraft.getInstance(), -0.5, -0.4, 3.4, 0, 40)));
        targets.add(new UiScenarios.Target("arene-objets-sol-banniere", 20, () -> view(Minecraft.getInstance(), 6.5, -0.2, 4.6, 0, 8)));
    }

    private static void view(final Minecraft mc, final double dx, final double dy, final double dz, final float yaw, final float pitch)
    {
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        final LocalPlayer player = mc.player;
        final Vec3 base = anchor != null ? anchor : player.position();
        player.setPos(base.x + dx, base.y + dy, base.z + dz);
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setYHeadRot(yaw);
        player.setXRot(pitch);
        player.xRotO = pitch;
    }

    /**
     * The clerk and a landed crate cannot be summoned by command ({@code noSummon}): put in by hand, the ones of an
     * earlier capture size taken away first. The crate is landed before it joins, so nothing of the airdrops runs.
     */
    private static void fixtures(@Nullable final net.minecraft.server.level.ServerLevel level, final Vec3 at)
    {
        if (level == null)
        {
            return;
        }
        level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(at, at).inflate(16),
          e -> e instanceof ArenaVendor || e instanceof ArenaCrateEntity || e instanceof ArenaBannerEntity).forEach(Entity::discard);
        final ArenaVendor vendor = ArenaKitParts.VENDOR.get().create(level);
        if (vendor != null)
        {
            vendor.moveTo(Math.floor(at.x) + 0.5, Math.floor(at.y), Math.floor(at.z) + 8.5, 180, 0);
            vendor.setYHeadRot(180);
            vendor.yBodyRot = 180;
            level.addFreshEntity(vendor);
        }
        final ArenaCrateEntity crate = ArenaAirdropParts.CRATE.get().create(level);
        if (crate != null)
        {
            crate.setLanded(true);
            crate.moveTo(Math.floor(at.x) - 2.5, Math.floor(at.y), Math.floor(at.z) + 8.5, 160, 0);
            level.addFreshEntity(crate);
        }
        final ArenaBannerEntity banner = ArenaReinforcementParts.BANNER.get().create(level);
        if (banner != null)
        {
            banner.moveTo(Math.floor(at.x) + 6.5, Math.floor(at.y), Math.floor(at.z) + 8.5, 180, 0);
            level.addFreshEntity(banner);
        }
    }

    /** Server commands that build the scene south of the player (who looks south). */
    private static List<String> scene()
    {
        final List<String> c = new ArrayList<>();
        final Vec3 a = anchor;
        final String at = "execute positioned " + Math.floor(a.x) + " " + Math.floor(a.y) + " " + Math.floor(a.z) + " run ";
        c.add("gamemode spectator @a");
        c.add("time set 6000");
        c.add("weather clear");
        c.add(at + "fill ~-9 ~ ~1 ~9 ~6 ~10 minecraft:air");
        c.add(at + "fill ~-9 ~-1 ~1 ~9 ~-1 ~10 minecraft:smooth_stone");
        // The golden door: two pillars and a lintel, lit as when it is open
        c.add(at + "fill ~-7 ~ ~5 ~-7 ~2 ~5 interregne:arena_golden_door[ouverte=true]");
        c.add(at + "fill ~-5 ~ ~5 ~-5 ~2 ~5 interregne:arena_golden_door[ouverte=true]");
        c.add(at + "fill ~-7 ~3 ~5 ~-5 ~3 ~5 interregne:arena_golden_door[ouverte=true]");
        c.add(at + "setblock ~-3 ~ ~5 interregne:arena_launchpad[facing=north]");
        c.add(at + "setblock ~-1 ~ ~5 interregne:arena_console[facing=north,pret=true]");
        // The same console recharging: its lamps and the frame of its screen turn red (tint 0, TrapClientParts)
        c.add(at + "setblock ~0 ~ ~5 interregne:arena_console[facing=north,pret=false]");
        c.add(at + "setblock ~1 ~ ~5 interregne:arena_brazier[lit=true]");
        c.add(at + "setblock ~3 ~ ~5 interregne:arena_pedestal");
        final String[] lying = {"arena_bat", "arena_crystal_small", "arena_crystal_large", "arena_relic", "arena_flame", "arena_life_shard",
          "arena_crown", "arena_lava_bomb", "arena_banner"};
        for (int i = 0; i < lying.length; i++)
        {
            c.add(at + "summon minecraft:item ~" + (i - 4) + " ~ ~3 {Item:{id:\"interregne:" + lying[i]
              + "\",count:1},PickupDelay:32767,Age:-32768}");
        }
        return c;
    }

    /** Every object big with its name, and the two GeckoLib entities, animated. */
    private static final class Board extends Screen
    {
        private final ArenaVendor vendor;
        private final ArenaCrateEntity falling;
        private final ArenaCrateEntity landed;

        Board()
        {
            super(Component.literal("arene-objets-planche"));
            final Minecraft mc = Minecraft.getInstance();
            vendor = new ArenaVendor(ArenaKitParts.VENDOR.get(), mc.level);
            falling = new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), mc.level);
            landed = new ArenaCrateEntity(ArenaAirdropParts.CRATE.get(), mc.level);
            landed.setLanded(true);
        }

        @Override
        public void tick()
        {
            // Out of the world nothing ticks them: their animation clock is their age
            vendor.tickCount++;
            falling.tickCount++;
            landed.tickCount++;
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            super.render(graphics, mouseX, mouseY, partialTick);
            final int top = height / 2;
            final int third = width / 3;
            entity(graphics, vendor, third / 2, top - 12, top / 2.6F, 200);
            entity(graphics, falling, third + third / 2, top - 12, top / 6.5F, 215);
            entity(graphics, landed, 2 * third + third / 2, top - 12, top / 5.4F, 215);
            label(graphics, "Guichetier", third / 2, top - 8);
            label(graphics, "Coffre (chute)", third + third / 2, top - 8);
            label(graphics, "Coffre (posé)", 2 * third + third / 2, top - 8);

            // At least 72 px per column: the longest name (« cristal-petit ») fits at any GUI scale
            final int columns = Math.max(4, Math.min(7, width / 72));
            final int rows = (OBJECTS.length + columns - 1) / columns;
            final int cell = Math.min(width / columns, (height - top - 4) / rows);
            final float scale = Math.max(1F, (cell - 16) / 18F);
            for (int i = 0; i < OBJECTS.length; i++)
            {
                final int cx = (i % columns) * (width / columns) + width / columns / 2;
                final int cy = top + 4 + (i / columns) * cell;
                final PoseStack pose = graphics.pose();
                pose.pushPose();
                pose.translate(cx - 8 * scale, cy, 0);
                pose.scale(scale, scale, 1);
                graphics.renderItem(stack(OBJECTS[i][1]), 0, 0);
                pose.popPose();
                label(graphics, OBJECTS[i][0], cx, cy + Math.round(17 * scale) + 2);
            }
        }

        /** Above the models (a 3D item is drawn up to z 150 and more), so that none hides a name. */
        private void label(final GuiGraphics graphics, final String text, final int cx, final int y)
        {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            graphics.drawString(font, text, cx - font.width(text) / 2, y, 0xFFFFFFFF, true);
            graphics.pose().popPose();
        }

        private static void entity(final GuiGraphics graphics, final Entity entity, final int x, final int y, final float size, final float yaw)
        {
            final PoseStack pose = graphics.pose();
            pose.pushPose();
            pose.translate(x, y, 100);
            pose.scale(size, size, -size);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotationDegrees(-15));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            Lighting.setupForEntityInInventory();
            final EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            RenderSystem.runAsFancy(() -> dispatcher.render(entity, 0, 0, 0, 0, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false),
              pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT));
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
