package com.squad.squad.service.impl;

import com.squad.squad.dto.user.AccountDeletionResult;
import com.squad.squad.entity.GroupMembership;
import com.squad.squad.entity.Player;
import com.squad.squad.entity.User;
import com.squad.squad.enums.GroupRole;
import com.squad.squad.exception.UserNotFoundException;
import com.squad.squad.repository.GroupMembershipRepository;
import com.squad.squad.repository.PlayerRepository;
import com.squad.squad.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Kullanıcının kendi hesabını silmesi (App Store / Google Play şartı, 29 Kas 2026).
 *
 * Kullanıcı satırı neredeyse her tabloda created_by/updated_by olarak bağlı olduğu için fiziksel silme yerine
 * ANONİMLEŞTİRME: giriş bilgileri ve kişisel veriler kalıcı olarak yok edilir, ekip geçmişi (gol, puan, maç) isimsiz kalır.
 *   - user: kullanıcı adı "silinmis-<id>", e-posta yok, şifre rastgele, pasif → giriş ve eski jetonlar çalışmaz
 *   - player (her ekipteki): "Silinmiş oyuncu", fotoğraf/ayak/mevki yok, pasif (yeni maç kadrosuna seçilmez)
 *   - silinir: ekip üyelikleri, cihaz jetonları, şifre sıfırlama kayıtları; bekleyen katılma/ekip istekleri reddedilir
 *   - katılma isteklerindeki ad/soyad ve Envers geçmiş tablolarındaki (…_log_table) eski kişisel veriler temizlenir
 * Bir ekibin tek admini silemez (önce adminliği devretmeli).
 */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);
    static final String DELETED_NAME = "Silinmiş";
    static final String DELETED_SURNAME = "oyuncu";

    private final UserRepository userRepository;
    private final GroupMembershipRepository groupMembershipRepository;
    private final PlayerRepository playerRepository;
    private final PasswordEncoder passwordEncoder;

    @PersistenceContext
    private EntityManager em;

    public AccountDeletionService(UserRepository userRepository, GroupMembershipRepository groupMembershipRepository,
                                  PlayerRepository playerRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.groupMembershipRepository = groupMembershipRepository;
        this.playerRepository = playerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AccountDeletionResult deleteOwnAccount(Integer userId, String password) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + userId));
        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            return AccountDeletionResult.wrongPassword();
        }

        List<GroupMembership> memberships = groupMembershipRepository.findByUserId(userId);
        List<String> lastAdminSquads = memberships.stream()
                .filter(m -> m.getRole() == GroupRole.ADMIN)
                .filter(m -> groupMembershipRepository.countBySquadIdAndRole(m.getSquad().getId(), GroupRole.ADMIN) <= 1)
                .filter(m -> groupMembershipRepository.findBySquadId(m.getSquad().getId()).size() > 1)
                .map(m -> m.getSquad().getName())
                .toList();
        if (!lastAdminSquads.isEmpty()) {
            return AccountDeletionResult.lastAdmin(lastAdminSquads);
        }

        List<Integer> playerIds = memberships.stream().map(m -> m.getPlayer().getId()).distinct().toList();

        // 1) Oyuncular: isimsiz + pasif (goller/puanlar ekip geçmişinde kalır)
        for (Player p : playerRepository.findAllById(playerIds)) {
            p.setName(DELETED_NAME);
            p.setSurname(DELETED_SURNAME);
            p.setPhoto(null);
            p.setFoot(null);
            p.setPosition(null);
            p.setActive(false);
        }

        // 2) Üyelikler
        groupMembershipRepository.deleteAll(memberships);

        // 3) Kullanıcı: giriş bilgileri yok edilir
        String anonymous = "silinmis-" + userId;
        user.setUsername(anonymous);
        user.setEmail(null);
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setActive(false);
        userRepository.save(user);
        em.flush();

        // 4) Envers dışı temizlik (native: geçmiş tablosuna yeni kişisel veri yazılmasın)
        native_("DELETE FROM device_tokens WHERE user_id = :u", "u", userId);
        native_("UPDATE device_tokens_log_table SET token = NULL WHERE user_id = :u", "u", userId);
        native_("DELETE FROM password_reset_token WHERE user_id = :u", "u", userId);
        native_("UPDATE password_reset_token_log_table SET token = NULL WHERE user_id = :u", "u", userId);
        // bekleyen istekler kapanır: silinmiş kullanıcı sonradan ekibe alınamasın / ekip kuramasın
        native_("UPDATE join_request SET status = 'REJECTED', reviewed_at = now() WHERE user_id = :u AND status = 'PENDING'", "u", userId);
        native_("UPDATE squad_request SET status = 'REJECTED' WHERE requested_by_user_id = :u AND status = 'PENDING'", "u", userId);
        native_("UPDATE join_request SET player_name = '" + DELETED_NAME + "', player_surname = '" + DELETED_SURNAME
                + "', player_position = NULL, player_foot = NULL WHERE user_id = :u", "u", userId);
        native_("UPDATE join_request_log_table SET player_name = '" + DELETED_NAME + "', player_surname = '" + DELETED_SURNAME
                + "', player_position = NULL, player_foot = NULL WHERE user_id = :u", "u", userId);
        em.createNativeQuery("UPDATE user_log_table SET username = :n, email = NULL, password = NULL WHERE id = :u")
                .setParameter("n", anonymous).setParameter("u", userId).executeUpdate();
        if (!playerIds.isEmpty()) {
            em.createNativeQuery("UPDATE player_log_table SET name = :n, surname = :s, photo = NULL, foot = NULL, position = NULL WHERE id IN (:ids)")
                    .setParameter("n", DELETED_NAME).setParameter("s", DELETED_SURNAME).setParameter("ids", playerIds)
                    .executeUpdate();
        }

        log.info("Account deleted (anonymized): userId={}, players={}", userId, playerIds);
        return AccountDeletionResult.deleted();
    }

    private void native_(String sql, String param, Object value) {
        em.createNativeQuery(sql).setParameter(param, value).executeUpdate();
    }
}
