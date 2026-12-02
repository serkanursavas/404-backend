package com.squad.squad.service.impl;

import com.squad.squad.entity.GroupMembership;
import com.squad.squad.entity.Season;
import com.squad.squad.entity.SeasonAward;
import com.squad.squad.repository.GroupMembershipRepository;
import com.squad.squad.repository.SeasonRepository;
import com.squad.squad.repository.SeasonStatsRepository;
import com.squad.squad.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Sezon töreni ve "son 2 hafta" bildirimi (kullanıcı kararı 30 Kas 2026, ~/futza/dokumler/sezon-plani.md). 10 dakikada bir:
 *  - Bitmiş, ödülü hesaplanmamış sezon:
 *      ceremony=false (özellikten önce bitmiş) → ödüller sessiz hesaplanır.
 *      ceremony=true  → bitişin ertesi günü 12:00'den sonra, oylaması açık maç kalmayınca, 10:00–24:00 arası:
 *                       ödüller + ekibe gizemli "şampiyonlar belli oldu" + kazananlara kişisel bildirim.
 *  - Süren sezon, bitime 14–10 gün kala, 12:00'den sonra, bir kez: ekibe "sezonun bitmesine 2 hafta".
 * Az maçlı sezonda (SeasonAwardService.MIN_GAMES) ödül yok → bildirim de yok.
 */
@Component
public class SeasonCeremonyScheduler {

    private static final Logger log = LoggerFactory.getLogger(SeasonCeremonyScheduler.class);

    static final int CEREMONY_HOUR = 12;
    static final int NOTIFY_FROM_HOUR = 10;
    static final int ENDING_DAYS = 14;
    static final int ENDING_LATEST_DAYS = 10;

    private final SeasonRepository seasonRepository;
    private final SeasonStatsRepository stats;
    private final SeasonAwardService awardService;
    private final GroupMembershipRepository membershipRepository;
    private final NotificationService notificationService;

    public SeasonCeremonyScheduler(SeasonRepository seasonRepository, SeasonStatsRepository stats,
                                   SeasonAwardService awardService, GroupMembershipRepository membershipRepository,
                                   NotificationService notificationService) {
        this.seasonRepository = seasonRepository;
        this.stats = stats;
        this.awardService = awardService;
        this.membershipRepository = membershipRepository;
        this.notificationService = notificationService;
    }

    @Scheduled(cron = "0 */10 * * * *")
    public void run() {
        run(LocalDateTime.now());
    }

    void run(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        for (Season s : seasonRepository.findAll()) {
            if (s.getAwardsAt() != null) continue;
            try {
                if (!s.getEndDate().isAfter(today)) {
                    if (!s.isCeremony()) awardService.compute(s.getId());
                    else if (ceremonyDue(s, now)) ceremony(s);
                } else if (endingDue(s, now)) {
                    endingNotice(s, now);
                }
            } catch (Exception e) {
                log.error("Season job failed: seasonId={}", s.getId(), e);
            }
        }
    }

    private boolean ceremonyDue(Season s, LocalDateTime now) {
        if (now.isBefore(s.getEndDate().atTime(CEREMONY_HOUR, 0))) return false;
        if (now.getHour() < NOTIFY_FROM_HOUR) return false;
        // Oylama başlangıçtan VOTING_HOURS sonra kendiliğinden kapanır; daha yeni ve oylanmamış maç = bekle
        LocalDateTime since = now.minusHours(VotingDeadlineService.VOTING_HOURS + 1);
        return stats.countPendingVotes(s.getSquadId(), s.getStartDate().atStartOfDay(), s.getEndDate().atStartOfDay(), since) == 0;
    }

