package com.adalisk.services.auth

import com.nimbusds.jwt.SignedJWT
import jakarta.inject.Singleton

@Singleton
open class JwtParser {
    fun extractUserUid(token: String): String {
        val jwt = token.removePrefix("Bearer ").trim()
        val signedJWT = SignedJWT.parse(jwt)
        return signedJWT.jwtClaimsSet.subject // sub
    }
}