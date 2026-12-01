package com.gamerboxd.gamerboxd.services;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.gamerboxd.gamerboxd.models.Game;
import com.gamerboxd.gamerboxd.utilities.GameSearchRanker;
import com.gamerboxd.gamerboxd.repositories.GameRepository;

@Service
public class GameService {
    private final GameRepository gameRepository;
    private final IGDBService igdbService;

    public GameService(GameRepository gameRepository, IGDBService igdbService) {
        this.gameRepository = gameRepository;
        this.igdbService = igdbService;
    }

    /**
     * Look up a {@code Game} by ID and get back our cached copy if we have one;
     * otherwise get a copy fetched from IGDBService and cache it.
     * 
     * @param igdbID The game's id on IGDB (Should be the same id in the db).
     * @return The game, or empty if this igdbID associates with nothing.
     * @throws IllegalStateException if the fetched game from IGDB has a
     *                               differing id from the provided igdbID.
     */
    public Optional<Game> getGameByID(int igdbID) {
        Optional<Game> cachedGame = gameRepository.findById(igdbID);
        if (cachedGame.isPresent()) {
            return cachedGame;
        }

        Game fetchedGame = igdbService.getGame(igdbID);
        if (fetchedGame == null) {
            return Optional.empty();
        }

        if (fetchedGame.getId() != igdbID) {
            throw new IllegalStateException(
                    "GameService::getGame: IGDB returned game id " + fetchedGame.getId() +
                            " for requested id " + igdbID);
        }

        return Optional.of(gameRepository.save(fetchedGame));
    }

    /**
     * Look up a {@code Game} by it's Steam app ID, fetches it from IGDB and caches
     * it. If the game is already cached, return that cached copy and do nothing
     * else.
     * Should only be called when the user links their library.
     * 
     * @param steamID  The game's Steam app id.
     * @param gameName The name of the game, used if title doesn't have a Steam ID
     *                 on IGDB
     * @return The game, or empty if this steam app ID associates with nothing.
     */
    public Optional<Game> getGameBySteamAppID(int steamID, String gameName) {
        Game fetchedGame = igdbService.getGameBySteamAppId(steamID, gameName);
        if (fetchedGame == null) {
            return Optional.empty();
        }

        Optional<Game> cachedGame = gameRepository.findById(fetchedGame.getId());
        if (cachedGame.isPresent()) {
            return cachedGame;
        }

        return Optional.of(gameRepository.save(fetchedGame));
    }

