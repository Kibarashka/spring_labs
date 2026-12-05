package com.example.datingsite.service;

import com.example.datingsite.model.ConnectionStatus;
import com.example.datingsite.model.Invitation;
import com.example.datingsite.model.InvitationStatus;
import com.example.datingsite.repository.InvitationFilter;

import java.util.List;
import java.util.Optional;

/**
 * Бізнес-логіка роботи із запрошеннями.
 */
public interface InvitationService {

    /**
     * Надсилає одне запрошення.
     *
     * @throws com.example.datingsite.exception.BusinessRuleException запрошення собі або повторне запрошення
     * @throws com.example.datingsite.exception.NotFoundException     відправника чи отримувача не існує
     */
    Invitation sendInvitation(Long senderId, Long receiverId);

    /**
     * Надсилає запрошення від одного відправника кільком отримувачам в одній транзакції
     * за принципом «все або нічого»: якщо хоча б одне запрошення створити неможливо,
     * відкочуються й усі вже вставлені в цій транзакції записи.
     */
    List<Invitation> sendInvitations(Long senderId, List<Long> receiverIds);

    List<Invitation> getAllInvitations();

    /** Фільтрація та пагінація запрошень (використовується REST API). */
    PagedResult<Invitation> findInvitations(InvitationFilter filter, int page, int size);

    Invitation getRequiredInvitation(Long invitationId);

    List<Invitation> getReceivedInvitations(Long receiverId);

    List<Invitation> getSentInvitations(Long senderId);

    Invitation acceptInvitation(Long invitationId, Long currentUserId);

    Invitation declineInvitation(Long invitationId, Long currentUserId);

    /**
     * Змінити стан запрошення може лише отримувач і лише поки воно очікує відповіді.
     * Повторне встановлення того самого стану нічого не змінює (ідемпотентність).
     */
    Invitation changeStatus(Long invitationId, Long currentUserId, InvitationStatus newStatus);

    /** Видалити (відкликати) запрошення може лише його учасник - відправник або отримувач. */
    void deleteInvitation(Long invitationId, Long currentUserId);

    /**
     * Отримувач бачить закриту інформацію відправника одразу після отримання запрошення,
     * а відправник бачить закриту інформацію отримувача лише після підтвердження.
     */
    boolean canViewPrivateInfo(Long viewerId, Long profileId);

    ConnectionStatus getConnectionStatus(Long viewerId, Long profileId);

    /** Запрошення від senderId до receiverId. */
    Optional<Invitation> findInvitation(Long senderId, Long receiverId);
}
