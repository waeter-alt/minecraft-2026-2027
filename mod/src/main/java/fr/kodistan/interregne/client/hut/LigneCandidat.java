package fr.kodistan.interregne.client.hut;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What a candidate's row says of their job and home, from the fullest wording to the shortest: {@link HireScreen} shows the
 * first that fits, never one cut short. Without a job, « Sans emploi » only says something among people who have one.
 */
final class LigneCandidat
{
    private LigneCandidat()
    {
    }

    static List<String> de(@Nullable final String job, final String home, final boolean amongEmployed)
    {
        final String court = home.replace("habite ", "");
        if (job == null)
        {
            return amongEmployed ? List.of("Sans emploi · " + home, "Sans emploi · " + court, "Sans emploi") : List.of(home, court);
        }
        return List.of(job + " · " + home, job + " · " + court, job);
    }
}
