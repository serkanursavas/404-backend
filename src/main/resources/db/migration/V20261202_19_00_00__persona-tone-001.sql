-- Persona tonu (kullanıcı onayı 2 Ara 2026): kategori şampiyonu yalnız POSITIVE personalardan hesaplanır
-- ("Delik Eldiven" alan kaleci şampiyonu olmasın). Entity'de alan yok; yalnız yerel sorgular okur, yeni persona varsayılan POSITIVE.
ALTER TABLE persona ADD COLUMN IF NOT EXISTS tone varchar(10) NOT NULL DEFAULT 'POSITIVE';
DO $$ BEGIN
    ALTER TABLE persona ADD CONSTRAINT persona_tone_chk CHECK (tone IN ('POSITIVE', 'NEGATIVE', 'NEUTRAL'));
EXCEPTION WHEN duplicate_object THEN NULL; END $$;

UPDATE persona SET tone = 'NEGATIVE' WHERE name IN (
    'Delik Eldiven', 'Kova',
    'Kasap', 'Rakibin Gizli Silahı', 'Panik Atak',
    'Turist Ömer', 'Taktik Tıkanıklık', 'Slow Motion',
    'Gol Olamayan Golcü', 'Kayıp Forvet', 'Güiza', 'Guiza',
    'Risk Makinesi', 'Tribün Golcüsü', 'Fizik Gücü Sıfır', 'Basit İşler Zor Adam', 'Temas Kaçağı', 'Sabri Reyiz',
    'Barut', 'Düştü Kaldırmayın', 'Ben FC', 'Bahane Fabrikası', 'Erken Havlu', 'Zemin Uzmanı', 'VAR Odası',
    'Moral Katili');
UPDATE persona SET tone = 'NEUTRAL' WHERE name IN (
    'Nöbetçi Kaleci', 'Karambol Golcüsü', 'Jeneriklik', 'Rakip Trolleme Uzmanı', 'Yanlışlıkla Kahraman');

-- Kural değişti: özellikten önce bitmiş (törensiz) sezonların ödülleri sessizce yeniden hesaplansın
-- (SeasonCeremonyScheduler 10 dk içinde; ceremony=false → bildirim yok). Törenli sezonlara dokunulmaz.
UPDATE season SET awards_at = NULL WHERE ceremony = false AND end_date <= CURRENT_DATE;
