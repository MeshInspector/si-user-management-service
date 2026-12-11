package com.adalisk.services.repository

import com.adalisk.services.entity.AccountHierarchy
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface AccountHierarchyRepository : CoroutineCrudRepository<AccountHierarchy, Long> {
    suspend fun existsByParentAccountId(parentAccountId: Long): Boolean

    @Query(
        """
SELECT EXISTS (
    SELECT 1
    FROM account_hierarchy h
    JOIN accounts p ON p.id = h.parent_account_id
    JOIN accounts c ON c.id = h.child_account_id
    WHERE p.uid = :parentAccountUid AND c.uid = :childAccountUid
)
"""
    )
    suspend fun existsByParentAccountUidAndChildAccountUid(parentAccountUid: UUID, childAccountUid: UUID): Boolean
}
