// [claude-build] Essais en jeu (runGameTestServer) des deux gardiens du donjon TUTO : le Mannequin d'armes fuit sur un perchoir a 75 % de sa
// vie et n'y est blesse que de pres ; le Precepteur ne marche pas, change de poste a chaque phase et n'est blesse que par la bonne lecon.
package fr.atelier.grappin;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Grappin.MODID)
@PrefixGameTestTemplate(false)
public final class TutoGameTests {
    private TutoGameTests() {
    }

    private static ListTag liste(Vec3... points) {
        ListTag l = new ListTag();
        for (Vec3 p : points) {
            l.add(DoubleTag.valueOf(p.x));
            l.add(DoubleTag.valueOf(p.y));
            l.add(DoubleTag.valueOf(p.z));
        }
        return l;
    }

    private static Mannequin mannequin(GameTestHelper aide, Vec3 perche) {
        Mannequin m = aide.spawnWithNoFreeWill(Grappin.MANNEQUIN.get(), 1, 2, 1);
        CompoundTag d = new CompoundTag();
        m.saveWithoutId(d);
        d.put("Perches", liste(aide.absoluteVec(perche)));
        m.load(d);
        return m;
    }

    @GameTest(template = "vide")
    public static void mannequinFuitSurSonPerchoir(GameTestHelper aide) {
        Vec3 perche = new Vec3(2.5, 6, 2.5);
        Mannequin m = mannequin(aide, perche);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        m.hurt(m.damageSources().playerAttack(joueur), 16.0F);                     // 60 -> 44 : sous 75 %
        aide.assertTrue(m.etat() == MannequinLogique.PERCHE, "le mannequin n'a pas fui");
        aide.assertTrue(m.position().distanceTo(aide.absoluteVec(perche)) < 0.01, "il n'est pas sur son perchoir");
        float vie = m.getHealth();
        m.hurt(m.damageSources().arrow(null, joueur), 5.0F);                       // une fleche d'en bas : rien
        aide.assertTrue(m.getHealth() == vie, "une fleche le blesse sur son perchoir");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void mannequinRevientAuSol(GameTestHelper aide) {
        Mannequin m = mannequin(aide, new Vec3(2.5, 6, 2.5));
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        m.hurt(m.damageSources().playerAttack(joueur), 16.0F);
        m.invulnerableTime = 0;
        m.hurt(m.damageSources().playerAttack(joueur), (float) MannequinLogique.DEGATS_POUR_REVENIR);
        aide.assertTrue(m.etat() == MannequinLogique.SOL, "assez frappe la-haut, il ne redescend pas");
        aide.succeed();
    }

    private static Precepteur precepteur(GameTestHelper aide) {
        Precepteur p = aide.spawn(Grappin.PRECEPTEUR.get(), 1, 2, 1);
        CompoundTag d = new CompoundTag();
        p.saveWithoutId(d);
        d.put("Postes", liste(aide.absoluteVec(new Vec3(1.5, 2, 1.5)), aide.absoluteVec(new Vec3(3.5, 2, 3.5)), aide.absoluteVec(new Vec3(1.5, 8, 3.5))));
        p.load(d);
        return p;
    }

    @GameTest(template = "vide")
    public static void precepteurChangeDePosteSansSauterDePhase(GameTestHelper aide) {
        Precepteur p = precepteur(aide);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        p.hurt(p.damageSources().playerAttack(joueur), 500.0F);
        aide.assertTrue(p.isAlive(), "un seul coup l'a tue");
        aide.assertTrue(p.phase() == 2, "il n'est pas passe en phase 2 : " + p.phase());
        aide.assertTrue(Math.abs(p.getHealth() - PrecepteurLogique.VIE * 2 / 3) < 0.01, "la phase 2 n'a pas toute sa vie");
        aide.assertTrue(p.position().distanceTo(aide.absoluteVec(new Vec3(3.5, 2, 3.5))) < 0.01, "il n'est pas a son second poste");
        aide.succeed();
    }

    @GameTest(template = "vide")
    public static void precepteurEndormiInvulnerable(GameTestHelper aide) {
        Precepteur p = precepteur(aide);
        CompoundTag d = new CompoundTag();
        p.saveWithoutId(d);
        d.putBoolean("Endormi", true);
        p.load(d);
        Player joueur = aide.makeMockPlayer(GameType.SURVIVAL);
        p.hurt(p.damageSources().playerAttack(joueur), 10.0F);
        aide.assertTrue(p.getHealth() == p.getMaxHealth(), "endormi, il est blesse");
        aide.assertTrue(p.endormi(), "il ne garde pas Endormi");
        aide.succeed();
    }
}
