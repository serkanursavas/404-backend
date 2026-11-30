package com.squad.squad.service.impl;

import com.squad.squad.dto.PersonaCategoryChampionDTO;
import com.squad.squad.dto.PersonaLeaderboardEntryDTO;
import com.squad.squad.dto.PlayerDTO;
import com.squad.squad.dto.PlayerPersonaDTO;
import com.squad.squad.dto.TopListProjection;
import com.squad.squad.dto.TopListsDTO;
import com.squad.squad.dto.season.SeasonPlayerSummaryDTO;
import com.squad.squad.entity.Game;
import com.squad.squad.entity.Roster;
import com.squad.squad.enums.TeamColor;
import com.squad.squad.repository.RosterRepository;
import com.squad.squad.repository.SeasonStatsRepository;
import com.squad.squad.service.BaseSquadService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Sezona göre istatistikler (kullanıcı kararı 30 Kas 2026, ~/futza/dokumler/sezon-plani.md). seasonId null = tüm zamanlar.
 * Kontrolörler sezon verilmeyince eski servis metotlarını çağırır (davranış aynı); personalar her durumda buradan
 * (maç sayısıyla) gelir.
 */
@Service
public class SeasonStatsService extends BaseSquadService {

    /** Sezonun puan sıralaması eşiği: oylanmış maçların en az %40'ında oynamış olmak. */
    public static final double RATING_MIN_SHARE = 0.40;
    static final int LIST_LIMIT = 10;
    static final int DUO_LIMIT = 5;

    private final SeasonService seasonService;
    private final SeasonStatsRepository stats;
    private final RosterRepository rosterRepository;

    public SeasonStatsService(SeasonService seasonService, SeasonStatsRepository stats, RosterRepository rosterRepository) {
        this.seasonService = seasonService;
        this.stats = stats;
        this.rosterRepository = rosterRepository;
    }

    private SeasonService.Range range(Integer seasonId) {
        return seasonService.range(seasonId, getSquadId());
    }

    public Page<Game> games(Integer seasonId, Pageable pageable) {
        SeasonService.Range r = range(seasonId);
        return stats.findAllBySquadIdAndDateTimeGreaterThanEqualAndDateTimeLessThanOrderByDateTimeDesc(
                getSquadId(), r.from(), r.to(), pageable);
    }

    public List<TopListsDTO> topScorers(Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        return stats.topScorers(getSquadId(), r.from(), r.to(), LIST_LIMIT).stream().map(row -> {
            TopListsDTO dto = new TopListsDTO((Integer) row[0], (String) row[1], (String) row[2],
                    ((Number) row[4]).longValue(), ((Number) row[5]).longValue());
            dto.setPosition((String) row[3]);
            return dto;
        }).toList();
    }

    /** Sezonun puan sıralaması: maç puanı ortalaması, oylanmış maçların ≥%40'ında oynayanlar. */
    public List<TopListsDTO> topRated(Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        int minGames = minGamesForRating(stats.countVotedGames(getSquadId(), r.from(), r.to()));
        return stats.ratings(getSquadId(), r.from(), r.to()).stream()
                .filter(row -> ((Number) row[5]).intValue() >= minGames)
                .limit(LIST_LIMIT)
                .map(row -> {
                    TopListsDTO dto = new TopListsDTO((Integer) row[0], (String) row[1], (String) row[2],
                            round2(((Number) row[4]).doubleValue()), ((Number) row[5]).longValue());
                    dto.setPosition((String) row[3]);
                    return dto;
                }).toList();
    }

    public static int minGamesForRating(long votedGames) {
        return (int) Math.max(1, Math.ceil(votedGames * RATING_MIN_SHARE));
    }

    /** Efsane ikililer: en çok aynı takımda oynayanlar, bir oyuncu bir kez (eski PlayerServiceImpl kuralı). */
    public List<TopListProjection> legendaryDuos(Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        return pickDisjoint(stats.legendaryDuos(getSquadId(), r.from(), r.to()), Set.of());
    }

    /** Rakip ikililer: en az birinin en çok karşılaştığı rakip; efsane ikililer ve kullanılmış oyuncular hariç. */
    public List<TopListProjection> rivalDuos(Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        Set<Set<Integer>> legendary = new HashSet<>();
        for (TopListProjection d : legendaryDuos(seasonId)) legendary.add(Set.of(d.getPlayer1Id(), d.getPlayer2Id()));

        List<TopListProjection> raw = stats.rivalDuos(getSquadId(), r.from(), r.to());
        Map<Integer, Integer> best = new HashMap<>(); // oyuncu → en çok karşılaştığı sayı (sorgudaki rn = 1)
        for (TopListProjection d : raw) {
            best.merge(d.getPlayer1Id(), d.getGamesAgainst(), Math::max);
            best.merge(d.getPlayer2Id(), d.getGamesAgainst(), Math::max);
        }
        List<TopListProjection> topForSomeone = raw.stream()
                .filter(d -> d.getGamesAgainst().equals(best.get(d.getPlayer1Id()))
                        || d.getGamesAgainst().equals(best.get(d.getPlayer2Id())))
                .toList();
        return pickDisjoint(topForSomeone, legendary);
    }

