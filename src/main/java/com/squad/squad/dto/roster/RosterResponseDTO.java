package com.squad.squad.dto.roster;

import jakarta.validation.constraints.NotNull;

public class RosterResponseDTO {

    @NotNull(message = "Player ID cannot be null")
    private Integer id;
    private String teamColor;
    private double rating;
    private Integer playerId;
    private String playerName;
    private String position;
    private Integer persona1;
    private Integer persona2;
    private Integer persona3;
    private Boolean hasVote;
    private Boolean hasPersonaVote;
    /** Misafir oyuncu (hesabı yok, oy veremez; oy cezası almaz). */
    private boolean guest;

    // Default constructor
    public RosterResponseDTO() {
    }

    // Getters and Setters

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getTeamColor() {
        return teamColor;
    }

    public void setTeamColor(String teamColor) {
        this.teamColor = teamColor;
    }

    public double getRating() {
        return Math.round(rating * 10.0) / 10.0;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public Integer getPlayerId() {
        return playerId;
    }

    public void setPlayerId(Integer playerId) {
        this.playerId = playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public Integer getPersona1() {
        return persona1;
    }

    public void setPersona1(Integer persona1) {
        this.persona1 = persona1;
    }

    public Integer getPersona2() {
        return persona2;
    }

    public void setPersona2(Integer persona2) {
        this.persona2 = persona2;
    }

    public Integer getPersona3() {
        return persona3;
    }

    public void setPersona3(Integer persona3) {
        this.persona3 = persona3;
    }

    public Boolean getHasVote() {
        return hasVote;
    }

    public void setHasVote(Boolean hasVote) {
        this.hasVote = hasVote;
    }

    public Boolean getHasPersonaVote() {
        return hasPersonaVote;
    }

    public void setHasPersonaVote(Boolean hasPersonaVote) {
        this.hasPersonaVote = hasPersonaVote;
    }

    public boolean isGuest() {
        return guest;
    }

    public void setGuest(boolean guest) {
        this.guest = guest;
    }
}
