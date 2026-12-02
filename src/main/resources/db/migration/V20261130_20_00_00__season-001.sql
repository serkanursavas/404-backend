-- Sezonlar (kullanıcı kararı 30 Kas 2026, ~/futza/dokumler/sezon-plani.md): yarım yıl, ekip başına satır.
-- Bahar = 1 Ocak–30 Haziran, Güz = 1 Temmuz–31 Aralık. Aralık [start_date, end_date) — end_date dahil DEĞİL.
-- İstatistikler sezon kimliğiyle sorulur, tarih aralığı buradan okunur (parametrik: sınır değiştirmek = satır güncellemek).
CREATE TABLE IF NOT EXISTS season (
    id                 serial PRIMARY KEY,
    squad_id           integer      NOT NULL REFERENCES squad (id) ON DELETE CASCADE,
    name               varchar(40)  NOT NULL,
    start_date         date         NOT NULL,
    end_date           date         NOT NULL,
    -- false: özellikten önce bitmiş sezon → ödülleri sessiz hesaplanır (tören bildirimi yok)
    ceremony           boolean      NOT NULL DEFAULT true,
    -- ödüller hesaplanınca dolar; "son 2 hafta" bildirimi gidince dolar
    awards_at          timestamp,
    ending_notified_at timestamp,
    CONSTRAINT season_range_chk CHECK (end_date > start_date),
    CONSTRAINT season_squad_start_uq UNIQUE (squad_id, start_date)
);

-- Sezon ödülleri. Paylaşılan ödülde aynı (sezon, tür, kategori) için birden çok satır olur.
-- award_type: TOP_SCORER | PLAYER_OF_SEASON | MVP_KING | PERSONA_CHAMPION | SEASON_DUO
CREATE TABLE IF NOT EXISTS season_award (
    id                serial PRIMARY KEY,
    season_id         integer        NOT NULL REFERENCES season (id) ON DELETE CASCADE,
    award_type        varchar(30)    NOT NULL,
    category          varchar(30),                    -- PERSONA_CHAMPION: persona kategorisi
    player_id         integer        NOT NULL REFERENCES player (id),
    partner_player_id integer REFERENCES player (id), -- SEASON_DUO: ikilinin diğeri
    value             numeric(10, 2) NOT NULL,        -- gol / ortalama puan / MVP / persona maçı / birlikte galibiyet
    games             integer        NOT NULL          -- o sezonda oynadığı (ikilide birlikte oynadıkları) maç
);
CREATE INDEX IF NOT EXISTS season_award_season_idx ON season_award (season_id);
CREATE INDEX IF NOT EXISTS season_award_player_idx ON season_award (player_id);
CREATE INDEX IF NOT EXISTS season_award_partner_idx ON season_award (partner_player_id);

-- Her ekip için ilk maçının sezonundan bugünkü sezona kadar bütün sezonlar (maçı olmayan ekipte yalnız bugünkü).
WITH first_game AS (
    SELECT s.id AS squad_id, COALESCE(MIN(g.date_time), now()) AS first_at
    FROM squad s
             LEFT JOIN game g ON g.squad_id = s.id
    GROUP BY s.id
), first_start AS (
    SELECT squad_id,
           make_date(EXTRACT(YEAR FROM first_at)::int, CASE WHEN EXTRACT(MONTH FROM first_at) <= 6 THEN 1 ELSE 7 END, 1) AS d
    FROM first_game
)
INSERT INTO season (squad_id, name, start_date, end_date, ceremony)
SELECT fs.squad_id,
       EXTRACT(YEAR FROM gs)::int || CASE WHEN EXTRACT(MONTH FROM gs) = 1 THEN ' Bahar' ELSE ' Güz' END,
       gs::date,
       (gs + interval '6 months')::date,
       (gs + interval '6 months')::date > CURRENT_DATE -- bitmiş sezonlar: tören yok
FROM first_start fs,
     generate_series(fs.d::timestamp, now(), interval '6 months') gs
ON CONFLICT (squad_id, start_date) DO NOTHING;
