-- Maç günü hatırlatması (kullanıcı kararı 4 Ara 2026): maçtan 5 saat önce kadroya bir kez. Gönderildiği an burada.
ALTER TABLE game_notification_state ADD COLUMN IF NOT EXISTS match_day_sent_at timestamp;
