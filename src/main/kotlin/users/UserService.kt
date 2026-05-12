package ru.handz.users

import ru.handz.config.DatabaseFactory.dbQuery
import ru.handz.db.Tables
import org.jetbrains.exposed.sql.*
import java.time.Instant

object UserService {

    suspend fun getPublic(userId: Long): PublicUserDto = dbQuery {
        val row = Tables.Users.selectAll().where { Tables.Users.id eq userId }.singleOrNull()
            ?: throw NoSuchElementException("user")
        val cats = Tables.UserCategories
            .select(Tables.UserCategories.category)
            .where { Tables.UserCategories.userId eq userId }
            .map { it[Tables.UserCategories.category] }
        val (avg, cnt) = computeRating(userId)
        PublicUserDto(
            id = row[Tables.Users.id].value,
            name = row[Tables.Users.name],
            role = row[Tables.Users.role],
            categories = cats,
            rating = avg,
            reviewsCount = cnt
        )
    }

    suspend fun listReviews(masterId: Long): List<ReviewDto> = dbQuery {
        Tables.Reviews
            .join(
                Tables.Users,
                JoinType.INNER,
                onColumn = Tables.Reviews.authorId,
                otherColumn = Tables.Users.id
            )
            .selectAll()
            .where { Tables.Reviews.masterId eq masterId }
            .orderBy(Tables.Reviews.createdAt to SortOrder.DESC)
            .map { row ->
                ReviewDto(
                    id = row[Tables.Reviews.id].value,
                    masterId = row[Tables.Reviews.masterId].value,
                    authorId = row[Tables.Reviews.authorId].value,
                    authorName = row[Tables.Users.name],
                    rating = row[Tables.Reviews.rating],
                    text = row[Tables.Reviews.text],
                    createdAt = row[Tables.Reviews.createdAt].toString()
                )
            }
    }

    suspend fun createReview(masterId: Long, authorId: Long, req: CreateReviewRequest): ReviewDto {
        require(masterId != authorId) { "can't review yourself" }
        require(req.rating in 1..5) { "rating must be 1..5" }
        require(req.text.isNotBlank()) { "text required" }

        // мастер ли это
        dbQuery {
            val row = Tables.Users.selectAll().where { Tables.Users.id eq masterId }.singleOrNull()
                ?: throw NoSuchElementException("master not found")
            require(row[Tables.Users.role] == "Master") { "target is not a master" }
        }

        val id = dbQuery {
            Tables.Reviews.insertAndGetId {
                it[Tables.Reviews.masterId] = masterId
                it[Tables.Reviews.authorId] = authorId
                it[Tables.Reviews.rating] = req.rating
                it[Tables.Reviews.text] = req.text.trim()
                it[Tables.Reviews.createdAt] = Instant.now()
            }.value
        }

        // обновим рейтинг во всех товарах мастера (для фильтров/сортировок на клиенте)
        val (avg, _) = dbQuery { computeRating(masterId) }
        dbQuery {
            Tables.Products.update({ Tables.Products.masterId eq masterId }) {
                it[rating] = avg
            }
        }

        return listReviews(masterId).first { it.id == id }
    }

    private fun computeRating(masterId: Long): Pair<Float, Int> {
        val rows = Tables.Reviews.select(Tables.Reviews.rating)
            .where { Tables.Reviews.masterId eq masterId }
            .map { it[Tables.Reviews.rating] }
        val cnt = rows.size
        val avg = if (cnt == 0) 0f else rows.average().toFloat()
        return avg to cnt
    }
}