    private static List<TopListProjection> pickDisjoint(List<TopListProjection> ordered, Set<Set<Integer>> skipPairs) {
        List<TopListProjection> out = new ArrayList<>();
        Set<Integer> used = new HashSet<>();
        for (TopListProjection d : ordered) {
            if (skipPairs.contains(Set.of(d.getPlayer1Id(), d.getPlayer2Id()))) continue;
            if (used.contains(d.getPlayer1Id()) || used.contains(d.getPlayer2Id())) continue;
            out.add(d);
            used.add(d.getPlayer1Id());
            used.add(d.getPlayer2Id());
            if (out.size() >= DUO_LIMIT) break;
        }
        return out;
    }

    public List<PersonaCategoryChampionDTO> personaCategoryChampions(Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        return stats.personaCategoryChampions(getSquadId(), r.from(), r.to()).stream()
                .map(row -> new PersonaCategoryChampionDTO((String) row[0], (Integer) row[1], (String) row[2],
                        (String) row[3], (String) row[4], ((Number) row[5]).intValue()))
                .toList();
    }

    public List<PersonaLeaderboardEntryDTO> personaLeaderboard(Integer personaId, Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        return stats.personaLeaderboard(personaId, getSquadId(), r.from(), r.to()).stream()
                .map(row -> new PersonaLeaderboardEntryDTO((Integer) row[0], (String) row[1], (String) row[2],
                        (String) row[3], ((Number) row[4]).intValue()))
                .toList();
    }

    public List<PlayerPersonaDTO> playerPersonas(Integer playerId, Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        return stats.playerTopPersonas(playerId, getSquadId(), r.from(), r.to()).stream()
                .map(row -> persona((Integer) row[0], (String) row[1], (String) row[2], (String) row[3], ((Number) row[4]).intValue()))
                .toList();
    }

    /** Oyuncu listesi için: herkesin tüm zamanlar ilk 3 personası (maç sayısıyla), tek sorgu. */
    public Map<Integer, List<PlayerPersonaDTO>> squadPersonas() {
        SeasonService.Range r = SeasonService.Range.ALL;
        Map<Integer, List<PlayerPersonaDTO>> out = new HashMap<>();
        for (Object[] row : stats.squadPersonaCounts(getSquadId(), r.from(), r.to())) {
            List<PlayerPersonaDTO> list = out.computeIfAbsent((Integer) row[0], k -> new ArrayList<>());
            if (list.size() < 3) {
                list.add(persona((Integer) row[1], (String) row[2], (String) row[3], (String) row[4], ((Number) row[5]).intValue()));
            }
        }
        return out;
    }

    private static PlayerPersonaDTO persona(Integer id, String name, String description, String category, int count) {
        PlayerPersonaDTO dto = new PlayerPersonaDTO();
        dto.setPersonaId(id);
        dto.setPersonaName(name);
        dto.setPersonaDescription(description);
        dto.setCategory(category);
        dto.setCount(count);
        return dto;
    }

    /** Oyuncu ayrıntısındaki karneyi sezonla değiştirir (puan = sezon maç puanı ortalaması, yoksa null). */
    public void applySeason(PlayerDTO dto, Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        Integer squadId = getSquadId();
        Integer playerId = dto.getId();
        dto.setTotalGoals((int) stats.countGoals(playerId, squadId, r.from(), r.to()));
        dto.setMvpCount((int) stats.countMvps(playerId, squadId, r.from(), r.to()));

        int wins = 0, draws = 0, losses = 0, games = 0, rated = 0;
        double ratingSum = 0;
        for (Roster roster : rosterRepository.findPlayedRostersWithGameForPlayer(playerId, squadId)) {
            Game game = roster.getGame();
            if (game.getDateTime().isBefore(r.from()) || !game.getDateTime().isBefore(r.to())) continue;
            games++;
            int home = game.getHomeTeamScore() == null ? 0 : game.getHomeTeamScore();
            int away = game.getAwayTeamScore() == null ? 0 : game.getAwayTeamScore();
            boolean black = TeamColor.fromString(roster.getTeamColor()) == TeamColor.BLACK;
            int mine = black ? home : away, theirs = black ? away : home;
            if (mine > theirs) wins++;
            else if (mine == theirs) draws++;
            else losses++;
            if (game.isVoted() && roster.getRating() > 0) {
                ratingSum += roster.getRating();
                rated++;
            }
        }
        dto.setGamesPlayed(games);
        dto.setWins(wins);
        dto.setDraws(draws);
        dto.setLosses(losses);
        dto.setRating(rated > 0 ? round2(ratingSum / rated) : null);
        dto.setPersonas(playerPersonas(playerId, seasonId));
    }

    public List<SeasonPlayerSummaryDTO> playerSummary(Integer seasonId) {
        SeasonService.Range r = range(seasonId);
        return stats.playerSummary(getSquadId(), r.from(), r.to()).stream()
                .map(row -> new SeasonPlayerSummaryDTO((Integer) row[0], ((Number) row[1]).intValue(),
                        ((Number) row[2]).intValue(), row[3] == null ? null : round2(((Number) row[3]).doubleValue()),
                        ((Number) row[4]).intValue()))
                .toList();
    }

    static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
