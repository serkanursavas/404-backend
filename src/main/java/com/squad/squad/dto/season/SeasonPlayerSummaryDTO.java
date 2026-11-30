package com.squad.squad.dto.season;

/** Oyuncunun sezon karnesi (Ekip listesi): oynanan maç, gol, oylanmış maç puanı ortalaması (yoksa null), MVP. */
public record SeasonPlayerSummaryDTO(Integer playerId, int games, int goals, Double rating, int mvps) {
}
