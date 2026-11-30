package com.gamerboxd.gamerboxd.utilities;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gamerboxd.gamerboxd.models.Game;

/**
 * Scores how well a game's name matches a search, forgiving the ways people
 * actually type: abbreviations ("civ"), numbers either way ("6" / "VI"),
 * acronyms ("gta"), half-typed words ("hollow kn") and small typos ("breth").
 * Ranking then blends the match with popularity, so the game people mean beats
 * its DLC, re-releases and obscure namesakes.
 */
public final class GameSearchRanker {
    /** Below this a result is noise, not a match. */
    public static final double MIN_MATCH = 0.5;

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "and", "or", "of", "to", "in", "on", "at", "for", "with", "by");
    private static final Map<String, String> ROMAN = Map.ofEntries(
            Map.entry("i", "1"), Map.entry("ii", "2"), Map.entry("iii", "3"), Map.entry("iv", "4"),
            Map.entry("v", "5"), Map.entry("vi", "6"), Map.entry("vii", "7"), Map.entry("viii", "8"),
            Map.entry("ix", "9"), Map.entry("x", "10"), Map.entry("xi", "11"), Map.entry("xii", "12"),
            Map.entry("xiii", "13"), Map.entry("xiv", "14"), Map.entry("xv", "15"), Map.entry("xvi", "16"));
    private static final Map<String, String> NUMBER_WORDS = Map.ofEntries(
            Map.entry("one", "1"), Map.entry("two", "2"), Map.entry("three", "3"), Map.entry("four", "4"),
            Map.entry("five", "5"), Map.entry("six", "6"), Map.entry("seven", "7"), Map.entry("eight", "8"),
            Map.entry("nine", "9"), Map.entry("ten", "10"), Map.entry("eleven", "11"), Map.entry("twelve", "12"));

    private GameSearchRanker() {
    }

    /** Matches above {@link #MIN_MATCH}, best first: match quality, then popularity. */
    public static List<Game> rank(String query, List<Game> games) {
        List<String> q = tokens(query);
        record Scored(Game game, double score) {
        }
        List<Scored> scored = new ArrayList<>();
        for (Game g : games) {
            double match = match(q, tokens(g.getName()));
            if (match >= MIN_MATCH)
                scored.add(new Scored(g, 4 * match + Math.log10(1 + g.getNumRatingsIGDB())));
        }
        return scored.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .map(Scored::game)
                .toList();
    }

    /** 0..1 for how well {@code name} matches {@code query}. */
    public static double match(String query, String name) {
        return match(tokens(query), tokens(name));
    }

    private static double match(List<String> query, List<String> name) {
        if (query.isEmpty() || name.isEmpty())
            return 0;
        if (query.equals(name))
            return 1;

        String initials = initials(name, false);
        String initialsNoStop = initials(name, true);
        boolean[] used = new boolean[name.size()];
        double credit = 0;
        int counted = 0;
        boolean missed = false;
        for (String q : query) {
            double best = 0;
            int bestAt = -1;
            for (int i = 0; i < name.size(); i++) {
                double c = tokenCredit(q, name.get(i));
                if (c > best) {
                    best = c;
                    bestAt = i;
                }
            }
            if (best < 1 && q.length() >= 2 && !isNumber(q)
                    && (initials.startsWith(q) || initialsNoStop.startsWith(q)
                            || (q.length() >= 3 && initials.contains(q)))) {
                best = 1; // "gta" -> Grand Theft Auto
                Arrays.fill(used, true);
            }
            if (bestAt >= 0 && best > 0)
                used[bestAt] = true;
            if (STOP_WORDS.contains(q) && best == 0)
                continue; // a missing "the" shouldn't sink a match
            counted++;
            credit += best;
            missed |= best == 0;
        }
        if (counted == 0)
            return 0;

        double coverage = credit / counted;
        if (missed)
            coverage *= 0.5; // every real word has to show up somewhere
        long extra = 0;
        for (int i = 0; i < name.size(); i++)
            if (!used[i] && !STOP_WORDS.contains(name.get(i)))
                extra++;
        // Exact matches keep 1.0; extra words ("Deluxe Edition") cost a little
        return Math.max(0, 0.95 * coverage - 0.02 * extra);
    }

    private static double tokenCredit(String q, String n) {
        if (n.equals(q))
            return 1;
        if (isNumber(q) || isNumber(n))
            return 0; // "6" must not match "60" or "7"
        if (n.startsWith(q))
            return q.length() >= 2 || n.length() == 1 ? 1 : 0.6;
        if (q.length() >= 4) {
            int allowed = q.length() >= 8 ? 2 : 1;
            if (editDistance(q, n) <= allowed
                    || (n.length() > q.length() && editDistance(q, n.substring(0, q.length())) <= allowed))
                return 0.75;
        }
        return 0;
    }

    /**
     * Normalized words, with roman numerals and number words as digits. A leading
     * lone "i" stays a word ("I Am Bread"), and so does a leading number word
     * ("Two Point Hospital").
     */
    public static List<String> tokens(String s) {
        String normalized = SearchTermNormalizer.normalize(s).orElse("");
        if (normalized.isEmpty())
            return List.of();
        List<String> out = new ArrayList<>();
        String[] words = normalized.split(" ");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (ROMAN.containsKey(w) && !(i == 0 && w.equals("i")))
                w = ROMAN.get(w);
            else if (NUMBER_WORDS.containsKey(w) && i > 0)
                w = NUMBER_WORDS.get(w);
            out.add(w);
        }
        return out;
    }

    /** The other way of writing a numeral token, if any: "6" -> "vi", "vi" -> "6". */
    public static String numeralAlternative(String token) {
        for (Map.Entry<String, String> e : ROMAN.entrySet()) {
            if (e.getValue().equals(token))
                return e.getKey();
            if (e.getKey().equals(token))
                return e.getValue();
        }
        return null;
    }

    public static boolean isStopWord(String token) {
        return STOP_WORDS.contains(token);
    }

    private static boolean isNumber(String s) {
        return !s.isEmpty() && s.chars().allMatch(Character::isDigit);
    }

    private static String initials(List<String> words, boolean skipStopWords) {
        StringBuilder sb = new StringBuilder();
        for (String w : words)
            if (!(skipStopWords && STOP_WORDS.contains(w)))
                sb.append(isNumber(w) ? w : w.substring(0, 1));
        return sb.toString();
    }

    private static int editDistance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++)
            prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }
}
