package dev.nilsschlegel.sso.infrastructure

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database

fun connectDatabase(
    url: String,
    user: String,
    password: String,
): AutoCloseable {
    val dataSource =
        HikariDataSource(
            HikariConfig().also {
                it.jdbcUrl = url
                it.username = user
                it.password = password
            },
        )
    Flyway
        .configure()
        .dataSource(dataSource)
        .load()
        .migrate()
    Database.connect(dataSource)
    return dataSource
}
