package fr.kodistan.interregne.client.build;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.colony.VilleJoueur;
import fr.kodistan.interregne.terrain.AncreSol;
import fr.kodistan.interregne.terrain.Brosse;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.terrain.RegleBrosse;
import fr.kodistan.interregne.terrain.Sol;
import fr.kodistan.interregne.terrain.TerraFinPayload;
import fr.kodistan.interregne.terrain.TerraHistoirePayload;
import fr.kodistan.interregne.terrain.TerraPassePayload;
import fr.kodistan.interregne.walls.Terrain;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * L'outil de terraformation côté client (conception v2, 2.6) : une brosse qu'on tient.
 * <ul>
 *   <li><b>Geste</b> : clic gauche ou droit tenu ({@link #appuyer}) ; à chaque tick tant qu'il est tenu ({@link #tick}), une
 *   passe part au serveur si la souris a changé de colonne, sinon toutes les {@value #CADENCE} ticks ; le relâchement
 *   ({@link #relacher}) ferme le geste. Le serveur rejoue chaque passe sur son monde et fait autorité.</li>
 *   <li><b>Curseur stable</b> : pendant un geste, la colonne visée est celle où le rayon de la souris coupe le plan horizontal
 *   du premier clic, pour que la brosse ne saute pas d'une crête à l'autre quand le terrain bouge sous elle.</li>
 *   <li><b>Contour</b> : {@link Brosse.Geste#apercu} sur les colonnes lues ici comme le serveur les lit, teintées selon leur
 *   poids, la frange du talus plus claire, un trait blanc doublé de sombre au bord (de jour comme de nuit) ; les colonnes que
 *   la brosse ne touchera pas hachurées de rouge (trait du bord rouge si aucune ne peut changer) ; pour Aplanir, un anneau à la hauteur visée. Rouge une demi-seconde quand le
 *   serveur dit que la passe n'a rien pu changer.</li>
 * </ul>
 * L'interdit vient de {@link RegleBrosse}, la même classe que le serveur : ce qui est hachuré est ce qu'il refusera, avec sa
 * raison ({@link #refus}).
 */
public final class TerraTool
{
    /** Une passe au moins tous ces ticks quand la souris ne bouge pas (5 par seconde). */
    static final int CADENCE = 4;
    /** Un son de pelle au plus tous ces ms. */
    private static final long SON_MS = 250;
    /** Colonnes lues gardées ce temps avant d'être relues (moins pendant un geste : le terrain bouge). */
    private static final long LUES_MS = 600;
    private static final long LUES_GESTE_MS = 250;
    /** L'aperçu est refait au moins à ce rythme, même souris immobile. */
    private static final long APERCU_MS = 250;
    /** Les bâtiments voisins (leur emprise est intouchable) sont relus à ce rythme, ou quand le curseur s'éloigne. */
    private static final long VOISINS_MS = 2000;
    private static final int VOISINS_PORTEE = 96;

    private static Brosse.Mode mode = Brosse.Mode.APLANIR;
    private static int diametre = 7;
    @Nullable
    private static BlockPos cursor;
    /** La colonne sous la souris elle-même : celle qu'on creuse. {@link #cursor} peut être celle du trou devant elle. */
    @Nullable
    private static BlockPos montree;
    private static String viseeCle = "";
    private static long viseeA;

    // Le geste en cours
    private static boolean tenu;
    private static int bouton;
    private static boolean lisser;
    private static int gesteId;
    private static int villeGeste = -1;
    private static double planY;
    /** Le sol sous l'appui, comme le geste du serveur le retient. */
    private static int depart;
    /** Du point que la souris montre sur ce plan au centre du pinceau : sous un surplomb, le regard touche le plan sur la corniche. */
    private static int decalageX, decalageZ;
    private static int visee = Brosse.SANS_VISEE;
    private static int envoyeX, envoyeZ;
    private static int depuisPasse;
    private static long sonA;
    /** La ville du dernier geste : c'est sa pile que le serveur annule. */
    private static int derniereVille = -1;

    // Ce qui est lu du monde
    private static final Map<Long, Sol.Colonne> LUES = new HashMap<>();
    private static long luesA;
    private static List<RegleBrosse.Batiment> batiments = List.of();
    private static RegleBrosse.Terres terres = (x, z) -> Brosse.Raison.HORS_VILLE;
    private static long voisinsA;
    private static int voisinsX, voisinsZ;

    // L'aperçu dessiné
    @Nullable
    private static Brosse.Apercu apercu;
    private static String apercuCle = "";
    private static long apercuA;
    /** {x, y, z, r, g, b, a} : une colonne teintée. */
    private static List<float[]> teintes = List.of();
    /** {x, y, z, côtés} : une colonne du bord du masque (1 ouest, 2 est, 4 nord, 8 sud). */
    private static List<float[]> bord = List.of();
    /** {x, y, z} : une colonne que la brosse ne touchera pas, hachurée de rouge (une teinte seule virait au brun sur l'herbe). */
    private static List<float[]> hachures = List.of();
    /** Aucune colonne sous le pinceau ne peut changer : le trait du bord est rouge avant même le clic. */
    private static boolean toutInterdit;
    /** Pourquoi : la raison la plus fréquente sous le pinceau. */
    private static Brosse.Raison raison = Brosse.Raison.AUCUNE;

    // Ce que le geste a changé (partie j2 : un Aplanir ou un Lisser d'un bloc ne se voyait pas, le joueur doutait que ça marche).
    // Le sol de chaque colonne avant la première passe qui l'approche, puis les colonnes dont le sol a bougé, surlignées
    // pendant le geste et quelques secondes après, avec le compte des blocs déplacés pour la carte.
    private static final long TRACE_MS = 4000;
    private static final long TRACE_CALCUL_MS = 300;
    /** Au-delà, les colonnes de plus sont ignorées : un très long geste garde un surlignage partiel plutôt que de ralentir. */
    private static final int TRACE_MAX = 8000;
    /** Le talus d'une passe déborde du pinceau : la trace prend ces colonnes de plus autour. */
    private static final int TRACE_MARGE = Brosse.debord();
    private static final Map<Long, Integer> AVANT = new HashMap<>();
    /** Parmi elles, le fond de celles qui étaient sous l'eau. */
    private static final Map<Long, Integer> LITS = new HashMap<>();
    /** {x, y, z} : une colonne dont le sol a bougé depuis le début du geste. */
    private static List<float[]> changees = List.of();
    private static int deplaces;
    private static long traceA;
    private static long debutA;
    /** Fin du dernier geste (0 pendant un geste) : la trace s'efface {@link #TRACE_MS} après. */
    private static long finA;

    private TerraTool()
    {
    }

    public static void reset()
    {
        relacher();
        cursor = null;
        mode = Brosse.Mode.APLANIR;
        // La taille choisie reste d'une ouverture de l'outil à l'autre, comme l'historique (partie j1). Pas de Config ici :
        // reset() tourne aussi en quittant le monde, config serveur déjà déchargée (plantage du client en fin de j1 et j2) ;
        // setDiametre la borne déjà et le serveur revérifie chaque passe.
        oublier();
    }

    private static void oublier()
    {
        LUES.clear();
        voisinsA = 0;
        apercu = null;
        apercuCle = "";
        teintes = List.of();
        bord = List.of();
        hachures = List.of();
        toutInterdit = false;
        effacerTrace();
    }

    private static void effacerTrace()
    {
        AVANT.clear();
        LITS.clear();
        changees = List.of();
        deplaces = 0;
        finA = 0;
    }

    /**
     * Les blocs que le geste en cours (ou fini depuis moins de quelques secondes) a déplacés, en somme des écarts de sol ;
     * -1 hors geste et sans trace, ou au tout début d'un geste quand le serveur n'a pas encore pu répondre.
     */
    public static int deplaces()
    {
        if (AVANT.isEmpty() || (tenu && deplaces == 0 && Util.getMillis() - debutA < 700))
        {
            return -1;
        }
        return deplaces;
    }

    static boolean hasCursor()
    {
        return cursor != null;
    }

    public static Brosse.Mode mode()
    {
        return mode;
    }

    public static void setMode(final Brosse.Mode next)
    {
        if (!tenu)
        {
            mode = next;
            apercuCle = "";
        }
    }

    public static int diametre()
    {
        return diametre;
    }

    public static void setDiametre(final int d)
    {
        final int borne = Brosse.diametre(Mth.clamp(d, Config.TERRA_BROSSE_MIN.get(), Config.TERRA_BROSSE_MAX.get()));
        if (borne != diametre)
        {
            diametre = borne;
            apercuCle = "";
        }
    }

    /** Un cran de taille : le diamètre reste impair, d'où deux colonnes par cran. */
    public static void changerTaille(final int crans)
    {
        setDiametre(diametre + 2 * crans);
    }

    public static boolean tenu()
    {
        return tenu;
    }

    /** Des colonnes sous le pinceau sont hachurées de rouge : la brosse n'y touchera pas. */
    public static boolean hachuree()
    {
        return !hachures.isEmpty();
    }

    /** Pourquoi des colonnes sont hachurées sous le pinceau, ou pourquoi le serveur vient de refuser ; null sinon. */
    @Nullable
    public static String refus()
    {
        final Brosse.Raison r = ClientTerra.bloque() ? ClientTerra.raison() : hachuree() ? raison : Brosse.Raison.AUCUNE;
        if (r != Brosse.Raison.AUCUNE && r != Brosse.Raison.HORS_VILLE && !hachuree())
        {
            // Le serveur refuse sans que rien ne soit hachuré : ne pas envoyer le joueur chercher du rouge
            return switch (r)
            {
                case ABORDS -> "Trop près d'un bâtiment";
                case MONDE -> "Limite du monde";
                default -> null;
            };
        }
        return switch (r)
        {
            case AUCUNE -> null;
            case ABORDS -> "En rouge : trop près d'un bâtiment";
            case BATIMENT -> "En rouge : un bâtiment";
            case CHANTIER -> "En rouge : un chantier en cours";
            case CONSTRUCTION -> "En rouge : une construction (route, mur, bloc posé)";
            case AUTRE_VILLE -> "En rouge : une autre ville";
            case HORS_VILLE -> "Hors de ta ville";
            case CITE -> "En rouge : la cité impériale";
            case MONDE -> "En rouge : la limite du monde";
        };
    }

    /**
     * Hauteur visée d'Aplanir, ou le bord du trou qu'Élever bouche : celle du geste tenu, sinon celle que prendrait un clic
     * ici ; {@link Brosse#SANS_VISEE} sinon.
     */
    public static int visee()
    {
        if (tenu)
        {
            // Partie j3 (056) : un geste Lisser ou Élever affichait « Sol mis à 74 », la hauteur du premier clic
            return lisser ? Brosse.SANS_VISEE : visee;
        }
        final Brosse.Apercu a = apercu;
        return a != null && !Screen.hasShiftDown() ? a.visee() : Brosse.SANS_VISEE;
    }

    /** La souris montre ce bloc du sol (hors geste : pendant un geste, c'est le plan du premier clic qui compte). */
    public static void aim(final BlockHitResult hit)
    {
        if (tenu)
        {
            return;
        }
        montree = aCielOuvert(hit);
        if (mode != Brosse.Mode.ELEVER || Screen.hasShiftDown())
        {
            cursor = montree;
            return;
        }
        final Vec3 oeil = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        final String cle = BlockPos.containing(oeil) + "|" + BlockPos.containing(hit.getLocation()) + "|" + hit.getDirection();
        final long now = Util.getMillis();
        if (cursor == null || !cle.equals(viseeCle) || now - viseeA > APERCU_MS)
        {
            viseeCle = cle;
            viseeA = now;
            cursor = dansLeTrou(hit, oeil, montree);
        }
    }

    /**
     * Le trou que le joueur montre pour le boucher. Vu de haut, la moitié de ce qu'on voit d'un trou est sa paroi du fond, et
     * elle appartient à la colonne d'à côté, déjà au niveau du bord : Élever faisait pousser une tour derrière le trou. On
     * prend donc la colonne devant la paroi, puis on ramène le pinceau sous la souris à la hauteur du bord, là où le couvercle
     * se dessine et où le geste tenu balaiera.
     */
    private static BlockPos dansLeTrou(final BlockHitResult hit, final Vec3 oeil, final BlockPos defaut)
    {
        final Level level = Minecraft.getInstance().level;
        if (level == null)
        {
            return defaut;
        }
        BlockPos fond = defaut;
        int bordTrou = Brosse.trou(TerraTool::lire, defaut.getX(), defaut.getZ());
        if (bordTrou == Brosse.SANS_VISEE && hit.getDirection().getAxis().isHorizontal())
        {
            fond = hit.getBlockPos().relative(hit.getDirection());
            bordTrou = Brosse.trou(TerraTool::lire, fond.getX(), fond.getZ());
        }
        // La lèvre du trou, trop haute pour en être le fond, ou le plat que le pinceau partage avec lui : le trou l'attire
        final int sol = lire(defaut.getX(), defaut.getZ()).sol();
        for (int k = 1; bordTrou == Brosse.SANS_VISEE && k <= Math.min(6, diametre / 2); k++)
        {
            for (final Direction d : Direction.Plane.HORIZONTAL)
            {
                final BlockPos pres = defaut.relative(d, k);
                final int b = Brosse.trou(TerraTool::lire, pres.getX(), pres.getZ());
                if (b != Brosse.SANS_VISEE && sol <= b)
                {
                    fond = pres;
                    bordTrou = b;
                    break;
                }
            }
        }
        if (bordTrou == Brosse.SANS_VISEE)
        {
            return defaut;
        }
        final Vec3 fin = hit.getLocation();
        final double t = (bordTrou + 1.0 - oeil.y) / (fin.y - oeil.y);
        if (oeil.y > bordTrou + 1.0 && t > 0 && t < 1)
        {
            final BlockPos couvercle = BlockPos.containing(oeil.lerp(fin, t));
            if (Brosse.trou(TerraTool::lire, couvercle.getX(), couvercle.getZ()) == bordTrou)
            {
                return couvercle;
            }
        }
        return fond;
    }

    /**
     * La colonne que le joueur montre. Au fond d'un trou, le regard finit sous un surplomb ou sur la paroi : le sol de cette
     * colonne-là est le haut de la falaise, et Élever poussait la falaise en laissant le trou ouvert (écran 1 du 24/12). On
     * revient donc le long du regard jusqu'à la première colonne que rien ne surplombe.
     */
    private static BlockPos aCielOuvert(final BlockHitResult hit)
    {
        final Minecraft mc = Minecraft.getInstance();
        final BlockPos touche = hit.getBlockPos();
        if (mc.level == null || !surplombe(mc.level, touche.getX(), touche.getZ(), touche.getY()))
        {
            return touche;
        }
        final Vec3 oeil = mc.gameRenderer.getMainCamera().getPosition();
        final Vec3 pas = oeil.subtract(hit.getLocation()).normalize().scale(0.5);
        Vec3 p = hit.getLocation();
        for (double reste = oeil.distanceTo(p); reste > 1; reste -= 0.5)
        {
            p = p.add(pas);
            final BlockPos ici = BlockPos.containing(p);
            if (!surplombe(mc.level, ici.getX(), ici.getZ(), ici.getY()))
            {
                return ici;
            }
        }
        return touche;
    }

    private static boolean surplombe(final Level level, final int x, final int z, final int y)
    {
        return Terrain.probe(level, x, z).ground() >= y + Brosse.TROU_MIN;
    }

    // --- Geste ---

    /**
     * Appui sur le sol : ouvre un geste et envoie sa première passe. {@code bouton} 0 gauche, 1 droit ; le clic droit ne fait
     * quelque chose qu'en Élever (il creuse) ou avec Maj (Lisser). {@code maj} : Maj tenue à l'appui, le geste lisse jusqu'au bout.
     */
    public static void appuyer(final int bouton, final boolean maj, @Nullable final Vec3[] rayonSouris)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (tenu || cursor == null || mc.level == null || ClientTerra.occupe())
        {
            return;
        }
        if (bouton == 1 && !maj && mode != Brosse.Mode.ELEVER)
        {
            return;
        }
        if (bouton == 1 && montree != null)
        {
            cursor = montree;
        }
        final IColonyView ville = villeEn(mc.level, cursor);
        if (ville == null)
        {
            // Hors de toute ville : le contour est rouge, rien ne part
            return;
        }
        tenu = true;
        TerraTool.bouton = bouton;
        lisser = maj;
        gesteId++;
        villeGeste = ville.getID();
        derniereVille = villeGeste;
        planY = cursor.getY() + 1.0;
        LUES.clear();
        depart = lire(cursor.getX(), cursor.getZ()).sol();
        // La même simulation que la première passe du serveur : même hauteur visée, même bord de trou
        voisins(mc.level, cursor, Util.getMillis());
        visee = new Brosse.Geste(maj ? Brosse.Mode.LISSER : mode, bouton == 1 ? -1 : 1).apercu(lecture(), cursor.getX(), cursor.getZ(), diametre).visee();
        if (!maj && mode == Brosse.Mode.ELEVER && visee != Brosse.SANS_VISEE)
        {
            // Un trou se bouche à son bord : c'est à cette hauteur que la souris balaie, pas au fond
            planY = visee + 1.0;
        }
        decalageX = 0;
        decalageZ = 0;
        final BlockPos montre = visee != Brosse.SANS_VISEE && mode == Brosse.Mode.ELEVER && !maj ? surLePlan(rayonSouris) : null;
        if (montre != null)
        {
            decalageX = cursor.getX() - montre.getX();
            decalageZ = cursor.getZ() - montre.getZ();
        }
        apercuCle = "";
        effacerTrace();
        debutA = Util.getMillis();
        // L'« avant » de la trace se lit frais : le cache peut tenir le sol d'avant une annulation
        LUES.clear();
        luesA = debutA;
        passe(true, cursor.getX(), cursor.getZ());
    }

    /**
     * Un tick client tant que le geste est tenu. {@code fx}, {@code fy} : la souris en fractions de l'écran (0 à 1 depuis le
     * haut à gauche).
     */
    public static void tick(final double fx, final double fy)
    {
        if (!tenu)
        {
            return;
        }
        final BlockPos montre = surLePlan(AerialCamera.ray(fx, fy));
        if (montre != null)
        {
            cursor = montre.offset(decalageX, 0, decalageZ);
        }
        if (cursor == null)
        {
            return;
        }
        if (mode == Brosse.Mode.ELEVER && !lisser && bouton == 0 && visee == Brosse.SANS_VISEE
              && lire(cursor.getX(), cursor.getZ()).sol() <= depart - Brosse.TROU_MIN)
        {
            // Glissé dans un trou : le serveur se met à le boucher, l'aperçu aussi
            visee = Brosse.trou(TerraTool::lire, cursor.getX(), cursor.getZ());
        }
        depuisPasse++;
        if (cursor.getX() != envoyeX || cursor.getZ() != envoyeZ || depuisPasse >= CADENCE)
        {
            passe(false, cursor.getX(), cursor.getZ());
        }
    }

    /** La colonne où ce regard traverse le plan du geste, ou null. */
    @Nullable
    private static BlockPos surLePlan(@Nullable final Vec3[] rayon)
    {
        if (rayon == null || Math.abs(rayon[1].y - rayon[0].y) <= 1e-6)
        {
            return null;
        }
        final double t = (planY - rayon[0].y) / (rayon[1].y - rayon[0].y);
        return t <= 0 || t > 1 ? null : new BlockPos(Mth.floor(rayon[0].x + (rayon[1].x - rayon[0].x) * t), (int) planY - 1,
          Mth.floor(rayon[0].z + (rayon[1].z - rayon[0].z) * t));
    }

    /** Fin du geste : relâchement, Échap, écran fermé ou outil quitté. Sans effet hors geste. */
    public static void relacher()
    {
        if (!tenu)
        {
            return;
        }
        tenu = false;
        visee = Brosse.SANS_VISEE;
        apercuCle = "";
        finA = Util.getMillis();
        if (Minecraft.getInstance().getConnection() != null)
        {
            PacketDistributor.sendToServer(new TerraFinPayload(gesteId));
        }
    }

    /** Relâche le geste seulement si c'est son bouton qui remonte. */
    public static void relacher(final int bouton)
    {
        if (tenu && bouton == TerraTool.bouton)
        {
            relacher();
        }
    }

    private static void passe(final boolean debut, final int x, final int z)
    {
        envoyeX = x;
        envoyeZ = z;
        depuisPasse = 0;
        noterAvant(x, z);
        PacketDistributor.sendToServer(new TerraPassePayload(villeGeste, gesteId, debut, mode.ordinal(), diametre, bouton, lisser, x, z));
        jus(x, z);
    }

    /** Le sol des colonnes que cette passe peut toucher, si on ne l'a pas encore : c'est l'« avant » de la trace. */
    private static void noterAvant(final int cx, final int cz)
    {
        final int r = diametre / 2 + TRACE_MARGE;
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                if (dx * dx + dz * dz > r * r || AVANT.size() >= TRACE_MAX)
                {
                    continue;
                }
                final int x = cx + dx;
                final int z = cz + dz;
                final long cle = ((long) x << 32) | (z & 0xFFFFFFFFL);
                if (!AVANT.containsKey(cle))
                {
                    final Sol.Colonne lue = lire(x, z);
                    if (!lue.a(Sol.INCONNU))
                    {
                        AVANT.put(cle, lue.sol());
                        if (lue.a(Sol.EAU))
                        {
                            LITS.put(cle, lue.lit());
                        }
                    }
                }
            }
        }
    }

    /** Relit le sol des colonnes notées (toutes les {@value #TRACE_CALCUL_MS} ms) ; efface la trace quand elle a fait son temps. */
    private static void trace(final long now)
    {
        if (AVANT.isEmpty())
        {
            return;
        }
        if (!tenu && finA > 0 && now - finA > TRACE_MS)
        {
            effacerTrace();
            return;
        }
        if (now - traceA < TRACE_CALCUL_MS)
        {
            return;
        }
        traceA = now;
        final List<float[]> c = new ArrayList<>();
        int total = 0;
        for (final Map.Entry<Long, Integer> e : AVANT.entrySet())
        {
            final int x = (int) (e.getKey() >> 32);
            final int z = (int) (long) e.getKey();
            final Sol.Colonne lue = lire(x, z);
            // Une mare bouchée à ras garde sa hauteur : c'est depuis son fond que la terre est montée
            final Integer lit = lue.a(Sol.EAU) ? null : LITS.get(e.getKey());
            final int avant = lit == null ? e.getValue() : lit;
            if (lue.a(Sol.INCONNU) || lue.sol() == avant)
            {
                continue;
            }
            total += Math.abs(lue.sol() - avant);
            c.add(new float[] {x, lue.sol() + 1.035f, z});
        }
        changees = c;
        deplaces = total;
    }

    /** Un son de pelle dont la hauteur suit l'altitude du sol, et un peu de poussière : côté client seulement. */
    private static void jus(final int x, final int z)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Level level = mc.level;
        if (level == null)
        {
            return;
        }
        final Sol.Colonne c = lire(x, z);
        if (c.a(Sol.INCONNU))
        {
            return;
        }
        final BlockPos sol = new BlockPos(x, c.sol(), z);
        final long now = Util.getMillis();
        if (now - sonA >= SON_MS)
        {
            sonA = now;
            final float hauteur = Mth.clamp(0.75f + (c.sol() - 64) / 120f, 0.6f, 1.4f);
            level.playLocalSound(x + 0.5, c.sol() + 1, z + 0.5, SoundEvents.ROOTED_DIRT_PLACE, SoundSource.BLOCKS, 0.35f, hauteur, false);
        }
        final BlockState etat = level.getBlockState(sol);
        if (etat.isAir())
        {
            return;
        }
        final BlockParticleOption poussiere = new BlockParticleOption(ParticleTypes.BLOCK, etat);
        final float rayon = diametre / 3f;
        for (int i = 0; i < 4; i++)
        {
            final double px = x + 0.5 + (level.random.nextDouble() - 0.5) * rayon;
            final double pz = z + 0.5 + (level.random.nextDouble() - 0.5) * rayon;
            level.addParticle(poussiere, px, c.sol() + 1.1, pz, 0, 0.08, 0);
        }
    }

    // --- Historique ---

    /** La ville dont le joueur annule les gestes : celle du dernier geste, sinon la sienne ; -1 sans aucune. */
    static int ville()
    {
        if (derniereVille >= 0)
        {
            return derniereVille;
        }
        final IColony own = VilleJoueur.ville();
        return own == null ? -1 : own.getID();
    }

    public static int annulables()
    {
        return ClientTerra.annulables();
    }

    public static int retablissables()
    {
        return ClientTerra.retablissables();
    }

    public static boolean occupe()
    {
        return ClientTerra.occupe();
    }

    public static void annuler()
    {
        histoire(false);
    }

    public static void retablir()
    {
        histoire(true);
    }

    private static void histoire(final boolean retablir)
    {
        final int ville = ville();
        if (ville < 0 || (retablir ? retablissables() : annulables()) == 0)
        {
            return;
        }
        relacher();
        effacerTrace();
        PacketDistributor.sendToServer(new TerraHistoirePayload(ville, retablir));
    }

    // --- Lecture ---

    @Nullable
    private static IColonyView villeEn(final Level level, final BlockPos pos)
    {
        final IColonyView ville = IColonyManager.getInstance().getClosestColonyView(level, pos);
        return ville != null && ville.isCoordInColony(level, pos) ? ville : null;
    }

    /** Une colonne telle que le serveur la lit (même {@link RegleBrosse}), gardée quelques centaines de ms. */
    private static Sol.Colonne lire(final int x, final int z)
    {
        final Level level = Minecraft.getInstance().level;
        if (level == null)
        {
            return Sol.Colonne.HORS;
        }
        final long cle = ((long) x << 32) | (z & 0xFFFFFFFFL);
        final Sol.Colonne connue = LUES.get(cle);
        if (connue != null)
        {
            return connue;
        }
        final Sol.Colonne lue = RegleBrosse.lire(level, x, z, batiments, terres);
        LUES.put(cle, lue);
        return lue;
    }

    private static Brosse.Lecture lecture()
    {
        return Brosse.Lecture.pres(TerraTool::lire, batiments);
    }

    /** Le sol d'un bâtiment, comme le serveur le calcule. */
    private static int plateau(final Level level, final IBuildingView b)
    {
        final var plan = b.getStructurePack() == null || b.getStructurePath() == null ? null : PlacementCheck.lire(level, b.getStructurePack(), b.getStructurePath());
        return plan == null ? Integer.MIN_VALUE : b.getPosition().getY() - AncreSol.decalage(plan);
    }

    /** La ville sous le curseur et l'emprise de ses bâtiments, relues de temps en temps : ce que la brosse ne touche pas. */
    private static void voisins(final Level level, final BlockPos centre, final long now)
    {
        if (now - voisinsA < VOISINS_MS && Math.abs(centre.getX() - voisinsX) < VOISINS_PORTEE / 2 && Math.abs(centre.getZ() - voisinsZ) < VOISINS_PORTEE / 2)
        {
            return;
        }
        voisinsA = now;
        voisinsX = centre.getX();
        voisinsZ = centre.getZ();
        final IColonyView ville = IColonyManager.getInstance().getClosestColonyView(level, centre);
        if (ville == null)
        {
            batiments = List.of();
            terres = (x, z) -> Brosse.Raison.HORS_VILLE;
        }
        else
        {
            if (!PlacementCheck.complet(false, () -> batiments = batiments(level, ville, centre)))
            {
                // Le plan d'un voisin se lit encore en fond : sa hauteur est redemandée à l'image suivante
                voisinsA = 0;
            }
            final CityZone cite = ClientMusic.cityZone();
            final String dimension = level.dimension().location().toString();
            terres = RegleBrosse.terres(level, ville.getID(),
              (x, z) -> cite != null && cite.contains(dimension, x + 0.5, z + 0.5, false) ? Brosse.Raison.CITE : Brosse.Raison.AUCUNE);
        }
        LUES.clear();
    }

    /** Les bâtiments de la ville près de {@code centre}, à leur niveau actuel, comme le serveur les prend. */
    private static List<RegleBrosse.Batiment> batiments(final Level level, final IColonyView ville, final BlockPos centre)
    {
        final List<RegleBrosse.Batiment> out = new ArrayList<>();
        for (final IBuildingView b : ville.getBuildings())
        {
            final BlockPos p = b.getPosition();
            if (Math.abs(p.getX() - centre.getX()) > VOISINS_PORTEE || Math.abs(p.getZ() - centre.getZ()) > VOISINS_PORTEE
                  || !(level.getBlockEntity(p) instanceof AbstractTileEntityColonyBuilding hutte))
            {
                continue;
            }
            final Tuple<BlockPos, BlockPos> coins = hutte.getSchematicCorners();
            if (coins != null && coins.getA() != null && coins.getB() != null)
            {
                final net.minecraft.world.level.levelgen.structure.BoundingBox boite = PlacementCheck.footprint(p, coins.getA(), coins.getB());
                out.add(new RegleBrosse.Batiment(boite, b.getBuildingLevel() == 0 || b.hasWorkOrder(),
                  plateau(level, b), new RegleBrosse.Murs(level, boite)));
            }
        }
        return out;
    }

    // --- Aperçu ---

    /** Le geste que l'aperçu simule : celui qui est tenu garde la hauteur de son premier clic. */
    private static Brosse.Geste geste(final Brosse.Mode m, final int sens)
    {
        return tenu ? Brosse.Geste.enCours(m, sens, visee) : new Brosse.Geste(m, sens);
    }

    private static void refaire(final Level level)
    {
        final long now = Util.getMillis();
        final BlockPos c = cursor;
        if (c == null)
        {
            apercu = null;
            teintes = List.of();
            bord = List.of();
            hachures = List.of();
            toutInterdit = false;
            return;
        }
        final boolean maj = tenu ? lisser : Screen.hasShiftDown();
        final Brosse.Mode m = maj ? Brosse.Mode.LISSER : mode;
        final int sens = tenu && bouton == 1 ? -1 : 1;
        final String cle = c.getX() + "," + c.getZ() + "|" + m + "|" + sens + "|" + diametre + "|" + tenu + "|" + visee;
        if (cle.equals(apercuCle) && now - apercuA < APERCU_MS)
        {
            return;
        }
        apercuCle = cle;
        apercuA = now;
        voisins(level, c, now);
        if (now - luesA > (tenu ? LUES_GESTE_MS : LUES_MS))
        {
            LUES.clear();
            luesA = now;
        }
        final Brosse.Apercu a = geste(m, sens).apercu(lecture(), c.getX(), c.getZ(), diametre);
        apercu = a;
        final boolean dehors = villeEn(level, c) == null;
        final List<float[]> t = new ArrayList<>();
        final List<float[]> h = new ArrayList<>();
        boolean libre = false;
        final int[] raisons = new int[Brosse.Raison.values().length];
        final Set<Long> masque = new HashSet<>();
        for (final Brosse.Case k : a.masque())
        {
            masque.add(((long) k.x() << 32) | (k.z() & 0xFFFFFFFFL));
        }
        for (final Brosse.Case k : a.masque())
        {
            final Sol.Colonne lue = lire(k.x(), k.z());
            if (lue.a(Sol.INCONNU))
            {
                continue;
            }
            final float[] teinte;
            final float alpha;
            final Brosse.Raison pourquoi = dehors ? Brosse.Raison.HORS_VILLE : k.raison();
            if (pourquoi != Brosse.Raison.AUCUNE)
            {
                raisons[pourquoi.ordinal()]++;
                teinte = ROUGE;
                alpha = 0.18f;
                h.add(new float[] {k.x(), lue.sol() + 1.025f, k.z()});
            }
            else
            {
                libre = true;
                teinte = teinte(m, sens, a.visee(), k.sol(), k.cible());
                alpha = 0.12f + 0.30f * k.poids();
            }
            t.add(new float[] {k.x(), dessus(m, sens, a.visee(), k, lue) + 1.02f, k.z(), teinte[0], teinte[1], teinte[2], alpha});
        }
        for (final Sol.Cible f : a.frange())
        {
            final Sol.Colonne lue = lire(f.x(), f.z());
            if (lue.a(Sol.INCONNU))
            {
                continue;
            }
            final float[] teinte = f.cible() > f.sol() ? MONTE : f.cible() < f.sol() ? DESCEND : NEUTRE;
            t.add(new float[] {f.x(), lue.sol() + 1.02f, f.z(), 0.5f + teinte[0] / 2, 0.5f + teinte[1] / 2, 0.5f + teinte[2] / 2, 0.16f});
        }
        final List<float[]> b = new ArrayList<>();
        for (final Brosse.Case k : a.masque())
        {
            final Sol.Colonne lue = lire(k.x(), k.z());
            if (lue.a(Sol.INCONNU))
            {
                continue;
            }
            final int cotes = (masque.contains((((long) k.x() - 1) << 32) | (k.z() & 0xFFFFFFFFL)) ? 0 : 1)
                                | (masque.contains((((long) k.x() + 1) << 32) | (k.z() & 0xFFFFFFFFL)) ? 0 : 2)
                                | (masque.contains(((long) k.x() << 32) | ((k.z() - 1) & 0xFFFFFFFFL)) ? 0 : 4)
                                | (masque.contains(((long) k.x() << 32) | ((k.z() + 1) & 0xFFFFFFFFL)) ? 0 : 8);
            if (cotes != 0)
            {
                b.add(new float[] {k.x(), dessus(m, sens, a.visee(), k, lue) + 1.03f, k.z(), cotes});
            }
        }
        teintes = t;
        bord = b;
        hachures = h;
        toutInterdit = !libre && !a.masque().isEmpty();
        raison = Brosse.Raison.AUCUNE;
        for (final Brosse.Raison r : Brosse.Raison.values())
        {
            raison = raisons[r.ordinal()] > raisons[raison.ordinal()] ? r : raison;
        }
    }

    /**
     * Où dessiner la colonne. Un trou qu'Élever va combler se montre comblé, à la hauteur de son bord : dessiné au fond, l'aperçu
     * se voyait à travers la roche, posé en apparence sur le terrain d'à côté.
     */
    private static int dessus(final Brosse.Mode m, final int sens, final int visee, final Brosse.Case k, final Sol.Colonne lue)
    {
        final boolean trou = m == Brosse.Mode.ELEVER && sens > 0 && visee != Brosse.SANS_VISEE && k.raison() == Brosse.Raison.AUCUNE;
        return trou ? Math.max(lue.sol(), visee) : lue.sol();
    }

    private static final float[] MONTE = {0.35f, 0.85f, 0.35f};
    private static final float[] DESCEND = {0.70f, 0.45f, 0.22f};
    private static final float[] LISSE = {0.45f, 0.72f, 1.00f};
    private static final float[] NEUTRE = {1.00f, 1.00f, 1.00f};
    private static final float[] ROUGE = {0.95f, 0.25f, 0.20f};
    private static final float[] SOMBRE = {0.05f, 0.05f, 0.08f};
    private static final float[] ANNEAU = {1.00f, 0.90f, 0.35f};
    private static final float[] TRACE = {1.00f, 0.82f, 0.20f};

    /** Aplanir : brun là où le sol est au-dessus de la hauteur visée (il descendra), vert au-dessous ; Élever vert, Creuser brun. */
    private static float[] teinte(final Brosse.Mode m, final int sens, final int visee, final int sol, final int cible)
    {
        return switch (m)
        {
            case APLANIR -> visee == Brosse.SANS_VISEE || sol == visee ? NEUTRE : sol > visee ? DESCEND : MONTE;
            case ELEVER -> visee != Brosse.SANS_VISEE && cible == sol ? NEUTRE : sens < 0 ? DESCEND : MONTE;
            case LISSER -> LISSE;
        };
    }

    // --- Dessin ---

    public static void render(final RenderLevelStageEvent event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return;
        }
        refaire(minecraft.level);
        final long now = Util.getMillis();
        trace(now);
        final boolean brosse = cursor != null && !(teintes.isEmpty() && bord.isEmpty());
        if (!brosse && changees.isEmpty())
        {
            return;
        }
        final Vec3 camera = event.getCamera().getPosition();
        final PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        final Matrix4f m = pose.last().pose();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        if (!changees.isEmpty())
        {
            // Les colonnes qui ont bougé : un voile doré qui bat pendant le geste, puis s'efface
            final float fondu = tenu || finA == 0 ? 1f : Mth.clamp(1f - (now - finA) / (float) TRACE_MS, 0f, 1f);
            final float bat = 0.8f + 0.2f * Mth.sin((now % 100_000L) / 160f);
            for (final float[] c : changees)
            {
                plat(out, m, c[0], c[1], c[2], c[0] + 1, c[2] + 1, TRACE[0], TRACE[1], TRACE[2], 0.42f * fondu * bat);
            }
        }
        if (!brosse)
        {
            buffers.endBatch(RenderType.debugQuads());
            pose.popPose();
            return;
        }
        for (final float[] c : teintes)
        {
            plat(out, m, c[0], c[1], c[2], c[0] + 1, c[2] + 1, c[3], c[4], c[5], c[6]);
        }
        for (final float[] c : hachures)
        {
            hachure(out, m, c[0], c[1], c[2]);
        }
        // Le trait du bord : un liseré sombre large, puis le trait clair (rouge quand la dernière passe n'a rien pu changer,
        // ou quand rien sous le pinceau ne peut changer)
        final float[] clair = ClientTerra.bloque() || toutInterdit ? ROUGE : NEUTRE;
        contour(out, m, 0.24f, 0f, SOMBRE, 0.55f);
        contour(out, m, 0.13f, 0.004f, clair, 0.95f);
        final int v = visee();
        if (v != Brosse.SANS_VISEE)
        {
            anneau(out, m, cursor.getX() + 0.5, v + 1.05, cursor.getZ() + 0.5, diametre / 2.0);
        }
        buffers.endBatch(RenderType.debugQuads());
        pose.popPose();
    }

    private static void contour(final VertexConsumer out, final Matrix4f m, final float t, final float dy, final float[] c, final float a)
    {
        for (final float[] k : bord)
        {
            final float x = k[0];
            final float y = k[1] + dy;
            final float z = k[2];
            final int cotes = (int) k[3];
            if ((cotes & 1) != 0)
            {
                plat(out, m, x, y, z, x + t, z + 1, c[0], c[1], c[2], a);
            }
            if ((cotes & 2) != 0)
            {
                plat(out, m, x + 1 - t, y, z, x + 1, z + 1, c[0], c[1], c[2], a);
            }
            if ((cotes & 4) != 0)
            {
                plat(out, m, x, y, z, x + 1, z + t, c[0], c[1], c[2], a);
            }
            if ((cotes & 8) != 0)
            {
                plat(out, m, x, y, z + 1 - t, x + 1, z + 1, c[0], c[1], c[2], a);
            }
        }
    }

    /** L'anneau horizontal de la hauteur visée d'Aplanir, sombre dessous, doré dessus : il flotte là où le sol arrivera. */
    private static void anneau(final VertexConsumer out, final Matrix4f m, final double cx, final double y, final double cz, final double rayon)
    {
        final int n = 48;
        for (int passe = 0; passe < 2; passe++)
        {
            final float[] c = passe == 0 ? SOMBRE : ANNEAU;
            final double large = passe == 0 ? 0.22 : 0.11;
            final float a = passe == 0 ? 0.5f : 0.95f;
            final double h = y + passe * 0.004;
            for (int i = 0; i < n; i++)
            {
                final double a0 = 2 * Math.PI * i / n;
                final double a1 = 2 * Math.PI * (i + 1) / n;
                final double ri = rayon - large / 2;
                final double re = rayon + large / 2;
                out.addVertex(m, (float) (cx + Math.cos(a0) * ri), (float) h, (float) (cz + Math.sin(a0) * ri)).setColor(c[0], c[1], c[2], a);
                out.addVertex(m, (float) (cx + Math.cos(a0) * re), (float) h, (float) (cz + Math.sin(a0) * re)).setColor(c[0], c[1], c[2], a);
                out.addVertex(m, (float) (cx + Math.cos(a1) * re), (float) h, (float) (cz + Math.sin(a1) * re)).setColor(c[0], c[1], c[2], a);
                out.addVertex(m, (float) (cx + Math.cos(a1) * ri), (float) h, (float) (cz + Math.sin(a1) * ri)).setColor(c[0], c[1], c[2], a);
            }
        }
    }

    /** Une bande en diagonale d'un coin à l'autre de la colonne : d'une colonne à la voisine, des rayures rouges continues. */
    private static void hachure(final VertexConsumer out, final Matrix4f m, final float x, final float y, final float z)
    {
        final float t = 0.28f;
        out.addVertex(m, x, y, z).setColor(ROUGE[0], ROUGE[1], ROUGE[2], 0.85f);
        out.addVertex(m, x + 1 - t, y, z + 1).setColor(ROUGE[0], ROUGE[1], ROUGE[2], 0.85f);
        out.addVertex(m, x + 1, y, z + 1).setColor(ROUGE[0], ROUGE[1], ROUGE[2], 0.85f);
        out.addVertex(m, x + t, y, z).setColor(ROUGE[0], ROUGE[1], ROUGE[2], 0.85f);
    }

    private static void plat(final VertexConsumer out, final Matrix4f m, final float xa, final float y, final float za, final float xb, final float zb,
      final float r, final float g, final float b, final float a)
    {
        out.addVertex(m, xa, y, za).setColor(r, g, b, a);
        out.addVertex(m, xa, y, zb).setColor(r, g, b, a);
        out.addVertex(m, xb, y, zb).setColor(r, g, b, a);
        out.addVertex(m, xb, y, za).setColor(r, g, b, a);
    }

    /** Pour les journaux des captures : ce que l'aperçu montre. */
    public static String resume()
    {
        final Brosse.Apercu a = apercu;
        return a == null ? "aucun aperçu" : "masque " + a.masque().size() + ", frange " + a.frange().size() + ", visée " + (a.visee() == Brosse.SANS_VISEE ? "-" : a.visee())
                                              + ", bloquées " + a.masque().stream().filter(k -> !k.libre()).count() + ", tenu " + tenu;
    }
}
