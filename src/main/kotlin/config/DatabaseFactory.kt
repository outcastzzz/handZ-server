package ru.handz.config

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.config.*
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction
import ru.handz.db.Tables

object DatabaseFactory {
    fun init(config: ApplicationConfig) {
        val ds = HikariDataSource(HikariConfig().apply {
            jdbcUrl = config.property("db.url").getString()
            username = config.property("db.user").getString()
            password = config.property("db.password").getString()
            driverClassName = "org.postgresql.Driver"
            maximumPoolSize = 10
            isAutoCommit = false
            transactionIsolation = "TRANSACTION_REPEATABLE_READ"
            initializationFailTimeout = 30_000
            connectionTimeout = 10_000
        })
        Database.connect(ds)
        transaction {
            SchemaUtils.createMissingTablesAndColumns(
                Tables.Users, Tables.UserCategories,
                Tables.Products, Tables.Favorites,
                Tables.Orders,
                Tables.Chats, Tables.Messages,
                Tables.Reviews, Tables.Purchases,
                Tables.Responses,
            )
        }
    }

    suspend fun <T> dbQuery(block: suspend () -> T): T =
        newSuspendedTransaction(Dispatchers.IO) { block() }
}