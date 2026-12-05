package com.example.datingsite.repository;

import com.example.datingsite.model.Profile;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Реалізація {@link ProfileDao} на основі {@link JdbcTemplate}.
 * <p>
 * Показано: {@link KeyHolder} для отримання згенерованого ключа, {@link RowMapper},
 * {@link ResultSetExtractor} (збирання анкети з кількох рядків JOIN-у), пакетне оновлення
 * ({@code batchUpdate}), {@code queryForObject} для скалярних значень.
 */
@Repository
public class JdbcTemplateProfileDao implements ProfileDao {

    private static final String INSERT_PROFILE = """
            INSERT INTO profiles (name, age, public_info, private_info)
            VALUES (?, ?, ?, ?)""";

    private static final String UPDATE_PROFILE = """
            UPDATE profiles
               SET name = ?, age = ?, public_info = ?, private_info = ?
             WHERE id = ?""";

    /**
     * Анкети з ключовими словами. Замість {base} підставляється підзапит до profiles
     * (з фільтрами, сортуванням і LIMIT/OFFSET), замість {order} - порядок сортування.
     * Пагінація виконується у підзапиті, щоб LIMIT рахував анкети, а не рядки JOIN-у.
     */
    private static final String SELECT_WITH_KEYWORDS = """
            SELECT p.id, p.name, p.age, p.public_info, p.private_info, k.keyword
              FROM ({base}) p
              LEFT JOIN profile_keywords k ON k.profile_id = p.id
             ORDER BY {order}, k.position""";

    private static final String INSERT_KEYWORD =
            "INSERT INTO profile_keywords (profile_id, position, keyword) VALUES (?, ?, ?)";

