package com.example.datingsite.service;

import com.example.datingsite.model.Profile;
import com.example.datingsite.repository.ProfileDao;
import com.example.datingsite.repository.ProfileFilter;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Бізнес-логіка роботи з анкетами.
 */
public interface ProfileService {

    /** Поля, за якими дозволено сортування. */
    List<String> SORTABLE_FIELDS = ProfileDao.SORTABLE_FIELDS;

    List<Profile> getAllProfiles();

    Optional<Profile> getProfileById(Long id);

    /** @throws com.example.datingsite.exception.NotFoundException якщо анкети немає */
    Profile getRequiredProfile(Long id);

    boolean exists(Long id);

    /** Пошук за фрагментом ключового слова; порожній запит повертає всі анкети. */
    List<Profile> searchProfiles(String keyword);

    /**
     * Фільтрація, сортування та пагінація анкет (використовується REST API).
     *
     * @param sortField одне з {@link #SORTABLE_FIELDS}
     */
    PagedResult<Profile> findProfiles(ProfileFilter filter, int page, int size, String sortField, boolean ascending);

    /** Анкети, проіндексовані за id, - зручно для відображення імен у списках запрошень. */
    Map<Long, Profile> getProfilesById();

    /** Транзакційно створює анкету разом з ключовими словами. */
    Profile createProfile(String name, int age, String publicInfo, String privateInfo, List<String> keywords);

    /**
     * Перевіряє, що анкета існує (інакше 404) і належить поточному користувачу (інакше 403).
     */
    Profile requireOwnProfile(Long currentUserId, Long profileId);

    /** Транзакційно оновлює анкету і замінює її ключові слова. */
    Profile updateProfile(Long currentUserId, Profile profile);

    /** Транзакційно видаляє анкету разом з усіма запрошеннями, у яких вона бере участь. */
    void deleteProfile(Long currentUserId, Long id);

    /** Перетворює рядок "музика, кіно , спорт" на список ключових слів без порожніх та повторів. */
    static List<String> parseKeywords(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return normalizeKeywords(Arrays.asList(raw.split(",")));
    }

    static List<String> normalizeKeywords(List<String> keywords) {
        if (keywords == null) {
            return List.of();
        }
        return keywords.stream()
                .filter(k -> k != null && !k.isBlank())
                .map(k -> k.trim().toLowerCase())
                .distinct()
                .toList();
    }
}
