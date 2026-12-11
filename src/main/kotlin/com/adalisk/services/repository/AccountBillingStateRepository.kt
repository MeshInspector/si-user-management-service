package com.adalisk.services.repository

import com.adalisk.services.entity.AccountBillingState
import io.micronaut.data.annotation.Query
import io.micronaut.data.jdbc.annotation.JdbcRepository
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.repository.kotlin.CoroutineCrudRepository
import java.util.UUID

@JdbcRepository(dialect = Dialect.POSTGRES)
interface AccountBillingStateRepository : CoroutineCrudRepository<AccountBillingState, Long> {
    suspend fun findByAccountId(accountId: Long): AccountBillingState?
    suspend fun deleteByAccountId(accountId: Long)

    @Query(
        """
SELECT bs.*
FROM account_billing_state bs
JOIN accounts a ON a.id = bs.account_id
WHERE a.uid = :accountUid
"""
    )
    suspend fun findByAccountUid(accountUid: UUID): AccountBillingState?
}
