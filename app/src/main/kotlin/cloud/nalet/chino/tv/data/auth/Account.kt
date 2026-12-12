package cloud.nalet.chino.tv.data.auth

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A single signed-in OIDC user. `id` is the Keycloak `sub` claim — stable
 * across logins for the same user so re-running the device flow on an
 * existing account updates the tokens in place rather than creating a
 * duplicate row in the picker.
 *
 * `email` also picks the avatar's colour, here on the TV: it is sent nowhere
 * for that. Empty string means "no email claim" — the colour then comes from
 * the name.
 */
@Serializable
data class Account(
    val id: String,
    val displayName: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtEpochMillis: Long,
    val lastUsedAt: Long,
)

@Serializable
internal data class AccountStoreBlob(
    @SerialName("accounts") val accounts: List<Account> = emptyList(),
    @SerialName("active_id") val activeId: String? = null,
)
