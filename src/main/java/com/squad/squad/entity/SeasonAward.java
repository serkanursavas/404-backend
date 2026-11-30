package com.squad.squad.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;

/** Sezon ödülü. Paylaşılan ödülde aynı (sezon, tür, kategori) için birden çok satır olur. */
@Entity
@Table(name = "season_award")
public class SeasonAward {

    public enum Type { TOP_SCORER, PLAYER_OF_SEASON, MVP_KING, PERSONA_CHAMPION, SEASON_DUO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "season_id", nullable = false)
    private Integer seasonId;

    @Enumerated(EnumType.STRING)
    @Column(name = "award_type", nullable = false, length = 30)
    private Type type;

    /** PERSONA_CHAMPION: persona kategorisi. */
    @Column(length = 30)
    private String category;

    @Column(name = "player_id", nullable = false)
    private Integer playerId;

    /** SEASON_DUO: ikilinin diğeri. */
    @Column(name = "partner_player_id")
    private Integer partnerPlayerId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal value;

    @Column(nullable = false)
    private int games;

    protected SeasonAward() {
    }

    public SeasonAward(Integer seasonId, Type type, String category, Integer playerId, Integer partnerPlayerId,
                       BigDecimal value, int games) {
        this.seasonId = seasonId;
        this.type = type;
        this.category = category;
        this.playerId = playerId;
        this.partnerPlayerId = partnerPlayerId;
        this.value = value;
        this.games = games;
    }

    public Integer getId() {
        return id;
    }

    public Integer getSeasonId() {
        return seasonId;
    }

    public Type getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public Integer getPlayerId() {
        return playerId;
    }

    public Integer getPartnerPlayerId() {
        return partnerPlayerId;
    }

    public BigDecimal getValue() {
        return value;
    }

    public int getGames() {
        return games;
    }
}
