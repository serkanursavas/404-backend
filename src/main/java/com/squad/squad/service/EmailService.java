package com.squad.squad.service;

public interface EmailService {
    void sendPasswordResetEmail(String toEmail, String resetLink);

    void sendPasswordResetCode(String toEmail, String code, int minutes);
}
