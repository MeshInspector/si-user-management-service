package com.adalisk.services.repository

import com.adalisk.services.entity.UserRole
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface UserRoleRepository : CoroutineCrudRepository<UserRole, Long> {
    suspend fun deleteByUserId(userId: Long)

    @Query("DELETE FROM user_roles WHERE role_id = :roleId")
    suspend fun deleteByRoleId(roleId: Long)

    @Query(
        """
    DELETE FROM user_roles
    WHERE user_id IN (SELECT id FROM users WHERE uid = :userUid)
    AND role_id IN (SELECT id FROM roles WHERE uid = :roleUid)
    """
    )
    suspend fun unassignRoleFromUser(roleUid: UUID, userUid: UUID): Long

    @Query("DELETE FROM user_roles WHERE role_id IN (SELECT id FROM roles WHERE account_id = :accountId)")
    suspend fun deleteByAccountId(accountId: Long)

    @Query("SELECT * FROM user_roles ORDER BY id")
    suspend fun findAllOrdered(): List<UserRole>

    @Query(
        """
    DELETE FROM user_roles where user_id <> 1
    """
    )
    suspend fun deleteAllExceptDefaultUsers()

    suspend fun findByUserIdAndRoleId(
        userId: Long,
        roleId: Long
    ): UserRole?

    @Query("""
DELETE FROM user_roles ur
WHERE ur.role_id IN (
    $SELECT_ROLE_IDS_WITH_ONLY_ONE_USER
)
""")
    suspend fun deleteForRolesWithOnlyOneUserByUserUids(userUids: Iterable<UUID>)
}
