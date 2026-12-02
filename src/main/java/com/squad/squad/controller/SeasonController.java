package com.squad.squad.controller;

import com.squad.squad.context.GroupContext;
import com.squad.squad.dto.season.SeasonAwardDTO;
import com.squad.squad.dto.season.SeasonDTO;
import com.squad.squad.entity.Player;
import com.squad.squad.entity.SeasonAward;
import com.squad.squad.repository.PlayerRepository;
import com.squad.squad.repository.SeasonAwardRepository;
import org.springframework.web.bind.annotation.PathVariable;
import java.util.Comparator;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.squad.squad.dto.season.SeasonPlayerSummaryDTO;
import com.squad.squad.service.impl.SeasonStatsService;
import org.springframework.web.bind.annotation.RequestParam;
import com.squad.squad.entity.Season;
import com.squad.squad.service.impl.SeasonService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/seasons")
public class SeasonController {

    private final SeasonService seasonService;
    private final SeasonStatsService seasonStats;
    private final SeasonAwardRepository awardRepository;
    private final PlayerRepository playerRepository;

    public SeasonController(SeasonService seasonService, SeasonStatsService seasonStats,
                            SeasonAwardRepository awardRepository, PlayerRepository playerRepository) {
        this.seasonService = seasonService;
        this.seasonStats = seasonStats;
        this.awardRepository = awardRepository;
        this.playerRepository = playerRepository;
    }

    /** Şampiyonlar: ekibin bütün sezon ödülleri, yeni sezondan eskiye. */
    @GetMapping("/awards")
    public List<SeasonAwardDTO> awards() {
        return awardsOf(GroupContext.getCurrentGroupId(), null);
    }

    /** Oyuncunun kupaları (profil rozetleri), yeni sezondan eskiye; ikili ödülde ortak olduğu da dahil. */
    @GetMapping("/trophies/{playerId}")
    public List<SeasonAwardDTO> trophies(@PathVariable Integer playerId) {
        return awardsOf(GroupContext.getCurrentGroupId(), playerId);
    }

    private List<SeasonAwardDTO> awardsOf(Integer squadId, Integer playerId) {
        Map<Integer, Season> seasons = seasonService.list(squadId).stream()
                .collect(Collectors.toMap(Season::getId, Function.identity()));
        if (seasons.isEmpty()) return List.of();
        Map<Integer, Player> players = playerRepository.findBySquadId(squadId).stream()
                .collect(Collectors.toMap(Player::getId, Function.identity()));
        return awardRepository.findBySeasonIdIn(List.copyOf(seasons.keySet())).stream()
                .filter(a -> playerId == null || playerId.equals(a.getPlayerId()) || playerId.equals(a.getPartnerPlayerId()))
                .sorted(Comparator.comparing((SeasonAward a) -> seasons.get(a.getSeasonId()).getStartDate()).reversed()
                        .thenComparing(a -> a.getType().ordinal())
                        .thenComparing(a -> a.getCategory() == null ? "" : a.getCategory())
                        .thenComparing(SeasonAward::getId))
                .map(a -> {
                    Season s = seasons.get(a.getSeasonId());
                    Player p = players.get(a.getPlayerId());
                    Player q = a.getPartnerPlayerId() == null ? null : players.get(a.getPartnerPlayerId());
                    return new SeasonAwardDTO(s.getId(), s.getName(), s.getStartDate(), a.getType().name(), a.getCategory(),
                            a.getPlayerId(), p == null ? null : p.getName(), p == null ? null : p.getSurname(),
                            a.getPartnerPlayerId(), q == null ? null : q.getName(), q == null ? null : q.getSurname(),
                            a.getValue(), a.getGames());
                })
                .toList();
    }

    /** Ekip listesi karnesi: oyuncu başına maç, gol, puan ortalaması, MVP (seasonId yok = tüm zamanlar). */
    @GetMapping("/player-summary")
    public List<SeasonPlayerSummaryDTO> playerSummary(@RequestParam(required = false) Integer seasonId) {
        return seasonStats.playerSummary(seasonId);
    }

    /** Ekibin sezonları, yeniden eskiye (ilk satır bugünkü sezon). */
    @GetMapping
    public List<SeasonDTO> list() {
        LocalDate today = LocalDate.now();
        return seasonService.list(GroupContext.getCurrentGroupId()).stream()
                .map(s -> toDto(s, today))
                .toList();
    }

    static SeasonDTO toDto(Season s, LocalDate today) {
        return new SeasonDTO(s.getId(), s.getName(), s.getStartDate(), s.getEndDate().minusDays(1), s.contains(today),
                s.getAwardsAt() != null);
    }
}
