package com.squad.squad.service.impl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Son görülme kaydı (user_activity). Kimliği doğrulanmış her istekte çağrılır; aynı kullanıcı için
 * en fazla {@link #ARALIK_MS} aralıkla yazar. Hata isteği asla bozmaz.
 */
@Service
public class UserActivityService {

    private static final Logger log = LoggerFactory.getLogger(UserActivityService.class);
    static final long ARALIK_MS = 10 * 60 * 1000L;
    private static final ZoneId TZ = ZoneId.of("Europe/Istanbul");

    private final JdbcTemplate jdbc;
    private final Map<Integer, Long> sonYazim = new ConcurrentHashMap<>();

    public UserActivityService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void goruldur(Integer userId, String userAgent) {
        if (userId == null) return;
        long simdi = System.currentTimeMillis();
        Long once = sonYazim.get(userId);
        if (once != null && simdi - once < ARALIK_MS) return;
        sonYazim.put(userId, simdi);
        try {
            LocalDateTime an = LocalDateTime.now(TZ);
            String ua = userAgent == null ? null : userAgent.substring(0, Math.min(200, userAgent.length()));
            jdbc.update("""
                    INSERT INTO user_activity (user_id, first_seen_at, last_seen_at, platform, user_agent)
                    VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT (user_id) DO UPDATE
                    SET last_seen_at = EXCLUDED.last_seen_at, platform = EXCLUDED.platform, user_agent = EXCLUDED.user_agent
                    """, userId, an, an, platform(userAgent), ua);
        } catch (Exception e) {
            log.warn("user_activity yazılamadı (user {}): {}", userId, e.getMessage());
        }
    }

    /** React Native: iOS → "FUTZA/… CFNetwork/… Darwin/…", Android → "okhttp/…". */
    static String platform(String ua) {
        if (ua == null) return "diger";
        String u = ua.toLowerCase();
        if (u.contains("okhttp") || u.contains("android")) return "android";
        if (u.contains("cfnetwork") || u.contains("darwin") || u.contains("iphone") || u.contains("ipad")) return "ios";
        return "diger";
    }
}
