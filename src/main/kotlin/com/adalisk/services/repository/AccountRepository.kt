package com.adalisk.services.repository

import com.adalisk.services.entity.Account
import com.adalisk.services.projection.AccountsWithOwnerPrj
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_ID
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.Page
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface AccountRepository : CoroutineCrudRepository<Account, Long> {
    @Query("SELECT 1")
    suspend fun ping(): Int

    @Query(value = "SELECT id FROM accounts WHERE id = :id FOR UPDATE", nativeQuery = true)
    suspend fun lockById(id: Long): Long

    suspend fun findByUid(uid: UUID): Account?
    suspend fun existsByUid(uid: UUID): Boolean

    @Query("SELECT uid FROM accounts WHERE region IN (:regions) ORDER BY id")
    suspend fun findUidsByRegionIn(regions: List<String>): List<UUID>

    @Query(
        value = """
SELECT
    a.account_name AS account_name,
    a.uid AS account_uid,
    a.app_name AS app_name,
    a.region AS region,
    a.disabled AS disabled,
    a.system_account AS system_account,
    u.uid AS user_uid,
    u.first_name AS first_name,
    u.last_name AS last_name,
    u.email AS email,
    b.plan_code AS plan_code,
    b.plan_name AS plan_name,
    b.plan_expiry_date AS plan_expiry_date,
    b.plan_status AS plan_status,
    b.access_status AS access_status,
    b.can_perform_billable_operations AS can_perform_billable_operations,
    b.balance_snapshot AS balance_snapshot,
    p.uid AS parent_account_uid,
    p.account_name AS parent_account_name
FROM accounts a
LEFT JOIN users u ON a.account_owner_id = u.id
LEFT JOIN account_billing_state b ON b.account_id = a.id
LEFT JOIN account_hierarchy h ON h.child_account_id = a.id
LEFT JOIN accounts p ON p.id = h.parent_account_id
WHERE
        (:searchTerm IS NULL OR
         a.uid::text = :searchTerm OR
         a.account_name ILIKE '%' || :searchTerm || '%' OR
         u.first_name ILIKE '%' || :searchTerm || '%' OR
         u.last_name ILIKE '%' || :searchTerm || '%' OR
         u.email ILIKE '%' || :searchTerm || '%'
         )
    AND (:appName IS NULL OR a.app_name = :appName)
    AND (:parentAccountId IS NULL OR h.parent_account_id = :parentAccountId)
    AND (:relation IS NULL
         OR (:relation = 'SUB' AND h.id IS NOT NULL)
         OR (:relation = 'PARENT' AND EXISTS (SELECT 1 FROM account_hierarchy c WHERE c.parent_account_id = a.id)))
    AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
    ORDER BY a.id DESC
""",
        countQuery = """
SELECT COUNT(1)
FROM accounts a
LEFT JOIN users u ON a.account_owner_id = u.id
LEFT JOIN account_hierarchy h ON h.child_account_id = a.id
WHERE
    (:searchTerm IS NULL OR
        a.uid::text = :searchTerm OR
        a.account_name ILIKE '%' || :searchTerm || '%' OR
        u.first_name ILIKE '%' || :searchTerm || '%' OR
        u.last_name ILIKE '%' || :searchTerm || '%' OR
        u.email ILIKE '%' || :searchTerm || '%'
     )
     AND (:appName IS NULL OR a.app_name = :appName)
     AND (:parentAccountId IS NULL OR h.parent_account_id = :parentAccountId)
     AND (:relation IS NULL
         OR (:relation = 'SUB' AND h.id IS NOT NULL)
         OR (:relation = 'PARENT' AND EXISTS (SELECT 1 FROM account_hierarchy c WHERE c.parent_account_id = a.id)))
    AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
"""
    )
    suspend fun findAllAccountsWithOwner(searchTerm: String?,
                                         appName: String?,
                                         parentAccountId: Long?,
                                         relation: String?,
                                         excludedRegions: List<String>,
        ownAccountUid: UUID,
                                         pageable: Pageable): Page<AccountsWithOwnerPrj>

    @Query(
        value = """
            SELECT
                a.account_name AS account_name,
                a.uid AS account_uid,
                a.app_name AS app_name,
    a.region AS region,
                a.disabled AS disabled,
                a.system_account AS system_account,
                u.uid AS user_uid,
                u.first_name AS first_name,
                u.last_name AS last_name,
                u.email AS email,
                b.plan_code AS plan_code,
                b.plan_name AS plan_name,
                b.plan_expiry_date AS plan_expiry_date,
                b.plan_status AS plan_status,
                b.access_status AS access_status,
                b.can_perform_billable_operations AS can_perform_billable_operations,
                b.balance_snapshot AS balance_snapshot,
                p.uid AS parent_account_uid,
                p.account_name AS parent_account_name
            FROM accounts a
            LEFT JOIN users u ON a.account_owner_id = u.id
            LEFT JOIN account_billing_state b ON b.account_id = a.id
            LEFT JOIN account_hierarchy h ON h.child_account_id = a.id
            LEFT JOIN accounts p ON p.id = h.parent_account_id
            WHERE a.uid in (:uids)
              AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
            ORDER BY a.id DESC
        """,
        countQuery = """
            SELECT COUNT(1)
            FROM accounts a
            WHERE a.uid in (:uids)
              AND (a.region NOT IN (:excludedRegions) OR a.uid = :ownAccountUid)
        """
    )
    suspend fun findAccountsWithOwnerByUids(uids: List<UUID>, excludedRegions: List<String>, ownAccountUid: UUID): List<AccountsWithOwnerPrj>

    @Query(
        """
SELECT
    a.account_name AS account_name,
    a.uid AS account_uid,
    a.app_name AS app_name,
    a.region AS region,
    a.disabled AS disabled,
    a.system_account AS system_account,
    u.uid AS user_uid,
    u.first_name AS first_name,
    u.last_name AS last_name,
    u.email AS email,
    b.plan_code AS plan_code,
    b.plan_name AS plan_name,
    b.plan_expiry_date AS plan_expiry_date,
    b.plan_status AS plan_status,
    b.access_status AS access_status,
    b.can_perform_billable_operations AS can_perform_billable_operations,
    b.balance_snapshot AS balance_snapshot,
    p.uid AS parent_account_uid,
    p.account_name AS parent_account_name
FROM accounts a
LEFT JOIN users u ON a.account_owner_id = u.id
LEFT JOIN account_billing_state b ON b.account_id = a.id
LEFT JOIN account_hierarchy h ON h.child_account_id = a.id
LEFT JOIN accounts p ON p.id = h.parent_account_id
WHERE a.uid = :uid
"""
    )
    suspend fun findByUidWithOwnerAndBilling(uid: UUID): AccountsWithOwnerPrj?

    @Query(
        """
DELETE FROM accounts where id != ${DEFAULT_ACCOUNT_ID}
"""
    )
    suspend fun deleteAllExceptDefaultAccounts(): Unit

    @Query("SELECT * FROM accounts ORDER BY id")
    suspend fun findAllOrdered(): List<Account>


    suspend fun findByAccountOwnerId(userId: Long): List<Account>

    @Query(
        """
SELECT p.*
FROM accounts p
JOIN account_hierarchy h ON h.parent_account_id = p.id
WHERE h.child_account_id = :childAccountId
"""
    )
    suspend fun findParentAccount(childAccountId: Long): Account?
}
