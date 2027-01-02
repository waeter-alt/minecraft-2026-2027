package fr.kodistan.interregne.client.arena.accueil;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The five shots, each a function of its own time: where the camera is, how the characters stand, what the arena shows.
 * Nothing here is known by the server. What the film changes on this client (the objectives put out, a pedestal, night
 * vision) is given back by {@link #rendre}.
 */
final class Plans
{
    static final int SURVOL = 0;
    static final int DUEL = 1;
    static final int OBJECTIF = 2;
    static final int SOCLE = 3;
    static final int DEPART = 4;

    /** The plunge into one's own eyes, in seconds, and the moment (0 to 1) the view changes over. */
    static final double PLONGEE = 1.5;
    static final double BASCULE = 0.45;

    static final double DUEL_BOUCLE = 4.2;
    static final double OBJECTIF_BOUCLE = 7;
    static final double SOCLE_BOUCLE = 5;
    private static final double[] COUPS = {0.35, 1.05, 1.75};
    static final double KO = 2.45;
    static final double CAPTURE_DEBUT = 1.6;
    static final double CAPTURE_FIN = 5.6;
    static final double RAMASSAGE = 1.6;

    /** Hearts before the pedestal, and what a red heart gives back ({@code ArenaPedestalEffects.HEART_HEAL}, 6 points). */
    static final int COEURS_AVANT = 4;
    static final int COEURS_RENDUS = 3;

    private static final double PAS = 0.25;
    private static final double MARCHE = 5.25;
    private static final double YEUX = 1.62;
    /** How far off the middle of the picture the clerk may stay when the player gets their eyes back, in degrees. */
    private static final float GUICHET_ECART = 36;
    private static final float DETOUR_MAX = 26;

    final String arene;
    final String cote;
    final ArenaLayout.SafeZone salle;
    final ArenaDefinition.Placement guichet;
    final ArenaLayout.Objective objectif;
    private final ArenaDefinition.Placement apparition;
    private final Cadrages cadrages;
    private final Figurant heros;
    private final Figurant rival;
    private final ItemStack porte;

    /** Where the stars leave from in the shot under way. */
    @Nullable
    Vec3 etoiles;
    @Nullable
    private Vec3 objet;
    /** The ground under the circle, by {@link Decor#cercle}'s bands and sectors, while its shot runs. */
    @Nullable
    private float[] solsCercle;
    /** 0 to 1: the circle being taken; below 0, no circle in this shot. */
    private double prise = -1;
    /** 1 the pedestal's heart is there, 0 picked up; below 0, no pedestal in this shot. */
    private double coeur = -1;
    @Nullable
    private ArenaGimmickPayload vrai;
    @Nullable
    private ArenaGimmickPayload faux;
    @Nullable
    private CompoundTag socleVrai;
    private long socleLu;
    private boolean nuit;
    @Nullable
    private double[] sols;
    private int solsPlan = -1;
    @Nullable
    private Vec3 pieds;

    private Plans(final ArenaDefinition arene, final ArenaLayout layout, final String cote, final Cadrages cadrages, final LocalPlayer joueur)
    {
        this.arene = arene.id();
        this.cote = cote;
        this.cadrages = cadrages;
        salle = layout.safeZones().stream().filter(zone -> zone.side().equals(cote)).findFirst().orElseThrow();
        guichet = arene.counters().stream().filter(placement -> placement.side().equals(cote)).findFirst().orElseThrow();
        apparition = arene.spawns().stream().filter(placement -> placement.side().equals(cote)).findFirst().orElseThrow();
        objectif = layout.objectives().getFirst();
        final ClientLevel level = (ClientLevel) joueur.level();
        heros = new Figurant(level, joueur.getSkin());
        rival = new Figurant(level, adversaire(joueur.getSkin()));
        porte = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID,
          objectif.id().equals("flamme") ? "arena_flame" : "arena_relic")));
    }

    /** Null when this arena has no framing or its file lacks what the shots need: no welcome then, the player keeps playing. */
    @Nullable
    static Plans lire(final String arene, final String cote, final LocalPlayer joueur)
    {
        final Cadrages cadrages = Cadrages.de(arene);
        if (cadrages == null)
        {
            return null;
        }
        try (InputStream in = Plans.class.getResourceAsStream("/data/" + InterregneMod.MODID + "/arene/" + arene + ".json"))
        {
            final JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            final ArenaDefinition definition = ArenaDefinition.parse(arene, json);
            return new Plans(definition, ArenaLayout.parse(arene, json), cote, cadrages, joueur);
        }
        catch (final IOException | RuntimeException e)
        {
            InterregneMod.LOGGER.error("Accueil de l'arène {} : fichier illisible, pas d'accueil", arene, e);
            return null;
        }
    }

    /** One of the game's default skins, never the hero's own. */
    private static PlayerSkin adversaire(final PlayerSkin heros)
    {
        final String nom = heros.texture().getPath().endsWith("/kai.png") ? "efe" : "kai";
        return new PlayerSkin(ResourceLocation.withDefaultNamespace("textures/entity/player/wide/" + nom + ".png"), null, null, null,
          PlayerSkin.Model.WIDE, false);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The terrain

    /** Whether the client has the ground this shot shows. */
    boolean charge(final int plan)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null || plan == DEPART)
        {
            return level != null;
        }
        final Vec3 sujet = sujet(plan);
        final Vec3 oeil = plan == SURVOL ? Cadrages.oeil(cadrages.survol(), cote, 0) : sujet;
        final int marge = plan == SURVOL ? 24 : 16;
        for (int dx = -marge; dx <= marge; dx += 8)
        {
            for (int dz = -marge; dz <= marge; dz += 8)
            {
                if (absent(level, sujet.x + dx, sujet.z + dz))
                {
                    return false;
                }
            }
        }
        // Sodium draws nothing at all from a chunk the client does not have
        return !absent(level, oeil.x, oeil.z) && !absent(level, oeil.x + 16, oeil.z) && !absent(level, oeil.x - 16, oeil.z)
                 && !absent(level, oeil.x, oeil.z + 16) && !absent(level, oeil.x, oeil.z - 16);
    }

    private static boolean absent(final ClientLevel level, final double x, final double z)
    {
        return level.getChunkSource().getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4, ChunkStatus.FULL, false) == null;
    }

    private Vec3 sujet(final int plan)
    {
        return switch (plan)
        {
            case DUEL -> cadrages.duel().milieu();
            case OBJECTIF -> Vec3.atBottomCenterOf(place());
            case SOCLE -> Vec3.atBottomCenterOf(socle());
            default -> new Vec3(0, cadrages.survol().vise(), 0);
        };
    }

    private BlockPos place()
    {
        return objectif.positions().get(cadrages.objectif().place());
    }

    private BlockPos socle()
    {
        return new BlockPos(cadrages.socle().x(), cadrages.socle().y(), cadrages.socle().z());
    }

    /** The height one stands at there, near {@code y}. */
    private static double sol(final ClientLevel level, final double x, final double z, final double y)
    {
        final int base = (int) Math.floor(y + 0.01);
        for (final int ecart : new int[] {0, 1, -1, -2})
        {
            final BlockPos pos = BlockPos.containing(x, base + ecart, z);
            final double ici = haut(level, pos);
            if (ici > 0 && ici < 1 && haut(level, pos.above()) == 0)
            {
                return pos.getY() + ici;
            }
            final double dessous = haut(level, pos.below());
            if (ici == 0 && dessous > 0)
            {
                return pos.getY() - 1 + dessous;
            }
        }
        return y;
    }

    private static double haut(final ClientLevel level, final BlockPos pos)
    {
        final VoxelShape forme = level.getBlockState(pos).getCollisionShape(level, pos);
        return forme.isEmpty() ? 0 : forme.max(Direction.Axis.Y);
    }

    /** A point of a walk, {@code reste} blocks before its end, on the ground. */
    private Vec3 marche(final int plan, final Vec3 fin, final double angle, final double reste)
    {
        if (sols == null || solsPlan != plan)
        {
            final ClientLevel level = Minecraft.getInstance().level;
            sols = new double[(int) (MARCHE / PAS) + 2];
            solsPlan = plan;
            double y = fin.y;
            for (int i = 0; i < sols.length; i++)
            {
                y = sol(level, fin.x + Math.cos(angle) * i * PAS, fin.z + Math.sin(angle) * i * PAS, y);
                sols[i] = y;
            }
        }
        final double rang = Math.min(sols.length - 1.001, reste / PAS);
        final int i = (int) rang;
        return new Vec3(fin.x + Math.cos(angle) * reste, sols[i] + (sols[i + 1] - sols[i]) * (rang - i), fin.z + Math.sin(angle) * reste);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The shots

    /**
     * @param t       seconds since the shot began
     * @param plongee seconds since « Choisir mon kit », below 0 before
     */
    CameraArene.Vue image(final int plan, final double t, final double plongee)
    {
        heros.visible = false;
        rival.visible = false;
        etoiles = null;
        objet = null;
        prise = -1;
        coeur = -1;
        final boolean ici = plan == DEPART || charge(plan);
        montrer();
        if (plan != SOCLE)
        {
            rendreSocle();
        }
        if (!ici)
        {
            // The place is out of reach (a very short view distance): the same words over one's own room
            return depart(t, -1);
        }
        return switch (plan)
        {
            case SURVOL -> new CameraArene.Vue(Cadrages.oeil(cadrages.survol(), cote, t), sujet(SURVOL), 60);
            case DUEL -> duel(t);
            case OBJECTIF -> capture(t);
            case SOCLE -> ramassage(t);
            default -> depart(t, plongee);
        };
    }

    private CameraArene.Vue duel(final double t)
    {
        final double u = t % DUEL_BOUCLE;
        final Vec3 milieu = cadrages.duel().milieu();
        final double angle = cadrages.duel().angle();
        final Vec3 droite = new Vec3(Math.sin(angle), 0, -Math.cos(angle));
        final boolean ko = u > KO;
        final Vec3 a = milieu.subtract(droite.scale(1.2));
        final Vec3 b = milieu.add(droite.scale(1.2 + (ko ? 0.7 * Cadrages.doux(0, 0.5, u - KO) : 0)));
        // Blow, answer, blow, and the last one
        heros.poser(t, a, b, 0, 0, coup(u, COUPS[0], COUPS[2], KO), touche(u, COUPS[1]), -1);
        if (!ko || u - KO < 1.4)
        {
            rival.poser(t, b, a, 0, 0, coup(u, COUPS[1]), touche(u, COUPS[0]) || touche(u, COUPS[2]), ko ? u - KO : -1);
        }
        etoiles = b.add(0, 1.3, 0);
        final double o = angle + 0.3 * Math.sin(t * 0.25);
        return new CameraArene.Vue(milieu.add(Math.cos(o) * 5.4, 2, Math.sin(o) * 5.4), milieu.add(0, 0.75, 0), 54.4);
    }

    private static float coup(final double u, final double... instants)
    {
        for (final double instant : instants)
        {
            final double k = (u - instant + 0.1) / 0.3;
            if (k > 0 && k < 1)
            {
                return (float) k;
            }
        }
        return 0;
    }

    private static boolean touche(final double u, final double instant)
    {
        return u > instant && u < instant + 0.3;
    }

    private CameraArene.Vue capture(final double t)
    {
        final double u = t % OBJECTIF_BOUCLE;
        final Cadrages.Objectif cadre = cadrages.objectif();
        final Vec3 milieu = sujet(OBJECTIF);
        final double k = Cadrages.doux(0, 1.5, u);
        final double reste = cadre.pas() * (1 - k);
        final Vec3 pos = marche(OBJECTIF, cadre.arrivee(milieu), cadre.marche(), reste);
        final Vec3 devant = pos.subtract(Math.cos(cadre.marche()), 0, Math.sin(cadre.marche()));
        heros.poser(t, pos, devant, cadre.pas() - reste, k < 1 ? 1 : 0, 0, false, -1);
        if (objectif.type().equals(ArenaObjectives.CARRIER))
        {
            objet = u < CAPTURE_DEBUT ? milieu.add(0, 0.5, 0) : pos.add(0, 2.15, 0);
        }
        etoiles = milieu.add(0, 2, 0);
        if (cadre.rayon() > 0)
        {
            prise = Cadrages.doux(0.6, 0.9, u);
            if (solsCercle == null)
            {
                solsCercle = solsCercle(milieu, cadre.rayon());
            }
        }
        return new CameraArene.Vue(cadre.oeil(milieu, t), cadre.cible(milieu), cadre.fov());
    }

    private static float[] solsCercle(final Vec3 milieu, final double rayon)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        final float[] sols = new float[Decor.BANDES * Decor.SECTEURS];
        for (int i = 0; i < sols.length; i++)
        {
            final double r = Decor.rayon(i / Decor.SECTEURS, rayon);
            final double a = Math.PI * 2 * (i % Decor.SECTEURS + 0.5) / Decor.SECTEURS;
            sols[i] = (float) (sol(level, milieu.x + Math.cos(a) * r, milieu.z + Math.sin(a) * r, milieu.y) - milieu.y);
        }
        return sols;
    }

    /** The capture's progress in the third shot, 0 to 1. */
    static float avancee(final double u)
    {
        return (float) Math.max(0, Math.min(1, (u - CAPTURE_DEBUT) / (CAPTURE_FIN - CAPTURE_DEBUT)));
    }

    private CameraArene.Vue ramassage(final double t)
    {
        final double u = t % SOCLE_BOUCLE;
        final Cadrages.Socle cadre = cadrages.socle();
        final Vec3 milieu = sujet(SOCLE);
        final double k = Cadrages.doux(0, 1.7, u);
        final double reste = 4 * (1 - k);
        final Vec3 pos = marche(SOCLE, milieu, cadre.marche(), reste);
        heros.poser(t, pos, pos.subtract(Math.cos(cadre.marche()), 0, Math.sin(cadre.marche())), 4 - reste, k < 1 ? 1 : 0, 0, false, -1);
        montrerSocle();
        coeur = 1 - Cadrages.doux(RAMASSAGE, RAMASSAGE + 0.2, u);
        final double o = cadre.angle() + 0.05 * Math.sin(t * 0.3);
        return new CameraArene.Vue(milieu.add(Math.cos(o) * 5.8, 2.6, Math.sin(o) * 5.8), milieu.add(0, 0.9, 0), 57.3);
    }

    /** The red hearts rising from the player as the pedestal heals them. */
    void soin()
    {
        final ClientLevel level = Minecraft.getInstance().level;
        final Vec3 at = sujet(SOCLE);
        for (int i = 0; i < 9; i++)
        {
            level.addParticle(ParticleTypes.HEART, at.x + (level.random.nextDouble() - 0.5) * 1.3, at.y + 0.9 + level.random.nextDouble() * 1.3,
              at.z + (level.random.nextDouble() - 0.5) * 1.3, 0, 0.1, 0);
        }
    }

    private CameraArene.Vue depart(final double t, final double plongee)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (pieds == null)
        {
            final Vec3 joueur = minecraft.player.position();
            pieds = salle.contains(joueur) ? joueur : Vec3.atBottomCenterOf(apparition.pos());
        }
        final Vec3 sortie = Vec3.directionFromRotation(0, apparition.angle());
        final double k = plongee < 0 ? 0 : Math.min(1, plongee / PLONGEE);
        final Vec3 yeux = pieds.add(0, YEUX, 0);
        if (k >= BASCULE)
        {
            final double fov = minecraft.options.fov().get();
            final Vec3 regard = Vec3.directionFromRotation(0, apparition.angle() + detour() * (float) Cadrages.doux(BASCULE, 1, k));
            return new CameraArene.Vue(yeux, yeux.add(regard), fov + 12 * (1 - Cadrages.doux(BASCULE, 1, k)));
        }
        heros.poser(t, pieds, pieds.add(sortie), 0, 0, 0, false, -1);
        final double q = k / BASCULE;
        final double z = q * q;
        final double o = (0.42 * Math.sin(t * 0.22) + 0.2) * (1 - z);
        final Vec3 vers = new Vec3(sortie.x * Math.cos(o) - sortie.z * Math.sin(o), 0, sortie.x * Math.sin(o) + sortie.z * Math.cos(o));
        final double rayon = 3.1 + (0.62 - 3.1) * z;
        final Vec3 voulu = pieds.add(vers.scale(rayon)).add(0, 1.8 + (YEUX - 1.8) * z, 0);
        final HitResult mur = minecraft.level.clip(new ClipContext(yeux, voulu, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
        final Vec3 oeil = mur.getType() == HitResult.Type.MISS ? voulu : mur.getLocation().add(yeux.subtract(voulu).normalize().scale(0.25));
        return new CameraArene.Vue(oeil, pieds.add(0, 1.12 + (YEUX - 1.12) * z, 0), 54.4);
    }

    /** The way the player faces when they are given their eyes back. */
    float sortie()
    {
        return apparition.angle() + detour();
    }

    /** From the way out, a little towards the clerk: both whole in the picture. */
    private float detour()
    {
        final Vec3 de = pieds != null ? pieds : Vec3.atBottomCenterOf(apparition.pos());
        final Vec3 vers = Vec3.atBottomCenterOf(guichet.pos()).subtract(de);
        final float ecart = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(vers.z, vers.x)) - 90 - apparition.angle());
        return Math.signum(ecart) * Mth.clamp(Math.abs(ecart) - GUICHET_ECART, 0, DETOUR_MAX);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // What the client shows meanwhile

    /** The arena's own state kept aside: during the film no circle but {@link Decor}'s, no event's darkness or storm. */
    private void montrer()
    {
        final ArenaGimmickPayload actuel = GimmickHudLayer.state();
        if (actuel != null && actuel != faux)
        {
            vrai = actuel;
        }
        faux = new ArenaGimmickPayload.Builder(arene).build();
        GimmickHudLayer.onState(faux);
    }

    /** The pedestal without its own small heart nor its thin beam: {@link Decor} draws big ones. */
    private void montrerSocle()
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (!(level.getBlockEntity(socle()) instanceof ArenaPedestalBlockEntity borne))
        {
            return;
        }
        final boolean amoi = socleVrai != null && borne.display().isEmpty() && borne.total() == MARQUE;
        if (!amoi)
        {
            // First time, or the server has just said something new about it
            socleVrai = borne.getUpdateTag(level.registryAccess());
            socleLu = level.getGameTime();
        }
        borne.show("", ROUGE, MARQUE - 1, MARQUE);
    }

    /** A length no real pedestal has: it tells the film's display from the server's. */
    private static final int MARQUE = 987_654;
    private static final int ROUGE = 0xFF4545;

    private void rendreSocle()
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (socleVrai == null || level == null)
        {
            return;
        }
        if (level.getBlockEntity(socle()) instanceof ArenaPedestalBlockEntity borne && borne.total() == MARQUE)
        {
            final int reste = socleVrai.getInt("remaining");
            if (reste > 0)
            {
                socleVrai.putInt("remaining", (int) Math.max(1, reste - (level.getGameTime() - socleLu)));
            }
            borne.handleUpdateTag(socleVrai, level.registryAccess());
        }
        socleVrai = null;
    }

    /** The Ténèbres would show nothing: seen as with night vision, on this client alone. */
    void eclairer()
    {
        final LocalPlayer joueur = Minecraft.getInstance().player;
        if (arene.equals("tenebres") && joueur != null && !joueur.hasEffect(MobEffects.NIGHT_VISION))
        {
            joueur.forceAddEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false), null);
            nuit = true;
        }
    }

    /** Everything back as the server has it. */
    void rendre()
    {
        heros.visible = false;
        rival.visible = false;
        objet = null;
        prise = -1;
        coeur = -1;
        rendreSocle();
        if (faux != null && GimmickHudLayer.state() == faux)
        {
            GimmickHudLayer.onState(vrai != null ? vrai : ArenaGimmickPayload.empty(arene));
        }
        faux = null;
        final LocalPlayer joueur = Minecraft.getInstance().player;
        if (nuit && joueur != null)
        {
            joueur.removeEffectNoUpdate(MobEffects.NIGHT_VISION);
        }
        nuit = false;
    }

    void dessiner(final PoseStack pose, final MultiBufferSource buffers, final Vec3 camera, final double t)
    {
        for (final Figurant figurant : List.of(heros, rival))
        {
            if (figurant.visible)
            {
                figurant.dessiner(pose, buffers, camera);
            }
        }
        if (objet != null)
        {
            // As ObjectiveClientParts draws it: big, turning, lit
            pose.pushPose();
            pose.translate(objet.x - camera.x, objet.y - camera.y + 0.12 * Math.sin(t * 2.5), objet.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees((float) (t * 80 % 360)));
            pose.scale(1.8F, 1.8F, 1.8F);
            final Minecraft minecraft = Minecraft.getInstance();
            minecraft.getItemRenderer().renderStatic(porte, ItemDisplayContext.GROUND, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers,
              minecraft.level, 0);
            pose.popPose();
        }
        if (coeur > 0)
        {
            Decor.coeur(pose, buffers, sujet(SOCLE), camera, t, coeur);
        }
    }

    /** What is seen through, over everything else. */
    void eclairs(final PoseStack pose, final MultiBufferSource buffers, final Vec3 camera)
    {
        if (prise < 0 && coeur <= 0)
        {
            return;
        }
        final VertexConsumer out = buffers.getBuffer(Decor.type());
        if (prise >= 0 && solsCercle != null)
        {
            Decor.cercle(pose.last(), out, sujet(OBJECTIF).subtract(camera), cadrages.objectif().rayon(), solsCercle, prise);
        }
        if (coeur > 0)
        {
            Decor.colonneRouge(pose.last(), out, sujet(SOCLE).subtract(camera), coeur);
        }
    }
}
