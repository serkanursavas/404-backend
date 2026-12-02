-- Persona metinleri futbol diline göre düzeltildi (kullanıcı onayı 2 Ara 2026). Yalnız metin; kimlik/kategori değişmez.
UPDATE persona SET description = 'Maç boyunca sahada kaybolan, ne top alabilen ne de etkili koşular yapabilen santrafor.'
 WHERE name = 'Kayıp Forvet';
UPDATE persona SET description = 'Sürekli gereksiz yan pas yapan, oyunu ileriye taşıyamayan ve temposuz futbol oynayan orta saha oyuncusu.'
 WHERE name = 'Taktik Tıkanıklık';
UPDATE persona SET description = 'Basit top kayıpları yapan, rakiplere gereksiz pozisyonlar veren güvenilmez oyuncu.'
 WHERE name = 'Risk Makinesi';
UPDATE persona SET description = 'Rakiplerine karşı mental olarak hep bir adım önde olan oyuncu.'
 WHERE name = 'Mentalist';
UPDATE persona SET description = 'Köşelere uzanıp imkânsız topları çıkaran, uçarak kurtarış yapan kaleci.'
 WHERE name = 'Uçan Panter';
UPDATE persona SET description = 'İkili mücadelelerin hiçbirini kazanamayan, rakiplerle temas etmekten kaçınan oyuncu.'
 WHERE name = 'Fizik Gücü Sıfır';
UPDATE persona SET name = 'Güiza'
 WHERE name = 'Guiza';
