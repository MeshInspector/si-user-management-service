package com.adalisk.services.repository

import com.adalisk.services.auth.Permission.ACCOUNT_OWNER
import com.adalisk.services.entity.Permission
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.projection.RolesExtendedPrj
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_ID
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.Page
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

// We need only roles with a single user assigned to them from the list, but not the others (including the userUids list)
const val SELECT_ROLE_IDS_WITH_ONLY_ONE_USER = """
SELECT r.id
FROM roles r
WHERE
  (SELECT COUNT(1)
   FROM user_roles ur
   WHERE ur.role_id = r.id
  ) = 1
  AND EXISTS (
    SELECT 1
    FROM user_roles ur2
    JOIN users u2 ON u2.id = ur2.user_id
    WHERE ur2.role_id = r.id
      AND u2.uid IN (:userUids)
  )
"""

@JdbcRepository(dialect = Dialect.POSTGRES)
interface RoleRepository : CoroutineCrudRepository<Role, Long> {
    suspend fun countByAccountId(accountId: Long): Long

    suspend fun findByUid(uid: UUID): Role?
    suspend fun findByUidIn(uids: List<UUID>): List<Role>
    suspend fun findByRoleTemplateId(roleTemplateId: Long): List<Role>
    suspend fun findByAccountIdAndRoleTemplateId(accountId: Long, roleTemplateId: Long): Role?

    @Query(SELECT_ROLE_IDS_WITH_ONLY_ONE_USER)
    suspend fun findRoleIdsWithOnlyOneUserByUserUids(userUids: Iterable<UUID>): List<Long>

    @Query(
        """
    SELECT r.*
    FROM roles r
    WHERE r.account_id = :accountId
    AND r.name = :roleName
    """
    )
    suspend fun findRoleByName(accountId: Long, roleName: String): Role?

    @Query(
        """
    SELECT DISTINCT r.*
    FROM users u
    JOIN roles r ON r.account_id = u.account_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM user_roles ur
        WHERE ur.role_id = r.id
        AND ur.user_id = u.id
    )
    AND u.uid = :userUid
    """
    )
    suspend fun findAvailableRolesForUserUid(userUid: UUID): List<Role>

    @Query(
        """
    SELECT r.*
    FROM users u
    JOIN user_roles ur ON u.id = ur.user_id
    JOIN roles r ON r.id = ur.role_id
    WHERE u.uid = :userUid
    """
    )
    suspend fun findRolesByUserUid(userUid: UUID): List<Role>

    @Query(
        """
    UPDATE roles 
    SET 
        role_template_id = NULL,
        auto_upgrade_permission_list = NULL
    WHERE role_template_id = :roleTemplateId
    """
    )
    suspend fun clearReferenceToTemplate(roleTemplateId: Long): Int

    @Query(
        value = """
    SELECT r.uid as role_uid,
           r.name as role_name,
           r.disabled as disabled,
           r.system_role as system_role,
           a.account_name as account_name,
           a.uid as account_uid,
           rt.uid as role_template_uid,
           rt.role_name as role_template_name,
           r.priority as priority,
           r.client_editable as client_editable,
           array_remove(array_agg(DISTINCT p.name ORDER BY p.name), NULL) AS permission_names
    FROM roles r
    JOIN accounts a ON r.account_id = a.id
    LEFT JOIN role_templates rt ON r.role_template_id = rt.id
    LEFT JOIN role_permissions rp ON r.id = rp.role_id
    LEFT JOIN permissions p ON rp.permission_id = p.id
    WHERE
        (:accountUid IS NULL OR a.uid = :accountUid)
      AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
      AND (
            :searchTerm IS NULL OR
            r.uid::text = :searchTerm OR
            a.uid::text = :searchTerm OR
            a.account_name ILIKE CONCAT('%', :searchTerm, '%') OR
            r.name ILIKE CONCAT('%', :searchTerm, '%')
          )
    GROUP BY r.id, r.uid, r.name, r.disabled, r.system_role, r.priority, r.client_editable,
             a.account_name, a.uid, rt.role_name, rt.uid
    """,
        countQuery = """
    SELECT COUNT(1)
    FROM roles r
    JOIN accounts a ON r.account_id = a.id
    WHERE
        (:accountUid IS NULL OR a.uid = :accountUid)
      AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
      AND (
            :searchTerm IS NULL OR
            r.uid::text = :searchTerm OR
            a.uid::text = :searchTerm OR
            a.account_name ILIKE CONCAT('%', :searchTerm, '%') OR
            r.name ILIKE CONCAT('%', :searchTerm, '%')
          )
    """
    )
    suspend fun findRolesExtended(
        accountUid: UUID?,
        searchTerm: String?,
        excludedRegions: List<String>,
        ownAccountUid: UUID,
        pageable: Pageable
    ): Page<RolesExtendedPrj>

