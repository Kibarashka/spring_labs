package com.example.datingsite.service;

import com.example.datingsite.exception.NotFoundException;
import com.example.datingsite.exception.OperationNotAllowedException;
import com.example.datingsite.model.Profile;
import com.example.datingsite.repository.InvitationDao;
import com.example.datingsite.repository.ProfileDao;
import com.example.datingsite.repository.ProfileFilter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Реалізація {@link ProfileService}.
 * <p>
 * За замовчуванням усі методи виконуються в транзакції лише для читання ({@code readOnly = true}
 * на рівні класу); методи, що змінюють дані, перевизначають це анотацією {@code @Transactional}.
 * Анкета зберігається у двох таблицях (profiles і profile_keywords), тому створення, оновлення
 * та видалення мають виконуватися атомарно: або всі SQL-оператори, або жодного.
 */
@Service
@Transactional(readOnly = true)
public class ProfileServiceImpl implements ProfileService {

    private final ProfileDao profileDao;
    private final InvitationDao invitationDao;

    // Ін'єкція залежностей через конструктор
    public ProfileServiceImpl(ProfileDao profileDao, InvitationDao invitationDao) {
        this.profileDao = profileDao;
        this.invitationDao = invitationDao;
    }

    @Override
    public List<Profile> getAllProfiles() {
        return profileDao.findAll();
    }

    @Override
    public Optional<Profile> getProfileById(Long id) {
        return profileDao.findById(id);
    }

    @Override
    public Profile getRequiredProfile(Long id) {
        return profileDao.findById(id)
                .orElseThrow(() -> new NotFoundException("Анкету з id=" + id + " не знайдено"));
    }

    @Override
    public boolean exists(Long id) {
        return profileDao.existsById(id);
    }

    @Override
    public List<Profile> searchProfiles(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return getAllProfiles();
        }
        return profileDao.findByKeyword(keyword);
    }

    @Override
    public PagedResult<Profile> findProfiles(ProfileFilter filter, int page, int size,
                                             String sortField, boolean ascending) {
        if (filter.minAge() != null && filter.maxAge() != null && filter.minAge() > filter.maxAge()) {
            throw new IllegalArgumentException("Параметр minAge не може бути більшим за maxAge");
        }
        if (!SORTABLE_FIELDS.contains(sortField)) {
            throw new IllegalArgumentException("Сортування за полем «" + sortField + "» не підтримується");
        }

        // Дві вибірки (COUNT і сторінка даних) в одній read-only транзакції
        long total = profileDao.count(filter);
        List<Profile> content = profileDao.search(filter, sortField, ascending, size, (long) page * size);
        return PagedResult.of(content, page, size, total);
    }

    @Override
    public Map<Long, Profile> getProfilesById() {
        Map<Long, Profile> result = new LinkedHashMap<>();
        getAllProfiles().forEach(p -> result.put(p.getId(), p));
        return result;
    }

    /**
     * INSERT у profiles (ключ генерує БД) + пакетний INSERT у profile_keywords.
     * Якщо другий крок завершиться помилкою, анкета без ключових слів у БД не залишиться.
     */
    @Override
    @Transactional
    public Profile createProfile(String name, int age, String publicInfo,
                                 String privateInfo, List<String> keywords) {
        Profile profile = new Profile(null, name.trim(), age,
                normalize(publicInfo), normalize(privateInfo), ProfileService.normalizeKeywords(keywords));
        Long id = profileDao.create(profile);
        profileDao.insertKeywords(id, profile.getKeywords());
        return profile;
    }

    @Override
    public Profile requireOwnProfile(Long currentUserId, Long profileId) {
        Profile profile = getRequiredProfile(profileId);
        if (!profileId.equals(currentUserId)) {
            throw new OperationNotAllowedException("Можна змінювати лише власну анкету");
        }
        return profile;
    }

    /** UPDATE profiles + DELETE старих і INSERT нових ключових слів - атомарно. */
    @Override
    @Transactional
    public Profile updateProfile(Long currentUserId, Profile profile) {
        requireOwnProfile(currentUserId, profile.getId());

        profile.setName(profile.getName().trim());
        profile.setPublicInfo(normalize(profile.getPublicInfo()));
        profile.setPrivateInfo(normalize(profile.getPrivateInfo()));
        profile.setKeywords(ProfileService.normalizeKeywords(profile.getKeywords()));

        profileDao.update(profile);
        profileDao.deleteKeywords(profile.getId());
        profileDao.insertKeywords(profile.getId(), profile.getKeywords());
        return profile;
    }

    /**
     * Зовнішні ключі invitations → profiles не мають каскадного видалення, тому спочатку
     * видаляються запрошення анкети, потім сама анкета (ключові слова - каскадно).
     */
    @Override
    @Transactional
    public void deleteProfile(Long currentUserId, Long id) {
        requireOwnProfile(currentUserId, id);
        invitationDao.deleteByProfileId(id);
        profileDao.deleteById(id);
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
