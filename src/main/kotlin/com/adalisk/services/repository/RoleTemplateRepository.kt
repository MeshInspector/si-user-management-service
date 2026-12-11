package com.adalisk.services.repository

import com.adalisk.services.entity.Permission
import com.adalisk.services.entity.RoleTemplate
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.Page
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutinePageableCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface RoleTemplateRepository : CoroutinePageableCrudRepository<RoleTemplate, Long> {
    suspend fun findByRoleName(roleName: String): RoleTemplate?
    suspend fun findByUid(uid: UUID): RoleTemplate?
    suspend fun deleteByUid(uid: UUID)

    @Query(
        """
    SELECT p.*
    FROM permissions p
    JOIN role_template_permissions rtp ON p.id = rtp.permission_id
    WHERE rtp.role_template_id = :roleTemplateId
    """
    )
    suspend fun findPermissionsByRoleTemplateId(roleTemplateId: Long): List<Permission>

    @Query(
        """
    SELECT p.*
    FROM permissions p
    WHERE NOT EXISTS (
        SELECT 1
        FROM role_template_permissions rtp
        JOIN role_templates rt ON rt.id = rtp.role_template_id
        WHERE rtp.permission_id = p.id
        AND rt.id = :roleTemplateId
    )
    """
    )
    suspend fun findAvailablePermissionsForRoleTemplateId(roleTemplateId: Long): List<Permission>

    @Query(
        """
    SELECT rt.*
    FROM role_templates rt
    WHERE
        (:searchTerm IS NULL OR
         rt.uid::text = :searchTerm  OR
         rt.role_name ILIKE '%' || :searchTerm || '%' OR
         rt.role_description ILIKE '%' || :searchTerm || '%')
    """, countQuery = """
        SELECT COUNT(1)
        FROM role_templates rt
        WHERE
            (:searchTerm IS NULL OR
             rt.uid::text = :searchTerm  OR
             rt.role_name ILIKE '%' || :searchTerm || '%' OR
             rt.role_description ILIKE '%' || :searchTerm || '%')
     """
    )
    suspend fun findByKeyword(searchTerm: String?, pageable: Pageable): Page<RoleTemplate>

    @Query(
        """
    SELECT rt.*
    FROM role_templates rt
    WHERE rt.default_role = TRUE
      AND rt.system_role = FALSE
      AND (rt.app_name = :appName OR rt.app_name IS NULL)
      AND rt.plan_code IS NULL
    """
    )
    suspend fun findDefaultTemplatesForApp(appName: String): List<RoleTemplate>

    @Query(
        """
    SELECT rt.*
    FROM role_templates rt
    WHERE LOWER(rt.plan_code) = LOWER(:planCode)
      AND (rt.app_name = :appName OR rt.app_name IS NULL)
      AND NOT EXISTS (
        SELECT 1
        FROM roles r
        WHERE r.role_template_id = rt.id
          AND r.account_id = :accountId
      )
    """
    )
    suspend fun findPlanTemplatesMissingInAccount(planCode: String, appName: String, accountId: Long): List<RoleTemplate>

    suspend fun findByRoleNameAndSystemRole(roleName: String, systemRole: Boolean): RoleTemplate?

    @Query(
        """
    (
        SELECT u.uid
        FROM users u
        JOIN user_roles ur ON u.id = ur.user_id
        JOIN roles r ON r.id = ur.role_id
        WHERE r.role_template_id = :roleTemplateId
    )
    UNION
    (
        SELECT u.uid
        FROM users u
        JOIN user_groups ug ON u.id = ug.user_id
        JOIN group_roles gr ON ug.group_id = gr.group_id
        JOIN roles r ON gr.role_id = r.id
        WHERE r.role_template_id = :roleTemplateId
    )
    """
    )
    suspend fun getUserUidsHavingRoleTemplate(roleTemplateId: Long): List<UUID>

    @Query(
        """
    INSERT INTO role_permissions (role_id, permission_id)
    SELECT :roleId, rtp.permission_id
    FROM role_template_permissions rtp
    WHERE rtp.role_template_id = :templateId
    ON CONFLICT (role_id, permission_id) DO NOTHING
    """
    )
    suspend fun copyPermissionsToRole(templateId: Long, roleId: Long)
}
