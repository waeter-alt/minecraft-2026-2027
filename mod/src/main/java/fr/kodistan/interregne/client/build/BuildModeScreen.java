package fr.kodistan.interregne.client.build;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.client.BuildToolMode;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The build mode's screen: the world seen from above is the background, the mouse points where the building goes, the
 * movement keys slide the camera without leaving the mode. Left click places, R turns, F flips, C reopens the catalogue.
 * The game is not paused.
 */
public final class BuildModeScreen extends Screen
{
    private static final int PAD = 8;
    /** Pixels of right-button travel under which a press does nothing instead of turning the view. */
    private static final double DRAG_SLOP = 4;
    /** Two orders closer than this are one click too many: the server answers only by chat. */
    private static final long PLACE_COOLDOWN_MS = 700;
    private static final long STATUS_MS = 2500;

    private record Button(int x, int y, int width, int height, Runnable action)
    {
    }

    private final List<Button> buttons = new ArrayList<>();
    private final List<int[]> panels = new ArrayList<>();
    private long lastFrame;
    private long lastPlaced;
    @Nullable
    private String status;
    private long statusAt;
    private boolean dragging;
    private double dragTravel;

    public BuildModeScreen()
    {
        super(Component.literal("Construire"));
    }

    @Override
    protected void init()
    {
        BuildMode.ensureStarted();
        lastFrame = Util.getMillis();
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // The world is the background
    }

    @Override
    public void onClose()
    {
        BuildMode.end();
        super.onClose();
    }

    // --- Frame ---

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        final long now = Util.getMillis();
        final double seconds = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        steer(seconds);

        buttons.clear();
        panels.clear();
        renderTop(graphics);
        renderBar(graphics, mouseX, mouseY);