    /** Відповідність полів сортування стовпцям (захист від SQL-ін'єкції через параметр sort). */
    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "p.id",
            "name", "LOWER(p.name)",
            "age", "p.age");

    /** Відображення одного рядка таблиці profiles на об'єкт (без ключових слів). */
    private static final RowMapper<Profile> PROFILE_ROW_MAPPER = (rs, rowNum) -> new Profile(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getInt("age"),
            rs.getString("public_info"),
            rs.getString("private_info"),
            List.of());

    /**
     * Результат LEFT JOIN profiles × profile_keywords містить по рядку на кожне ключове слово.
     * Extractor проходить увесь ResultSet і збирає з цих рядків анкети, зберігаючи порядок.
     */
    private static final ResultSetExtractor<List<Profile>> PROFILES_WITH_KEYWORDS = rs -> {
        Map<Long, Profile> profiles = new LinkedHashMap<>();
        int rowNum = 0;
        while (rs.next()) {
            long id = rs.getLong("id");
            Profile profile = profiles.get(id);
            if (profile == null) {
                profile = PROFILE_ROW_MAPPER.mapRow(rs, rowNum);
                profiles.put(id, profile);
            }
            String keyword = rs.getString("keyword");
            if (keyword != null) {
                profile.getKeywords().add(keyword);
            }
            rowNum++;
        }
        return new ArrayList<>(profiles.values());
    };

    private final JdbcTemplate jdbcTemplate;

    public JdbcTemplateProfileDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ===== CRUD =====

    @Override
    public Long create(Profile profile) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            // Вказуємо, значення якого стовпця потрібно повернути після INSERT
            PreparedStatement ps = connection.prepareStatement(INSERT_PROFILE, new String[]{"id"});
            ps.setString(1, profile.getName());
            ps.setInt(2, profile.getAge());
            ps.setString(3, profile.getPublicInfo());
            ps.setString(4, profile.getPrivateInfo());
            return ps;
        }, keyHolder);

        Long id = keyHolder.getKeyAs(Long.class);
        profile.setId(id);
        return id;
    }

    @Override
    public Optional<Profile> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        List<Profile> result = queryWithKeywords(
                "SELECT * FROM profiles p WHERE p.id = ?", "p.id", id);
        return result.stream().findFirst();
    }

    @Override
    public boolean update(Profile profile) {
        int rows = jdbcTemplate.update(UPDATE_PROFILE,
                profile.getName(), profile.getAge(), profile.getPublicInfo(),
                profile.getPrivateInfo(), profile.getId());
        return rows == 1;
    }

    @Override
    public boolean deleteById(Long id) {
        return jdbcTemplate.update("DELETE FROM profiles WHERE id = ?", id) == 1;
    }

    @Override
    public boolean existsById(Long id) {
        if (id == null) {
            return false;
        }
        Boolean exists = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM profiles WHERE id = ?)", Boolean.class, id);
        return Boolean.TRUE.equals(exists);
    }

    // ===== ключові слова =====

    @Override
    public void insertKeywords(Long profileId, List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return;
        }
        // Пакетна обробка: усі INSERT надсилаються до БД одним пакетом
        jdbcTemplate.batchUpdate(INSERT_KEYWORD, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                ps.setLong(1, profileId);
                ps.setInt(2, i);
                ps.setString(3, keywords.get(i));
            }

            @Override
            public int getBatchSize() {
                return keywords.size();
            }
        });
    }

    @Override
    public int deleteKeywords(Long profileId) {
        return jdbcTemplate.update("DELETE FROM profile_keywords WHERE profile_id = ?", profileId);
    }

    // ===== пошук =====

    @Override
    public List<Profile> findAll() {
        return queryWithKeywords("SELECT * FROM profiles p", "p.id");
    }

    @Override
    public List<Profile> findByKeyword(String keyword) {
        return search(new ProfileFilter(keyword, null, null, null), "id", true, Integer.MAX_VALUE, 0);
    }

    @Override
    public List<Profile> findByAgeBetween(int minAge, int maxAge) {
        return queryWithKeywords(
                "SELECT * FROM profiles p WHERE p.age BETWEEN ? AND ?", "p.age, p.id", minAge, maxAge);
    }

    @Override
    public List<Profile> search(ProfileFilter filter, String sortField, boolean ascending, int limit, long offset) {
        String sortColumn = SORT_COLUMNS.get(sortField);
        if (sortColumn == null) {
            throw new IllegalArgumentException("Сортування за полем «" + sortField + "» не підтримується");
        }
        // Другорядне сортування за id робить порядок детермінованим
        String order = sortColumn + (ascending ? " ASC" : " DESC") + ", p.id";

        List<Object> params = new ArrayList<>();
        String base = "SELECT * FROM profiles p" + where(filter, params)
                + " ORDER BY " + order + " LIMIT ? OFFSET ?";
        params.add(limit);
        params.add(offset);
        return queryWithKeywords(base, order, params.toArray());
    }

    @Override
    public long count(ProfileFilter filter) {
        List<Object> params = new ArrayList<>();
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM profiles p" + where(filter, params), Long.class, params.toArray());
        return count == null ? 0 : count;
    }

    // ===== допоміжні методи =====

    private List<Profile> queryWithKeywords(String base, String order, Object... params) {
        String sql = SELECT_WITH_KEYWORDS.replace("{base}", base).replace("{order}", order);
        return jdbcTemplate.query(sql, PROFILES_WITH_KEYWORDS, params);
    }

    /** Будує умову WHERE з критеріїв фільтра; значення додаються до params (лише через параметри ?). */
    private static String where(ProfileFilter filter, List<Object> params) {
        List<String> conditions = new ArrayList<>();
        if (filter != null) {
            if (filter.keyword() != null && !filter.keyword().isBlank()) {
                conditions.add("""
                        EXISTS (SELECT 1 FROM profile_keywords pk
                                 WHERE pk.profile_id = p.id AND LOWER(pk.keyword) LIKE ? ESCAPE '\\')""");
                params.add(containsPattern(filter.keyword()));
            }
            if (filter.name() != null && !filter.name().isBlank()) {
                conditions.add("LOWER(p.name) LIKE ? ESCAPE '\\'");
                params.add(containsPattern(filter.name()));
            }
            if (filter.minAge() != null) {
                conditions.add("p.age >= ?");
                params.add(filter.minAge());
            }
            if (filter.maxAge() != null) {
                conditions.add("p.age <= ?");
                params.add(filter.maxAge());
            }
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    /** Шаблон LIKE "%фрагмент%"; символи %, _ та \ у фрагменті екрануються. */
    private static String containsPattern(String value) {
        String escaped = value.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
