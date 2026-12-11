package com.adalisk.services.repository

import com.adalisk.services.entity.UserGroup
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface UserGroupRepository : CoroutineCrudRepository<UserGroup, Long> {
    suspend fun deleteByUserId(userId: Long)
    suspend fun deleteByGroupId(groupId: Long)

    @Query(
        """
    DELETE FROM user_groups
    WHERE user_id = (SELECT id FROM users WHERE uid = :userUid)
    AND group_id = (SELECT id FROM groups WHERE uid = :groupUid)
    """
    )
    suspend fun removeUserFromGroup(userUid: UUID, groupUid: UUID): Long

    @Query("DELETE FROM user_groups WHERE user_id IN (SELECT id FROM users WHERE account_id = :accountId) OR group_id IN  (SELECT id FROM groups WHERE account_id = :accountId)")
    suspend fun deleteByAccountId(accountId: Long)

    @Query("SELECT * FROM user_groups ORDER BY id")
    suspend fun findAllOrdered(): List<UserGroup>

    @Query(
        """
    DELETE FROM user_groups
    WHERE user_id IN (SELECT id FROM users WHERE uid IN (:userUids))
    """
    )
    suspend fun deleteByUserUids(userUids: Iterable<UUID>)
}
