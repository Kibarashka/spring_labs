package com.example.datingsite;

import com.example.datingsite.model.Profile;
import com.example.datingsite.repository.InvitationDao;
import com.example.datingsite.repository.InvitationFilter;
import com.example.datingsite.repository.ProfileDao;
import com.example.datingsite.repository.ProfileFilter;
import com.example.datingsite.service.ProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Транзакційні методи сервісів: фіксація (COMMIT) за відсутності помилок і відкат (ROLLBACK) при помилці.
 */
@DatabaseTest
class TransactionTests {

    private static final InvitationFilter ALL = new InvitationFilter(null, null, null);

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private InvitationDao invitationDao;

    @Autowired
    private ProfileDao profileDao;

    @Autowired
    private ProfileService profileService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    // ===== масове надсилання запрошень =====

    @Test
    void batchWithoutErrorsIsCommitted() throws Exception {
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[2,3,5]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[*].id", contains(4, 5, 6)))
                .andExpect(jsonPath("$[*].receiverId", contains(2, 3, 5)));

        assertThat(invitationDao.count(ALL)).isEqualTo(6);
    }

    @Test
    void batchWithUnknownReceiverIsRolledBack() throws Exception {
        // Запрошення 1→2 і 1→3 вставляються, на 999 виникає помилка - відкочуються всі три
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[2,3,999]}"))
                .andExpect(status().isNotFound());

        assertThat(invitationDao.count(ALL)).isEqualTo(3);
        assertThat(invitationDao.findBySenderAndReceiver(1L, 2L)).isEmpty();
        assertThat(invitationDao.findBySenderAndReceiver(1L, 3L)).isEmpty();

        // Значення послідовності, взяті у відкоченій транзакції, не повертаються
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[2]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].id").value(6));
    }

    @Test
    void batchWithExistingInvitationIsRolledBack() throws Exception {
        // 4→1 уже існує (seed), тож зустрічне 1→4 недопустиме
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[5,4]}"))
                .andExpect(status().isConflict());
        // Повтор id у списку: друге запрошення 1→2 - дубль першого
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[2,2]}"))
                .andExpect(status().isConflict());

        assertThat(invitationDao.count(ALL)).isEqualTo(3);
        assertThat(invitationDao.count(new InvitationFilter(1L, null, null))).isZero();
    }

    @Test
    void batchValidationFailsBeforeTransaction() throws Exception {
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[2,1]}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/invitations/batch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"senderId\":1,\"receiverIds\":[]}"))
                .andExpect(status().isBadRequest());
    }

    // ===== анкета у двох таблицях =====

    @Test
    void profileCreationIsRolledBackWhenKeywordInsertFails() {
        // Ключове слово довше за VARCHAR(30): INSERT у profiles виконано, batch INSERT ключових слів - помилка БД
        assertThatThrownBy(() -> profileService.createProfile("Taras", 23, null, null,
                List.of("музика", "x".repeat(40))))
                .isInstanceOf(DataAccessException.class);

        assertThat(profileDao.count(new ProfileFilter(null, "Taras", null, null))).isZero();
        assertThat(profileDao.findAll()).hasSize(5);
    }

    @Test
    void withoutTransactionPartialDataRemains() {
        // Ті самі кроки через DAO без транзакції сервісу: кожен оператор фіксується окремо (auto-commit)
        Long id = profileDao.create(new Profile(null, "Taras", 23, null, null, List.of()));
        assertThatThrownBy(() -> profileDao.insertKeywords(id, List.of("музика", "x".repeat(40))))
                .isInstanceOf(DataAccessException.class);

        assertThat(profileDao.findById(id)).isPresent();
    }

    @Test
    void deletingProfileRemovesItsInvitationsAndKeywordsInOneTransaction() throws Exception {
        mockMvc.perform(delete("/api/profiles/2").header("X-User-Id", "2"))
                .andExpect(status().isNoContent());

        assertThat(profileDao.existsById(2L)).isFalse();
        assertThat(invitationDao.findAll()).extracting(i -> i.getId()).containsExactly(2L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM profile_keywords WHERE profile_id = 2", Integer.class)).isZero();
    }
}
