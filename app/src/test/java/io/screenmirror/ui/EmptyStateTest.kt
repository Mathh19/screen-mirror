package io.screenmirror.ui

import io.screenmirror.app.Connection
import org.junit.Assert.assertEquals
import org.junit.Test

class EmptyStateTest {
    @Test fun `connection line lights the pieces already in place`() {
        assertEquals(listOf(true, false, false, true), litPieces(Connection.NO_DEVICE))
        assertEquals(listOf(true, true, true, false), litPieces(Connection.WAITING_PERMISSION))
        assertEquals(listOf(true, true, true, true), litPieces(Connection.CONNECTING))
    }
}
