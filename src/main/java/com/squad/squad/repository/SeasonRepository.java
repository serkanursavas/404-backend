package com.squad.squad.repository;

import com.squad.squad.entity.Season;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SeasonRepository extends JpaRepository<Season, Integer> {

    List<Season> findBySquadIdOrderByStartDateDesc(Integer squadId);

    Optional<Season> findFirstBySquadIdOrderByStartDateDesc(Integer squadId);

    Optional<Season> findBySquadIdAndStartDate(Integer squadId, LocalDate startDate);
}
