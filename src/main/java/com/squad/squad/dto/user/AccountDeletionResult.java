package com.squad.squad.dto.user;

import java.util.List;

/** DELETE /api/users/me sonucu: silindi, şifre yanlış ya da tek admin olduğu ekipler var. */
public record AccountDeletionResult(Status status, List<String> lastAdminSquads) {

    public enum Status { DELETED, WRONG_PASSWORD, LAST_ADMIN }

    public static AccountDeletionResult deleted() {
        return new AccountDeletionResult(Status.DELETED, List.of());
    }

    public static AccountDeletionResult wrongPassword() {
        return new AccountDeletionResult(Status.WRONG_PASSWORD, List.of());
    }

    public static AccountDeletionResult lastAdmin(List<String> squads) {
        return new AccountDeletionResult(Status.LAST_ADMIN, squads);
    }
}
