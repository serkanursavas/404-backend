package com.squad.squad.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.squad.squad.entity.GameLocation;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WeatherSchedulerTest {

    private static long epoch(LocalDateTime t) {
        return t.atZone(ZoneId.of("Europe/Istanbul")).toEpochSecond();
    }

    @Test
    void picksSlotNearestToKickoff() throws Exception {
        LocalDateTime kickoff = LocalDateTime.of(2026, 12, 3, 20, 30);
        String json = "{\"list\":["
                + "{\"dt\":" + epoch(kickoff.minusHours(3)) + ",\"weather\":[{\"description\":\"clear sky\"}]},"
                + "{\"dt\":" + epoch(kickoff.plusMinutes(30)) + ",\"weather\":[{\"description\":\"light rain\"}]},"
                + "{\"dt\":" + epoch(kickoff.plusHours(3)) + ",\"weather\":[{\"description\":\"snow\"}]}]}";
        assertEquals("light rain", WeatherScheduler.description(new ObjectMapper().readTree(json), kickoff));
    }

    @Test
    void emptyListGivesNull() throws Exception {
        assertNull(WeatherScheduler.description(new ObjectMapper().readTree("{\"list\":[]}"), LocalDateTime.now()));
    }

    @Test
    void queryUsesCoordinatesOrAdana() {
        GameLocation l = new GameLocation();
        l.setLatitude(37.0);
        l.setLongitude(35.32);
        assertEquals("lat=37.0&lon=35.32", WeatherScheduler.query(l));
        assertEquals("q=adana", WeatherScheduler.query(null));
        assertEquals("q=adana", WeatherScheduler.query(new GameLocation()));
    }
}
