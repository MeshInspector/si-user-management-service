package com.adalisk.services.repository

import com.adalisk.services.entity.RolePermission
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_ID
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface RolePermissionRepository : CoroutineCrudRepository<RolePermission, Long> {
    suspend fun deleteByPermissionId(permissionId: Long)
    suspend fun deleteByRoleId(roleId: Long)
    suspend fun deleteByRoleIdAndPermissionId(roleId: Long, permissionId: Long)

    @Query("DELETE FROM role_permissions WHERE role_id IN (SELECT id FROM roles WHERE account_id = :accountId)")
    suspend fun deleteByAccountId(accountId: Long)

    @Query("DELETE FROM role_permissions WHERE role_id IN (SELECT id FROM roles WHERE account_id <> ${DEFAULT_ACCOUNT_ID})")
    suspend fun deleteAllExceptDefaultAccounts()

    @Query(
        """
    DELETE FROM role_permissions rp
    WHERE rp.role_id IN (
        $SELECT_ROLE_IDS_WITH_ONLY_ONE_USER
    )
    """
    )
    suspend fun deleteRolesWithOnlyOneUserByUserUids(userUids: Iterable<UUID>)

    @Query("SELECT * FROM role_permissions ORDER BY id")
    suspend fun findAllOrdered(): List<RolePermission>
}
