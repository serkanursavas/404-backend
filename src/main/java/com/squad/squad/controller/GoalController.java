package com.squad.squad.controller;

import com.squad.squad.dto.DTOvalidators.GoalDTOValidator;
import com.squad.squad.dto.TopListsDTO;
import com.squad.squad.dto.goal.AddGoalsRequestDTO;
import com.squad.squad.dto.goal.GoalAddRequestDTO;
import com.squad.squad.entity.Roster;
import com.squad.squad.service.GameService;
import com.squad.squad.service.GroupAuthorizationService;
import com.squad.squad.service.impl.SeasonStatsService;
import org.springframework.web.bind.annotation.*;

import com.squad.squad.service.GoalService;

import org.springframework.http.ResponseEntity;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/goals")
public class GoalController {

    private final GoalService goalService;
    private final GameService gameService;
    private final GoalDTOValidator goalDTOValidator;
    private final GroupAuthorizationService authService;
    private final SeasonStatsService seasonStats;

    public GoalController(GoalService goalService, GameService gameService, GoalDTOValidator goalDTOValidator, GroupAuthorizationService authService, SeasonStatsService seasonStats) {
        this.seasonStats = seasonStats;
        this.goalService = goalService;
        this.gameService = gameService;
        this.goalDTOValidator = goalDTOValidator;
        this.authService = authService;
    }

    @PostMapping("/admin/addGoals")
    public ResponseEntity<?> addGoals(@RequestBody AddGoalsRequestDTO requestDto) {
        authService.requireAdmin();
        Integer gameId = requestDto.getGameId();
        List<GoalAddRequestDTO> goalDtos = requestDto.getGoals();

        if (goalDtos == null || goalDtos.isEmpty()) {
            return ResponseEntity.badRequest().body("Goal list cannot be empty");
        }

        List<Roster> gameRosters = gameService.getRostersByGameId(gameId);

        List<String> errors = goalDTOValidator.validate(goalDtos, gameRosters);
        if (!errors.isEmpty()) {
            return ResponseEntity.badRequest().body(errors);
        }

        goalService.addGoals(requestDto);
        return ResponseEntity.ok("Goals created successfully");
    }

    @PutMapping("/admin/game/{gameId}")
    public ResponseEntity<?> updateGoals(@PathVariable Integer gameId, @RequestBody(required = false) List<GoalAddRequestDTO> goals) {
        authService.requireAdmin();

        List<GoalAddRequestDTO> desiredGoals = goals == null ? new ArrayList<>() : goals;

        if (!desiredGoals.isEmpty()) {
            List<Roster> gameRosters = gameService.getRostersByGameId(gameId);
            List<String> errors = goalDTOValidator.validate(desiredGoals, gameRosters);
            if (!errors.isEmpty()) {
                return ResponseEntity.badRequest().body(errors);
            }
        }

        goalService.updateGoalsForGame(gameId, desiredGoals);
        return ResponseEntity.ok("Goals updated successfully");
    }

    @GetMapping("/topScorers")
    public List<TopListsDTO> getTopScorers(@RequestParam(required = false) Integer seasonId) {
        if (seasonId != null) return seasonStats.topScorers(seasonId);
        return goalService.getTopScorers();
    }
}