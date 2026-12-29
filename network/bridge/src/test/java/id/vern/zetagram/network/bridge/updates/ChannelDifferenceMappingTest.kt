package id.vern.zetagram.network.bridge.updates

import org.junit.Assert.assertEquals
import org.junit.Test
import id.vern.zetagram.core.models.PeerId
import id.vern.zetagram.network.bridge.MtprotoUpdate
import uniffi.monogram_mtproto.UpdateEventDto

class ChannelDifferenceMappingTest {
    @Test
    fun channelDifferenceInvalidationMarkerSurvivesMapping() {
        assertEquals(
            listOf(MtprotoUpdate.Ignored("channel_difference_too_long:-10042")),
            UpdateEventDto.Ignored("channel_difference_too_long:-10042").toMtprotoUpdates(),
        )
    }

    @Test
    fun channelHistoryLostUsesExistingHistoryInvalidation() {
        assertEquals(
            listOf(MtprotoUpdate.Ignored("channel_difference_too_long:-10042")),
            UpdateEventDto.ChannelHistoryLost(-10042L).toMtprotoUpdates(),
        )
    }

    @Test
    fun messagePinsChangedTargetsTheAffectedDialog() {
        assertEquals(
            listOf(MtprotoUpdate.MessagePinsChanged(PeerId(-10042L))),
            UpdateEventDto.MessagePinsChanged(-10042L).toMtprotoUpdates(),
        )
    }
}
