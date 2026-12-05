package com.example.datingsite;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.jdbc.Sql;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Інтеграційний тест на PostgreSQL у Testcontainers.
 * Перед кожним тестом виконується db/02-data.sql: таблиці очищаються, лічильники ключів скидаються
 * і тестові дані вставляються заново, тому кожен тест стартує з однакового стану БД
 * (анкети 1..5, запрошення 1..3, наступне запрошення отримає id 4).
 * Контекст Spring і контейнер спільні для всіх тестів - перезапуск не потрібен.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Sql(scripts = "file:db/02-data.sql")
public @interface DatabaseTest {
}
