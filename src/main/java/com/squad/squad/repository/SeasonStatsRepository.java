package com.squad.squad.repository;

import com.squad.squad.dto.TopListProjection;
import com.squad.squad.entity.Game;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Tarih aralıklı (sezon) istatistik sorguları. Aralık [from, to), maçın başlama saatine göre; tüm zamanlar = SeasonService.Range.ALL.
 * Personalar oy sayısıyla değil, "kaç maçta ilk 3'e girdi" (roster.persona1–3) ile sayılır (kullanıcı kararı 30 Kas 2026):
 * oy sayacı player_persona tarihsiz olduğu için sezona bölünemez. 'special' (MVP) kategorisi hariç, misafirler hariç.
 */
public interface SeasonStatsRepository extends Repository<Game, Integer> {

    String IN_RANGE = " g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to ";

    Page<Game> findAllBySquadIdAndDateTimeGreaterThanEqualAndDateTimeLessThanOrderByDateTimeDesc(
            Integer squadId, LocalDateTime from, LocalDateTime to, Pageable pageable);

    @Query(value = "SELECT COUNT(*) FROM game g WHERE" + IN_RANGE + "AND g.is_voted", nativeQuery = true)
    long countVotedGames(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query(value = "SELECT COUNT(*) FROM game g WHERE" + IN_RANGE + "AND g.is_played", nativeQuery = true)
    long countPlayedGames(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Oylaması hâlâ açık olabilecek maçlar (başlangıcı `since`'ten sonra, oylanmamış): sezon töreni bunları bekler. */
    @Query(value = "SELECT COUNT(*) FROM game g WHERE" + IN_RANGE + "AND NOT g.is_voted AND g.date_time > :since", nativeQuery = true)
    long countPendingVotes(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                           @Param("since") LocalDateTime since);

    /** Gol kralı: playerId, name, surname, position, goals, games (aralıktaki kadro sayısı). */
    @Query(value = """
            SELECT p.id, p.name, p.surname, p.position, COUNT(gl.id) AS goals,
                   (SELECT COUNT(*) FROM roster r JOIN game g2 ON g2.id = r.game_id
                    WHERE r.player_id = p.id AND g2.squad_id = :squadId AND g2.date_time >= :from AND g2.date_time < :to) AS games
            FROM goal gl
            JOIN player p ON p.id = gl.player_id
            JOIN game g ON g.id = gl.game_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to AND gl.active = true AND p.is_guest = false
            GROUP BY p.id, p.name, p.surname, p.position
            ORDER BY goals DESC, games ASC, p.id
            LIMIT :lim
            """, nativeQuery = true)
    List<Object[]> topScorers(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from,
                              @Param("to") LocalDateTime to, @Param("lim") int limit);

    /** Oylanmış maçlarda maç puanı ortalaması: playerId, name, surname, position, avgRating, games. Eşik serviste. */
    @Query(value = """
            SELECT p.id, p.name, p.surname, p.position, AVG(r.rating) AS avg_rating, COUNT(*) AS games
            FROM roster r
            JOIN game g ON g.id = r.game_id
            JOIN player p ON p.id = r.player_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
              AND g.is_voted AND r.rating > 0 AND p.is_guest = false
            GROUP BY p.id, p.name, p.surname, p.position
            ORDER BY avg_rating DESC, games DESC, p.id
            """, nativeQuery = true)
    List<Object[]> ratings(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Ekip özeti (Ekip listesi / karne): playerId, playedGames, goals, avgRating (null olabilir), mvps. */
    @Query(value = """
            SELECT p.id,
                   COUNT(r.id) FILTER (WHERE g.is_played) AS games,
                   (SELECT COUNT(*) FROM goal gl JOIN game g2 ON g2.id = gl.game_id
                    WHERE gl.player_id = p.id AND gl.active = true
                      AND g2.squad_id = :squadId AND g2.date_time >= :from AND g2.date_time < :to) AS goals,
                   AVG(r.rating) FILTER (WHERE g.is_voted AND r.rating > 0) AS avg_rating,
                   (SELECT COUNT(*) FROM game g3
                    WHERE g3.mvp_id = p.id AND g3.squad_id = :squadId AND g3.date_time >= :from AND g3.date_time < :to) AS mvps
            FROM player p
            JOIN roster r ON r.player_id = p.id
            JOIN game g ON g.id = r.game_id
            WHERE p.squad_id = :squadId AND g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
            GROUP BY p.id
            """, nativeQuery = true)
    List<Object[]> playerSummary(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query(value = """
            SELECT COUNT(*) FROM goal gl JOIN game g ON g.id = gl.game_id
            WHERE gl.player_id = :playerId AND gl.active = true AND g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
            """, nativeQuery = true)
    long countGoals(@Param("playerId") Integer playerId, @Param("squadId") Integer squadId,
                    @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query(value = "SELECT COUNT(*) FROM game g WHERE g.mvp_id = :playerId AND" + IN_RANGE, nativeQuery = true)
    long countMvps(@Param("playerId") Integer playerId, @Param("squadId") Integer squadId,
                   @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Aynı takımda en çok birlikte oynayan ikililer (efsane ikililer). Sıralama/eleme serviste. */
    @Query(value = """
            SELECT r1.player_id AS player1Id, r2.player_id AS player2Id,
                   CONCAT(p1.name, ' ', p1.surname) AS player1Name, CONCAT(p2.name, ' ', p2.surname) AS player2Name,
                   COUNT(*) AS games_together
            FROM roster r1
            JOIN roster r2 ON r1.game_id = r2.game_id AND r1.team_color = r2.team_color AND r1.player_id < r2.player_id
            JOIN game g ON g.id = r1.game_id
            JOIN player p1 ON p1.id = r1.player_id
            JOIN player p2 ON p2.id = r2.player_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
              AND p1.is_guest = false AND p2.is_guest = false
            GROUP BY r1.player_id, r2.player_id, p1.name, p1.surname, p2.name, p2.surname
            ORDER BY games_together DESC, player1Id, player2Id
            """, nativeQuery = true)
    List<TopListProjection> legendaryDuos(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from,
                                          @Param("to") LocalDateTime to);

    /** Karşı takımlarda en çok karşılaşan ikililer (rakip ikililer). Eleme serviste. */
    @Query(value = """
            SELECT r1.player_id AS player1Id, r2.player_id AS player2Id,
                   CONCAT(p1.name, ' ', p1.surname) AS player1Name, CONCAT(p2.name, ' ', p2.surname) AS player2Name,
                   COUNT(*) AS games_against
            FROM roster r1
            JOIN roster r2 ON r1.game_id = r2.game_id AND r1.team_color <> r2.team_color AND r1.player_id < r2.player_id
            JOIN game g ON g.id = r1.game_id
            JOIN player p1 ON p1.id = r1.player_id
            JOIN player p2 ON p2.id = r2.player_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
              AND p1.is_guest = false AND p2.is_guest = false
            GROUP BY r1.player_id, r2.player_id, p1.name, p1.surname, p2.name, p2.surname
            ORDER BY games_against DESC, player1Id, player2Id
            """, nativeQuery = true)
    List<TopListProjection> rivalDuos(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from,
                                      @Param("to") LocalDateTime to);

    /** Her persona kategorisinde lider (yalnız POSITIVE tonlu personalar): category, playerId, name, surname, position, total (maç). */
    @Query(value = """
            WITH totals AS (
                SELECT r.player_id, per.category, COUNT(DISTINCT r.id) AS total
                FROM roster r
                JOIN game g ON g.id = r.game_id
                JOIN persona per ON per.id IN (r.persona1, r.persona2, r.persona3)
                JOIN player pl ON pl.id = r.player_id
                WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
                  AND per.category <> 'special' AND per.tone = 'POSITIVE' AND pl.is_guest = false
                GROUP BY r.player_id, per.category
            ), ranked AS (
                SELECT *, ROW_NUMBER() OVER (PARTITION BY category ORDER BY total DESC, player_id) AS rn FROM totals
            )
            SELECT rk.category, pl.id, pl.name, pl.surname, pl.position, rk.total
            FROM ranked rk JOIN player pl ON pl.id = rk.player_id
            WHERE rk.rn = 1
            ORDER BY rk.category
            """, nativeQuery = true)
    List<Object[]> personaCategoryChampions(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from,
                                            @Param("to") LocalDateTime to);

    /** Bütün (oyuncu, kategori) toplamları — ödül hesabı için, yalnız POSITIVE tonlu personalar: playerId, category, total (maç). */
    @Query(value = """
            SELECT r.player_id, per.category, COUNT(DISTINCT r.id) AS total
            FROM roster r
            JOIN game g ON g.id = r.game_id
            JOIN persona per ON per.id IN (r.persona1, r.persona2, r.persona3)
            JOIN player pl ON pl.id = r.player_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
              AND per.category <> 'special' AND per.tone = 'POSITIVE' AND pl.is_guest = false
            GROUP BY r.player_id, per.category
            """, nativeQuery = true)
    List<Object[]> personaCategoryTotals(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from,
                                         @Param("to") LocalDateTime to);

    /** Bir personanın sıralaması: playerId, name, surname, position, count (maç). */
    @Query(value = """
            SELECT pl.id, pl.name, pl.surname, pl.position, COUNT(*) AS cnt
            FROM roster r
            JOIN game g ON g.id = r.game_id
            JOIN player pl ON pl.id = r.player_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
              AND :personaId IN (r.persona1, r.persona2, r.persona3) AND pl.is_guest = false
            GROUP BY pl.id, pl.name, pl.surname, pl.position
            ORDER BY cnt DESC, pl.name
            LIMIT 10
            """, nativeQuery = true)
    List<Object[]> personaLeaderboard(@Param("personaId") Integer personaId, @Param("squadId") Integer squadId,
                                      @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Oyuncunun en çok aldığı 3 persona: personaId, name, description, category, count (maç). */
    @Query(value = """
            SELECT per.id, per.name, per.description, per.category, COUNT(*) AS cnt
            FROM roster r
            JOIN game g ON g.id = r.game_id
            JOIN persona per ON per.id IN (r.persona1, r.persona2, r.persona3)
            WHERE r.player_id = :playerId AND g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to
              AND per.category <> 'special'
            GROUP BY per.id, per.name, per.description, per.category
            ORDER BY cnt DESC, per.id
            LIMIT 3
            """, nativeQuery = true)
    List<Object[]> playerTopPersonas(@Param("playerId") Integer playerId, @Param("squadId") Integer squadId,
                                     @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Ekipteki herkesin persona sayıları (oyuncu listesi için tek sorgu): playerId, personaId, name, description, category, count. */
    @Query(value = """
            SELECT r.player_id, per.id, per.name, per.description, per.category, COUNT(*) AS cnt
            FROM roster r
            JOIN game g ON g.id = r.game_id
            JOIN persona per ON per.id IN (r.persona1, r.persona2, r.persona3)
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to AND per.category <> 'special'
            GROUP BY r.player_id, per.id, per.name, per.description, per.category
            ORDER BY r.player_id, cnt DESC, per.id
            """, nativeQuery = true)
    List<Object[]> squadPersonaCounts(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from,
                                      @Param("to") LocalDateTime to);

    /** Aynı takımda birlikte kazanılan maçlar (Sezonun İkilisi): player1Id, player2Id, wins, gamesTogether, goalDiff
     *  (birlikte oynadıkları maçlarda takımlarının attığı − yediği gol toplamı), pairGoals (o maçlarda ikisinin attığı gol),
     *  ratingSum (o maçlarda ikisinin maç puanları toplamının ortalaması). */
    @Query(value = """
            SELECT r1.player_id, r2.player_id,
                   COUNT(*) FILTER (WHERE (UPPER(r1.team_color) = 'BLACK' AND g.home_team_score > g.away_team_score)
                                       OR (UPPER(r1.team_color) <> 'BLACK' AND g.away_team_score > g.home_team_score)) AS wins,
                   COUNT(*) AS games,
                   SUM(CASE WHEN UPPER(r1.team_color) = 'BLACK'
                            THEN COALESCE(g.home_team_score, 0) - COALESCE(g.away_team_score, 0)
                            ELSE COALESCE(g.away_team_score, 0) - COALESCE(g.home_team_score, 0) END) AS goal_diff,
                   SUM((SELECT COUNT(*) FROM goal go WHERE go.game_id = g.id AND go.active
                            AND go.player_id IN (r1.player_id, r2.player_id))) AS pair_goals,
                   AVG(COALESCE(r1.rating, 0) + COALESCE(r2.rating, 0)) AS rating_sum
            FROM roster r1
            JOIN roster r2 ON r1.game_id = r2.game_id AND r1.team_color = r2.team_color AND r1.player_id < r2.player_id
            JOIN game g ON g.id = r1.game_id
            JOIN player p1 ON p1.id = r1.player_id
            JOIN player p2 ON p2.id = r2.player_id
            WHERE g.squad_id = :squadId AND g.date_time >= :from AND g.date_time < :to AND g.is_played
              AND p1.is_guest = false AND p2.is_guest = false
            GROUP BY r1.player_id, r2.player_id
            """, nativeQuery = true)
    List<Object[]> duoWins(@Param("squadId") Integer squadId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
