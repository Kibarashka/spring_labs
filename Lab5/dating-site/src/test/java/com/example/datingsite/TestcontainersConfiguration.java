package com.example.datingsite;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Тести працюють зі справжнім PostgreSQL: Testcontainers запускає тимчасовий Docker-контейнер
 * з тим самим образом і тими самими скриптами db/, що й compose.yaml.
 * {@code @ServiceConnection} автоматично налаштовує DataSource на цей контейнер.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17-alpine")
                .withCopyFileToContainer(MountableFile.forHostPath("db"), "/docker-entrypoint-initdb.d/");
    }
}