    @Query("DELETE FROM roles WHERE account_id = :accountId")
    suspend fun deleteByAccountId(accountId: Long)


    @Query("DELETE FROM roles WHERE id IN (:roleIds) AND system_role = false")
    suspend fun deleteByIds(roleIds: Iterable<Long>)

    @Query("DELETE FROM roles WHERE account_id <> ${DEFAULT_ACCOUNT_ID}")
    suspend fun deleteAllExceptDefaultAccounts()

    @Query("SELECT * FROM roles ORDER BY id")
    suspend fun findAllOrdered(): List<Role>

    @Query(
        """
    SELECT u.*
    FROM users u
    JOIN user_roles ur ON u.id = ur.user_id
    JOIN roles r ON r.id = ur.role_id
    WHERE r.uid = :roleUid
    """
    )
    suspend fun findUsersByRoleUid(roleUid: UUID): List<User>

    @Query(
        """
    SELECT DISTINCT u.*
    FROM users u
    JOIN roles r ON r.account_id = u.account_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM user_roles ur
        WHERE ur.user_id = u.id
        AND ur.role_id = r.id
    )
    AND r.uid = :roleUid
    """
    )
    suspend fun findAvailableUsersForRoleUid(roleUid: UUID): List<User>

    @Query(
        """
    SELECT p.*
    FROM permissions p
    JOIN role_permissions rp ON p.id = rp.permission_id
    JOIN roles r ON r.id = rp.role_id
    WHERE r.uid = :roleUid
    """
    )
    suspend fun findPermissionsByRoleUid(roleUid: UUID): List<Permission>

    @Query(
        """
    SELECT p.*
    FROM permissions p
    WHERE NOT EXISTS (
        SELECT 1
        FROM role_permissions rp
        JOIN roles r ON r.id = rp.role_id
        WHERE rp.permission_id = p.id
        AND r.uid = :roleUid
    )
    """
    )
    suspend fun findAvailablePermissionsForRoleUid(roleUid: UUID): List<Permission>

    @Query(
        """
    SELECT r.*
    FROM roles r
    JOIN role_templates rt ON r.role_template_id = rt.id
    JOIN accounts a ON a.id = r.account_id
    WHERE r.account_id = :accountId
    AND rt.default_role = TRUE
    AND (rt.app_name = a.app_name OR rt.app_name IS NULL)
    AND NOT EXISTS (
        SELECT 1
        FROM user_roles ur
        WHERE ur.role_id = r.id
          AND ur.user_id = :userId
      )
    """
    )
    suspend fun findDefaultRolesForAccount(accountId: Long, userId: Long): List<Role>

    @Query(
        """
    SELECT r.*
    FROM roles r
    JOIN role_templates rt ON r.role_template_id = rt.id
    WHERE r.account_id = :accountId
      AND rt.plan_code IS NOT NULL
      AND LOWER(rt.plan_code) <> LOWER(:planCode)
    """
    )
    suspend fun findRolesOfOtherPlans(accountId: Long, planCode: String): List<Role>

    @Query(
        """
    SELECT EXISTS (
        SELECT 1
        FROM role_permissions rp
        JOIN permissions p ON p.id = rp.permission_id
        WHERE rp.role_id IN (:roleIds)
          AND p.code = '${ACCOUNT_OWNER}'
    )
    """
    )
    suspend fun anyGrantsAccountOwner(roleIds: Iterable<Long>): Boolean

