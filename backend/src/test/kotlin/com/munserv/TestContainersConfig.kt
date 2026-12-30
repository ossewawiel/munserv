package com.munserv

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.time.Duration

/**
 * TestContainers configuration for integration tests.
 * Uses a PostGIS-enabled PostgreSQL container and an S3 photo store.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestContainersConfig {
    companion object {
        const val PHOTO_BUCKET = "test-photos"
        const val PHOTO_STORE_KEY = "munserv-test"
        const val PHOTO_STORE_SECRET = "munserv-test-secret"
        private const val PHOTO_STORE_PORT = 7070

        private val postgisImage =
            DockerImageName
                .parse("postgis/postgis:18-3.6")
                .asCompatibleSubstituteFor("postgres")

        /** One store for all contexts of a test run. */
        private val photoStore: GenericContainer<*> by lazy {
            GenericContainer(DockerImageName.parse("versity/versitygw:v1.9.0"))
                .withCreateContainerCmdModifier { command ->
                    command.withEntrypoint(
                        "sh",
                        "-c",
                        "mkdir -p /data/$PHOTO_BUCKET && " +
                            "exec versitygw --port :$PHOTO_STORE_PORT --health /health posix /data",
                    )
                }.withEnv("ROOT_ACCESS_KEY", PHOTO_STORE_KEY)
                .withEnv("ROOT_SECRET_KEY", PHOTO_STORE_SECRET)
                .withExposedPorts(PHOTO_STORE_PORT)
                .waitingFor(Wait.forHttp("/health"))
                .apply { start() }
        }

        fun photoStoreEndpoint(): String = "http://${photoStore.host}:${photoStore.getMappedPort(PHOTO_STORE_PORT)}"
    }

    @Bean
    @ServiceConnection
    fun postgresContainer(): PostgreSQLContainer =
        PostgreSQLContainer(postgisImage).apply {
            withDatabaseName("testdb")
            withUsername("test")
            withPassword("test")
            withStartupTimeout(Duration.ofMinutes(3))
        }

    @Bean
    fun photoStoreSettings(): DynamicPropertyRegistrar =
        DynamicPropertyRegistrar { registry ->
            registry.add("munserv.photo-store.endpoint") { photoStoreEndpoint() }
            registry.add("munserv.photo-store.bucket") { PHOTO_BUCKET }
            registry.add("munserv.photo-store.access-key") { PHOTO_STORE_KEY }
            registry.add("munserv.photo-store.secret-key") { PHOTO_STORE_SECRET }
        }
}
