-- Reference data only: roles, session types, specialties (transferred from
-- db/init/002_reference_data.sql) plus the geography seed of phase 3.5.
-- No users, no patient data, no credentials.

INSERT INTO roles (id, name) VALUES
    (1, 'PATIENT'),
    (2, 'ELDERLY'),
    (3, 'DOCTOR'),
    (4, 'ADMIN');

INSERT INTO session_types (code, display_name) VALUES
    ('IN_PERSON', 'In-person'),
    ('VIRTUAL',   'Virtual'),
    ('BOTH',      'In-person or virtual');

-- The names and their order are the contract of RuleBasedSymptomAnalyzer and VoiceIntentParser
-- (and of assessment-scenarios.json, which refers to the ids below): do not reorder.
INSERT INTO specialties (name) VALUES
    ('General Practice'),
    ('Internal Medicine'),
    ('Cardiology'),
    ('Neurology'),
    ('Dermatology'),
    ('Orthopedics'),
    ('Ear, Nose and Throat'),
    ('Gastroenterology'),
    ('Psychiatry'),
    ('Pediatrics');

-- ---------------------------------------------------------------------------
-- 31 provinces of Iran
-- ---------------------------------------------------------------------------
INSERT INTO provinces (code, name) VALUES
    ('01', 'Alborz'),
    ('02', 'Ardabil'),
    ('03', 'Bushehr'),
    ('04', 'Chaharmahal and Bakhtiari'),
    ('05', 'East Azerbaijan'),
    ('06', 'Isfahan'),
    ('07', 'Fars'),
    ('08', 'Gilan'),
    ('09', 'Golestan'),
    ('10', 'Hamadan'),
    ('11', 'Hormozgan'),
    ('12', 'Ilam'),
    ('13', 'Kerman'),
    ('14', 'Kermanshah'),
    ('15', 'Khuzestan'),
    ('16', 'Kohgiluyeh and Boyer-Ahmad'),
    ('17', 'Kurdistan'),
    ('18', 'Lorestan'),
    ('19', 'Markazi'),
    ('20', 'Mazandaran'),
    ('21', 'North Khorasan'),
    ('22', 'Qazvin'),
    ('23', 'Qom'),
    ('24', 'Razavi Khorasan'),
    ('25', 'Semnan'),
    ('26', 'Sistan and Baluchestan'),
    ('27', 'South Khorasan'),
    ('28', 'Tehran'),
    ('29', 'West Azerbaijan'),
    ('30', 'Yazd'),
    ('31', 'Zanjan');

