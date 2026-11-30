package com.squad.squad.service.impl;

import com.squad.squad.entity.Season;
import com.squad.squad.exception.NotFoundException;
import com.squad.squad.repository.SeasonRepository;
import com.squad.squad.repository.SquadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sezonlar (kullanıcı kararı 30 Kas 2026, ~/futza/dokumler/sezon-plani.md). Yarım yıl: Bahar 1 Oca–30 Haz, Güz 1 Tem–31 Ara.
 * İstatistik uçları sezon kimliği alır; tarih aralığı burada çözülür (kimlik yoksa = tüm zamanlar, eski sürümler bozulmaz).
 * Yeni sezon kendiliğinden açılır: her gece ve ekibin sezon listesi istendiğinde.
 */
@Service
public class SeasonService {

    private static final Logger log = LoggerFactory.getLogger(SeasonService.class);

    /** Sorgularda kullanılan aralık: from dahil, to hariç. */
    public record Range(LocalDateTime from, LocalDateTime to) {
        public static final Range ALL = new Range(LocalDateTime.of(1970, 1, 1, 0, 0), LocalDateTime.of(2100, 1, 1, 0, 0));
    }

    private final SeasonRepository seasonRepository;
    private final SquadRepository squadRepository;
    private final TransactionTemplate tx;

    public SeasonService(SeasonRepository seasonRepository, SquadRepository squadRepository,
                         PlatformTransactionManager transactionManager) {
        this.seasonRepository = seasonRepository;
        this.squadRepository = squadRepository;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** Sezon kimliği → tarih aralığı. null = tüm zamanlar. Başka ekibin sezonu = bulunamadı. */
    public Range range(Integer seasonId, Integer squadId) {
        if (seasonId == null) return Range.ALL;
        Season s = seasonRepository.findById(seasonId)
                .filter(x -> x.getSquadId().equals(squadId))
                .orElseThrow(() -> new NotFoundException("Season not found: " + seasonId));
        return new Range(s.getStartDate().atStartOfDay(), s.getEndDate().atStartOfDay());
    }

    /** Ekibin sezonları, yeniden eskiye; bugünkü sezon yoksa önce açılır. */
    public List<Season> list(Integer squadId) {
        ensureCurrent(squadId, LocalDate.now());
        return seasonRepository.findBySquadIdOrderByStartDateDesc(squadId);
    }

    public Season current(Integer squadId) {
        return ensureCurrent(squadId, LocalDate.now());
    }

    /** Bugünü içeren sezona kadar eksik sezonları açar (aradaki boş yarım yıllar dahil); bugünkü sezonu döner. */
    public Season ensureCurrent(Integer squadId, LocalDate today) {
        Season last = seasonRepository.findFirstBySquadIdOrderByStartDateDesc(squadId).orElse(null);
        if (last != null && last.contains(today)) return last;
        LocalDate start = last == null ? startOf(today) : last.getEndDate();
        Season created = last;
        while (!start.isAfter(today)) {
            created = createIfMissing(squadId, start);
            start = created.getEndDate();
        }
        return created;
    }

    private Season createIfMissing(Integer squadId, LocalDate start) {
        try {
            return tx.execute(s -> seasonRepository.findBySquadIdAndStartDate(squadId, start).orElseGet(() -> {
                Season season = seasonRepository.save(new Season(squadId, nameOf(start), start, start.plusMonths(6)));
                log.info("Season opened: squadId={}, {}", squadId, season.getName());
                return season;
            }));
        } catch (DataIntegrityViolationException e) { // aynı anda iki istek açmaya çalıştı
            return seasonRepository.findBySquadIdAndStartDate(squadId, start).orElseThrow();
        }
    }

    /** Her gece 00:01: bütün ekiplerde yeni sezon (1 Ocak / 1 Temmuz). */
    @Scheduled(cron = "0 1 0 * * *")
    public void openNewSeasons() {
        LocalDate today = LocalDate.now();
        for (Integer squadId : squadRepository.findAll().stream().map(sq -> sq.getId()).toList()) {
            try {
                ensureCurrent(squadId, today);
            } catch (Exception e) {
                log.error("Season open failed: squadId={}", squadId, e);
            }
        }
    }

    /** Günü içeren sezonun ilk günü: 1 Ocak ya da 1 Temmuz. */
    public static LocalDate startOf(LocalDate day) {
        return LocalDate.of(day.getYear(), day.getMonthValue() <= 6 ? 1 : 7, 1);
    }

    public static String nameOf(LocalDate start) {
        return start.getYear() + (start.getMonthValue() == 1 ? " Bahar" : " Güz");
    }
}
