package fr.kodistan.interregne.client.cite.foule;

import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.foule.FouleSim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The crowd's looks: one skin per id of {@link FouleSim#PEAUX_ADULTES} and {@link FouleSim#PEAUX_ENFANTS}, read from
 * textures/entity/foule/&lt;id&gt;.png, or else textures/entity/vendeur/&lt;id&gt;.png (the adults wear the vendors'
 * strollers' skins, as ShopRenderers picks them); and the impostors' atlas built once from those skins: for each skin, a
 * front and a back picture in a cell of 16 x 32 pixels put together from the skin's faces (base and outer layer), so a far
 * passer-by is one quad. A child's picture has the proportions of the child's model (18 pixels high) and stands at the
 * bottom of its cell, so it keeps its size when it turns from a model into an impostor.
 */
public final class FouleSkins
{
    public static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "foule_imposteurs");
    public static final int LARGEUR = 16;
    public static final int HAUTEUR = 32;
    /** Height of a child's picture: head, body and legs of 6 pixels each, as the model's young scales draw them. */
    public static final int HAUTEUR_ENFANT = 18;
    private static final List<String> PEAUX = java.util.stream.Stream.concat(FouleSim.PEAUX_ADULTES.stream(), FouleSim.PEAUX_ENFANTS.stream()).toList();

    public record Skin(ResourceLocation texture, boolean slim)
    {
    }

    private static Skin[] skins;
    private static boolean atlas;

    private FouleSkins()
    {
    }

    public static int nombre()
    {
        return PEAUX.size();
    }

    /** Index of a skin id; an unknown one counts as the first. */
    public static int index(final String peau)
    {
        return Math.max(0, PEAUX.indexOf(peau));
    }

    public static Skin skin(final int index)
    {
        if (skins == null)
        {
            skins = new Skin[PEAUX.size()];
            for (int i = 0; i < PEAUX.size(); i++)
            {
                final String id = PEAUX.get(i);
                final ResourceLocation foule = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/foule/" + id + ".png");
                final ResourceLocation vendeur = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/entity/vendeur/" + id + ".png");
                if (existe(foule))
                {
                    skins[i] = new Skin(foule, false);
                }
                else if (existe(vendeur))
                {
                    skins[i] = new Skin(vendeur, false);
                }
                else
                {
                    // Never in a shipped build (FoulePeauxTest): drawn anyway so the crowd still walks, but said loudly
                    InterregneMod.LOGGER.error("Foule : peau « {} » introuvable ({} ni {}), peau Minecraft par défaut à la place", id, foule, vendeur);
                    final PlayerSkin fallback = DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)));
                    skins[i] = new Skin(fallback.texture(), fallback.model() == PlayerSkin.Model.SLIM);
                }
            }
        }
        return skins[index];
    }

    /** Whether the skin of this index is a child's. */
    public static boolean enfant(final int index)
    {
        return index >= FouleSim.PEAUX_ADULTES.size();
    }

    private static boolean existe(final ResourceLocation texture)
    {
        return Minecraft.getInstance().getResourceManager().getResource(texture).isPresent();
    }

    /** The impostors' atlas, built on first use (render thread). */
    public static ResourceLocation atlas()
    {
        if (!atlas)
        {
            atlas = true;
            final int n = nombre();
            final NativeImage image = new NativeImage(LARGEUR * 2, HAUTEUR * n, true);
            image.fillRect(0, 0, image.getWidth(), image.getHeight(), 0);
            for (int i = 0; i < n; i++)
            {
                final NativeImage peau = lire(skin(i).texture());
                if (peau != null)
                {
                    try (peau)
                    {
                        if (enfant(i))
                        {
                            final int bas = i * HAUTEUR + HAUTEUR - HAUTEUR_ENFANT;
                            vignetteEnfant(peau, image, 0, bas, true, skin(i).slim());
                            vignetteEnfant(peau, image, LARGEUR, bas, false, skin(i).slim());
                        }
                        else
                        {
                            vignette(peau, image, 0, i * HAUTEUR, true, skin(i).slim());
                            vignette(peau, image, LARGEUR, i * HAUTEUR, false, skin(i).slim());
                        }
                    }
                }
            }
            Minecraft.getInstance().getTextureManager().register(ATLAS, new DynamicTexture(image));
        }
        return ATLAS;
    }

    /** The atlas is rebuilt on next use (resources reloaded). */
    public static void oublier()
    {
        skins = null;
        if (atlas)
        {
            Minecraft.getInstance().getTextureManager().release(ATLAS);
        }
        atlas = false;
    }

    @Nullable
    private static NativeImage lire(final ResourceLocation texture)
    {
        final Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(texture);
        if (res.isEmpty())
        {
            InterregneMod.LOGGER.error("Foule : peau introuvable {}, vignette vide dans l'atlas des imposteurs", texture);
            return null;
        }
        try (InputStream in = res.get().open())
        {
            return NativeImage.read(in);
        }
        catch (final Exception e)
        {
            InterregneMod.LOGGER.warn("Foule : peau illisible {} ({})", texture, e.toString());
            return null;
        }
    }

    /**
     * One 16 x 32 picture: head, body, arms and legs seen from the front (or the back), the outer layer over the base.
     * Seen from the front the character's right is on the picture's left. A skin of the old 64 x 32 layout has no left
     * limbs nor outer layer but the hat: the right ones stand in.
     */
    private static void vignette(final NativeImage peau, final NativeImage out, final int ox, final int oy, final boolean face, final boolean slim)
    {
        final boolean moderne = peau.getHeight() >= 64;
        final int bras = slim ? 3 : 4;
        final int[][] parts;
        if (face)
        {
            parts = new int[][] {
              // src x, src y, w, h, dest x, dest y, outer src x, outer src y (-1 none)
              {8, 8, 8, 8, 4, 0, 40, 8},
              {20, 20, 8, 12, 4, 8, 20, 36},
              {44, 20, bras, 12, 4 - bras, 8, 44, 36},
              {moderne ? 36 : 44, moderne ? 52 : 20, bras, 12, 12, 8, moderne ? 52 : -1, 52},
              {4, 20, 4, 12, 4, 20, 4, 36},
              {moderne ? 20 : 4, moderne ? 52 : 20, 4, 12, 8, 20, moderne ? 4 : -1, 52},
            };
        }
        else
        {
            // Back of a limb of width w and depth 4 whose texture starts at u: u + 8 + w
            parts = new int[][] {
              {24, 8, 8, 8, 4, 0, 56, 8},
              {32, 20, 8, 12, 4, 8, 32, 36},
              {moderne ? 40 + bras : 48 + bras, moderne ? 52 : 20, bras, 12, 4 - bras, 8, moderne ? 56 + bras : -1, 52},
              {48 + bras, 20, bras, 12, 12, 8, 48 + bras, 36},
              {moderne ? 28 : 12, moderne ? 52 : 20, 4, 12, 4, 20, moderne ? 12 : -1, 52},
              {12, 20, 4, 12, 8, 20, 12, 36},
            };
        }
        for (final int[] p : parts)
        {
            copier(peau, out, p[0], p[1], p[2], p[3], ox + p[4], oy + p[5]);
            if (p[6] >= 0 && (moderne || p[7] == 8))
            {
                copier(peau, out, p[6], p[7], p[2], p[3], ox + p[4], oy + p[5]);
            }
        }
    }

    /**
     * A child's 16 x 18 picture, as the young model draws it: head 8 x 8 shrunk to 6 x 6 (scale 0.75), body, arms and
     * legs halved (body 4 x 6, limbs 2 x 6), centred like the adult's.
     */
    private static void vignetteEnfant(final NativeImage peau, final NativeImage out, final int ox, final int oy, final boolean face, final boolean slim)
    {
        final NativeImage adulte = new NativeImage(LARGEUR, HAUTEUR, true);
        try (adulte)
        {
            adulte.fillRect(0, 0, LARGEUR, HAUTEUR, 0);
            vignette(peau, adulte, 0, 0, face, slim);
            final int bras = slim ? 3 : 4;
            // adult rect in the 16 x 32 picture (x, y, w, h) -> child rect in the 16 x 18 one
            reduire(adulte, out, 4, 0, 8, 8, ox + 5, oy, 6, 6);
            reduire(adulte, out, 4, 8, 8, 12, ox + 6, oy + 6, 4, 6);
            reduire(adulte, out, 4 - bras, 8, bras, 12, ox + 4, oy + 6, 2, 6);
            reduire(adulte, out, 12, 8, bras, 12, ox + 10, oy + 6, 2, 6);
            reduire(adulte, out, 4, 20, 4, 12, ox + 6, oy + 12, 2, 6);
            reduire(adulte, out, 8, 20, 4, 12, ox + 8, oy + 12, 2, 6);
        }
    }

    /** Copies a rectangle into a smaller one, each pixel out taken from the middle of the pixels it stands for. */
    private static void reduire(final NativeImage src, final NativeImage out, final int sx, final int sy, final int sw, final int sh,
      final int dx, final int dy, final int dw, final int dh)
    {
        for (int y = 0; y < dh; y++)
        {
            for (int x = 0; x < dw; x++)
            {
                final int c = src.getPixelRGBA(sx + (int) ((x + 0.5) * sw / dw), sy + (int) ((y + 0.5) * sh / dh));
                if ((c >>> 24) >= 128)
                {
                    out.setPixelRGBA(dx + x, dy + y, c);
                }
            }
        }
    }

    private static void copier(final NativeImage peau, final NativeImage out, final int sx, final int sy, final int w, final int h, final int dx, final int dy)
    {
        for (int y = 0; y < h; y++)
        {
            for (int x = 0; x < w; x++)
            {
                if (sx + x >= peau.getWidth() || sy + y >= peau.getHeight())
                {
                    continue;
                }
                final int c = peau.getPixelRGBA(sx + x, sy + y);
                if ((c >>> 24) >= 128)
                {
                    out.setPixelRGBA(dx + x, dy + y, c | 0xFF000000);
                }
            }
        }
    }
}
