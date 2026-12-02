package com.squad.squad.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.squad.squad.entity.Game;
import com.squad.squad.entity.GameLocation;
import com.squad.squad.repository.GameRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

/**
 * Maçın hava durumu maç kaydına SUNUCUDA yazılır (kullanıcı kararı 2 Ara 2026: web kapandı; mobilde yalnız admin Ana'yı
 * maça ≤3 saat kala açarsa yazılıyordu). Her 15 dk: önümüzdeki 3 saatte başlayacak, havası boş maçlar için OpenWeather
 * 5 günlük tahminden maç saatine en yakın dilimin açıklaması ("light rain") — web/mobil ile aynı biçim.
 * Anahtar yoksa (OPENWEATHER_API_KEY) hiçbir şey yapmaz. Saha konumu yoksa Adana.
 */
@Service
public class WeatherScheduler {

    private static final Logger log = LoggerFactory.getLogger(WeatherScheduler.class);
    static final Duration WINDOW = Duration.ofHours(3);
    private static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private final GameRepository gameRepository;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public WeatherScheduler(GameRepository gameRepository, ObjectMapper objectMapper,
                            @Value("${app.openweather.api-key:}") String apiKey) {
        this.gameRepository = gameRepository;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Scheduled(cron = "0 */15 * * * *")
    @Transactional
    public void run() {
        if (apiKey.isEmpty()) return;
        LocalDateTime now = LocalDateTime.now(ZONE);
        List<Game> games = gameRepository.findWeatherCandidates(now, now.plus(WINDOW));
        for (Game g : games) {
            try {
                String desc = description(fetch(query(g.getGameLocation())), g.getDateTime());
                if (desc != null && !desc.isBlank()) {
                    g.setWeather(desc);
                    gameRepository.save(g);
                    log.info("Weather saved: gameId={}, weather={}", g.getId(), desc);
                }
            } catch (Exception e) {
                log.warn("Weather fetch failed: gameId={}: {}", g.getId(), e.toString());
            }
        }
    }

    static String query(GameLocation l) {
        return l != null && l.getLatitude() != null && l.getLongitude() != null
                ? String.format(Locale.ROOT, "lat=%s&lon=%s", l.getLatitude(), l.getLongitude())
                : "q=adana";
    }

    private JsonNode fetch(String q) throws Exception {
        URI uri = URI.create("https://api.openweathermap.org/data/2.5/forecast?" + q + "&units=metric&appid=" + apiKey);
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IllegalStateException("OpenWeather HTTP " + r.statusCode());
        return objectMapper.readTree(r.body());
    }

    /** Tahmin listesinde maç saatine en yakın dilimin açıklaması; liste boşsa null. */
    static String description(JsonNode forecast, LocalDateTime kickoff) {
        long target = kickoff.atZone(ZONE).toEpochSecond();
        JsonNode best = null;
        for (JsonNode item : forecast.path("list")) {
            if (best == null || Math.abs(item.path("dt").asLong() - target) < Math.abs(best.path("dt").asLong() - target)) {
                best = item;
            }
        }
        if (best == null) return null;
        String d = best.path("weather").path(0).path("description").asText("");
        return d.isBlank() ? null : d;
    }
}
