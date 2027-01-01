package fr.kodistan.interregne.cite.foule;

import fr.kodistan.interregne.cite.foule.FouleGraphe.Voie;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * The shortest way, from every cell of the crowd's ways, to the nearest of a few cells (the doors' thresholds): worked
 * out once for everybody, then each passer-by only reads the next cell.
 */
final class FouleChamp
{
    static final int ARRIVE = -1;
    private static final int COUPE = -2;
    /** Changing ways costs a little more than walking on: its seam shows a sidestep. */
    private static final double COUT_LIEN = 0.3;

    /** The cells of the ways, numbered, and from which cells each is reached. */
    static final class Noeuds
    {
        private final FouleGraphe graphe;
        private final int[] debut;
        private final int[] voie;
        private final IntArrayList[] depuis;

        Noeuds(final FouleGraphe graphe, final FouleSim.Lien[][][] liens)
        {
            this.graphe = graphe;
            final int n = graphe.points();
            debut = new int[graphe.voies().size()];
            voie = new int[n];
            depuis = new IntArrayList[n];
            int k = 0;
            for (int v = 0; v < debut.length; v++)
            {
                debut[v] = k;
                for (int i = 0; i < graphe.voies().get(v).size(); i++)
                {
                    voie[k] = v;
                    depuis[k++] = new IntArrayList();
                }
            }
            for (int a = 0; a < n; a++)
            {
                final int v = voie[a];
                final int i = a - debut[v];
                if (i > 0)
                {
                    depuis[a - 1].add(a);
                }
                if (i < graphe.voies().get(v).size() - 1)
                {
                    depuis[a + 1].add(a);
                }
                if (liens[v][i] != null)
                {
                    for (final FouleSim.Lien l : liens[v][i])
                    {
                        depuis[debut[l.voie()] + l.cellule()].add(a);
                    }
                }
            }
        }

        /** The cell of a way long enough to walk at this place, or -1. */
        int de(final int x, final int y, final int z)
        {
            for (int a = 0; a < voie.length; a++)
            {
                final Voie v = graphe.voies().get(voie[a]);
                final int i = a - debut[voie[a]];
                if (v.x()[i] == x && v.z()[i] == z && Math.abs(v.y()[i] - y) <= 1 && v.size() >= 2)
                {
                    return a;
                }
            }
            return -1;
        }

        private double cout(final int a, final int b)
        {
            final Voie va = graphe.voies().get(voie[a]);
            final Voie vb = graphe.voies().get(voie[b]);
            final int i = a - debut[voie[a]];
            final int j = b - debut[voie[b]];
            return Math.hypot(va.x()[i] - vb.x()[j], va.z()[i] - vb.z()[j]) + (voie[a] == voie[b] ? 0 : COUT_LIEN);
        }
    }

    private record Essai(double distance, int noeud)
    {
    }

    private final Noeuds noeuds;
    private final int[] seuils;
    private final double[] distance;
    private final int[] suite;
    private final int[] source;

    /** Toward these cells, those marked closed left out. */
    FouleChamp(final Noeuds noeuds, final int[] seuils, final boolean[] fermes)
    {
        this.noeuds = noeuds;
        this.seuils = seuils;
        final int n = noeuds.voie.length;
        distance = new double[n];
        suite = new int[n];
        source = new int[n];
        Arrays.fill(distance, Double.MAX_VALUE);
        Arrays.fill(suite, COUPE);
        Arrays.fill(source, -1);
        final PriorityQueue<Essai> file = new PriorityQueue<>((a, b) -> a.distance != b.distance ? Double.compare(a.distance, b.distance) : Integer.compare(a.noeud, b.noeud));
        for (int k = 0; k < seuils.length; k++)
        {
            if (!fermes[k] && source[seuils[k]] < 0)
            {
                distance[seuils[k]] = 0;
                suite[seuils[k]] = ARRIVE;
                source[seuils[k]] = k;
                file.add(new Essai(0, seuils[k]));
            }
        }
        while (!file.isEmpty())
        {
            final Essai e = file.poll();
            if (e.distance > distance[e.noeud])
            {
                continue;
            }
            for (final int a : noeuds.depuis[e.noeud])
            {
                final double d = e.distance + noeuds.cout(a, e.noeud);
                if (d < distance[a])
                {
                    distance[a] = d;
                    suite[a] = e.noeud;
                    source[a] = source[e.noeud];
                    file.add(new Essai(d, a));
                }
            }
        }
    }

    /** The same cells with others closed. */
    FouleChamp(final FouleChamp autre, final boolean[] fermes)
    {
        this(autre.noeuds, autre.seuils, fermes);
    }

    private int noeud(final int v, final int cellule)
    {
        return noeuds.debut[v] + cellule;
    }

    boolean atteint(final int v, final int cellule)
    {
        return source[noeud(v, cellule)] >= 0;
    }

    /** Blocks left to walk. */
    double distance(final int v, final int cellule)
    {
        return distance[noeud(v, cellule)];
    }

    /** Which of the cells aimed at is the nearest. */
    int source(final int v, final int cellule)
    {
        return source[noeud(v, cellule)];
    }

    /** The next cell, to be read with {@link #voie} and {@link #cellule}, or {@link #ARRIVE}. */
    int suite(final int v, final int cellule)
    {
        return suite[noeud(v, cellule)];
    }

    int seuil(final int k)
    {
        return seuils[k];
    }

    int voie(final int noeud)
    {
        return noeuds.voie[noeud];
    }

    int cellule(final int noeud)
    {
        return noeud - noeuds.debut[noeuds.voie[noeud]];
    }
}
