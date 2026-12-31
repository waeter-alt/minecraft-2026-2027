package fr.kodistan.interregne.client.arena.reapparition;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.network.ArenaDeathPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One death in the arena, from « Éliminé » to the respawn: its clock, the room chosen, and the camera's view at this
 * moment. It outlives the screen: the pause menu opened over it by Escape gives it back where it was.
 */
public final class FilmReapparition implements CameraArene.Film
{
    /** Past the countdown the screen stays black this long, then shows the room again: the server is late. */
    private static final double NOIR = 1.2;
    private static final double RELEVE = 0.4;
    private static final double BIAIS_MAX = 1.45;
    /** A killer further than this is out of the picture anyway. */
    private static final double TUEUR_PROCHE = 7;

    private final ArenaDeathPayload mort;
    private final double duree;
    @Nullable
    private final PlanArene plan;
    @Nullable
    private final ClientLevel monde;
    private final Vec3 depart;
    private final Vec3 arrivee;
    /** Which way the head of the body lies. */
    private final Vec3 tete;
    private final List<Corps> corps = new ArrayList<>();

    private double temps;
    private boolean fige;
    private int choisie;
    @Nullable
    private Trajet.Position de;
    private double tourA = -9;
    private int tour;
    /** How far the camera turns round the flags to stay over loaded chunks; settled before it takes off. */
    private double biais;

    public FilmReapparition(final ArenaDeathPayload mort)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        this.mort = mort;
        this.duree = Math.max(Trajet.MORTE + Trajet.VOL + Trajet.PLONGEE, mort.ticks() / 20.0);
        this.monde = minecraft.level;
        final PlanArene lu = PlanArene.courant();
        // The choice sent to the server is an index in its list: a plan that counts otherwise would send elsewhere
        this.plan = lu != null && lu.salles().size() == mort.spawns().size() ? lu : null;
        this.choisie = Mth.clamp(mort.chosen(), 0, Math.max(0, mort.spawns().size() - 1));

