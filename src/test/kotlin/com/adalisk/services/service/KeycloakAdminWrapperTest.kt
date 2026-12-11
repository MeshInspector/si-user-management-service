package com.adalisk.services.service

import com.adalisk.services.config.KeycloakConfig
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.keycloak.admin.client.Keycloak
import java.net.InetSocketAddress
import java.util.Base64
import java.util.UUID

class KeycloakAdminWrapperTest {

    private data class AdminRequest(val method: String, val path: String, val authorization: String?, val body: String)

    private lateinit var server: HttpServer
    private lateinit var keycloak: Keycloak

    private val tokenRequests = mutableListOf<String>()
    private val tokenAuthorizations = mutableListOf<String?>()
    private val adminRequests = mutableListOf<AdminRequest>()

    private var tokenStatus = 200
    private var deleteStatus = 204
    private var getStatus = 200
    private var userEnabled = true

    @BeforeEach
    fun setUp() {
        server = HttpServer.create(InetSocketAddress(0), 0)

        server.createContext("/realms/main/protocol/openid-connect/token") { exchange ->
            tokenRequests += exchange.requestBody.readBytes().decodeToString()
            tokenAuthorizations += exchange.requestHeaders.getFirst("Authorization")
            if (tokenStatus == 200) {
                respond(exchange, 200, """{"access_token":"service-account-token","expires_in":300,"token_type":"Bearer"}""")
            } else {
                respond(exchange, tokenStatus, """{"error":"invalid_client"}""")
            }
        }
        server.createContext("/admin/realms/main/users/") { exchange ->
            val request = AdminRequest(
                exchange.requestMethod,
                exchange.requestURI.path,
                exchange.requestHeaders.getFirst("Authorization"),
                exchange.requestBody.readBytes().decodeToString(),
            )
            adminRequests += request
            val uid = request.path.substringAfterLast('/')
            when (request.method) {
                "DELETE" -> respond(exchange, deleteStatus, "")
                "GET" -> respond(exchange, getStatus, """{"id":"$uid","username":"user@example.com","enabled":$userEnabled}""")
                "PUT" -> respond(exchange, 204, "")
                else -> respond(exchange, 405, "")
            }
        }

        server.start()
        keycloak = KeycloakConfig().keycloakAdmin("http://localhost:${server.address.port}", "main", "si-backend", "backend-secret")
    }

    @AfterEach
    fun tearDown() {
        keycloak.close()
        server.stop(0)
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun wrapper(admin: Keycloak? = keycloak) = KeycloakAdminWrapper(admin, "main")

    private fun requests(method: String) = adminRequests.filter { it.method == method }

    @Test
    fun `deletes the user by uid, which is the keycloak user id`() = runTest {
        val uid = UUID.randomUUID()

        wrapper().deleteUser(uid)

        val delete = requests("DELETE").single()
        assertEquals("/admin/realms/main/users/$uid", delete.path)
        assertEquals("Bearer service-account-token", delete.authorization)
    }

    @Test
    fun `authenticates as the si-backend service account`() = runTest {
        wrapper().deleteUser(UUID.randomUUID())

        assertEquals("grant_type=client_credentials", tokenRequests.single())
        val credentials = Base64.getEncoder().encodeToString("si-backend:backend-secret".toByteArray())
        assertEquals("Basic $credentials", tokenAuthorizations.single())
    }

    // The caller deletes from both providers blindly, so an account that never reached Keycloak is the
    // ordinary case, not a failure.
    @Test
    fun `a user who is not in keycloak is not an error`() = runTest {
        deleteStatus = 404

        wrapper().deleteUser(UUID.randomUUID())

        assertEquals(1, requests("DELETE").size)
    }

    @Test
    fun `any other delete failure throws, so the caller can log it`() {
        deleteStatus = 500

        assertThrows(IllegalStateException::class.java) {
            runBlocking { wrapper().deleteUser(UUID.randomUUID()) }
        }
    }

    @Test
    fun `a rejected service account throws before any admin call is made`() {
        tokenStatus = 401

        assertThrows(Exception::class.java) {
            runBlocking { wrapper().deleteUser(UUID.randomUUID()) }
        }
        assertTrue(adminRequests.isEmpty())
    }

    @Test
    fun `disabling puts the whole representation back with enabled false`() = runTest {
        val uid = UUID.randomUUID()

        wrapper().setUserEnabled(uid, false)

        val put = requests("PUT").single()
        assertEquals("/admin/realms/main/users/$uid", put.path)
        assertEquals("Bearer service-account-token", put.authorization)
        assertTrue(put.body.contains(""""enabled":false"""), put.body)
        assertTrue(put.body.contains(""""username":"user@example.com""""), put.body)
    }

    @Test
    fun `enabling an already enabled user changes nothing`() = runTest {
        userEnabled = true

        wrapper().setUserEnabled(UUID.randomUUID(), true)

        assertEquals(1, requests("GET").size)
        assertTrue(requests("PUT").isEmpty())
    }

    @Test
    fun `changing the status of a user who is not in keycloak is not an error`() = runTest {
        getStatus = 404

        wrapper().setUserEnabled(UUID.randomUUID(), false)

        assertTrue(requests("PUT").isEmpty())
    }

    @Test
    fun `an unconfigured environment skips keycloak entirely`() = runTest {
        wrapper(admin = null).deleteUser(UUID.randomUUID())
        wrapper(admin = null).setUserEnabled(UUID.randomUUID(), false)

        assertTrue(tokenRequests.isEmpty())
        assertTrue(adminRequests.isEmpty())
    }
}
