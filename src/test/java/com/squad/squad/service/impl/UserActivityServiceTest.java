package com.squad.squad.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserActivityServiceTest {

    @Test
    void platformUserAgenttanCikar() {
        assertThat(UserActivityService.platform("FUTZA/3 CFNetwork/1568.200.51 Darwin/24.1.0")).isEqualTo("ios");
        assertThat(UserActivityService.platform("okhttp/4.12.0")).isEqualTo("android");
        assertThat(UserActivityService.platform("Mozilla/5.0 (Macintosh)")).isEqualTo("diger");
        assertThat(UserActivityService.platform(null)).isEqualTo("diger");
    }

    @Test
    void ayniKullaniciAralikIcindeTekYazilir() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UserActivityService s = new UserActivityService(jdbc);
        s.goruldur(7, "okhttp/4.12.0");
        s.goruldur(7, "okhttp/4.12.0");
        s.goruldur(8, "okhttp/4.12.0");
        verify(jdbc, times(2)).update(anyString(), any(Object[].class));
    }

    @Test
    void yazimHatasiIstegiBozmaz() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object[].class))).thenThrow(new RuntimeException("db yok"));
        new UserActivityService(jdbc).goruldur(7, "okhttp/4.12.0");
    }
}
