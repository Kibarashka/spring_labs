package com.example.datingsite.repository;

import com.example.datingsite.model.Invitation;
import com.example.datingsite.model.InvitationStatus;

import java.util.List;
import java.util.Optional;

/**
 * DAO для таблиці invitations.
 */
public interface InvitationDao {

    // ===== CRUD =====

    /**
     * Створює запрошення у стані PENDING. Первинний ключ береться з послідовності invitations_seq,
     * дата створення - значення за замовчуванням стовпця created_at.
     *
     * @return згенерований id
     */
    Long create(Long senderId, Long receiverId);

    Optional<Invitation> findById(Long id);

    /**
     * Змінює стан запрошення, лише якщо поточний стан дорівнює expected
     * (умова в WHERE захищає від одночасної зміни стану кількома запитами).
     *
     * @return true, якщо запис оновлено
     */
    boolean updateStatus(Long id, InvitationStatus expected, InvitationStatus newStatus);

    /** @return true, якщо запис існував */
    boolean deleteById(Long id);

    /**
     * Видаляє всі запрошення, у яких бере участь анкета (як відправник або отримувач).
     *
     * @return кількість видалених запрошень
     */
    int deleteByProfileId(Long profileId);

    // ===== пошук =====

    List<Invitation> findAll();

    List<Invitation> findBySenderId(Long senderId);

    List<Invitation> findByReceiverId(Long receiverId);

    /** Запрошення від senderId до receiverId (в одному напрямку). */
    Optional<Invitation> findBySenderAndReceiver(Long senderId, Long receiverId);

    /** Пошук за критеріями (відправник, отримувач, стан) з пагінацією, впорядкування за id. */
    List<Invitation> search(InvitationFilter filter, int limit, long offset);

    long count(InvitationFilter filter);
}