        if (!overUi(mouseX, mouseY) && !dragging)
        {
            final BlockHitResult hit = AerialCamera.pick(mouseX / (double) width, mouseY / (double) height);
            if (hit != null)
            {
                BuildMode.aim(hit);
            }
        }
    }

    /**
     * Moves the camera with the player's own movement keys (so ZQSD on an AZERTY keyboard), faster with sprint.
     */
    private void steer(final double seconds)
    {
        final double forward = (held(minecraft.options.keyUp) ? 1 : 0) - (held(minecraft.options.keyDown) ? 1 : 0);
        final double right = (held(minecraft.options.keyRight) ? 1 : 0) - (held(minecraft.options.keyLeft) ? 1 : 0);
        final double speed = AerialCamera.distance() * (held(minecraft.options.keySprint) ? 1.8 : 0.9) * seconds;
        AerialCamera.move(forward * speed, right * speed, seconds);
    }

    private boolean held(final KeyMapping key)
    {
        final InputConstants.Key bound = key.getKey();
        return bound.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), bound.getValue());
    }

    /**
     * What to do, at the top: the keys, then the last word of the server if it refused, or the order just sent.
     */
    private void renderTop(final GuiGraphics graphics)
    {
        final List<FormattedCharSequence> lines = new ArrayList<>(font.split(Component.literal(
          "Clic gauche : poser · R : tourner · F : retourner · ZQSD : déplacer · clic droit glissé : orbiter · molette : zoom · C : autre bâtiment · Échap : quitter"),
          Math.min(width - 2 * PAD - 16, 520)));
        int y = PAD;
        y = plate(graphics, lines, y, Palette.PAPER_LIGHT, Palette.INK);
        final Component refusal = BuildMode.recentMessage();
        if (refusal != null)
        {
            y = plate(graphics, font.split(refusal, Math.min(width - 2 * PAD - 16, 520)), y + 4, Palette.RED_SOFT, Palette.RED);
        }
        else if (status != null && Util.getMillis() - statusAt < STATUS_MS)
        {
            plate(graphics, font.split(Component.literal(status), Math.min(width - 2 * PAD - 16, 520)), y + 4, Palette.GREEN_SOFT, Palette.GREEN);
        }
    }

    /**
     * A centred plate of text lines at {@code y}; returns the y under it.
     */
    private int plate(final GuiGraphics graphics, final List<FormattedCharSequence> lines, final int y, final int fill, final int ink)
    {
        int textW = 0;
        for (final FormattedCharSequence line : lines)
        {
            textW = Math.max(textW, font.width(line));
        }
        final int w = textW + 16;
        final int x = (width - w) / 2;
        final int h = 8 + lines.size() * 10;
        Ui.plate(graphics, x, y, x + w, y + h, fill, Palette.EDGE, fill);
        for (int i = 0; i < lines.size(); i++)
        {
            graphics.drawString(font, lines.get(i), x + 8, y + 5 + i * 10, ink, false);
        }
        panels.add(new int[] {x, y, w, h});
        return y + h;
    }

    /**
     * The bar at the bottom: what is being placed, turn and flip, the catalogue, the build-now choice, leave.
     */
    private void renderBar(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int h = Ui.BUTTON_H + 4;
        final int y = height - PAD - h;
        final String building = Ui.fit(font, BuildMode.name(), Math.max(60, width / 5));
        final boolean ready = BuildMode.hasBuilding();
        int x = PAD;

        // The name of what is being placed
        final int nameW = font.width(building) + 16;
        Ui.plate(graphics, x, y, x + nameW, y + h, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
        graphics.drawString(font, building, x + 8, y + (h - 8) / 2, Palette.INK, false);
        panels.add(new int[] {x, y, nameW, h});
        x += nameW + 4;

        x = button(graphics, mouseX, mouseY, x, y, h, "Tourner", Ui.ButtonStyle.SECONDARY, ready, () -> BuildMode.rotate(Rotation.CLOCKWISE_90));
        x = button(graphics, mouseX, mouseY, x, y, h, "Retourner", Ui.ButtonStyle.SECONDARY, ready, BuildMode::mirror);
        button(graphics, mouseX, mouseY, x, y, h, "Catalogue", Ui.ButtonStyle.SECONDARY, true, this::openCatalogue);

        // Right side, from the edge inward
        int right = width - PAD;
        final String leave = "Quitter";
        right -= buttonWidth(leave) + 4;
        button(graphics, mouseX, mouseY, right + 4, y, h, leave, Ui.ButtonStyle.DANGER, true, this::onClose);
        final String mode = BuildToolMode.buildNow() ? "Construire maintenant" : "Poser le plan seul";
        right -= buttonWidth(mode) + 4;
        button(graphics, mouseX, mouseY, right + 4, y, h, mode, Ui.ButtonStyle.PRIMARY, true, BuildToolMode::toggle);
    }

    private int buttonWidth(final String label)
    {
        return font.width(label) + 20;
    }

    /**
     * Draws a button at the bar's left or right end; returns the x for the next one on the left side.
     */
    private int button(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int h, final String label,
      final Ui.ButtonStyle style, final boolean enabled, final Runnable action)
    {
        final int w = buttonWidth(label);
        Ui.button(graphics, font, x, y, w, h, label, style, enabled, enabled && Ui.inside(mouseX, mouseY, x, y, w, h));
        buttons.add(new Button(x, y, w, h, enabled ? action : () -> {}));
        panels.add(new int[] {x, y, w, h});
        return x + w + 4;
    }

    private boolean overUi(final double mouseX, final double mouseY)
    {
        for (final int[] panel : panels)
        {
            if (Ui.inside(mouseX, mouseY, panel[0], panel[1], panel[2], panel[3]))
            {
                return true;
            }
        }
        return false;
    }

    private void openCatalogue()
    {
        CatalogueScreen.open(minecraft.player.blockPosition(), this);
    }

    private void place()
    {
        final long now = Util.getMillis();
        if (now - lastPlaced < PLACE_COOLDOWN_MS)
        {
            return;
        }
        if (BuildMode.send())
        {
            lastPlaced = now;
            status = BuildToolMode.buildNow() ? "Ordre de construction envoyé" : "Ordre de pose du plan envoyé";
            statusAt = now;
        }
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0)
        {
            for (final Button b : buttons)
            {
                if (Ui.inside(mouseX, mouseY, b.x, b.y, b.width, b.height))
                {
                    b.action.run();
                    return true;
                }
            }
            if (!overUi(mouseX, mouseY))
            {
                place();
            }
            return true;
        }
        if (button == 1 || button == 2)
        {
            dragging = true;
            dragTravel = 0;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY)
    {
        if (button == 1 || button == 2)
        {
            dragTravel += Math.abs(dragX) + Math.abs(dragY);
            if (button == 2 || dragTravel > DRAG_SLOP)
            {
                AerialCamera.rotate(dragX * 0.5, dragY * 0.4);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        if (button == 1 || button == 2)
        {
            dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        AerialCamera.zoom(Math.pow(0.88, scrollY));
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        // Letters are the same physical keys on QWERTY and AZERTY here (R, F, C)
        if (keyCode == GLFW.GLFW_KEY_R)
        {
            BuildMode.rotate(hasShiftDown() ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_F)
        {
            BuildMode.mirror();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_C)
        {
            openCatalogue();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
