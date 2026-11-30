package com.squad.squad.service.impl;

import com.squad.squad.entity.Game;
import com.squad.squad.entity.Player;
import com.squad.squad.entity.Roster;
import com.squad.squad.entity.RosterPersona;
import com.squad.squad.event.MVPAnnouncedEvent;
import com.squad.squad.repository.GameRepository;
import com.squad.squad.repository.PlayerRepository;
import com.squad.squad.repository.RatingRepository;
import com.squad.squad.repository.RosterPersonaRepository;
import com.squad.squad.repository.RosterRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Oylamanın süreyle kapanması + oy vermeyene ceza (kullanıcı kararı 30 Kas 2026).
 *
 * Normalde oylama herkes oy verince kapanır (RatingServiceImpl.checkIfVotingIsComplete). Bir kişi bile oy vermezse
 * hiç kapanmıyordu; artık başlangıçtan VOTING_HOURS sonra VoteReminderScheduler bunu çağırır ve oylama eldeki oylarla kapanır:
 *   - maç puanı = aldığı puanların ortalaması; hiç puan almadıysa (takım arkadaşları oy vermedi) 0 değil,
 *     genel ortalaması (o da yoksa maçın ortalaması, o da yoksa NEUTRAL) — genel puanı haksız yere çökmesin
 *   - oy vermeyenin maç puanı PENALTY düşer, en az MIN_RATING (misafir oyuncular hariç: hesapları yok, oy veremezler)
 *   - personalar, genel puanlar, MVP ve "Oylamalar tamamlandı" normal kapanıştaki gibi
 * İstek bağlamı (kadro başlığı) yok: kadro maçın kendisinden okunur.
 */
@Service
public class VotingDeadlineService {

    private static final Logger log = LoggerFactory.getLogger(VotingDeadlineService.class);

    public static final int VOTING_HOURS = 24;
    public static final double PENALTY = 2.0;
    static final double MIN_RATING = 1.0;
    static final double NEUTRAL = 6.0;

    private final GameRepository gameRepository;
    private final RosterRepository rosterRepository;
    private final RatingRepository ratingRepository;
    private final RosterPersonaRepository rosterPersonaRepository;
    private final PlayerRepository playerRepository;
    private final ApplicationEventPublisher eventPublisher;

    public VotingDeadlineService(GameRepository gameRepository, RosterRepository rosterRepository,
                                 RatingRepository ratingRepository, RosterPersonaRepository rosterPersonaRepository,
                                 PlayerRepository playerRepository, ApplicationEventPublisher eventPublisher) {
        this.gameRepository = gameRepository;
        this.rosterRepository = rosterRepository;
        this.ratingRepository = ratingRepository;
        this.rosterPersonaRepository = rosterPersonaRepository;
        this.playerRepository = playerRepository;
        this.eventPublisher = eventPublisher;
    }

    /** Kapanış sonucu: ceza alan (oy vermeyen) oyuncuların kimlikleri. Oylama zaten kapanmışsa null. */
    public record Result(Integer squadId, List<Integer> penalizedPlayerIds) {
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Result closeVoting(Integer gameId) {
        Game game = gameRepository.findByIdWithLock(gameId).orElse(null);
        if (game == null || game.isVoted() || game.getSquad() == null) return null;
        Integer squadId = game.getSquad().getId();

        List<Roster> rosters = rosterRepository.findAllByGameId(gameId);
        Map<Roster, Double> received = new HashMap<>();
        double sum = 0;
        int count = 0;
        for (Roster r : rosters) {
            Double avg = ratingRepository.findAverageRatingByRoster(r);
            received.put(r, avg);
            if (avg != null) {
                sum += avg;
                count++;
            }
        }
        double gameAverage = count > 0 ? sum / count : NEUTRAL;

        List<Integer> penalized = new ArrayList<>();
        for (Roster r : rosters) {
            Double avg = received.get(r);
            double rating;
            if (avg != null) {
                rating = avg;
            } else {
                Double general = r.getPlayer().getRating();
                rating = general != null && general > 0 ? general : gameAverage;
            }
            if (!Boolean.TRUE.equals(r.getHasVote()) && !r.getPlayer().isGuest()) { // misafir oy veremez → ceza yok
                rating = Math.max(MIN_RATING, rating - PENALTY);
                penalized.add(r.getPlayer().getId());
            }
            r.setRating(rating);

            List<RosterPersona> top = rosterPersonaRepository.findTop3ByRosterId(r.getId());
            r.setPersona1(!top.isEmpty() ? top.get(0).getPersona().getId() : null);
            r.setPersona2(top.size() > 1 ? top.get(1).getPersona().getId() : null);
            r.setPersona3(top.size() > 2 ? top.get(2).getPersona().getId() : null);
        }
        rosterRepository.saveAll(rosters);
        rosterRepository.flush();

        // Genel puan = oyuncunun bu ekipteki bütün maç puanlarının ortalaması (RosterServiceImpl.updatePlayerGeneralRating ile aynı)
        for (Roster r : rosters) {
            Player p = r.getPlayer();
            double general = rosterRepository.findRosterByPlayerIdAndSquadId(p.getId(), squadId).stream()
                    .mapToDouble(Roster::getRating).average().orElse(0.0);
            p.setRating(general);
            playerRepository.save(p);
        }

        game.setVoted(true);
        Integer mvpId = rosterPersonaRepository.findMvpByGameId(gameId); // yalnız bu maçın MVP oyları
        game.setMvpId(mvpId);
        gameRepository.save(game);

        if (mvpId != null) {
            String mvpName = playerRepository.findById(mvpId).map(Player::getName).orElse("");
            eventPublisher.publishEvent(new MVPAnnouncedEvent(gameId, squadId, mvpName));
        }
        log.info("Voting closed at deadline: gameId={}, penalized players={}", gameId, penalized);
        return new Result(squadId, penalized);
    }
}
