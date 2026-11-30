package com.gamerboxd.gamerboxd.services;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.utilities.GameSearchRanker;

/**
 * Class responsible for translating IGDB game database entries into our own
 * Game model.
 */

@Service
public class IGDBService {

    private static final String FIELDS = "fields name,summary,rating,rating_count,total_rating_count,first_release_date,genres.name,artworks.image_id,platforms.name,cover.image_id,themes.name;";
    private static final int IGDB_MAX_LIMIT = 500; // 500 is the max size. does not mean we get 500 results

    private final RestClient rest;
    private final TwitchTokenService tokens;
    private final String clientId;

    public IGDBService(TwitchTokenService tokens,
            @Value("${IGDB_CLIENT_ID}") String clientId) {
        this.rest = RestClient.builder().baseUrl("https://api.igdb.com/v4").build();
        this.tokens = tokens;
        this.clientId = clientId;
    }

    private <T> T post(String endpoint, String body, ParameterizedTypeReference<T> type) {
        try {
            return send(endpoint, body, type);
        } catch (HttpClientErrorException.Unauthorized e) {
            // An error here means the token is no longer valid
            tokens.invalidate();
            return send(endpoint, body, type);
        } catch (HttpClientErrorException.TooManyRequests e) {
            // we got rate limited :(
            // wait and try again
            try {
                Thread.sleep(1000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(ie);
            }

            return send(endpoint, body, type);

        }
    }

    // IGDB allows 4 requests a second. Remember when the last few started and wait
    // for a free slot, so bursts (a search fans out to several lookups) stay under it.
    private static final int REQUESTS_PER_SECOND = 4;
    private final Deque<Long> recentRequests = new ArrayDeque<>();

    private void awaitRateLimit() {
        synchronized (recentRequests) {
            while (true) {
                long now = System.currentTimeMillis();
                while (!recentRequests.isEmpty() && now - recentRequests.peekFirst() >= 1000)
                    recentRequests.pollFirst();
                if (recentRequests.size() < REQUESTS_PER_SECOND) {
                    recentRequests.addLast(now);
                    return;
                }
                try {
                    recentRequests.wait(1000 - (now - recentRequests.peekFirst()) + 1);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                }
            }
        }
    }

    private <T> T send(String endpoint, String body, ParameterizedTypeReference<T> type) {
        awaitRateLimit();
        return rest.post()
                .uri(endpoint)
                .header("Client-ID", clientId)
                .header("Authorization", "Bearer " + tokens.getToken())
                .contentType(MediaType.TEXT_PLAIN)
                .body(body)
                .retrieve()
                .body(type);
    }

    /**
     * @param name   name of the game to search for.
     * @param limit  number of games to search for.
     * @param offset number of games to skip.
     */
    public List<Game> getSearchResults(String name, int limit) {
        String safe = name.replace("\\", "\\\\").replace("\"", "\\\"");
        String query = "search \"" + safe + "\"; " + FIELDS + " limit " + limit + ";";
        return fetchGames(query);
    }

    /** Returns null if IGDB has no game with this id. */
    public Game getGame(int id) {
        String query = FIELDS + " where id = " + id + ";";
        List<Game> result = fetchGames(query);
        return result.isEmpty() ? null : result.get(0);
    }

    /**
     * Fetch many games in as few IGDB requests as possible. Unknown ids are
     * silently omitted.
     */
    public List<Game> getGames(Collection<Integer> ids) {
        List<Integer> distinct = ids.stream().distinct().toList();
        List<Game> result = new ArrayList<>();

        for (int i = 0; i < distinct.size(); i += IGDB_MAX_LIMIT) {
            List<Integer> chunk = distinct.subList(i, Math.min(i + IGDB_MAX_LIMIT, distinct.size()));
            String idList = chunk.stream().map(String::valueOf).collect(Collectors.joining(","));
            String query = FIELDS + " where id = (" + idList + "); limit " + chunk.size() + ";";
            result.addAll(fetchGames(query));
        }
        return result;
    }

    /**
     * Main games released in the last {@code days} days, most hyped first.
     * Hype (pre-release follows) keeps out the flood of tiny releases.
     */
    public List<Game> getNewReleases(int days, int limit) {
        long now = Instant.now().getEpochSecond();
        long since = now - days * 86_400L;
        String query = FIELDS + " where first_release_date >= " + since + " & first_release_date <= " + now
                + " & cover != null & hypes >= 5 & game_type = 0; sort hypes desc; limit " + limit + ";";
        return fetchGames(query);
    }

    // Main games, standalone expansions, remakes, remasters, expanded games and ports.
    // Leaves out DLC, bundles, mods, episodes, seasons, packs and updates.
    private static final String MAIN_GAMES = "game_type = (0,4,8,9,10,11) & cover != null";
    private static final int CANDIDATES = 50;
    private static final int AUTOCOMPLETE_CANDIDATES = 20;
    private static final String AUTOCOMPLETE_FIELDS = "fields name,rating_count,total_rating_count,first_release_date,cover.image_id;";

    /**
     * Games that might match a search, for {@link GameSearchRanker} to rank. Asks
     * IGDB's own search, then a word-by-word match (prefixes, numerals both ways,
     * alternative names like "GTA") ordered by popularity, and if both come up
     * short, a looser pass on each word's first few letters to survive typos.
     *
     * @param fullSearch false for autocomplete: fewer candidates and no whole-word
     *                   text search (it can't help with half-typed words), so
     *                   suggestions come back fast
     */
    public List<Game> getSearchCandidates(String query, boolean fullSearch) {
        List<String> words = GameSearchRanker.tokens(query).stream()
                .filter(w -> !GameSearchRanker.isStopWord(w))
                .toList();
        if (words.isEmpty())
            return List.of();
        int limit = fullSearch ? CANDIDATES : AUTOCOMPLETE_CANDIDATES;
        // Autocomplete only shows a name, cover and year; skipping the rest makes IGDB answer much faster
        String fields = fullSearch ? FIELDS : AUTOCOMPLETE_FIELDS;

        String sort = "; sort total_rating_count desc; limit " + limit + ";";

        // Independent lookups, so ask IGDB for them at once: its own text search (full
        // search only), alternative names ("GTA", "BotW") and the word-by-word name match
        // Extra lookups only widen the net; if one fails, search with what the rest found
        CompletableFuture<List<Game>> text = fullSearch
                ? CompletableFuture.supplyAsync(() -> fetchGames("search \"" + String.join(" ", words) + "\"; "
                        + fields + " where " + MAIN_GAMES + "; limit " + limit + ";"))
                        .exceptionally(e -> List.of())
                : CompletableFuture.completedFuture(List.of());
        CompletableFuture<List<Game>> aliases = CompletableFuture
                .supplyAsync(() -> byAlternativeName(words, fields, sort))
                .exceptionally(e -> List.of());
        List<Game> byName = fetchGames(fields + " where " + MAIN_GAMES + " & " + allWords(words, false) + sort);

        Map<Integer, Game> found = new LinkedHashMap<>();
        text.join().forEach(g -> found.putIfAbsent(g.getId(), g));
        byName.forEach(g -> found.putIfAbsent(g.getId(), g));
        aliases.join().forEach(g -> found.putIfAbsent(g.getId(), g));

        // Typos: only worth another round trip when the precise passes found nothing usable
        if (GameSearchRanker.rank(query, List.copyOf(found.values())).size() < (fullSearch ? 3 : 1)) {
            try {
                fetchGames(fields + " where " + MAIN_GAMES + " & " + allWords(words, true) + sort)
                        .forEach(g -> found.putIfAbsent(g.getId(), g));
            } catch (RuntimeException e) {
                // keep what we have
            }
        }
        return new ArrayList<>(found.values());
    }

    /**
     * Games with an alternative name starting with the query, e.g. "GTA 5". Looked up
     * on IGDB's alternative_names endpoint, which is far faster than filtering games by it.
     */
    private List<Game> byAlternativeName(List<String> words, String fields, String sort) {
        List<String> phrases = new ArrayList<>(List.of(String.join(" ", words)));
        List<String> swapped = words.stream()
                .map(w -> GameSearchRanker.numeralAlternative(w) == null ? w : GameSearchRanker.numeralAlternative(w))
                .toList();
        if (!swapped.equals(words))
            phrases.add(String.join(" ", swapped)); // "gta 5" also finds "GTA V"
        String where = phrases.stream().map(p -> "name ~ \"" + p + "\"*").collect(Collectors.joining(" | "));

        List<JsonNode> rows = post("/alternative_names", "fields game; where " + where + "; limit 50;",
                new ParameterizedTypeReference<List<JsonNode>>() {
                });
        String ids = rows.stream().filter(r -> r.hasNonNull("game")).map(r -> String.valueOf(r.get("game").asInt()))
                .distinct().collect(Collectors.joining(","));
        if (ids.isEmpty())
            return List.of();
        return fetchGames(fields + " where id = (" + ids + ") & " + MAIN_GAMES + sort);
    }

    /** Every word must appear in the name. Words are a-z0-9 only. */
    private static String allWords(List<String> words, boolean typoTolerant) {
        List<String> clauses = new ArrayList<>();
        for (String w : words) {
            List<String> variants = new ArrayList<>(List.of(w));
            String alt = GameSearchRanker.numeralAlternative(w);
            if (alt != null)
                variants.add(alt);
            List<String> ors = new ArrayList<>();
            for (String v : variants) {
                if (typoTolerant && v.length() >= 5)
                    v = v.substring(0, v.length() >= 7 ? 4 : 3); // "breth" -> "bre"
                // Short words only count at a word start, so "vi" doesn't match "civilization"
                String pattern = v.length() <= 2 ? "\" " + v + "\"" : "\"" + v + "\"";
                ors.add("name ~ *" + pattern + "*");
                if (v.length() <= 2)
                    ors.add("name ~ \"" + v + "\"*");
            }
            clauses.add("(" + String.join(" | ", ors) + ")");
        }
        return String.join(" & ", clauses);
    }

    // used to seed the search suggestion engine
    public List<String> get250MostPopularTitles() {
        List<String> result = new ArrayList<>();

        List<JsonNode> nodes = post("/popularity_primitives",
                "fields game_id, value, popularity_type; sort value desc; limit 250; where popularity_type = 1;",
                new ParameterizedTypeReference<List<JsonNode>>() {
                });

        for (int i = 0; i < nodes.size(); i++) {
            int gameId = nodes.get(i).get("game_id").asInt();
            Game foundGame = getGame(gameId);
            if (foundGame == null)
                continue;
            result.add(foundGame.getName());

            // don't spam IGDB
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break; // still save what we collected so far
            }
        }

        return result;
    }

