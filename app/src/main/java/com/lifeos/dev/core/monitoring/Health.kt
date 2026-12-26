package com.lifeos.dev.core.monitoring

enum class Health(val label: String) {
    UNKNOWN("Not checked"),
    HEALTHY("Healthy"),
    DEGRADED("Slow"),
    UNAVAILABLE("Unavailable"),
    AUTHENTICATION_FAILED("Authentication failed");

    val isDown get() = this == UNAVAILABLE || this == AUTHENTICATION_FAILED
}

/** Redirects count as up; they are not followed. */
fun classifyHealth(code: Int, millis: Long) = when {
    code == 401 || code == 403 -> Health.AUTHENTICATION_FAILED
    code !in 200..399 -> Health.UNAVAILABLE
    millis > 3_000 -> Health.DEGRADED
    else -> Health.HEALTHY
}

/** Alerts only on a change between up and down, or between kinds of failure. */
fun alertFor(old: Health, new: Health): String? = when {
    new.isDown && new != old -> "is down: ${new.label}"
    old.isDown && !new.isDown -> "has recovered"
    else -> null
}