    /**
     * - A wrapper function for the IGDBService function. <br>
     * - Use for searching the IGDB database for a game by name. <br>
     * - Skips the cache to make sure results are unified. <br>
     * - Merges in the cached Gamerboxd ratings, as IGDB knows nothing about them.
     * 
     * @param name  the name of the game you want to search.
     * @param limit maximum number of search results you want back */
    /** Best matches for a typed name, most likely first. See {@link GameSearchRanker}. */
    public List<Game> getSearchResultsByName(String name, int limit) {
        List<Game> results = GameSearchRanker.rank(name, igdbService.getSearchCandidates(name, true)).stream()
                .limit(limit)
                .toList();

        List<Integer> ids = results.stream().map(Game::getId).toList();
        Map<Integer, Game> cached = gameRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Game::getId, Function.identity()));

        return results.stream().map(g -> {
            Game c = cached.get(g.getId());
            if (c == null) {
                return g;
            }
            return new Game(g.getId(), g.getName(), g.getSummary(), g.getReleaseDate(),
                    g.getRatingIGDB(), g.getNumRatingsIGDB(), c.getRatingGamerboxd(),
                    g.getGenres(), g.getArtworkLinks(), g.getPlatforms(), g.getCoverLink(), g.getThemes());
        }).toList();
    }

    private static final int SUGGESTIONS = 6;
    private static final int SUGGESTION_CACHE_SIZE = 500;
    // Autocomplete fires on nearly every keystroke; most prefixes repeat, so keep recent answers
    private final Map<String, List<Game>> suggestionCache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Game>> eldest) {
                    return size() > SUGGESTION_CACHE_SIZE;
                }
            });

    /** Likely games for a half-typed search, most popular first. */
    public List<Game> getSuggestions(String query) {
        String key = String.join(" ", GameSearchRanker.tokens(query));
        if (key.isEmpty())
            return List.of();
        List<Game> cached = suggestionCache.get(key);
        if (cached != null)
            return cached;
        List<Game> games = GameSearchRanker.rank(query, igdbService.getSearchCandidates(query, false)).stream()
                .limit(SUGGESTIONS)
                .toList();
        suggestionCache.put(key, games);
        return games;
    }

    /** 
     * List of games by popularity (from number of igdb ratings). 
     * @param games games to sort. 
     * @param ascending least to most popular. */
    public List<Game> sortByPopularity(List<Game> games, boolean ascending) {
        Comparator<Game> comparator = Comparator.comparingInt(Game::getNumRatingsIGDB);
        return games.stream().sorted(ascending ? comparator : comparator.reversed()).toList();
    }

    /** 
     * List of games by release date.
     * @param games to sort.
     * @param ascending oldest -> newest */
    public List<Game> sortByReleaseDate(List<Game> games, boolean ascending) {
        Comparator<String> direction = ascending 
                                     ? Comparator.naturalOrder() 
                                     : Comparator.reverseOrder();

        return games.stream()
                .sorted(Comparator.comparing(Game::getReleaseDate, Comparator.nullsLast(direction)))
                .toList();
    }

    /**
     *  List of games by rating, tie break with igdb rating 
     * @param games games to sort.
     * @param ascending sorted from lowest to highest */
    public List<Game> sortByRating(List<Game> games, boolean ascending) {
        Comparator<Double> dir = Comparator.nullsLast(ascending
                               ? Comparator.<Double>naturalOrder()
                               : Comparator.<Double>reverseOrder());

        return games.stream()
                .sorted(Comparator.comparing(Game::getRatingGamerboxd, dir)
                        .thenComparing(Game::getRatingIGDB, dir))
                .toList();
    }

    public List<Game> removeMatureGames(List<Game> games) {
        return games.stream()
                .filter(g -> g.getThemes() == null
                        || g.getThemes().stream().noneMatch("Erotic"::equalsIgnoreCase))
                .toList();
    }

    /**
     * @param games A list of games 
     * @return A list of genres that are contained in the games, sorted by appearance count.
     */
    public List<String> getGenres(List<Game> games) {
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (Game game : games) {
            if (game.getGenres() == null) {
                continue;
            }

            for (String genre : new LinkedHashSet<>(game.getGenres())) {
                counts.merge(genre, 1, Integer::sum);
            }
        }

        return counts.entrySet().stream()
            .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
            .map(Map.Entry::getKey)
            .collect(Collectors.toList());
    }

    /**
     * @param games A list of games, ideally as close to the amount of games as the IGDB limit.
     * @param genre The genres we want to keep. Remove a game from the list if it doesnt include all of the genres in `genre`.
     * @return a new List of games that have every genre in genres.
     */
    public List<Game> filterByGenre(List<Game> games, List<String> genres) {
        if (genres == null || genres.isEmpty()) {
            return games;
        }

        return games.stream()
                .filter(game -> game.getGenres() != null
                        && new HashSet<>(game.getGenres()).containsAll(genres))
                .toList();
    }
    
    /**
     * Iteratively update the id's associated `Game`'s ratingGamerboxd using:
     * 
     * <pre>
     *  New Average = Old Average + (x - Old Average)/(n + 1)
     * </pre>
     * 
     * @param igdbID The game's id on IGDB (Should be the same id in the db).
     * @param rating The star rating in [0, 5] (star rating).
     * @param adding Choice whether to add rating to total or remove it
     * @exception IllegalArgumentException for `rating` not in desired range.
     * @exception IllegalArgumentException for bad `igdbId`. */
    public void updateGameRating(int igdbID, int rating, boolean adding) {
        if (rating < 0 || rating > 5) {
            throw new IllegalArgumentException(
                    "GameService::updateGameRating: parameter `rating` " +
                            "must be between 0 and 5. Got: " + rating + ".");
        }

        Game game = getGameByID(igdbID).orElseThrow(() -> new IllegalArgumentException(
                "GameService::updateGameRatin: parameter `igdbId` " +
                        "doesn't map to any associated `Game`. Got: " + igdbID + "."));

        if (adding) {
            game.updateRatingGamerboxd(rating);
        } else {
            game.removeRatingGamerboxd(rating);
        }
        gameRepository.save(game);
    }

    public Map<Integer, Game> getGamesByIDs(Collection<Integer> igdbIDs) {
        List<Integer> ids = igdbIDs.stream().distinct().toList();

        Map<Integer, Game> games = gameRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Game::getId, Function.identity()));

        List<Integer> missing = ids.stream().filter(id -> !games.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            // ideally ONE IGDB request: where id = (1,2,3,...)
            List<Game> fetched = igdbService.getGames(missing); // new method
            gameRepository.saveAll(fetched).forEach(g -> games.put(g.getId(), g));
        }
        return games;
    }

    /** Covers for the home page collage: games we already have cached, so no IGDB request. */
    public List<Game> getCollageGames() {
        return gameRepository.findTop36ByCoverLinkNotNullOrderByNumRatingsGamerboxdDescIdAsc();
    }

    /** Enough cover tiles to fill the hero wall, in a fresh random order on every load. */
    public List<Game> getCollageTiles() {
        return collageTiles(getCollageGames(), 72, new Random());
    }

    /**
     * {@code count} tiles drawn at random from {@code games}. Each pick skips the
     * last few covers placed, so the same game never sits next to itself, and the
     * wall never lines up into rows that repeat the same order.
     */
    static List<Game> collageTiles(List<Game> games, int count, Random random) {
        if (games.isEmpty())
            return List.of();
        int gap = Math.min(games.size() / 2, 16); // how many recent tiles a pick must differ from
        List<Game> tiles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            List<Game> recent = tiles.subList(Math.max(0, tiles.size() - gap), tiles.size());
            List<Game> choices = games.stream().filter(g -> !recent.contains(g)).toList();
            tiles.add(choices.get(random.nextInt(choices.size())));
        }
        return tiles;
    }

    public Map<Integer, String> getGameNames(Collection<Integer> gameIds) {
        List<Integer> ids = gameIds.stream().distinct().toList();

        Map<Integer, String> names = gameRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Game::getId, Game::getName));

        for (int id : ids) {
            if (!names.containsKey(id)) {
                getGameByID(id).ifPresent(g -> names.put(id, g.getName()));
            }
        }
        return names;
    }

}
