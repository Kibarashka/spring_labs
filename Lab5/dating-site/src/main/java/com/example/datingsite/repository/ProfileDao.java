package com.example.datingsite.repository;

import com.example.datingsite.model.Profile;

import java.util.List;
import java.util.Optional;

/**
 * DAO для таблиць profiles та profile_keywords.
 * <p>
 * Методи DAO виконують окремі SQL-операції і самі транзакціями не керують:
 * операції, що змінюють кілька таблиць (анкета + її ключові слова), об'єднуються
 * в одну транзакцію на рівні сервісу.
 */
public interface ProfileDao {

    /** Поля, за якими дозволено сортування в {@link #search}. */
    List<String> SORTABLE_FIELDS = List.of("id", "name", "age");

    // ===== CRUD =====

    /**
     * Додає запис до таблиці profiles (без ключових слів).
     * Первинний ключ генерує БД (IDENTITY), його значення записується в profile.id і повертається.
     *
     * @return згенерований id
     */
    Long create(Profile profile);

    /** Анкета разом з ключовими словами. */
    Optional<Profile> findById(Long id);

    /**
     * Оновлює поля анкети (без ключових слів).
     *
     * @return true, якщо запис існував і був оновлений
     */
    boolean update(Profile profile);

    /**
     * Видаляє анкету (ключові слова видаляються каскадно).
     *
     * @return true, якщо запис існував
     */
    boolean deleteById(Long id);

    boolean existsById(Long id);

    // ===== ключові слова =====

    /** Пакетне (batch) додавання ключових слів анкети у заданому порядку. */
    void insertKeywords(Long profileId, List<String> keywords);

    /** @return кількість видалених ключових слів */
    int deleteKeywords(Long profileId);

    // ===== пошук =====

    /** Усі анкети, впорядковані за id. */
    List<Profile> findAll();

    /** Анкети, у яких хоча б одне ключове слово містить заданий фрагмент (без урахування регістру). */
    List<Profile> findByKeyword(String keyword);

    /** Анкети з віком у заданому діапазоні (включно). */
    List<Profile> findByAgeBetween(int minAge, int maxAge);

    /**
     * Пошук за кількома критеріями з сортуванням і пагінацією на рівні SQL (ORDER BY / LIMIT / OFFSET).
     *
     * @param sortField одне з {@link #SORTABLE_FIELDS}
     */
    List<Profile> search(ProfileFilter filter, String sortField, boolean ascending, int limit, long offset);

    /** Кількість анкет, що відповідають критеріям (для пагінації). */
    long count(ProfileFilter filter);
}
