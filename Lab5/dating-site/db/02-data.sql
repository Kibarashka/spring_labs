-- =====================================================================
-- ЛР5. Тестові дані.
-- Скрипт можна виконувати повторно: він очищає таблиці і скидає лічильники ключів,
-- тож після нього анкети знову мають id 1..5, а наступне запрошення отримає id 4.
-- =====================================================================

TRUNCATE TABLE invitations, profile_keywords, profiles RESTART IDENTITY;

-- id генеруються автоматично (IDENTITY): 1 - Anna, 2 - Oleg, 3 - Iryna, 4 - Maksym, 5 - Sofia
INSERT INTO profiles (name, age, public_info, private_info) VALUES
    ('Anna',   22, 'Люблю подорожі та музику',                         'anna@example.com'),
    ('Oleg',   25, 'Захоплююсь спортом',                               'oleg@example.com'),
    ('Iryna',  24, 'Фотографую міста і варю найкращу каву на районі',  'iryna@example.com'),
    ('Maksym', 27, NULL,                                               '+380 67 000 00 00'),
    ('Sofia',  21, 'Студентка КПІ, бігаю марафони',                    NULL);

INSERT INTO profile_keywords (profile_id, position, keyword) VALUES
    (1, 0, 'музика'), (1, 1, 'подорожі'),
    (2, 0, 'спорт'),  (2, 1, 'футбол'),
    (3, 0, 'фото'),   (3, 1, 'кава'),    (3, 2, 'подорожі'),
    (4, 0, 'ігри'),   (4, 1, 'кіно'),
    (5, 0, 'спорт'),  (5, 1, 'біг'),     (5, 2, 'книги');

-- id беруться з послідовності invitations_seq: 1, 2, 3
INSERT INTO invitations (sender_id, receiver_id, status, created_at) VALUES
    (2, 3, 'ACCEPTED', TIMESTAMP '2026-11-20 18:00:00'),
    (4, 1, 'PENDING',  TIMESTAMP '2026-11-25 10:15:00'),
    (5, 2, 'DECLINED', TIMESTAMP '2026-11-27 21:40:00');