        final LocalPlayer joueur = minecraft.player;
        if (monde == null || joueur == null)
        {
            this.arrivee = mort.death().add(0, 9, 8.5);
            this.depart = mort.death().add(0, 3, 3);
            this.tete = Vec3.ZERO;
            return;
        }
        this.arrivee = LieuDeMort.oeil(monde, joueur, mort.death(), tueur(), Math.toRadians(joueur.getYRot()), plan == null ? 0.95 : plan.cadrage().fov());
        // Along its own line of sight, which is free
        this.depart = mort.death().add(0, 0.5, 0).lerp(arrivee, 0.42);
        this.tete = Corps.couche(monde, mort.death(), arrivee);
        corps.add(Corps.tombe(monde, joueur.getSkin(), mort.death(), tete));
    }

    @Nullable
    private Vec3 tueur()
    {
        for (final Player autre : monde.players())
        {
            if (!mort.killer().isEmpty() && autre.getGameProfile().getName().equals(mort.killer()) && autre.position().closerThan(mort.death(), TUEUR_PROCHE))
            {
                return autre.position();
            }
        }
        return null;
    }

    /** UiShot: a stand-in for the killer, who is a real player in a match. */
    public void figurerTueur()
    {
        if (monde != null)
        {
            final PlayerSkin peau = new PlayerSkin(ResourceLocation.withDefaultNamespace("textures/entity/player/wide/kai.png"), null, null, null,
              PlayerSkin.Model.WIDE, false);
            corps.add(Corps.debout(monde, peau, mort.death(), tete, new ItemStack(Items.DIAMOND_SWORD)));
        }
    }

    public void dessiner(final PoseStack pose, final MultiBufferSource buffers, final Vec3 camera)
    {
        for (final Corps un : corps)
        {
            un.dessiner(pose, buffers, camera, temps);
        }
    }

    /** A body that cannot be drawn is given up, not the film. */
    public void sansCorps()
    {
        corps.clear();
    }

    /** Runs the clock; not called while the game is paused. */
    public void avancer(final double secondes)
    {
        if (!fige)
        {
            temps += secondes;
        }
    }

    /** UiShot: held at this moment, on this room. */
    public void figer(final double secondes, final int salle)
    {
        fige = true;
        temps = secondes;
        choisie = salle;
        de = null;
    }

    /** UiShot: as if the player had just turned from this room, {@code depuis} seconds ago. */
    public void figerTour(final int salleQuittee, final double depuis)
    {
        final int vers = choisie;
        choisie = salleQuittee;
        de = position();
        choisie = vers;
        tour = 1;
        tourA = temps - depuis;
    }

    @Override
    public CameraArene.Vue image()
    {
        if (plan == null)
        {
            return null;
        }
        final double k = Trajet.lisse(0, Trajet.MORTE, temps);
        final CameraArene.Vue lieu = new CameraArene.Vue(depart.lerp(arrivee, k), mort.death().add(0, 0.3, 0), plan.cadrage().fov());
        // The server is late: back over the room rather than a black screen without end
        final double t = enRetard() ? duree - Trajet.PLONGEE : temps;
        if (fige || temps < Trajet.MORTE)
        {
            biais = biais();
        }
        final Trajet.Position position = position();
        final CameraArene.Vue vue = Trajet.vue(plan, t, duree, lieu, position, biais);
        final Vec3 mat = plan.centre().add(Math.cos(position.angle()) * position.distance(), vue.oeil().y, Math.sin(position.angle()) * position.distance());
        return new CameraArene.Vue(charge(vue.oeil(), mat), vue.cible(), vue.fov());
    }

    /**
     * At a small render distance the chunks stop just behind the rooms: the camera then looks at them from the side, the
     * least it takes for the four of them.
     */
    private double biais()
    {
        if (monde == null || plan.cadrage().dedans())
        {
            return 0;
        }
        double pire = 0;
        for (int i = 0; i < plan.salles().size(); i++)
        {
            final Trajet.Position salle = Trajet.Position.de(plan.salles().get(i), toit(i));
            while (pire < BIAIS_MAX && !entoure(Trajet.orbite(plan, salle, pire).oeil()))
            {
                pire += 0.04;
            }
        }
        return pire;
    }

    /** Sodium draws nothing at all from a chunk the client does not have: closer to the room until there is one. */
    private Vec3 charge(final Vec3 oeil, final Vec3 mat)
    {
        if (monde == null)
        {
            return oeil;
        }
        for (double k = 0; k < 1; k += 0.01)
        {
            final Vec3 essai = oeil.lerp(mat, k);
            if (entoure(essai))
            {
                return essai;
            }
        }
        return oeil;
    }

    private boolean entoure(final Vec3 oeil)
    {
        final int x = Mth.floor(oeil.x) >> 4;
        final int z = Mth.floor(oeil.z) >> 4;
        for (int dx = -1; dx <= 1; dx++)
        {
            for (int dz = -1; dz <= 1; dz++)
            {
                if (!monde.getChunkSource().hasChunk(x + dx, z + dz))
                {
                    return false;
                }
            }
        }
        return true;
    }

    private Trajet.Position position()
    {
        final Trajet.Position vers = Trajet.Position.de(plan.salles().get(choisie), toit(choisie));
        if (de == null)
        {
            return vers;
        }
        final double angle = de.angle() + Trajet.tour(de.angle(), vers.angle(), tour);
        final Trajet.Position but = new Trajet.Position(angle, vers.distance(), vers.toit(), vers.sol());
        return de.vers(but, Trajet.lisse(0, Trajet.TOUR, temps - tourA));
    }

    private double toit(final int salle)
    {
        return monde == null ? plan.salles().get(salle).mat().y : Toits.mat(monde, plan, salle);
    }

    /**
     * Picks this room and turns the camera to it.
     *
     * @param sens which way to go round for the room opposite: 1 towards growing angles, -1 the other way
     * @return false when nothing changes: the same room, too early, or the dive already began
     */
    public boolean choisir(final int salle, final int sens)
    {
        if (salle == choisie || salle < 0 || salle >= mort.spawns().size() || temps < Trajet.MORTE || temps > duree - Trajet.PLONGEE)
        {
            return false;
        }
        if (plan != null)
        {
            de = position();
            tour = sens;
            tourA = temps;
        }
        choisie = salle;
        return true;
    }

    /** The world the film was shot in is still there. */
    public boolean tournable()
    {
        return plan != null && monde == Minecraft.getInstance().level;
    }

    @Nullable
    public PlanArene plan()
    {
        return plan;
    }

    public ArenaDeathPayload mort()
    {
        return mort;
    }

    public int choisie()
    {
        return choisie;
    }

    public double temps()
    {
        return temps;
    }

    public boolean fige()
    {
        return fige;
    }

    public double reste()
    {
        return Math.max(0, duree - temps);
    }

    public double duree()
    {
        return duree;
    }

    private boolean enRetard()
    {
        return temps > duree + NOIR;
    }

    /** How black the screen is: the end of the dive, and the wait for the server's word after it. */
    public double noir()
    {
        return enRetard() ? 1 - Trajet.borne((temps - duree - NOIR) / RELEVE) : Trajet.borne((Trajet.plongee(temps, duree) - 0.5) * 2);
    }

    /** How present the choice is on the screen: comes in at the end of the flight, goes out as the dive begins. */
    public double interfaceVisible()
    {
        final double arrive = Trajet.lisse(Trajet.MORTE + Trajet.VOL, Trajet.MORTE + Trajet.VOL + 0.25, temps);
        return enRetard() ? 1 - noir() : arrive * (1 - Trajet.borne(Trajet.plongee(temps, duree) * 3));
    }

    /** The flag of the chosen room steps aside and its circle lights up once the camera has left the place of death. */
    public boolean montreChoix()
    {
        return plan != null && temps > Trajet.MORTE + Trajet.VOL * 0.35;
    }
}
