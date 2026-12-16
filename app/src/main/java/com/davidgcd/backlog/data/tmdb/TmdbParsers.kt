package com.davidgcd.backlog.data.tmdb

import com.davidgcd.backlog.model.CastMember
import com.davidgcd.backlog.model.ActorHit
import com.davidgcd.backlog.model.MediaTitle
import com.davidgcd.backlog.model.PersonFilmography
import com.davidgcd.backlog.model.TitleKey
import com.davidgcd.backlog.model.TitleKind
import com.davidgcd.backlog.model.WatchProvider
import com.davidgcd.backlog.model.Trailer
import com.davidgcd.backlog.model.WatchProviders
import com.davidgcd.backlog.util.TmdbImage
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneOffset

/** One of the user's own TMDB lists (the ones they created on themoviedb.org); the watchlist is not among them. */
data class TmdbUserList(val id: Long, val name: String, val itemCount: Int)

/** A line of a TMDB list: the title, and the user's own rating when the list is "rated" (1–10). */
data class TmdbListItem(val title: MediaTitle, val userRating: Int?)

/**
 * Turns TMDB's JSON into [MediaTitle]s. Pure functions, no network — the part covered by unit tests.
 * TMDB answers in French when asked (`language=fr-FR`), genre names included.
 */
object TmdbParsers {

