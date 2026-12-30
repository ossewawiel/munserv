package com.munserv

import org.flywaydb.core.Flyway
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.test.context.DynamicPropertyRegistrar
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.sql.DriverManager
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * TestContainers configuration for integration tests.
 * Uses a PostGIS-enabled PostgreSQL container and an S3 photo store, one of each for a test JVM.
 * Every Spring context gets a database of its own on that server.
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

        private const val MIGRATED = "testdb"

        // Every context keeps its pool of ten open, and PostgreSQL allows a hundred connections by default.
        private const val MAX_CONNECTIONS = 500

        /** The server, with one migrated database that every context gets a copy of. */
        private val server: PostgreSQLContainer by lazy {
            TestContainersConfig()
                .postgresContainer()
                .apply {
                    withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=$MAX_CONNECTIONS")
                    start()
                    Flyway
                        .configure()
                        .dataSource(jdbcUrl, username, password)
                        .load()
                        .migrate()
                }
        }
        private val copies = AtomicInteger()

        private fun copyOfTheMigratedDatabase(): String {
            val name = "context_${copies.incrementAndGet()}"
            // From another database, because a template may have no connection
            DriverManager.getConnection(urlOf("postgres"), server.username, server.password).use { connection ->
                connection.createStatement().use { it.execute("CREATE DATABASE $name TEMPLATE $MIGRATED") }
            }
            return urlOf(name)
        }

        private fun urlOf(database: String): String =
            "jdbc:postgresql://${server.host}:${server.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT)}/$database"

        fun photoStoreEndpoint(): String = "http://${photoStore.host}:${photoStore.getMappedPort(PHOTO_STORE_PORT)}"
    }

    @Bean
    fun databaseOfThisContext(): JdbcConnectionDetails {
        val url = copyOfTheMigratedDatabase()
        return object : JdbcConnectionDetails {
            override fun getJdbcUrl(): String = url

            override fun getUsername(): String = server.username

            override fun getPassword(): String = server.password
        }
    }

    /** A server that nobody started yet, for a test that needs an empty one. */
    fun postgresContainer(): PostgreSQLContainer =
        PostgreSQLContainer(postgisImage).apply {
            withDatabaseName(MIGRATED)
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
