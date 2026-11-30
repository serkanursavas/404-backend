package com.squad.squad.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Ekip sezonu (yarım yıl: "2026 Bahar" 1 Oca–30 Haz, "2026 Güz" 1 Tem–31 Ara). Aralık [startDate, endDate).
 * Bkz. ~/futza/dokumler/sezon-plani.md ve SeasonService.
 */
@Entity
@Table(name = "season")
public class Season {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "squad_id", nullable = false)
    private Integer squadId;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Dahil değil: sezonun son günü endDate − 1. */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** false: özellikten önce bitmiş sezon, ödülleri sessiz hesaplanır. */
    @Column(nullable = false)
    private boolean ceremony = true;

    @Column(name = "awards_at")
    private LocalDateTime awardsAt;

    @Column(name = "ending_notified_at")
    private LocalDateTime endingNotifiedAt;

    protected Season() {
    }

    public Season(Integer squadId, String name, LocalDate startDate, LocalDate endDate) {
        this.squadId = squadId;
        this.name = name;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public boolean contains(LocalDate day) {
        return !day.isBefore(startDate) && day.isBefore(endDate);
    }

    public Integer getId() {
        return id;
    }

    public Integer getSquadId() {
        return squadId;
    }

    public String getName() {
        return name;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public boolean isCeremony() {
        return ceremony;
    }

    public LocalDateTime getAwardsAt() {
        return awardsAt;
    }

    public void setAwardsAt(LocalDateTime awardsAt) {
        this.awardsAt = awardsAt;
    }

    public LocalDateTime getEndingNotifiedAt() {
        return endingNotifiedAt;
    }

    public void setEndingNotifiedAt(LocalDateTime endingNotifiedAt) {
        this.endingNotifiedAt = endingNotifiedAt;
    }
}
