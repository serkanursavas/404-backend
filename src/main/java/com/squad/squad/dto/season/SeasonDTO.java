package com.squad.squad.dto.season;

import java.time.LocalDate;

/** Sezon listesi satırı. lastDay dahil (sezonun son günü); awardsReady: ödüller hesaplandı. */
public record SeasonDTO(Integer id, String name, LocalDate startDate, LocalDate lastDay, boolean current, boolean awardsReady) {
}