-- Provincial capitals plus the largest cities. This is intentionally not the full official list:
-- the complete municipal catalogue is a data task (see the final report).
INSERT INTO cities (province_id, name)
SELECT p.id, c.city
  FROM (VALUES
        ('Alborz', 'Karaj'), ('Alborz', 'Fardis'), ('Alborz', 'Hashtgerd'), ('Alborz', 'Eshtehard'),
        ('Ardabil', 'Ardabil'), ('Ardabil', 'Parsabad'), ('Ardabil', 'Meshgin Shahr'), ('Ardabil', 'Khalkhal'),
        ('Bushehr', 'Bushehr'), ('Bushehr', 'Borazjan'), ('Bushehr', 'Bandar Ganaveh'), ('Bushehr', 'Khormoj'),
        ('Chaharmahal and Bakhtiari', 'Shahrekord'), ('Chaharmahal and Bakhtiari', 'Borujen'),
        ('Chaharmahal and Bakhtiari', 'Farsan'),
        ('East Azerbaijan', 'Tabriz'), ('East Azerbaijan', 'Maragheh'), ('East Azerbaijan', 'Marand'),
        ('East Azerbaijan', 'Mianeh'), ('East Azerbaijan', 'Ahar'),
        ('Isfahan', 'Isfahan'), ('Isfahan', 'Kashan'), ('Isfahan', 'Khomeyni Shahr'),
        ('Isfahan', 'Najafabad'), ('Isfahan', 'Shahreza'),
        ('Fars', 'Shiraz'), ('Fars', 'Marvdasht'), ('Fars', 'Jahrom'), ('Fars', 'Kazerun'), ('Fars', 'Lar'),
        ('Gilan', 'Rasht'), ('Gilan', 'Bandar Anzali'), ('Gilan', 'Lahijan'), ('Gilan', 'Astara'),
        ('Golestan', 'Gorgan'), ('Golestan', 'Gonbad-e Kavus'), ('Golestan', 'Aliabad-e Katul'),
        ('Golestan', 'Bandar Torkaman'),
        ('Hamadan', 'Hamadan'), ('Hamadan', 'Malayer'), ('Hamadan', 'Nahavand'), ('Hamadan', 'Tuyserkan'),
        ('Hormozgan', 'Bandar Abbas'), ('Hormozgan', 'Qeshm'), ('Hormozgan', 'Minab'),
        ('Hormozgan', 'Bandar Lengeh'),
        ('Ilam', 'Ilam'), ('Ilam', 'Dehloran'), ('Ilam', 'Abdanan'),
        ('Kerman', 'Kerman'), ('Kerman', 'Sirjan'), ('Kerman', 'Rafsanjan'), ('Kerman', 'Bam'),
        ('Kerman', 'Jiroft'),
        ('Kermanshah', 'Kermanshah'), ('Kermanshah', 'Eslamabad-e Gharb'), ('Kermanshah', 'Harsin'),
        ('Kermanshah', 'Kangavar'),
        ('Khuzestan', 'Ahvaz'), ('Khuzestan', 'Abadan'), ('Khuzestan', 'Dezful'),
        ('Khuzestan', 'Masjed Soleyman'), ('Khuzestan', 'Khorramshahr'),
        ('Kohgiluyeh and Boyer-Ahmad', 'Yasuj'), ('Kohgiluyeh and Boyer-Ahmad', 'Dehdasht'),
        ('Kohgiluyeh and Boyer-Ahmad', 'Dogonbadan'),
        ('Kurdistan', 'Sanandaj'), ('Kurdistan', 'Saqqez'), ('Kurdistan', 'Marivan'), ('Kurdistan', 'Baneh'),
        ('Lorestan', 'Khorramabad'), ('Lorestan', 'Borujerd'), ('Lorestan', 'Dorud'),
        ('Lorestan', 'Aligudarz'),
        ('Markazi', 'Arak'), ('Markazi', 'Saveh'), ('Markazi', 'Khomeyn'), ('Markazi', 'Mahallat'),
        ('Mazandaran', 'Sari'), ('Mazandaran', 'Babol'), ('Mazandaran', 'Amol'),
        ('Mazandaran', 'Qaem Shahr'), ('Mazandaran', 'Chalous'), ('Mazandaran', 'Behshahr'),
        ('North Khorasan', 'Bojnord'), ('North Khorasan', 'Shirvan'), ('North Khorasan', 'Esfarayen'),
        ('Qazvin', 'Qazvin'), ('Qazvin', 'Takestan'), ('Qazvin', 'Alvand'),
        ('Qom', 'Qom'),
        ('Razavi Khorasan', 'Mashhad'), ('Razavi Khorasan', 'Neyshabur'), ('Razavi Khorasan', 'Sabzevar'),
        ('Razavi Khorasan', 'Torbat-e Heydarieh'), ('Razavi Khorasan', 'Quchan'),
        ('Razavi Khorasan', 'Kashmar'),
        ('Semnan', 'Semnan'), ('Semnan', 'Shahroud'), ('Semnan', 'Damghan'), ('Semnan', 'Garmsar'),
        ('Sistan and Baluchestan', 'Zahedan'), ('Sistan and Baluchestan', 'Zabol'),
        ('Sistan and Baluchestan', 'Chabahar'), ('Sistan and Baluchestan', 'Saravan'),
        ('Sistan and Baluchestan', 'Iranshahr'),
        ('South Khorasan', 'Birjand'), ('South Khorasan', 'Qaen'), ('South Khorasan', 'Ferdows'),
        ('South Khorasan', 'Tabas'),
        ('Tehran', 'Tehran'), ('Tehran', 'Islamshahr'), ('Tehran', 'Shahriar'), ('Tehran', 'Varamin'),
        ('Tehran', 'Pakdasht'), ('Tehran', 'Robat Karim'), ('Tehran', 'Qarchak'),
        ('West Azerbaijan', 'Urmia'), ('West Azerbaijan', 'Khoy'), ('West Azerbaijan', 'Miyandoab'),
        ('West Azerbaijan', 'Bukan'), ('West Azerbaijan', 'Mahabad'),
        ('Yazd', 'Yazd'), ('Yazd', 'Meybod'), ('Yazd', 'Ardakan'), ('Yazd', 'Bafq'),
        ('Zanjan', 'Zanjan'), ('Zanjan', 'Abhar'), ('Zanjan', 'Khorramdarreh')
       ) AS c(province, city)
  JOIN provinces p ON p.name = c.province;
