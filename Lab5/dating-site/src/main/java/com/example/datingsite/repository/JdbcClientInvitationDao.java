package com.example.datingsite.repository;

import com.example.datingsite.model.Invitation;
import com.example.datingsite.model.InvitationStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Реалізація {@link InvitationDao} на основі {@link JdbcClient} (fluent API, Spring 6.1+).
 * <p>
 * Показано: іменовані параметри (:name), кінцеві методи {@code .optional()}, {@code .list()},
 * {@code .single()}, оновлення з поверненням кількості змінених рядків та ключа через {@link KeyHolder}.
 */
@Repository
public class JdbcClientInvitationDao implements InvitationDao {

    private static final String SELECT = """
            SELECT id, sender_id, receiver_id, status, created_at
              FROM invitations""";

    private static final RowMapper<Invitation> ROW_MAPPER = (rs, rowNum) -> new Invitation(
            rs.getLong("id"),
            rs.getLong("sender_id"),
            rs.getLong("receiver_id"),
            InvitationStatus.valueOf(rs.getString("status")),
            rs.getObject("created_at", LocalDateTime.class));

    private final JdbcClient jdbcClient;

    public JdbcClientInvitationDao(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // ===== CRUD =====

    @Override
    public Long create(Long senderId, Long receiverId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql("INSERT INTO invitations (sender_id, receiver_id) VALUES (:senderId, :receiverId)")
                .param("senderId", senderId)
                .param("receiverId", receiverId)
                .update(keyHolder, "id");
        return keyHolder.getKeyAs(Long.class);
    }

    @Override
    public Optional<Invitation> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jdbcClient.sql(SELECT + " WHERE id = :id")
                .param("id", id)
                .query(ROW_MAPPER)
                .optional();
    }

    @Override
    public boolean updateStatus(Long id, InvitationStatus expected, InvitationStatus newStatus) {
        int rows = jdbcClient.sql("""
                        UPDATE invitations
                           SET status = :newStatus
                         WHERE id = :id AND status = :expected""")
                .param("newStatus", newStatus.name())
                .param("id", id)
                .param("expected", expected.name())
                .update();
        return rows == 1;
    }

    @Override
    public boolean deleteById(Long id) {
        return jdbcClient.sql("DELETE FROM invitations WHERE id = :id")
                .param("id", id)
                .update() == 1;
    }

    @Override
    public int deleteByProfileId(Long profileId) {
        return jdbcClient.sql("DELETE FROM invitations WHERE sender_id = :profileId OR receiver_id = :profileId")
                .param("profileId", profileId)
                .update();
    }

    // ===== пошук =====

    @Override
    public List<Invitation> findAll() {
        return jdbcClient.sql(SELECT + " ORDER BY id")
                .query(ROW_MAPPER)
                .list();
    }

    @Override
    public List<Invitation> findBySenderId(Long senderId) {
        return search(new InvitationFilter(senderId, null, null), Integer.MAX_VALUE, 0);
    }

    @Override
    public List<Invitation> findByReceiverId(Long receiverId) {
        return search(new InvitationFilter(null, receiverId, null), Integer.MAX_VALUE, 0);
    }

    @Override
    public Optional<Invitation> findBySenderAndReceiver(Long senderId, Long receiverId) {
        return jdbcClient.sql(SELECT + " WHERE sender_id = :senderId AND receiver_id = :receiverId")
                .param("senderId", senderId)
                .param("receiverId", receiverId)
                .query(ROW_MAPPER)
                .optional();
    }

    @Override
    public List<Invitation> search(InvitationFilter filter, int limit, long offset) {
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = SELECT + where(filter, params) + " ORDER BY id LIMIT :limit OFFSET :offset";
        params.put("limit", limit);
        params.put("offset", offset);
        return jdbcClient.sql(sql)
                .params(params)
                .query(ROW_MAPPER)
                .list();
    }

    @Override
    public long count(InvitationFilter filter) {
        Map<String, Object> params = new LinkedHashMap<>();
        return jdbcClient.sql("SELECT COUNT(*) FROM invitations" + where(filter, params))
                .params(params)
                .query(Long.class)
                .single();
    }

    private static String where(InvitationFilter filter, Map<String, Object> params) {
        List<String> conditions = new ArrayList<>();
        if (filter != null) {
            if (filter.senderId() != null) {
                conditions.add("sender_id = :senderId");
                params.put("senderId", filter.senderId());
            }
            if (filter.receiverId() != null) {
                conditions.add("receiver_id = :receiverId");
                params.put("receiverId", filter.receiverId());
            }
            if (filter.status() != null) {
                conditions.add("status = :status");
                params.put("status", filter.status().name());
            }
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }
}