    @Query(
        """
    INSERT INTO user_roles (user_id, role_id)
    SELECT u.id, :roleId
    FROM users u
    JOIN accounts a ON a.id = u.account_id
    WHERE u.account_id = :accountId
      AND (
        u.id = a.account_owner_id
        OR EXISTS (
            SELECT 1
            FROM user_roles ur
            JOIN role_permissions rp ON rp.role_id = ur.role_id
            JOIN permissions p ON p.id = rp.permission_id
            WHERE ur.user_id = u.id
              AND p.code = '${ACCOUNT_OWNER}'
        )
      )
    ON CONFLICT (user_id, role_id) DO NOTHING
    """
    )
    suspend fun assignRoleToAccountOwners(roleId: Long, accountId: Long)

    @Query(
        """
    INSERT INTO user_roles (user_id, role_id)
    SELECT u.id, r.id
    FROM users u
    JOIN roles r ON r.account_id = u.account_id
    JOIN role_templates rt ON rt.id = r.role_template_id
    WHERE u.id = :userId
      AND rt.default_role = TRUE
    ON CONFLICT (user_id, role_id) DO NOTHING
    """
    )
    suspend fun assignDefaultRolesToUser(userId: Long)

    @Query(
        """
    SELECT r.*
    FROM roles r
    WHERE r.account_id = :accountId
      AND r.auto_assign_to_users = TRUE
      AND NOT EXISTS (
        SELECT 1
        FROM user_roles ur
        WHERE ur.role_id = r.id
          AND ur.user_id = :userId
      )
    """
    )
    suspend fun findAutoAssignableRolesInAccount(accountId: Long, userId: Long): List<Role>

    @Query(
        """
    SELECT r.*
    FROM roles r
    WHERE r.account_id = :accountId
      AND r.auto_assign_to_groups = TRUE
      AND NOT EXISTS (
        SELECT 1
        FROM group_roles ur
        WHERE ur.role_id = r.id
          AND ur.group_id = :groupId
      )
    """
    )
    suspend fun findAutoAssignableOnGroupsRolesInAccount(accountId: Long, groupId: Long): List<Role>

    @Query(
        """
    (
        SELECT u.uid
        FROM users u
        JOIN user_roles ur ON u.id = ur.user_id
        JOIN roles r ON r.id = ur.role_id
        WHERE r.uid = :roleUid
    )
    UNION
    (
        SELECT u.uid
        FROM users u
        JOIN user_groups ug ON u.id = ug.user_id
        JOIN group_roles gr ON ug.group_id = gr.group_id
        JOIN roles r ON gr.role_id = r.id
        WHERE r.uid = :roleUid
    )
    """
    )
    suspend fun getUserUidsHavingRole(roleUid: UUID): List<UUID>

    @Query(
        """
    INSERT INTO role_permissions (role_id, permission_id)
    SELECT r.id, :permissionId
    FROM roles r
    WHERE r.role_template_id = :roleTemplateId
    ON CONFLICT (role_id, permission_id) DO NOTHING
    """
    )
    suspend fun assignPermissionOnRolesFromTemplate(roleTemplateId: Long, permissionId: Long)

    @Query(
        """
    DELETE FROM role_permissions rp
    USING roles r
    WHERE rp.role_id = r.id
      AND r.role_template_id = :roleTemplateId
      AND rp.permission_id = :permissionId
    """
    )
    suspend fun unassignPermissionFromRolesFromTemplate(
        roleTemplateId: Long,
        permissionId: Long
    )

    @Query(
        """
    INSERT INTO user_roles (user_id, role_id)
    SELECT u.id, :roleId
    FROM users u
    WHERE u.account_id = :accountId
    ON CONFLICT (user_id, role_id) DO NOTHING
    """
    )
    suspend fun assignRoleToAllUsersInAccount(roleId: Long, accountId: Long)

    @Query(
        """
    INSERT INTO group_roles (group_id, role_id)
    SELECT g.id, :roleId
    FROM groups g
    WHERE g.account_id = :accountId
    ON CONFLICT (group_id, role_id) DO NOTHING
    """
    )
    suspend fun assignRoleToAllGroupsInAccount(roleId: Long, accountId: Long)
}
