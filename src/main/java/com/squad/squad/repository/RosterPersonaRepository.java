package com.squad.squad.repository;

import com.squad.squad.entity.RosterPersona;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RosterPersonaRepository extends JpaRepository<RosterPersona, Integer> {

    Optional<RosterPersona> findByRosterIdAndPersonaId(Integer rosterId, Integer personaId);

    @Query(value = "SELECT * FROM roster_persona WHERE persona_id != 68 AND roster_id = :rosterId ORDER BY count DESC LIMIT 3", nativeQuery = true)
    List<RosterPersona> findTop3ByRosterId(@Param("rosterId") Integer rosterId);

    @Query(value = "SELECT r.player_id " +
            "FROM roster_persona rp " +
            "LEFT JOIN roster r ON rp.roster_id = r.id " +
            "LEFT JOIN game g ON r.game_id = g.id " +
            "WHERE persona_id = 68 AND g.squad_id = :squadId " +
            "ORDER BY rp.count DESC " +
            "LIMIT 1", nativeQuery = true)
    Integer findMvp(@Param("squadId") Integer squadId);

    // Süreyle kapanan oylama (VotingDeadlineService): MVP yalnız bu maçın MVP oylarından; oy yoksa null
    @Query(value = "SELECT r.player_id FROM roster_persona rp JOIN roster r ON rp.roster_id = r.id " +
            "WHERE rp.persona_id = 68 AND r.game_id = :gameId AND rp.count > 0 " +
            "GROUP BY r.player_id ORDER BY SUM(rp.count) DESC, r.player_id LIMIT 1", nativeQuery = true)
    Integer findMvpByGameId(@Param("gameId") Integer gameId);

    @Modifying
    @Query(value = "DELETE FROM roster_persona rp USING roster r, game g WHERE rp.roster_id = r.id AND r.game_id = g.id AND g.squad_id = :squadId", nativeQuery = true)
    void deleteAllBySquadId(@Param("squadId") Integer squadId);

    @Query(value = "SELECT persona_id FROM roster_persona WHERE persona_id != 68 AND roster_id = :rosterId GROUP BY persona_id ORDER BY SUM(count) DESC LIMIT 3", nativeQuery = true)
    List<Integer> findTop3PersonaIdsByRosterId(@Param("rosterId") Integer rosterId);

    @Query(value = "SELECT r.player_id FROM roster_persona rp LEFT JOIN roster r ON rp.roster_id = r.id LEFT JOIN game g ON r.game_id = g.id WHERE persona_id = 68 AND g.squad_id = :squadId GROUP BY r.player_id ORDER BY SUM(rp.count) DESC LIMIT 1", nativeQuery = true)
    Integer findMvpGrouped(@Param("squadId") Integer squadId);

    /** Maçta verilen toplam MVP oyu (her oy veren en fazla bir MVP seçer → MVP seçen kişi sayısı). */
    @Query(value = "SELECT COALESCE(SUM(rp.count), 0) FROM roster_persona rp JOIN roster r ON rp.roster_id = r.id " +
            "WHERE rp.persona_id = 68 AND r.game_id = :gameId", nativeQuery = true)
    Integer sumMvpVotesByGameId(@Param("gameId") Integer gameId);

    /** Oyuncunun o maçta aldığı MVP oyu. */
    @Query(value = "SELECT COALESCE(SUM(rp.count), 0) FROM roster_persona rp JOIN roster r ON rp.roster_id = r.id " +
            "WHERE rp.persona_id = 68 AND r.game_id = :gameId AND r.player_id = :playerId", nativeQuery = true)
    Integer sumMvpVotesByGameIdAndPlayerId(@Param("gameId") Integer gameId, @Param("playerId") Integer playerId);
}
