package com.zenkit.reader.data

import com.zenkit.reader.domain.GroupNames
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GroupRepositoryTest {
    private fun repository(dao: FakeGroupDao = FakeGroupDao()): RoomGroupRepository =
        RoomGroupRepository(groupDao = dao, transaction = fakeTransaction())

    @Test
    fun createGroupNormalizesAndRejectsInvalidOrDuplicate() = runTest {
        val repo = repository()
        val created = repo.createGroup("  我的   书架  ", now = 100L)
        assertIs<GroupCreateOutcome.Created>(created)
        assertEquals("我的 书架", created.group.name)
        assertEquals(100L, created.group.createdAt)

        val blank = repo.createGroup("   ", now = 200L)
        assertIs<GroupCreateOutcome.Rejected>(blank)
        assertEquals("分组名称不能为空", blank.message)

        val tooLong = repo.createGroup("字".repeat(GroupNames.MAX_LENGTH + 1), now = 200L)
        assertIs<GroupCreateOutcome.Rejected>(tooLong)
        assertEquals("分组名称不能超过 ${GroupNames.MAX_LENGTH} 个字", tooLong.message)

        val duplicate = repo.createGroup("我的 书架", now = 200L)
        assertIs<GroupCreateOutcome.Rejected>(duplicate)
        assertEquals("已存在同名分组", duplicate.message)
        assertEquals(1, repo.observeGroups().first().size)
    }

    @Test
    fun membershipsCanBeAddedRemovedAndObserved() = runTest {
        val repo = repository()
        val first = (repo.createGroup("玄幻", 10L) as GroupCreateOutcome.Created).group
        val second = (repo.createGroup("已读", 20L) as GroupCreateOutcome.Created).group

        assertTrue(repo.observeMemberships().first().isEmpty())

        repo.setBookGroup(bookId = 1L, groupId = first.id, member = true)
        repo.setBookGroup(bookId = 1L, groupId = first.id, member = true)
        repo.setBookGroup(bookId = 1L, groupId = second.id, member = true)
        repo.setBookGroup(bookId = 2L, groupId = second.id, member = true)

        val memberships = repo.observeMemberships().first()
        assertEquals(setOf(first.id, second.id), memberships[1L])
        assertEquals(setOf(second.id), memberships[2L])
        assertNull(memberships[3L])

        repo.setBookGroup(bookId = 1L, groupId = first.id, member = false)
        assertEquals(setOf(second.id), repo.observeMemberships().first()[1L])

        repo.clearBookGroups(1L)
        assertEquals(mapOf(2L to setOf(second.id)), repo.observeMemberships().first())
    }

    @Test
    fun deleteGroupRemovesItsMemberships() = runTest {
        val repo = repository()
        val keep = (repo.createGroup("保留", 10L) as GroupCreateOutcome.Created).group
        val drop = (repo.createGroup("删除", 20L) as GroupCreateOutcome.Created).group
        repo.setBookGroup(1L, keep.id, true)
        repo.setBookGroup(1L, drop.id, true)
        repo.setBookGroup(2L, drop.id, true)

        repo.deleteGroup(drop.id)

        assertEquals(listOf(keep.id), repo.observeGroups().first().map { it.id })
        assertEquals(mapOf(1L to setOf(keep.id)), repo.observeMemberships().first())
    }
}
