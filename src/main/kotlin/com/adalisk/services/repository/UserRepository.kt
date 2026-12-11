package com.adalisk.services.repository

import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.entity.Permission
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.projection.UserWithAccountPrj
import com.adalisk.services.projection.UserWithRolesAccountPrj
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.Page
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutinePageableCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface UserRepository : CoroutinePageableCrudRepository<User, Long> {
    @Query(
        value = """SELECT COUNT(*) FROM users WHERE account_id = :accountId AND service_user = FALSE AND "system_user" = FALSE AND disabled = FALSE""",
        nativeQuery = true,
    )
    suspend fun countActiveRegularUsersByAccountId(accountId: Long): Long

    @Query(
        """
    SELECT EXISTS (
        SELECT 1
        FROM users u
        JOIN user_roles ur ON ur.user_id = u.id
        JOIN role_permissions rp ON rp.role_id = ur.role_id
        JOIN permissions p ON p.id = rp.permission_id
        WHERE u.account_id = :accountId
          AND p.code = '${ROOT_ADMIN}'
        UNION ALL
        SELECT 1
        FROM users u
        JOIN user_groups ug ON ug.user_id = u.id
        JOIN group_roles gr ON gr.group_id = ug.group_id
        JOIN role_permissions rp ON rp.role_id = gr.role_id
        JOIN permissions p ON p.id = rp.permission_id
        WHERE u.account_id = :accountId
          AND p.code = '${ROOT_ADMIN}'
    )
    """
    )
    suspend fun existsRootAdminInAccount(accountId: Long): Boolean

    suspend fun findByUid(uid: UUID): User?

    suspend fun findByAccountIdAndServiceUser(accountId: Long, serviceUser: Boolean): User?

    @Query(
        """
SELECT u.*
FROM users u
JOIN accounts a ON a.id = u.account_id
WHERE a.uid = :accountUid AND u.service_user = TRUE
LIMIT 1
"""
    )
    suspend fun findServiceUserByAccountUid(accountUid: UUID): User?

    @Query("select exists (select 1 from users where LOWER(email) = LOWER(:email))")
    suspend fun existsByEmail(email: String): Boolean

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun findOneByEmailIgnoreCase(email: String): User?

    @Query(
        """
SELECT DISTINCT p.*
FROM permissions p
JOIN role_permissions rp ON p.id = rp.permission_id
JOIN roles r ON rp.role_id = r.id
WHERE rp.role_id IN (
    SELECT ur.role_id
    FROM user_roles ur
    WHERE ur.user_id = :userId
    UNION
    SELECT gr.role_id
    FROM user_groups ug
    JOIN group_roles gr ON gr.group_id = ug.group_id
    JOIN groups g ON gr.group_id = g.id
    WHERE ug.user_id = :userId
      AND g.disabled = FALSE
)
AND r.disabled = FALSE
AND p.disabled = FALSE
    """
    )
    suspend fun findPermissionsByUserId(userId: Long): List<Permission>

    @Query(
        """
SELECT r.*
FROM roles r
WHERE r.id IN (
    SELECT ur.role_id
    FROM user_roles ur
    WHERE ur.user_id = :userId
    UNION
    SELECT gr.role_id
    FROM user_groups ug
    JOIN group_roles gr ON gr.group_id = ug.group_id
    JOIN groups g ON g.id = ug.group_id
    WHERE ug.user_id = :userId
      AND g.disabled = FALSE
)
AND r.disabled = FALSE
ORDER BY r.priority DESC, r.id ASC
LIMIT 1
    """
    )
    suspend fun getTopUserRole(userId: Long): Role?


    @Query(
        value = """
WITH user_permissions AS (
    SELECT DISTINCT role_assignments.user_id, p.code AS permission_code
    FROM (
        SELECT ur.user_id, ur.role_id
        FROM user_roles ur
        UNION
        SELECT ug.user_id, gr.role_id
        FROM user_groups ug
        JOIN group_roles gr ON gr.group_id = ug.group_id
        JOIN groups g ON g.id = ug.group_id
        WHERE g.disabled = FALSE
    ) role_assignments
    JOIN users u ON u.id = role_assignments.user_id AND u.account_id = :accountId
    JOIN roles r ON r.id = role_assignments.role_id AND r.disabled = FALSE
    JOIN role_permissions rp ON rp.role_id = role_assignments.role_id
    JOIN permissions p ON p.id = rp.permission_id AND p.disabled = FALSE
)
SELECT * FROM users u
WHERE u.account_id = :accountId
AND (:includePermission IS NULL OR EXISTS (
    SELECT 1 FROM user_permissions up
    WHERE up.user_id = u.id AND up.permission_code = :includePermission
))
AND (:excludePermission IS NULL OR NOT EXISTS (
    SELECT 1 FROM user_permissions up
    WHERE up.user_id = u.id AND up.permission_code = :excludePermission
))
AND (:searchTerm IS NULL OR
    u.uid::text = :searchTerm OR
    u.first_name ILIKE '%' || :searchTerm || '%' OR
    u.last_name ILIKE '%' || :searchTerm || '%' OR
    u.email ILIKE '%' || :searchTerm || '%')
""",
        countQuery = """
WITH user_permissions AS (
    SELECT DISTINCT role_assignments.user_id, p.code AS permission_code
    FROM (
        SELECT ur.user_id, ur.role_id
        FROM user_roles ur
        UNION
        SELECT ug.user_id, gr.role_id
        FROM user_groups ug
        JOIN group_roles gr ON gr.group_id = ug.group_id
        JOIN groups g ON g.id = ug.group_id
        WHERE g.disabled = FALSE
    ) role_assignments
    JOIN users u ON u.id = role_assignments.user_id AND u.account_id = :accountId
    JOIN roles r ON r.id = role_assignments.role_id AND r.disabled = FALSE
    JOIN role_permissions rp ON rp.role_id = role_assignments.role_id
    JOIN permissions p ON p.id = rp.permission_id AND p.disabled = FALSE
)
SELECT COUNT(1) FROM users u
WHERE u.account_id = :accountId
AND (:includePermission IS NULL OR EXISTS (
    SELECT 1 FROM user_permissions up
    WHERE up.user_id = u.id AND up.permission_code = :includePermission
))
AND (:excludePermission IS NULL OR NOT EXISTS (
    SELECT 1 FROM user_permissions up
    WHERE up.user_id = u.id AND up.permission_code = :excludePermission
))
AND (:searchTerm IS NULL OR
    u.uid::text = :searchTerm OR
    u.first_name ILIKE '%' || :searchTerm || '%' OR
    u.last_name ILIKE '%' || :searchTerm || '%' OR
    u.email ILIKE '%' || :searchTerm || '%')
""",
    )
    suspend fun findUsersByAccountIdFilteredByPermission(
        accountId: Long,
        searchTerm: String?,
        excludePermission: String?,
        includePermission: String?,
        pageable: Pageable,
    ): Page<User>

    @Query(
        """
DELETE FROM users where id <> $DEFAULT_ACCOUNT_OWNER_ID
"""
    )
    suspend fun deleteAllExceptDefaultUsers()

    @Query("DELETE FROM users WHERE account_id = :accountId")
    suspend fun deleteByAccountId(accountId: Long)

    suspend fun findByAccountId(accountId: Long): List<User>

    @Query("SELECT uid FROM users WHERE account_id = :accountId")
    suspend fun getUserUidsByAccountId(accountId: Long): List<UUID>

    @Query(
        value = """
SELECT
    u.id,
    u.uid AS user_uid,
    u.first_name,
    u.last_name,
    u.email,
    u.disabled,
    u.system_user,
    a.account_name,
    a.uid AS account_uid,
    u.created_when AS created_when,
    array_remove(array_agg(DISTINCT r.name), NULL) AS role_names
FROM users u
JOIN accounts a ON u.account_id = a.id
LEFT JOIN user_roles ur ON ur.user_id = u.id
LEFT JOIN user_groups ug ON ug.user_id = u.id
LEFT JOIN group_roles gr ON gr.group_id = ug.group_id
LEFT JOIN roles r ON r.id = COALESCE(ur.role_id, gr.role_id)
WHERE
    (:searchTerm IS NULL OR
     u.uid::text = :searchTerm  OR
     a.account_name ILIKE '%' || :searchTerm || '%' OR
     u.first_name ILIKE '%' || :searchTerm || '%' OR
     u.last_name  ILIKE '%' || :searchTerm || '%' OR
     u.email      ILIKE '%' || :searchTerm || '%')
    AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
GROUP BY
    u.id, u.uid, u.first_name, u.last_name, u.email,
    u.disabled, u.system_user, u.created_when,
    a.account_name, a.uid
""", countQuery = """
SELECT COUNT(1)
FROM (
    SELECT 1
    FROM users u
    JOIN accounts a ON u.account_id = a.id
    LEFT JOIN user_roles ur ON ur.user_id = u.id
    LEFT JOIN user_groups ug ON ug.user_id = u.id
    LEFT JOIN group_roles gr ON gr.group_id = ug.group_id
    LEFT JOIN roles r ON r.id = COALESCE(ur.role_id, gr.role_id)
    WHERE
        (:searchTerm IS NULL OR
         u.uid::text = :searchTerm  OR
         a.account_name ILIKE '%' || :searchTerm || '%' OR
         u.first_name ILIKE '%' || :searchTerm || '%' OR
         u.last_name  ILIKE '%' || :searchTerm || '%' OR
         u.email      ILIKE '%' || :searchTerm || '%')
        AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
    GROUP BY
        u.id, u.uid, u.first_name, u.last_name, u.email,
        u.disabled, u.system_user, u.created_when,
        a.account_name, a.uid
) as total_count
        """
    )
    suspend fun searchUsersByKeyword(
        searchTerm: String?,
        excludedRegions: List<String>,
        ownAccountUid: UUID,
        pageable: Pageable
    ): Page<UserWithRolesAccountPrj>

    @Query(
        value = """
SELECT
    u.id,
    u.uid AS user_uid,
    u.first_name,
    u.last_name,
    u.email,
    u.disabled,
    u.system_user,
    a.account_name,
    a.uid AS account_uid,
    u.created_when AS created_when,
    array_remove(array_agg(DISTINCT r.name), NULL) AS role_names
FROM users u
JOIN accounts a ON u.account_id = a.id
LEFT JOIN user_roles ur ON ur.user_id = u.id
LEFT JOIN user_groups ug ON ug.user_id = u.id
LEFT JOIN group_roles gr ON gr.group_id = ug.group_id
LEFT JOIN roles r ON r.id = COALESCE(ur.role_id, gr.role_id)
WHERE a.uid = :accountUid
  AND (:searchTerm IS NULL OR
       u.uid::text = :searchTerm  OR
       u.first_name ILIKE '%' || :searchTerm || '%' OR
       u.last_name  ILIKE '%' || :searchTerm || '%' OR
       u.email      ILIKE '%' || :searchTerm || '%')
GROUP BY
    u.id, u.uid, u.first_name, u.last_name, u.email,
    u.disabled, u.system_user, u.created_when,
    a.account_name, a.uid
""", countQuery = """
SELECT COUNT(1)
FROM (
    SELECT 1
    FROM users u
    JOIN accounts a ON u.account_id = a.id
    LEFT JOIN user_roles ur ON ur.user_id = u.id
    LEFT JOIN user_groups ug ON ug.user_id = u.id
    LEFT JOIN group_roles gr ON gr.group_id = ug.group_id
    LEFT JOIN roles r ON r.id = COALESCE(ur.role_id, gr.role_id)
    WHERE a.uid = :accountUid
      AND (:searchTerm IS NULL OR
           u.uid::text = :searchTerm  OR
           u.first_name ILIKE '%' || :searchTerm || '%' OR
           u.last_name  ILIKE '%' || :searchTerm || '%' OR
           u.email      ILIKE '%' || :searchTerm || '%')
    GROUP BY
        u.id, u.uid, u.first_name, u.last_name, u.email,
        u.disabled, u.system_user, u.created_when,
        a.account_name, a.uid
) as total_count
        """
    )
    suspend fun searchUsersByKeywordInAccount(
        accountUid: UUID,
        searchTerm: String?,
        pageable: Pageable
    ): Page<UserWithRolesAccountPrj>

    @Query(
        value = """
SELECT
    u.id,
    u.uid AS user_uid,
    u.first_name,
    u.last_name,
    u.email,
    u.username,
    u.disabled,
    u.system_user,
    a.account_name,
    a.uid AS account_uid
FROM users u
JOIN accounts a ON u.account_id = a.id
WHERE u.uid IN (:uids)
  AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
"""
    )
    suspend fun findUsersByUids(uids: List<UUID>, excludedRegions: List<String>, ownAccountUid: UUID): List<UserWithAccountPrj>
}
