package com.example.datingsite.service;

import com.example.datingsite.exception.BusinessRuleException;
import com.example.datingsite.exception.NotFoundException;
import com.example.datingsite.exception.OperationNotAllowedException;
import com.example.datingsite.model.ConnectionStatus;
import com.example.datingsite.model.Invitation;
import com.example.datingsite.model.InvitationStatus;
import com.example.datingsite.repository.InvitationDao;
import com.example.datingsite.repository.InvitationFilter;
import com.example.datingsite.repository.ProfileDao;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Реалізація {@link InvitationService}.
 * Методи читання виконуються в read-only транзакції (анотація на рівні класу).
 */
@Service
@Transactional(readOnly = true)
public class InvitationServiceImpl implements InvitationService {

    private InvitationDao invitationDao;
    private ProfileDao profileDao;

    // Ін'єкція залежностей через сетери
    @Autowired
    public void setInvitationDao(InvitationDao invitationDao) {
        this.invitationDao = invitationDao;
    }

    @Autowired
    public void setProfileDao(ProfileDao profileDao) {
        this.profileDao = profileDao;
    }

    @Override
    @Transactional
    public Invitation sendInvitation(Long senderId, Long receiverId) {
        if (senderId.equals(receiverId)) {
            throw new BusinessRuleException("Не можна надіслати запрошення самому собі");
        }
        if (!profileDao.existsById(senderId)) {
            throw new NotFoundException("Відправника з id=" + senderId + " не знайдено");
        }
        if (!profileDao.existsById(receiverId)) {
            throw new NotFoundException("Отримувача з id=" + receiverId + " не знайдено");
        }
        if (invitationDao.findBySenderAndReceiver(senderId, receiverId).isPresent()) {
            throw new BusinessRuleException("Запрошення користувачу з id=" + receiverId + " вже було надіслано");
        }
        if (invitationDao.findBySenderAndReceiver(receiverId, senderId).isPresent()) {
            throw new BusinessRuleException("Користувач з id=" + receiverId
                    + " уже надіслав вам запрошення - дайте на нього відповідь");
        }

        Long id = invitationDao.create(senderId, receiverId);
        // Повторне читання повертає значення, згенеровані БД (created_at, status за замовчуванням)
        return getRequiredInvitation(id);
    }

    /**
     * Транзакційний метод: усі INSERT виконуються в одній транзакції.
     * <p>
     * Перевірки виконуються по черзі для кожного отримувача, тож до моменту помилки частина
     * запрошень уже вставлена в БД. Виняток (RuntimeException) виходить за межі методу,
     * і транзакційний проксі виконує ROLLBACK - у БД не залишається жодного з цих запрошень.
     * Виклик {@link #sendInvitation} зсередини класу не проходить через проксі, тому окремої
     * транзакції не створює, а виконується в поточній.
     */
    @Override
    @Transactional
    public List<Invitation> sendInvitations(Long senderId, List<Long> receiverIds) {
        if (receiverIds == null || receiverIds.isEmpty()) {
            throw new IllegalArgumentException("Список отримувачів порожній");
        }
        List<Invitation> created = new ArrayList<>();
        for (Long receiverId : receiverIds) {
            created.add(sendInvitation(senderId, receiverId));
        }
        return created;
    }

    @Override
    public List<Invitation> getAllInvitations() {
        return invitationDao.findAll();
    }

    @Override
    public PagedResult<Invitation> findInvitations(InvitationFilter filter, int page, int size) {
        long total = invitationDao.count(filter);
        List<Invitation> content = invitationDao.search(filter, size, (long) page * size);
        return PagedResult.of(content, page, size, total);
    }

    @Override
    public Invitation getRequiredInvitation(Long invitationId) {
        return invitationDao.findById(invitationId)
                .orElseThrow(() -> new NotFoundException("Запрошення з id=" + invitationId + " не знайдено"));
    }

    @Override
    public List<Invitation> getReceivedInvitations(Long receiverId) {
        return invitationDao.findByReceiverId(receiverId);
    }

