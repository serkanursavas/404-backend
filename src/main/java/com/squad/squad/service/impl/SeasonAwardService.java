package com.squad.squad.service.impl;

import com.squad.squad.entity.Player;
import com.squad.squad.entity.Season;
import com.squad.squad.entity.SeasonAward;
import com.squad.squad.entity.SeasonAward.Type;
import com.squad.squad.repository.PlayerRepository;
import com.squad.squad.repository.SeasonAwardRepository;
import com.squad.squad.repository.SeasonRepository;
import com.squad.squad.repository.SeasonStatsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Sezon ödülleri (kullanıcı kararı 30 Kas 2026, ~/futza/dokumler/sezon-plani.md). Yalnız ≥ MIN_GAMES oynanmış sezonda;
 * misafirler alamaz. Son eşitlik kuralı da bozamazsa ödül paylaşılır (hepsine satır).
 *   Gol Kralı           en çok gol → daha az maç
 *   Sezonun Oyuncusu    en yüksek maç puanı ort. (oylanmış maçların ≥%40'ı) → daha çok maç
 *   Maçların Adamı      en çok MVP → sezon puan ortalaması yüksek olan
 *   Persona şampiyonu   kategori başına en çok POZİTİF persona maçı → daha az maç
 *   Sezonun İkilisi     aynı takımda en çok birlikte galibiyet → daha az birlikte maç
 * Ekip bağlamı (GroupContext) yok: zamanlayıcıdan çağrılır, ekip sezondan okunur.
 */
@Service
public class SeasonAwardService {

    private static final Logger log = LoggerFactory.getLogger(SeasonAwardService.class);

    public static final int MIN_GAMES = 6;

    private final SeasonRepository seasonRepository;
    private final SeasonAwardRepository awardRepository;
    private final SeasonStatsRepository stats;
    private final PlayerRepository playerRepository;

    public SeasonAwardService(SeasonRepository seasonRepository, SeasonAwardRepository awardRepository,
                              SeasonStatsRepository stats, PlayerRepository playerRepository) {
        this.seasonRepository = seasonRepository;
        this.awardRepository = awardRepository;
        this.stats = stats;
        this.playerRepository = playerRepository;
    }

    /** Ödülleri (yeniden) hesaplar, kaydeder, awardsAt'i doldurur. Az maçlı sezonda boş liste. */
    @Transactional
    public List<SeasonAward> compute(Integer seasonId) {
        Season s = seasonRepository.findById(seasonId).orElseThrow();
        Integer squadId = s.getSquadId();
        LocalDateTime from = s.getStartDate().atStartOfDay(), to = s.getEndDate().atStartOfDay();

        awardRepository.deleteBySeasonId(seasonId);
        awardRepository.flush();
        List<SeasonAward> awards = new ArrayList<>();
        long played = stats.countPlayedGames(squadId, from, to);
        if (played >= MIN_GAMES) {
            Set<Integer> guests = playerRepository.findBySquadId(squadId).stream()
                    .filter(Player::isGuest).map(Player::getId).collect(Collectors.toSet());

            // oyuncu → (maç, puan ort., MVP) — eşitlik kuralları için
            Map<Integer, Object[]> summary = new HashMap<>();
            for (Object[] row : stats.playerSummary(squadId, from, to)) summary.put((Integer) row[0], row);

            awards.addAll(topScorer(seasonId, stats.topScorers(squadId, from, to, 1000)));
            awards.addAll(playerOfSeason(seasonId, stats.ratings(squadId, from, to),
                    SeasonStatsService.minGamesForRating(stats.countVotedGames(squadId, from, to))));
            awards.addAll(mvpKing(seasonId, summary, guests));
            awards.addAll(personaChampions(seasonId, stats.personaCategoryTotals(squadId, from, to), summary));
            awards.addAll(seasonDuo(seasonId, stats.duoWins(squadId, from, to)));
            awardRepository.saveAll(awards);
        }
        s.setAwardsAt(LocalDateTime.now());
        seasonRepository.save(s);
        log.info("Season awards computed: seasonId={} ({}), played={}, awards={}", seasonId, s.getName(), played, awards.size());
        return awards;
    }

    /** satır: playerId, name, surname, position, goals, games */
    private List<SeasonAward> topScorer(Integer seasonId, List<Object[]> rows) {
        List<Object[]> best = best(rows, r -> num(r[4]), r -> -num(r[5]));
        return best.stream().filter(r -> num(r[4]) > 0)
                .map(r -> new SeasonAward(seasonId, Type.TOP_SCORER, null, (Integer) r[0], null, bd(num(r[4])), (int) num(r[5])))
                .toList();
    }

    /** satır: playerId, name, surname, position, avgRating, games (misafirler sorguda hariç) */
    private List<SeasonAward> playerOfSeason(Integer seasonId, List<Object[]> rows, int minGames) {
        List<Object[]> eligible = rows.stream().filter(r -> num(r[5]) >= minGames).toList();
        return best(eligible, r -> round2(num(r[4])), r -> num(r[5])).stream()
                .map(r -> new SeasonAward(seasonId, Type.PLAYER_OF_SEASON, null, (Integer) r[0], null,
                        bd(num(r[4])), (int) num(r[5])))
                .toList();
    }

    /** summary satırı: playerId, games, goals, avgRating, mvps */
    private List<SeasonAward> mvpKing(Integer seasonId, Map<Integer, Object[]> summary, Set<Integer> guests) {
        List<Object[]> rows = summary.values().stream()
                .filter(r -> !guests.contains((Integer) r[0]) && num(r[4]) > 0).toList();
        return best(rows, r -> num(r[4]), r -> r[3] == null ? 0 : round2(num(r[3]))).stream()
                .map(r -> new SeasonAward(seasonId, Type.MVP_KING, null, (Integer) r[0], null, bd(num(r[4])), (int) num(r[1])))
                .toList();
    }

    /** satır: playerId, category, total (misafirler sorguda hariç) */
    private List<SeasonAward> personaChampions(Integer seasonId, List<Object[]> rows, Map<Integer, Object[]> summary) {
        Map<String, List<Object[]>> byCategory = rows.stream().collect(Collectors.groupingBy(r -> (String) r[1], TreeMap::new, Collectors.toList()));
        List<SeasonAward> out = new ArrayList<>();
        byCategory.forEach((category, list) -> {
            for (Object[] r : best(list, x -> num(x[2]), x -> -gamesOf(summary, (Integer) x[0]))) {
                if (num(r[2]) <= 0) continue;
                out.add(new SeasonAward(seasonId, Type.PERSONA_CHAMPION, category, (Integer) r[0], null, bd(num(r[2])),
                        (int) gamesOf(summary, (Integer) r[0])));
            }
        });
        return out;
    }

    /** satır: player1Id, player2Id, wins, gamesTogether, goalDiff, pairGoals, ratingSum (misafirler sorguda hariç).
     *  TEK ikili (kullanıcı kararı 2 Ara — paylaşılmaz): en çok galibiyet → daha az birlikte maç → birlikte gol farkı yüksek →
     *  o maçlarda ikisinin attığı gol çok → maç puanları toplamı yüksek → en son: küçük oyuncu kimlikleri (belirlenimci). */
    private List<SeasonAward> seasonDuo(Integer seasonId, List<Object[]> rows) {
        return rows.stream().filter(r -> num(r[2]) > 0)
                .min(java.util.Comparator.<Object[]>comparingDouble(r -> -num(r[2]))
                        .thenComparingDouble(r -> num(r[3]))
                        .thenComparingDouble(r -> -num(r[4]))
                        .thenComparingDouble(r -> -num(r[5]))
                        .thenComparingDouble(r -> -num(r[6]))
                        .thenComparingInt(r -> (Integer) r[0])
                        .thenComparingInt(r -> (Integer) r[1]))
                .map(r -> List.of(new SeasonAward(seasonId, Type.SEASON_DUO, null, (Integer) r[0], (Integer) r[1], bd(num(r[2])), (int) num(r[3]))))
                .orElse(List.of());
    }

    /** En yüksek birincil değer, eşitse en yüksek ikincil değer; ikisi de eşit olanların hepsi (paylaşılan ödül). */
    private static List<Object[]> best(List<Object[]> rows, java.util.function.ToDoubleFunction<Object[]> primary,
                                       java.util.function.ToDoubleFunction<Object[]> secondary) {
        if (rows.isEmpty()) return List.of();
        double p = rows.stream().mapToDouble(primary).max().orElseThrow();
        List<Object[]> top = rows.stream().filter(r -> primary.applyAsDouble(r) == p).toList();
        double s = top.stream().mapToDouble(secondary).max().orElseThrow();
        return top.stream().filter(r -> secondary.applyAsDouble(r) == s).toList();
    }

    private static double gamesOf(Map<Integer, Object[]> summary, Integer playerId) {
        Object[] r = summary.get(playerId);
        return r == null ? 0 : num(r[1]);
    }

    private static double num(Object o) {
        return o == null ? 0 : ((Number) o).doubleValue();
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }
}
