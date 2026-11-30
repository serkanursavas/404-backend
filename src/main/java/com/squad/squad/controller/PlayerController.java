package com.squad.squad.controller;

import com.squad.squad.context.GroupContext;
import com.squad.squad.dto.DTOvalidators.PlayerDTOValidator;
import com.squad.squad.dto.TopListProjection;
import com.squad.squad.dto.TopListsDTO;
import com.squad.squad.dto.player.GetAllActivePlayersDTO;
import com.squad.squad.dto.player.GetAllPlayersDTO;
import com.squad.squad.dto.player.PlayerUpdateRequestDTO;
import com.squad.squad.repository.PlayerRepository;
import com.squad.squad.service.GroupAuthorizationService;
import com.squad.squad.service.impl.SeasonStatsService;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.squad.squad.dto.PlayerDTO;
import com.squad.squad.service.PlayerService;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

@RestController
@RequestMapping("/api/players")
public class PlayerController {
    private final PlayerService playerService;
    private final PlayerDTOValidator playerDTOValidator;
    private final PlayerRepository playerRepository;
    private final GroupAuthorizationService authService;
    private final SeasonStatsService seasonStats;

    public PlayerController(PlayerService playerService, PlayerDTOValidator playerDTOValidator, PlayerRepository playerRepository, GroupAuthorizationService authService, SeasonStatsService seasonStats) {
        this.seasonStats = seasonStats;
        this.playerService = playerService;
        this.playerDTOValidator = playerDTOValidator;
        this.playerRepository = playerRepository;
        this.authService = authService;
    }

    @GetMapping("/getAllPlayers")
    public ResponseEntity<List<PlayerDTO>> getAllPlayers() {
        List<PlayerDTO> players = playerService.getAllPlayers();
        Map<Integer, List<com.squad.squad.dto.PlayerPersonaDTO>> personas = seasonStats.squadPersonas(); // maç sayısıyla
        players.forEach(p -> p.setPersonas(personas.getOrDefault(p.getId(), List.of())));
        return ResponseEntity.ok(players);
    }

    @GetMapping("/getPlayerById/{id}")
    public ResponseEntity<PlayerDTO> getPlayerById(@PathVariable Integer id,
                                                   @RequestParam(required = false) Integer seasonId) {
        PlayerDTO dto = playerService.getPlayerById(id);
        if (seasonId != null) seasonStats.applySeason(dto, seasonId); // karne + personalar sezondan
        else dto.setPersonas(seasonStats.playerPersonas(id, null)); // tüm zamanlar, maç sayısıyla
        return ResponseEntity.ok(dto);
    }

    @PutMapping("/admin/updatePlayer")
    public ResponseEntity<?> updatePlayer(@RequestBody PlayerUpdateRequestDTO updatedPlayer) {
        authService.requireAdmin();
        List<String> errors = playerDTOValidator.validateUpdate(updatedPlayer);

        if (!errors.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
        }

        playerService.updatePlayer(updatedPlayer);
        return ResponseEntity.ok("Player updated successfully");
    }

    @GetMapping("/admin/getAllActivePlayers")
    public List<GetAllActivePlayersDTO> getAllActivePlayers() {
        authService.requireAdmin();
        return playerService.getAllActivePlayers();
    }

    @GetMapping("/getTopRatedPlayers")
    public List<TopListsDTO> getTopRatedPlayers(@RequestParam(required = false) Integer seasonId) {
        if (seasonId != null) return seasonStats.topRated(seasonId);
        return playerService.getTopRatedPlayersWithoutRecentGames();
    }

    @GetMapping("/getTopFormPlayers")
    public List<TopListProjection> getTopFormPlayers() {
        return playerRepository.getTopFormPlayers(GroupContext.getCurrentGroupId());
    }

    @GetMapping("/getLegendaryDuos")
    public List<TopListProjection> getLegendaryDuos(@RequestParam(required = false) Integer seasonId) {
        if (seasonId != null) return seasonStats.legendaryDuos(seasonId);
        return playerService.getLegendaryDuos();
    }

    @GetMapping("/getRivalDuos")
    public List<TopListProjection> getRivalDuos(@RequestParam(required = false) Integer seasonId) {
        if (seasonId != null) return seasonStats.rivalDuos(seasonId);
        return playerService.getRivalDuos();
    }
}