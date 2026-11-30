package com.squad.squad.repository;

import com.squad.squad.entity.SeasonAward;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SeasonAwardRepository extends JpaRepository<SeasonAward, Integer> {

    List<SeasonAward> findBySeasonIdIn(List<Integer> seasonIds);

    void deleteBySeasonId(Integer seasonId);
}