    @Override
    public List<Invitation> getSentInvitations(Long senderId) {
        return invitationDao.findBySenderId(senderId);
    }

    @Override
    @Transactional
    public Invitation acceptInvitation(Long invitationId, Long currentUserId) {
        return changeStatus(invitationId, currentUserId, InvitationStatus.ACCEPTED);
    }

    @Override
    @Transactional
    public Invitation declineInvitation(Long invitationId, Long currentUserId) {
        return changeStatus(invitationId, currentUserId, InvitationStatus.DECLINED);
    }

    @Override
    @Transactional
    public Invitation changeStatus(Long invitationId, Long currentUserId, InvitationStatus newStatus) {
        Invitation invitation = getRequiredInvitation(invitationId);

        if (!invitation.getReceiverId().equals(currentUserId)) {
            throw new OperationNotAllowedException("Відповісти на запрошення може лише отримувач");
        }
        if (invitation.getStatus() == newStatus) {
            return invitation;
        }
        if (newStatus == InvitationStatus.PENDING || !invitation.isPending()) {
            throw new BusinessRuleException(transitionError(invitation.getStatus(), newStatus));
        }

        // UPDATE ... WHERE status = 'PENDING': якщо стан щойно змінив інший запит, рядок не оновиться
        if (!invitationDao.updateStatus(invitationId, InvitationStatus.PENDING, newStatus)) {
            throw new BusinessRuleException(transitionError(
                    getRequiredInvitation(invitationId).getStatus(), newStatus));
        }
        invitation.setStatus(newStatus);
        return invitation;
    }

    @Override
    @Transactional
    public void deleteInvitation(Long invitationId, Long currentUserId) {
        Invitation invitation = getRequiredInvitation(invitationId);
        if (!invitation.involves(currentUserId)) {
            throw new OperationNotAllowedException("Видалити запрошення може лише його учасник");
        }
        invitationDao.deleteById(invitationId);
    }

    @Override
    public boolean canViewPrivateInfo(Long viewerId, Long profileId) {
        if (viewerId.equals(profileId)) {
            return true;
        }

        boolean viewerInvitationAccepted = invitationDao
                .findBySenderAndReceiver(viewerId, profileId)
                .map(Invitation::isAccepted)
                .orElse(false);

        boolean profileInvitedViewer = invitationDao
                .findBySenderAndReceiver(profileId, viewerId)
                .isPresent();

        return viewerInvitationAccepted || profileInvitedViewer;
    }

    @Override
    public ConnectionStatus getConnectionStatus(Long viewerId, Long profileId) {
        if (viewerId.equals(profileId)) {
            return ConnectionStatus.SELF;
        }

        Optional<Invitation> sent = invitationDao.findBySenderAndReceiver(viewerId, profileId);
        if (sent.isPresent()) {
            return switch (sent.get().getStatus()) {
                case PENDING -> ConnectionStatus.INVITATION_SENT;
                case ACCEPTED -> ConnectionStatus.MATCHED;
                case DECLINED -> ConnectionStatus.DECLINED;
            };
        }

        Optional<Invitation> received = invitationDao.findBySenderAndReceiver(profileId, viewerId);
        if (received.isPresent()) {
            return switch (received.get().getStatus()) {
                case PENDING -> ConnectionStatus.INVITATION_RECEIVED;
                case ACCEPTED -> ConnectionStatus.MATCHED;
                case DECLINED -> ConnectionStatus.DECLINED;
            };
        }

        return ConnectionStatus.NONE;
    }

    @Override
    public Optional<Invitation> findInvitation(Long senderId, Long receiverId) {
        return invitationDao.findBySenderAndReceiver(senderId, receiverId);
    }

    private static String transitionError(InvitationStatus from, InvitationStatus to) {
        return "Неможливо змінити стан запрошення з «" + from.getDisplayName()
                + "» на «" + to.getDisplayName() + "»";
    }
}