    fun parseActors(json: String): List<ActorHit> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return results.objects().mapNotNull { person ->
            if (person.optString("known_for_department") != "Acting" || person.optBoolean("adult")) return@mapNotNull null
            val id = person.optLong("id")
            val name = (person.opt("name") as? String)?.trim().orEmpty()
            if (id <= 0 || name.isEmpty()) return@mapNotNull null
            val titles = person.optJSONArray("known_for")?.objects().orEmpty().mapNotNull {
                (it.opt("title") as? String ?: it.opt("name") as? String)?.takeIf(String::isNotBlank)
            }
            ActorHit(id, name, person.opt("profile_path") as? String, titles)
        }.distinctBy { it.id }
    }

    /** `{"genres":[{"id":28,"name":"Action"}]}` → id → name. */
    fun parseGenres(json: String): Map<Int, String> {
        val genres = runCatching { JSONObject(json).optJSONArray("genres") }.getOrNull() ?: return emptyMap()
        return genres.objects().mapNotNull { g ->
            val name = g.optString("name").ifEmpty { null } ?: return@mapNotNull null
            g.optInt("id", -1).takeIf { it >= 0 }?.let { it to name }
        }.toMap()
    }

    fun totalPages(json: String): Int = runCatching { JSONObject(json).optInt("total_pages", 1) }.getOrDefault(1).coerceAtLeast(1)

    /**
     * `results` of a search / chart / watchlist / rated page. [forcedKind] is set for endpoints that
     * only return one kind (their items carry no `media_type`); `/search/multi` passes null and
     * people (`media_type: person`) are dropped.
     */
    fun parseList(json: String, forcedKind: TitleKind?, genreNames: Map<Int, String>): List<TmdbListItem> {
        val results = runCatching { JSONObject(json).optJSONArray("results") }.getOrNull() ?: return emptyList()
        return results.objects().mapNotNull { item ->
            val kind = forcedKind ?: when (item.optString("media_type")) {
                "movie" -> TitleKind.MOVIE
                "tv" -> TitleKind.SERIES
                else -> return@mapNotNull null
            }
            val tmdbId = item.optLong("id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
            val name = (if (kind == TitleKind.SERIES) item.optString("name") else item.optString("title")).trim()
            if (name.isEmpty()) return@mapNotNull null
            val date = item.optString(if (kind == TitleKind.SERIES) "first_air_date" else "release_date").ifEmpty { null }
            val release = parseDate(date)
            TmdbListItem(
                title = MediaTitle(
                    id = TitleKey.of(kind, tmdbId),
                    title = name,
                    kind = kind,
                    year = release?.let { LocalDate.ofEpochDay(it / SECONDS_PER_DAY).year } ?: date?.take(4)?.toIntOrNull(),
                    releaseDate = release,
                    posterUrl = TmdbImage.stored(item.optString("poster_path").ifEmpty { null }),
                    genres = item.optJSONArray("genre_ids")?.let { ids -> (0 until ids.length()).mapNotNull { genreNames[ids.optInt(it, -1)] } } ?: emptyList(),
                    plot = item.optString("overview").ifEmpty { null },
                    rating = item.optDoubleOrNull("vote_average")?.takeIf { item.optInt("vote_count", 1) > 0 },
                ),
                userRating = item.optDoubleOrNull("rating")?.let { Math.round(it).toInt() }?.coerceIn(1, 10),
            )
        }
    }

    /** `/movie/{id}` or `/tv/{id}` with `append_to_response=credits`. */
    /** Le dernier épisode diffusé et le prochain d'une série (`/tv/{id}`) ; null si la réponse est illisible. */
    fun parseEpisodes(json: String): SeriesEpisodes? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        fun JSONObject.episode(): EpisodeInfo? {
            val season = optInt("season_number", -1).takeIf { it >= 0 } ?: return null
            val number = optInt("episode_number", -1).takeIf { it >= 1 } ?: return null
            return EpisodeInfo(season, number, parseDate(optString("air_date").ifEmpty { null }), optString("name").ifEmpty { null })
        }
        return SeriesEpisodes(
            o.optJSONObject("last_episode_to_air")?.episode(),
            o.optJSONObject("next_episode_to_air")?.episode(),
            o.optInt("number_of_seasons", 0).takeIf { it > 0 },
        )
    }

    fun parseDetails(json: String, kind: TitleKind): MediaTitle? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val tmdbId = o.optLong("id", -1).takeIf { it >= 0 } ?: return null
        val name = (if (kind == TitleKind.SERIES) o.optString("name") else o.optString("title")).trim()
        if (name.isEmpty()) return null
        val date = o.optString(if (kind == TitleKind.SERIES) "first_air_date" else "release_date").ifEmpty { null }
        val release = parseDate(date)
        val credits = o.optJSONObject("credits")
        val directors = if (kind == TitleKind.SERIES) {
            o.optJSONArray("created_by")?.objects()?.mapNotNull { it.optString("name").ifEmpty { null } }
        } else {
            credits?.optJSONArray("crew")?.objects()?.filter { it.optString("job") == "Director" }?.mapNotNull { it.optString("name").ifEmpty { null } }
        }
        val runtime = if (kind == TitleKind.SERIES) {
            o.optJSONArray("episode_run_time")?.let { if (it.length() > 0) it.optInt(0) else null }
        } else {
            o.optInt("runtime", 0)
        }?.takeIf { it > 0 }
        return MediaTitle(
            id = TitleKey.of(kind, tmdbId),
            title = name,
            kind = kind,
            year = release?.let { LocalDate.ofEpochDay(it / SECONDS_PER_DAY).year } ?: date?.take(4)?.toIntOrNull(),
            releaseDate = release,
            posterUrl = TmdbImage.stored(o.optString("poster_path").ifEmpty { null }),
            genres = o.optJSONArray("genres")?.objects()?.mapNotNull { it.optString("name").ifEmpty { null } } ?: emptyList(),
            plot = o.optString("overview").ifEmpty { null },
            rating = o.optDoubleOrNull("vote_average")?.takeIf { o.optInt("vote_count", 1) > 0 },
            runtimeMinutes = runtime,
            directors = directors?.takeIf { it.isNotEmpty() }?.joinToString(", "),
            cast = credits?.optJSONArray("cast")?.objects()?.mapNotNull { it.optString("name").ifEmpty { null } }?.take(6)?.takeIf { it.isNotEmpty() }?.joinToString(", "),
        )
    }

    /**
     * The people of a `/movie|tv/{id}?append_to_response=credits` answer, with their photos:
     * directors (the creators for a series) first, then the [maxCast] top-billed actors.
     */
    fun parseCredits(json: String, kind: TitleKind, maxCast: Int = 12): List<CastMember> {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return emptyList()
        val credits = o.optJSONObject("credits")
        val directorObjects = if (kind == TitleKind.SERIES) {
            o.optJSONArray("created_by")?.objects()
        } else {
            credits?.optJSONArray("crew")?.objects()?.filter { it.optString("job") == "Director" }
        }.orEmpty()
        fun JSONObject.photo() = optString("profile_path").ifEmpty { null }
        fun JSONObject.personId() = optLong("id", -1).takeIf { it >= 0 }
        val directors = directorObjects.mapNotNull { d ->
            d.optString("name").ifEmpty { null }?.let { CastMember(it, null, d.photo(), isDirector = true, personId = d.personId()) }
        }.distinctBy { it.name }
        val actors = credits?.optJSONArray("cast")?.objects().orEmpty().mapNotNull { a ->
            a.optString("name").ifEmpty { null }?.let { CastMember(it, a.optString("character").ifEmpty { null }, a.photo(), isDirector = false, personId = a.personId()) }
        }.take(maxCast)
        return directors + actors
    }

    /**
     * `/person/{id}?append_to_response=combined_credits`: the films & séries the person acted in
     * ([asDirector] false) or directed ([asDirector] true), newest first, each title once.
     * Talk shows and news (where people only appear as themselves) are left out of the acting list.
     */
    fun parsePersonFilmography(json: String, asDirector: Boolean, genreNames: Map<Int, String>): PersonFilmography? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val name = o.optString("name").ifEmpty { null } ?: return null
        val combined = o.optJSONObject("combined_credits")
        val entries = if (asDirector) {
            combined?.optJSONArray("crew")?.objects()?.filter { it.optString("job") == "Director" }
        } else {
            combined?.optJSONArray("cast")?.objects()?.filterNot { e ->
                e.optJSONArray("genre_ids")?.let { ids -> (0 until ids.length()).any { ids.optInt(it) in NON_FICTION_GENRES } } == true
            }
        }.orEmpty()
        val unique = entries
            .filter { it.optString("media_type") == "movie" || it.optString("media_type") == "tv" }
            .distinctBy { it.optString("media_type") + ":" + it.optLong("id", -1) }
        val titles = parseList(JSONObject().put("results", JSONArray(unique)).toString(), forcedKind = null, genreNames = genreNames)
            .map { it.title }
            .sortedWith(compareByDescending<MediaTitle> { it.releaseDate != null }.thenByDescending { it.releaseDate ?: 0L })
        return PersonFilmography(name, o.optString("profile_path").ifEmpty { null }, titles)
    }

    /**
     * `/movie|tv/{id}/watch/providers`: the offers for [region], or null when TMDB has none for it.
     * "free" and "ads" (free with advertising) are one list here; each list is ordered by TMDB's display priority.
     */
    fun parseWatchProviders(json: String, region: String): WatchProviders? {
        val entry = runCatching { JSONObject(json).optJSONObject("results")?.optJSONObject(region) }.getOrNull() ?: return null
        fun providers(key: String): List<WatchProvider> =
            (entry.optJSONArray(key)?.objects() ?: emptyList())
                .sortedBy { it.optInt("display_priority", Int.MAX_VALUE) }
                .mapNotNull { p ->
                    val id = p.optInt("provider_id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
                    val name = p.optString("provider_name").ifEmpty { null } ?: return@mapNotNull null
                    WatchProvider(id, name, TmdbImage.logo(p.optString("logo_path").ifEmpty { null }))
                }
        val result = WatchProviders(
            link = entry.optString("link").ifEmpty { null },
            subscription = providers("flatrate"),
            rent = providers("rent"),
            buy = providers("buy"),
            free = (providers("free") + providers("ads")).distinctBy { it.id },
        )
        return result.takeUnless { it.isEmpty }
    }

    /**
     * `/movie|tv/{id}/videos`: the best YouTube trailer — French first, then any other language
     * (original version) — official ones before the rest; null when TMDB lists none.
     */
    fun parseTrailer(json: String): Trailer? {
        val videos = runCatching { JSONObject(json).optJSONArray("results")?.objects() }.getOrNull() ?: return null
        return videos
            .filter { it.optString("site") == "YouTube" && it.optString("type") == "Trailer" && it.optString("key").isNotEmpty() }
            .sortedWith(
                compareByDescending<JSONObject> { it.optString("iso_639_1") == "fr" }
                    .thenByDescending { it.optBoolean("official", false) }
                    .thenByDescending { it.optString("iso_639_1") == "en" },
            )
            .firstOrNull()
            ?.let { Trailer(it.optString("key"), isFrench = it.optString("iso_639_1") == "fr") }
    }

    /**
     * A v4 `/list/{id}/items` answer: `{"success":true,"results":[{"media_type":"tv","media_id":1,"success":false}]}`.
     * True only when the call and every item went through; an answer without `results` relies on `success` alone.
     */
    fun parseV4ItemsSuccess(json: String): Boolean {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (!o.optBoolean("success", false)) return false
        val results = o.optJSONArray("results") ?: return true
        return results.objects().all { it.optBoolean("success", false) }
    }

    /** `{"request_token":"…"}` / `{"session_id":"…"}` style single-string fields. */
    fun stringField(json: String, field: String): String? =
        runCatching { JSONObject(json).optString(field).ifEmpty { null } }.getOrNull()

    /** `/account/{id}/lists` → the lists, in TMDB's order; entries without an id or a name are dropped. */
    fun parseUserLists(json: String): List<TmdbUserList> {
        val results = runCatching { JSONObject(json).optJSONArray("results") }.getOrNull() ?: return emptyList()
        return results.objects().mapNotNull { o ->
            val id = o.optLong("id", -1).takeIf { it > 0 } ?: return@mapNotNull null
            val name = o.optString("name").trim().ifEmpty { return@mapNotNull null }
            TmdbUserList(id, name, o.optInt("item_count", 0))
        }
    }

    /** `/{movie|tv}/{id}/account_states` → is the title in the user's watchlist? */
    fun parseInWatchlist(json: String): Boolean = runCatching { JSONObject(json).optBoolean("watchlist", false) }.getOrDefault(false)

    /** `/list/{id}` → the keys (`movie:603`, `tv:1396`) of the titles on one page of that list; people and junk are skipped. */
    fun parseListItemKeys(json: String): Set<String> = listItems(json).mapNotNull { o ->
        val id = o.optLong("id", -1).takeIf { it > 0 } ?: return@mapNotNull null
        "${TitleKey.prefix(if (o.optString("media_type") == "tv") TitleKind.SERIES else TitleKind.MOVIE)}:$id"
    }.toSet()

    /** `/list/{id}` → the titles of one page of that list, films and series alike. */
    fun parseListTitles(json: String, genreNames: Map<Int, String>): List<MediaTitle> =
        parseList(JSONObject().put("results", JSONArray(listItems(json))).toString(), forcedKind = null, genreNames = genreNames).map { it.title }

    /**
     * The `items` of a list page, each with a `media_type` (`movie` / `tv`). Some answers omit it: a film has a `title`
     * or a `release_date`, a series a `first_air_date` or a `name`; people and unreadable entries are dropped.
     */
    private fun listItems(json: String): List<JSONObject> {
        val items = runCatching { JSONObject(json).optJSONArray("items") }.getOrNull() ?: return emptyList()
        return items.objects().mapNotNull { o ->
            if (o.optLong("id", -1) <= 0) return@mapNotNull null
            val type = when (o.optString("media_type")) {
                "movie", "tv" -> o.optString("media_type")
                "" -> when {
                    o.has("title") || o.has("release_date") -> "movie"
                    o.has("first_air_date") || (o.has("name") && !o.has("known_for_department")) -> "tv"
                    else -> return@mapNotNull null
                }
                else -> return@mapNotNull null
            }
            o.put("media_type", type)
        }
    }

    /** `/account` → id + username. */
    fun parseAccount(json: String): Pair<Long, String?>? {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val id = o.optLong("id", -1).takeIf { it >= 0 } ?: return null
        return id to o.optString("username").ifEmpty { null }
    }

    /** `2010-07-16` (or `2010-7-6`) → UTC epoch seconds; a bare year, blank or garbage → null. */
    fun parseDate(text: String?): Long? {
        val parts = text?.trim()?.split('-') ?: return null
        if (parts.size != 3) return null
        val (y, m, d) = parts.map { it.toIntOrNull() ?: return null }
        return runCatching { LocalDate.of(y, m, d).atStartOfDay().toEpochSecond(ZoneOffset.UTC) }.getOrNull()
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONObject.optDoubleOrNull(key: String): Double? = if (has(key) && !isNull(key)) optString(key).toDoubleOrNull() else null

    private const val SECONDS_PER_DAY = 86_400L

    /** TMDB genre ids of news (10763) and talk shows (10767). */
    private val NON_FICTION_GENRES = setOf(10763, 10767)
}

/** Un épisode d'une série : numéroté `S02E05`, avec sa date de diffusion (UTC, secondes) quand TMDB la connaît. */
data class EpisodeInfo(val season: Int, val number: Int, val airDate: Long?, val name: String?) {
    val label: String get() = "S%02dE%02d".format(season, number)
}

data class SeriesEpisodes(val last: EpisodeInfo?, val next: EpisodeInfo?, val seasons: Int? = null)

/** Quand prévenir d'un nouvel épisode : diffusé tout récemment, et pas déjà annoncé. */
object EpisodeRules {
    const val RECENT_DAYS = 3L
    private const val DAY_SECONDS = 86_400L

    fun shouldNotify(last: EpisodeInfo?, lastNotifiedLabel: String?, nowEpochSeconds: Long): Boolean {
        last ?: return false
        val aired = last.airDate ?: return false
        if (last.label == lastNotifiedLabel) return false
        val ageDays = (nowEpochSeconds - aired) / DAY_SECONDS
        return aired <= nowEpochSeconds + DAY_SECONDS && ageDays <= RECENT_DAYS
    }
}
