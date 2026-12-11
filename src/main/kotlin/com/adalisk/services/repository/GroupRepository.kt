package com.adalisk.services.repository

import com.adalisk.services.entity.Group
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.projection.GroupWithAccountPrj
import com.adalisk.services.projection.GroupWithRolesPrj
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface GroupRepository : CoroutineCrudRepository<Group, Long> {
    suspend fun countByAccountId(accountId: Long): Long

    suspend fun findByUid(uid: UUID): Group?

    @Query("DELETE FROM groups WHERE account_id = :accountId")
    suspend fun deleteByAccountId(accountId: Long)

    @Query(
        """
    SELECT g.*
    FROM users u
    JOIN user_groups ug ON u.id = ug.user_id
    JOIN groups g ON g.id = ug.group_id
    WHERE u.uid = :userUid
    ORDER BY g.id
    """
    )
    suspend fun findGroupsByUserUid(userUid: UUID): List<Group>

    @Query(
        """
    SELECT g.uid AS group_uid,
        g.name AS group_name,
        g.disabled AS disabled,
        a.uid AS account_uid
    FROM groups g
    JOIN accounts a ON g.account_id = a.id
    WHERE g.uid IN (:uids)
      AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
    """
    )
    suspend fun findSummariesByUids(uids: Collection<UUID>, excludedRegions: List<String>, ownAccountUid: UUID): List<GroupWithAccountPrj>

    @Query(
        """
    SELECT DISTINCT g.*
    FROM users u
    JOIN groups g ON g.account_id = u.account_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM user_groups ug
        WHERE ug.group_id = g.id
        AND ug.user_id = u.id
    )
    AND u.uid = :userUid
    ORDER BY g.id
    """
    )
    suspend fun findAvailableGroupsForUserUid(userUid: UUID): List<Group>

    @Query(
        """
    SELECT g.uid as group_uid,
        g.name as group_name,
        g.disabled as disabled,
        a.account_name as account_name,
        a.uid as account_uid,
        r.name as role_name,
        r.uid as role_uid
    FROM groups g
    JOIN accounts a ON g.account_id = a.id
    LEFT JOIN group_roles gr ON g.id = gr.group_id
    LEFT JOIN roles r ON r.id = gr.role_id
    WHERE (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
    ORDER BY g.id
"""
    )
    suspend fun findGroupsWithRolesAndAccount(excludedRegions: List<String>, ownAccountUid: UUID): List<GroupWithRolesPrj>

    @Query(
        """
    SELECT g.uid as group_uid,
        g.name as group_name,
        g.disabled as disabled,
        a.account_name as account_name,
        a.uid as account_uid,
        r.name as role_name,
        r.uid as role_uid
    FROM groups g
    JOIN accounts a ON g.account_id = a.id
    LEFT JOIN group_roles gr ON g.id = gr.group_id
    LEFT JOIN roles r ON r.id = gr.role_id
    WHERE a.uid = :accountUid
    ORDER BY g.id
"""
    )
    suspend fun findGroupsWithRolesAndAccountByAccountUid(accountUid: UUID): List<GroupWithRolesPrj>

    @Query("SELECT * FROM groups ORDER BY id")
    suspend fun findAllOrdered(): List<Group>

    @Query(
        """
    SELECT u.*
    FROM users u
    JOIN user_groups ug ON u.id = ug.user_id
    JOIN groups g ON g.id = ug.group_id
    WHERE g.uid = :groupUid
    """
    )
    suspend fun findUsersByGroupUid(groupUid: UUID): List<User>

    @Query(
        """
    SELECT DISTINCT u.*
    FROM users u
    JOIN groups g ON g.account_id = u.account_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM user_groups ug
        WHERE ug.user_id = u.id
        AND ug.group_id = g.id
    )
    AND g.uid = :groupUid
    """
    )
    suspend fun findAvailableUsersForGroupUid(groupUid: UUID): List<User>


    @Query(
        """
    SELECT r.*
    FROM roles r
    JOIN group_roles gr ON r.id = gr.role_id
    JOIN groups g ON g.id = gr.group_id
    WHERE g.uid = :groupUid
    """
    )
    suspend fun findRolesByGroupUid(groupUid: UUID): List<Role>

    @Query(
        """
    SELECT DISTINCT r.*
    FROM roles r
    JOIN groups g ON r.account_id = g.account_id
    WHERE NOT EXISTS (
        SELECT 1
        FROM group_roles gr
        WHERE gr.group_id = g.id
        AND gr.role_id = r.id
    )
    AND g.uid = :groupUid
    """
    )
    suspend fun findAvailableRolesForGroupUid(groupUid: UUID): List<Role>

    @Query(
        """
    SELECT u.uid
    FROM users u
    JOIN user_groups ug ON u.id = ug.user_id
    JOIN groups g ON g.id = ug.group_id
    WHERE g.uid = :groupUid
    """
    )
    suspend fun getAssignedUserUids(groupUid: UUID): List<UUID>
}
