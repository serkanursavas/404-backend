-- Son görülme (kullanıcı kararı 2 Ara 2026): kim mobilden giriş yaptı / ne zaman en son açtı.
-- Web 2 Ara'da kapatıldı → kimliği doğrulanmış her istek mobil uygulamadan gelir; platform User-Agent'tan çıkarılır.
-- Envers denetimi YOK (her açılışta denetim satırı üretmesin); UserActivityService yerel upsert ile yazar.
CREATE TABLE IF NOT EXISTS user_activity (
    user_id       integer      PRIMARY KEY REFERENCES "user" (id) ON DELETE CASCADE,
    first_seen_at timestamp    NOT NULL,
    last_seen_at  timestamp    NOT NULL,
    platform      varchar(16)  NOT NULL,
    user_agent    varchar(200)
);