    private void ceremony(Season s) {
        List<SeasonAward> awards = awardService.compute(s.getId());
        if (awards.isEmpty()) return;
        Map<Integer, Integer> userByPlayer = userByPlayer(s.getSquadId());

        Map<String, Object> data = data("SEASON_AWARDS", s);
        notificationService.sendPushToUsers(new HashSet<>(userByPlayer.values()),
                "🏆 " + s.getName() + " şampiyonları belli oldu", "Kupayı kim kaldırdı? Görmek için dokun.", data);

        // Kazananlara kişisel: oyuncu → kazandığı ödüllerin adları (ikilide iki oyuncu da)
        Map<Integer, List<String>> won = new LinkedHashMap<>();
        for (SeasonAward a : awards) {
            won.computeIfAbsent(a.getPlayerId(), k -> new ArrayList<>()).add(awardName(a));
            if (a.getPartnerPlayerId() != null) won.computeIfAbsent(a.getPartnerPlayerId(), k -> new ArrayList<>()).add(awardName(a));
        }
        won.forEach((playerId, names) -> {
            Integer userId = userByPlayer.get(playerId);
            if (userId == null) return; // hesabı yok / silinmiş
            Map<String, Object> d = data("SEASON_WINNER", s);
            d.put("playerId", playerId);
            String title = names.size() == 1 ? "Tebrikler! 🏆" : "Tebrikler! " + names.size() + " kupa 🏆";
            // "Gol Kralı sensin! 2026 Güz kupası profilinde." (sezon adına ek getirmemek için ayrı cümle)
            String body = names.size() > 1 ? s.getName() + ": " + String.join(" · ", names) + ". Kupaların profilinde."
                    : names.get(0).equals("Sezonun İkilisi") ? "Sezonun İkilisi sizsiniz! " + s.getName() + " kupası profilinde."
                    : names.get(0) + " sensin! " + s.getName() + " kupası profilinde.";
            notificationService.sendPushToUsers(Set.of(userId), title, body, d);
        });
        log.info("Season ceremony sent: seasonId={} ({}), winners={}", s.getId(), s.getName(), won.keySet());
    }

    private boolean endingDue(Season s, LocalDateTime now) {
        if (!s.isCeremony() || s.getEndingNotifiedAt() != null) return false;
        LocalDate first = s.getEndDate().minusDays(ENDING_DAYS), last = s.getEndDate().minusDays(ENDING_LATEST_DAYS);
        LocalDate today = now.toLocalDate();
        if (today.isBefore(first) || today.isAfter(last) || now.getHour() < CEREMONY_HOUR) return false;
        return stats.countPlayedGames(s.getSquadId(), s.getStartDate().atStartOfDay(), s.getEndDate().atStartOfDay()) > 0;
    }

    private void endingNotice(Season s, LocalDateTime now) {
        s.setEndingNotifiedAt(now);
        seasonRepository.save(s);
        notificationService.sendPushToUsers(new HashSet<>(userByPlayer(s.getSquadId()).values()),
                "Sezonun bitmesine 2 hafta kaldı ⏳", "Son düzlük: krallık yarışı kızışıyor, sıralamaya bak.",
                data("SEASON_ENDING", s));
        log.info("Season ending notice sent: seasonId={} ({})", s.getId(), s.getName());
    }

    private Map<Integer, Integer> userByPlayer(Integer squadId) {
        return membershipRepository.findBySquadId(squadId).stream()
                .filter(GroupMembership::isActive)
                .collect(Collectors.toMap(gm -> gm.getPlayer().getId(), gm -> gm.getUser().getId(), (a, b) -> a));
    }

    private static Map<String, Object> data(String type, Season s) {
        Map<String, Object> d = new HashMap<>();
        d.put("type", type);
        d.put("squadId", s.getSquadId());
        d.put("seasonId", s.getId());
        return d;
    }

    static String awardName(SeasonAward a) {
        return switch (a.getType()) {
            case TOP_SCORER -> "Gol Kralı";
            case PLAYER_OF_SEASON -> "Sezonun Oyuncusu";
            case MVP_KING -> "Maçların Adamı";
            case SEASON_DUO -> "Sezonun İkilisi";
            case PERSONA_CHAMPION -> categoryName(a.getCategory()) + " şampiyonu";
        };
    }

    static String categoryName(String category) {
        return switch (category == null ? "" : category) {
            case "bireysel" -> "Bireysel";
            case "defans" -> "Defans";
            case "forvet" -> "Forvet";
            case "kaleci" -> "Kaleci";
            case "orta_saha" -> "Orta saha";
            case "takim_dinamigi" -> "Takım dinamiği";
            case "teknik" -> "Teknik";
            default -> category;
        };
    }
}
