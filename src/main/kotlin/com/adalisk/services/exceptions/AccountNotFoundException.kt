package com.adalisk.services.exceptions

class AccountNotFoundException : RuntimeException {
    constructor(message: String?) : super(message)
}
