-- Şifre sıfırlama uygulama içinde 6 haneli kodla (3 Ara 2026: web kapandı, e-postadaki link web'e gidiyordu).
ALTER TABLE password_reset_token ADD COLUMN IF NOT EXISTS code varchar(6);
ALTER TABLE password_reset_token ADD COLUMN IF NOT EXISTS attempts integer NOT NULL DEFAULT 0;
ALTER TABLE password_reset_token_log_table ADD COLUMN IF NOT EXISTS code varchar(6);
ALTER TABLE password_reset_token_log_table ADD COLUMN IF NOT EXISTS attempts integer;
