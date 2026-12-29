package id.vern.zetagram.network.bridge.session

import id.vern.zetagram.core.models.Passkey
import id.vern.zetagram.core.models.PasskeyCredential
import uniffi.monogram_mtproto.PasskeyCredentialDto
import uniffi.monogram_mtproto.PasskeyDto

internal fun PasskeyCredential.toNative() = PasskeyCredentialDto(
    id, rawId, clientData, authenticatorData, signature, userHandle, attestationData,
)

internal fun PasskeyDto.toModel() = Passkey(id, name, date, softwareEmojiId, lastUsageDate)