    public Game getGameBySteamAppId(int appId, String gameName) {
        String query = "fields game; where external_game_source = 1 & uid = \"" + appId + "\"; limit 1;";
        List<JsonNode> nodes = post("/external_games", query,
                new ParameterizedTypeReference<List<JsonNode>>() {
                });

        if (nodes.isEmpty() || !nodes.get(0).hasNonNull("game")) {
            List<Game> searchResults = this.getSearchResults(gameName, 1);
            if (searchResults.size() == 0)
                return null;
            else
                return searchResults.get(0);
        }
        return getGame(nodes.get(0).get("game").asInt());
    }

    private List<Game> fetchGames(String query) {
        List<JsonNode> nodes = post("/games", query,
                new ParameterizedTypeReference<List<JsonNode>>() {
                });
        return nodes.stream().map(this::toGame).toList();
    }

    private Game toGame(JsonNode n) {
        int id = n.get("id").asInt();
        String name = n.hasNonNull("name") ? n.get("name").asString() : null;
        String summary = n.hasNonNull("summary") ? n.get("summary").asString() : null;
        Double rating = n.hasNonNull("rating") ? n.get("rating").asDouble() : null;
        // total_rating_count adds critic scores, so it's the better popularity signal when present
        int numRatings = Math.max(n.path("rating_count").asInt(0), n.path("total_rating_count").asInt(0));

        String releaseDate = null;
        if (n.hasNonNull("first_release_date")) {
            releaseDate = Instant.ofEpochSecond(n.get("first_release_date").asLong())
                    .atZone(ZoneOffset.UTC).toLocalDate().toString(); // e.g. "2017-03-03"
        }

        List<String> genres = new ArrayList<>();
        if (n.hasNonNull("genres")) {
            for (JsonNode g : n.get("genres")) {
                genres.add(g.get("name").asString());
            }
        }

        List<String> artworks = new ArrayList<>();
        if (n.hasNonNull("artworks")) {
            for (JsonNode a : n.get("artworks")) {
                artworks.add("https://images.igdb.com/igdb/image/upload/t_720p/"
                        + a.get("image_id").asString() + ".jpg");
            }
        }

        List<String> platforms = new ArrayList<>();
        if (n.hasNonNull("platforms")) {
            for (JsonNode g : n.get("platforms")) {
                platforms.add(g.get("name").asString());
            }
        }

        String cover = n.hasNonNull("cover")
                ? "https://images.igdb.com/igdb/image/upload/t_cover_big/" + n.get("cover").get("image_id").asString()
                        + ".webp"
                : null;

        List<String> themes = new ArrayList<>();
        if (n.hasNonNull("themes")) {
            for (JsonNode g : n.get("themes")) {
                themes.add(g.get("name").asString());
            }
        }

        return new Game(id, name, summary, releaseDate, rating, numRatings, null, genres, artworks, platforms, cover,
                themes);
    }
}