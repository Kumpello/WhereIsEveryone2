package com.kumpello.whereiseveryone.feature.main.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class FriendRequestNotificationsTest {
    @Test
    fun `new incoming names alert including a replacement with the same count`() {
        assertEquals(
            PeopleNotificationChange.Alert,
            peopleNotificationChange(emptySet(), setOf("alice"), false),
        )
        assertEquals(
            PeopleNotificationChange.Alert,
            peopleNotificationChange(setOf("alice"), setOf("bob"), true),
        )
    }

    @Test
    fun `unchanged requests do not notify again even after dismissal`() {
        for (isShowing in listOf(true, false)) {
            assertEquals(
                PeopleNotificationChange.None,
                peopleNotificationChange(setOf("alice", "bob"), setOf("bob", "alice"), isShowing),
            )
        }
    }

    @Test
    fun `accepting or rejecting updates remaining names quietly`() {
        assertEquals(
            PeopleNotificationChange.Update,
            peopleNotificationChange(setOf("alice", "bob"), setOf("bob"), true),
        )
    }

    @Test
    fun `removing names does not restore a dismissed notification`() {
        assertEquals(
            PeopleNotificationChange.None,
            peopleNotificationChange(setOf("alice", "bob"), setOf("bob"), false),
        )
    }

    @Test
    fun `no pending requests cancels the notification including one from a previous process`() {
        assertEquals(
            PeopleNotificationChange.Cancel,
            peopleNotificationChange(setOf("alice"), emptySet(), true),
        )
        assertEquals(
            PeopleNotificationChange.Cancel,
            peopleNotificationChange(emptySet(), emptySet(), true),
        )
        assertEquals(
            PeopleNotificationChange.None,
            peopleNotificationChange(emptySet(), emptySet(), false),
        )
    }
}
