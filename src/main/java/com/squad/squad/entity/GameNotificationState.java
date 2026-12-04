package com.squad.squad.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Maç sonrası bildirim takviminde maç başına gönderilen son adım (bkz. VoteReminderScheduler). */
@Entity
@Table(name = "game_notification_state")
public class GameNotificationState {

    @Id
    @Column(name = "game_id")
    private Integer gameId;

    @Column(name = "last_step", nullable = false)
    private int lastStep = -1;

    /** Maç günü hatırlatmasının gönderildiği an (MatchDayReminderScheduler); null = gönderilmedi. */
    @Column(name = "match_day_sent_at")
    private LocalDateTime matchDaySentAt;

    protected GameNotificationState() {
    }

    public GameNotificationState(Integer gameId) {
        this.gameId = gameId;
    }

    public Integer getGameId() {
        return gameId;
    }

    public int getLastStep() {
        return lastStep;
    }

    public void setLastStep(int lastStep) {
        this.lastStep = lastStep;
    }

    public LocalDateTime getMatchDaySentAt() {
        return matchDaySentAt;
    }

    public void setMatchDaySentAt(LocalDateTime matchDaySentAt) {
        this.matchDaySentAt = matchDaySentAt;
    }
}
