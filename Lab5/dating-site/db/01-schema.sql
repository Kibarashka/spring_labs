-- =====================================================================
-- ЛР5. Схема БД сайту знайомств (PostgreSQL 17)
-- =====================================================================
-- Генерування первинних ключів показано двома способами:
--   * profiles.id    - autoincrement-поле (GENERATED ALWAYS AS IDENTITY);
--   * invitations.id - явна послідовність invitations_seq (CREATE SEQUENCE + DEFAULT nextval).
-- =====================================================================

DROP TABLE IF EXISTS invitations;
DROP TABLE IF EXISTS profile_keywords;
DROP TABLE IF EXISTS profiles;
DROP SEQUENCE IF EXISTS invitations_seq;

-- Анкети користувачів
CREATE TABLE profiles (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         VARCHAR(50)  NOT NULL,
    age          INTEGER      NOT NULL CHECK (age BETWEEN 18 AND 100),
    public_info  VARCHAR(500),
    private_info VARCHAR(200)
);

-- Ключові слова анкети (зв'язок 1:N). position зберігає порядок слів у анкеті.
-- Ключові слова видаляються разом з анкетою (ON DELETE CASCADE).
CREATE TABLE profile_keywords (
    profile_id BIGINT      NOT NULL REFERENCES profiles (id) ON DELETE CASCADE,
    position   INTEGER     NOT NULL,
    keyword    VARCHAR(30) NOT NULL,
    PRIMARY KEY (profile_id, position),
    CONSTRAINT uq_profile_keyword UNIQUE (profile_id, keyword)
);

CREATE INDEX idx_profile_keywords_keyword ON profile_keywords (keyword);

-- Послідовність для первинного ключа запрошень.
-- OWNED BY прив'язує її до стовпця: TRUNCATE ... RESTART IDENTITY скидає і її.
CREATE SEQUENCE invitations_seq START WITH 1 INCREMENT BY 1;

-- Запрошення. На відміну від ключових слів, каскадного видалення немає (ON DELETE RESTRICT):
-- перед видаленням анкети сервіс має видалити її запрошення в межах однієї транзакції.
CREATE TABLE invitations (
    id          BIGINT      NOT NULL DEFAULT nextval('invitations_seq') PRIMARY KEY,
    sender_id   BIGINT      NOT NULL REFERENCES profiles (id) ON DELETE RESTRICT,
    receiver_id BIGINT      NOT NULL REFERENCES profiles (id) ON DELETE RESTRICT,
    status      VARCHAR(10) NOT NULL DEFAULT 'PENDING'
                CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED')),
    created_at  TIMESTAMP   NOT NULL DEFAULT LOCALTIMESTAMP,
    CONSTRAINT chk_invitation_not_self CHECK (sender_id <> receiver_id),
    CONSTRAINT uq_invitation_pair UNIQUE (sender_id, receiver_id)
);

ALTER SEQUENCE invitations_seq OWNED BY invitations.id;

CREATE INDEX idx_invitations_receiver ON invitations (receiver_id);
