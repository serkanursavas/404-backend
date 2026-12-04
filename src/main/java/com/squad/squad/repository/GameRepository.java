package com.squad.squad.repository;

import com.squad.squad.entity.Game;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface GameRepository extends JpaRepository<Game, Integer> {

    Optional<Game> findByIdAndSquadId(Integer id, Integer squadId);

    @Query("SELECT g FROM Game g LEFT JOIN FETCH g.roster WHERE g.id = :id")
    Optional<Game> findByIdWithRoster(@Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM Game g WHERE g.id = :id")
    Optional<Game> findByIdWithLock(@Param("id") Integer id);

    Game findTopBySquadIdOrderByDateTimeDesc(Integer squadId);

    Game findBySquadIdAndIsPlayedFalse(Integer squadId);

    // VoteReminderScheduler: oylaması kapanmamış, başlangıcı verilen aralıkta olan maçlar (tüm ekipler).
    /** Hava yazılacak maçlar: oynanmamış, [from, to] arasında başlayacak, havası boş (WeatherScheduler). */
    @Query("SELECT g FROM Game g LEFT JOIN FETCH g.gameLocation WHERE g.isPlayed = false AND g.dateTime BETWEEN :from AND :to "
            + "AND (g.weather IS NULL OR TRIM(g.weather) = '')")
    List<Game> findWeatherCandidates(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT g FROM Game g WHERE g.isVoted = false AND g.dateTime BETWEEN :from AND :to")
    List<Game> findUnvotedStartedBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT g FROM Game g LEFT JOIN FETCH g.gameLocation WHERE g.isPlayed = false AND g.isVoted = false "
            + "AND g.dateTime BETWEEN :from AND :to")
    List<Game> findUpcomingBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // Shortcut canlı gol girişi: "isPlayed" aslında "başlama saati geçti" demek, "maç bitti"
    // değil (bkz. checkAndUpdateUnplayedGame). Canlı maç, oylanmamış + kick-off zaman
    // penceresi içinde olan maçtır. dateTime DESC ile en güncel önce gelir.
    @Query("SELECT g FROM Game g WHERE g.squad.id = :squadId AND g.isVoted = false "
            + "AND g.dateTime BETWEEN :windowStart AND :now ORDER BY g.dateTime DESC")
    List<Game> findLiveCandidates(@Param("squadId") Integer squadId, @Param("windowStart") LocalDateTime windowStart,
            @Param("now") LocalDateTime now);

    boolean existsBySquadIdAndIsPlayedFalseOrSquadIdAndIsVotedFalse(Integer squadId1, Integer squadId2);

    // Oyuncu profili: kaç kez MVP seçildiği. mvpId sadece oylama tamamlanınca set edildiği
    // için ayrıca isVoted filtresine gerek yok.
    long countByMvpIdAndSquad_Id(Integer mvpId, Integer squadId);

    Page<Game> findAllBySquadIdOrderByDateTimeDesc(Integer squadId, Pageable pageable);

    @Query(value = """
    SELECT
        p.id AS id,
        p.name AS name,
        p.surname AS surname,
        p.photo AS photo,
        p.position AS position,
        COALESCE(p.rating, 0.0) AS rating,
        r.persona1 AS persona1,
        r.persona2 AS persona2,
        r.persona3 AS persona3
    FROM game g
    INNER JOIN player p ON g.mvp_id = p.id
    LEFT JOIN roster r ON r.game_id = g.id AND r.player_id = p.id AND r.active = true
    WHERE g.is_played = true AND g.is_voted = true AND g.squad_id = :squadId AND p.is_guest = false
    AND g.date_time = (SELECT MAX(g2.date_time) FROM Game g2 WHERE g2.is_played = true AND g2.is_voted = true AND g2.squad_id = :squadId)
    ORDER BY g.date_time DESC
    LIMIT 1
    """, nativeQuery = true)
    List<Object[]> findLatestVotedMvpRaw(@Param("squadId") Integer squadId);

    // Legacy methods kept for backward compatibility
    Game findTopByOrderByDateTimeDesc();
    Game findByIsPlayedFalse();
    boolean existsByIsPlayedFalseOrIsVotedFalse();
    Page<Game> findAllByOrderByDateTimeDesc(Pageable pageable);
}
