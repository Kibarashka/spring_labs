package com.example.datingsite;

import com.example.datingsite.model.Invitation;
import com.example.datingsite.model.InvitationStatus;
import com.example.datingsite.model.Profile;
import com.example.datingsite.repository.InvitationDao;
import com.example.datingsite.repository.InvitationFilter;
import com.example.datingsite.repository.ProfileDao;
import com.example.datingsite.repository.ProfileFilter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Перевірка DAO на справжній БД: JdbcTemplate (анкети) та JdbcClient (запрошення).
 */
@DatabaseTest
class DaoTests {

    @Autowired
    private ProfileDao profileDao;

    @Autowired
    private InvitationDao invitationDao;

    // ===== JdbcTemplateProfileDao =====

    @Test
    void createReturnsKeyGeneratedByIdentityColumn() {
        Profile profile = new Profile(null, "Taras", 23, "Граю на гітарі", null, List.of());

        Long id = profileDao.create(profile);
        profileDao.insertKeywords(id, List.of("музика", "гітара"));

        assertThat(id).isEqualTo(6L);
        assertThat(profile.getId()).isEqualTo(6L);
        Profile saved = profileDao.findById(id).orElseThrow();
        assertThat(saved.getName()).isEqualTo("Taras");
        assertThat(saved.getPrivateInfo()).isNull();
        assertThat(saved.getKeywords()).containsExactly("музика", "гітара");
    }

    @Test
    void readUpdateDelete() {
        assertThat(profileDao.findById(999L)).isEmpty();

        Profile anna = profileDao.findById(1L).orElseThrow();
        assertThat(anna.getKeywords()).containsExactly("музика", "подорожі");

        anna.setAge(30);
        assertThat(profileDao.update(anna)).isTrue();
        assertThat(profileDao.findById(1L).orElseThrow().getAge()).isEqualTo(30);

        assertThat(profileDao.deleteKeywords(1L)).isEqualTo(2);
        assertThat(profileDao.findById(1L).orElseThrow().getKeywords()).isEmpty();

        assertThat(profileDao.existsById(1L)).isTrue();
        assertThat(profileDao.existsById(999L)).isFalse();
        assertThat(profileDao.deleteById(999L)).isFalse();
    }

    @Test
    void foreignKeyWithoutCascadeForbidsDeletingProfileWithInvitations() {
        // Анкета 2 бере участь у запрошеннях 2→3 та 5→2 (ON DELETE RESTRICT)
        assertThatThrownBy(() -> profileDao.deleteById(2L))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Анкету без запрошень видалено, її ключові слова - каскадно
        Long id = profileDao.create(new Profile(null, "Temp", 30, null, null, List.of()));
        profileDao.insertKeywords(id, List.of("тест"));
        assertThat(profileDao.deleteById(id)).isTrue();
        assertThat(profileDao.deleteById(id)).isFalse();
        assertThat(profileDao.findByKeyword("тест")).isEmpty();
    }

    @Test
    void searchMethods() {
        assertThat(profileDao.findByKeyword("СПОРТ")).extracting(Profile::getName)
                .containsExactly("Oleg", "Sofia");
        assertThat(profileDao.findByAgeBetween(22, 25)).extracting(Profile::getName)
                .containsExactly("Anna", "Iryna", "Oleg");

        ProfileFilter filter = new ProfileFilter("подорож", null, 23, null);
        assertThat(profileDao.search(filter, "age", false, 10, 0)).extracting(Profile::getName)
                .containsExactly("Iryna");
        assertThat(profileDao.count(filter)).isEqualTo(1);

        // Пагінація рахує анкети, а не рядки JOIN-у з ключовими словами
        List<Profile> secondPage = profileDao.search(new ProfileFilter(null, null, null, null), "name", true, 2, 2);
        assertThat(secondPage).extracting(Profile::getName).containsExactly("Maksym", "Oleg");
        assertThat(secondPage.get(1).getKeywords()).containsExactly("спорт", "футбол");

        // Символи шаблону LIKE у введенні користувача екрануються
        assertThat(profileDao.count(new ProfileFilter(null, "%", null, null))).isZero();
    }

    // ===== JdbcClientInvitationDao =====

    @Test
    void invitationCreateReturnsKeyFromSequence() {
        Long id = invitationDao.create(1L, 2L);

        assertThat(id).isEqualTo(4L);
        Invitation invitation = invitationDao.findById(id).orElseThrow();
        assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.PENDING);
        assertThat(invitation.getCreatedAt()).isNotNull();
    }

    @Test
    void invitationReadUpdateDelete() {
        assertThat(invitationDao.findById(999L)).isEmpty();
        assertThat(invitationDao.findBySenderAndReceiver(4L, 1L)).isPresent();
        assertThat(invitationDao.findBySenderAndReceiver(1L, 4L)).isEmpty();

        // Умовне оновлення: стан змінюється лише з очікуваного
        assertThat(invitationDao.updateStatus(2L, InvitationStatus.ACCEPTED, InvitationStatus.DECLINED)).isFalse();
        assertThat(invitationDao.updateStatus(2L, InvitationStatus.PENDING, InvitationStatus.ACCEPTED)).isTrue();
        assertThat(invitationDao.findById(2L).orElseThrow().getStatus()).isEqualTo(InvitationStatus.ACCEPTED);

        assertThat(invitationDao.deleteById(2L)).isTrue();
        assertThat(invitationDao.deleteById(2L)).isFalse();
        assertThat(invitationDao.deleteByProfileId(2L)).isEqualTo(2);
        assertThat(invitationDao.findAll()).isEmpty();
    }

    @Test
    void invitationSearch() {
        assertThat(invitationDao.findBySenderId(2L)).extracting(Invitation::getReceiverId).containsExactly(3L);
        assertThat(invitationDao.findByReceiverId(2L)).extracting(Invitation::getSenderId).containsExactly(5L);

        InvitationFilter accepted = new InvitationFilter(null, null, InvitationStatus.ACCEPTED);
        assertThat(invitationDao.count(accepted)).isEqualTo(1);
        assertThat(invitationDao.search(accepted, 10, 0)).extracting(Invitation::getId).containsExactly(1L);
        assertThat(invitationDao.search(new InvitationFilter(null, null, null), 2, 1))
                .extracting(Invitation::getId).containsExactly(2L, 3L);
    }

    @Test
    void uniqueConstraintRejectsDuplicateInvitation() {
        assertThatThrownBy(() -> invitationDao.create(2L, 3L))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
