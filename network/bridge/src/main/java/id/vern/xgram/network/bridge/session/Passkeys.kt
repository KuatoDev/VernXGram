package id.vern.xgram.network.bridge.session

import id.vern.xgram.core.models.Passkey
import id.vern.xgram.core.models.PasskeyCredential
import uniffi.monogram_mtproto.PasskeyCredentialDto
import uniffi.monogram_mtproto.PasskeyDto

internal fun PasskeyCredential.toNative() = PasskeyCredentialDto(
    id, rawId, clientData, authenticatorData, signature, userHandle, attestationData,
)

internal fun PasskeyDto.toModel() = Passkey(id, name, date, softwareEmojiId, lastUsageDate)
