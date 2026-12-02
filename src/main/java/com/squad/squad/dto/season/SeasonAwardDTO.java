package com.squad.squad.dto.season;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Sezon ödülü (Şampiyonlar / kupa rozetleri). type: TOP_SCORER | PLAYER_OF_SEASON | MVP_KING | PERSONA_CHAMPION | SEASON_DUO.
 * category: PERSONA_CHAMPION'da persona kategorisi. partner*: SEASON_DUO'da ikilinin diğeri.
 * value: gol / puan ortalaması / MVP / persona maçı / birlikte galibiyet; games: o sezon oynadığı (ikilide birlikte) maç.
 */
public record SeasonAwardDTO(Integer seasonId, String seasonName, LocalDate seasonStart, String type, String category,
                             Integer playerId, String playerName, String playerSurname,
                             Integer partnerId, String partnerName, String partnerSurname,
                             BigDecimal value, int games) {
}
