package com.squad.squad.service.impl;

import com.squad.squad.entity.Game;
import com.squad.squad.entity.GameNotificationState;
import com.squad.squad.entity.GroupMembership;
import com.squad.squad.entity.Roster;
import com.squad.squad.repository.GameNotificationStateRepository;
import com.squad.squad.repository.GameRepository;
import com.squad.squad.repository.GroupMembershipRepository;
import com.squad.squad.repository.RosterRepository;
import com.squad.squad.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Maç günü hatırlatması (kullanıcı kararı 4 Ara 2026): maçtan HOURS_BEFORE saat önce, kadrodaki hesabı olan herkese bir kez.
 *   "Bugün 22:00 maç var ⚽" · "Saha · Siyah takımdasın"   (maç gece yarısından sonraysa "Bu gece 00:30 maç var")
 * Gönderim anı 00:00–08:00'a düşerse maç günü 08:00'e kayar; o da maça 1 saatten az kalıyorsa gönderilmez.
 * Maç gönderim anından sonra kurulduysa gönderilmez ("Yeni maç oluşturuldu" zaten gitti). Sunucu kapalı kalıp gecikirse
 * maç başlayana kadar yine gönderilir. Gönderildiği an game_notification_state.match_day_sent_at'te.
 */
@Component
public class MatchDayReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(MatchDayReminderScheduler.class);

    static final int HOURS_BEFORE = 5;
    static final int QUIET_UNTIL_HOUR = 8;

    private final GameRepository gameRepository;
    private final RosterRepository rosterRepository;
    private final GroupMembershipRepository groupMembershipRepository;
    private final GameNotificationStateRepository stateRepository;
    private final NotificationService notificationService;
    private final TransactionTemplate tx;

    public MatchDayReminderScheduler(GameRepository gameRepository, RosterRepository rosterRepository,
                                     GroupMembershipRepository groupMembershipRepository,
                                     GameNotificationStateRepository stateRepository,
                                     NotificationService notificationService,
                                     PlatformTransactionManager transactionManager) {
        this.gameRepository = gameRepository;
        this.rosterRepository = rosterRepository;
        this.groupMembershipRepository = groupMembershipRepository;
        this.stateRepository = stateRepository;
        this.notificationService = notificationService;
        this.tx = new TransactionTemplate(transactionManager);
    }

    private record Push(Integer userId, String title, String body, Map<String, Object> data) {
    }

    @Scheduled(cron = "30 */5 * * * *")
    public void run() {
        run(LocalDateTime.now());
    }

    void run(LocalDateTime now) {
        List<Integer> gameIds = gameRepository.findUpcomingBetween(now, now.plusHours(HOURS_BEFORE))
                .stream().map(Game::getId).toList();
        for (Integer gameId : gameIds) {
            try {
                List<Push> pushes = tx.execute(s -> process(gameId, now));
                if (pushes == null) continue;
                for (Push p : pushes) notificationService.sendPushToUsers(Set.of(p.userId()), p.title(), p.body(), p.data());
                if (!pushes.isEmpty()) log.info("Match day reminder sent: gameId={}, users={}", gameId, pushes.size());
            } catch (Exception e) {
                log.error("Match day reminder failed: gameId={}", gameId, e);
            }
        }
    }

    /** Gönderim anı; null = bu maça hatırlatma yok. */
    static LocalDateTime dueTime(LocalDateTime kickoff) {
        LocalDateTime due = kickoff.minusHours(HOURS_BEFORE);
        if (due.getHour() < QUIET_UNTIL_HOUR) due = kickoff.toLocalDate().atTime(QUIET_UNTIL_HOUR, 0);
        return due.isAfter(kickoff.minusHours(1)) ? null : due;
    }

    private List<Push> process(Integer gameId, LocalDateTime now) {
        Game game = gameRepository.findById(gameId).orElse(null);
        if (game == null || game.isPlayed() || game.isVoted() || game.getSquad() == null) return null;
        LocalDateTime kickoff = game.getDateTime();
        LocalDateTime due = dueTime(kickoff);
        if (due == null || now.isBefore(due) || !now.isBefore(kickoff)) return null;

        GameNotificationState state = stateRepository.findById(gameId).orElseGet(() -> new GameNotificationState(gameId));
        if (state.getMatchDaySentAt() != null) return null;
        state.setMatchDaySentAt(now);
        stateRepository.save(state);
        if (game.getCreatedAt() != null && game.getCreatedAt().isAfter(due)) return List.of();

        Integer squadId = game.getSquad().getId();
        Map<Integer, Integer> userByPlayer = groupMembershipRepository.findBySquadId(squadId).stream()
                .filter(GroupMembership::isActive)
                .collect(Collectors.toMap(gm -> gm.getPlayer().getId(), gm -> gm.getUser().getId(), (a, b) -> a));

        String time = String.format("%02d:%02d", kickoff.getHour(), kickoff.getMinute());
        String title = (kickoff.toLocalDate().isAfter(now.toLocalDate()) ? "Bu gece " : "Bugün ") + time + " maç var ⚽";
        String place = game.getGameLocation() != null ? game.getGameLocation().getLocation() : null;

        List<Push> pushes = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (Roster r : rosterRepository.findAllByGameId(gameId)) {
            if (!r.isActive() || r.getPlayer() == null) continue;
            Integer userId = userByPlayer.get(r.getPlayer().getId());
            if (userId == null || !seen.add(userId)) continue;
            String team = "BLACK".equals(r.getTeamColor()) ? "Siyah takımdasın."
                    : "WHITE".equals(r.getTeamColor()) ? "Beyaz takımdasın." : "Kadroda sen de varsın.";
            String body = place == null || place.isBlank() ? team : place + " · " + team;
            Map<String, Object> data = new HashMap<>();
            data.put("type", "MATCH_DAY");
            data.put("gameId", gameId);
            data.put("squadId", squadId);
            pushes.add(new Push(userId, title, body, data));
        }
        return pushes;
    }
}
