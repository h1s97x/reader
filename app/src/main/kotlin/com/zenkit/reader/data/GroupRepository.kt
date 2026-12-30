package com.zenkit.reader.data

import com.zenkit.reader.domain.BookGroup
import com.zenkit.reader.domain.GroupNames
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface GroupCreateOutcome {
    data class Created(val group: BookGroup) : GroupCreateOutcome

    data class Rejected(val message: String) : GroupCreateOutcome
}

/** 书架自定义分组：创建 / 删除分组，维护书籍与分组的多对多归属关系。 */
interface GroupRepository {
    fun observeGroups(): Flow<List<BookGroup>>

    /** 书籍 id -> 所属分组 id 集合；未归类的书不出现在 Map 中。 */
    fun observeMemberships(): Flow<Map<Long, Set<Long>>>

    suspend fun createGroup(rawName: String, now: Long): GroupCreateOutcome

    suspend fun deleteGroup(groupId: Long)

    suspend fun setBookGroup(bookId: Long, groupId: Long, member: Boolean)

    suspend fun clearBookGroups(bookId: Long)
}

class RoomGroupRepository(
    private val groupDao: GroupDao,
    private val transaction: suspend (suspend () -> Unit) -> Unit,
) : GroupRepository {
    override fun observeGroups(): Flow<List<BookGroup>> =
        groupDao.observeGroups().map { list -> list.map { it.toDomain() } }

    override fun observeMemberships(): Flow<Map<Long, Set<Long>>> =
        groupDao.observeLinks().map { links ->
            links.groupBy({ it.bookId }, { it.groupId })
                .mapValues { (_, ids) -> ids.toSet() }
                .filterValues { it.isNotEmpty() }
        }

    override suspend fun createGroup(rawName: String, now: Long): GroupCreateOutcome {
        val error = GroupNames.validate(rawName)
        if (error != null) return GroupCreateOutcome.Rejected(error)
        val name = GroupNames.normalize(rawName)
        val existing = groupDao.getGroups()
        if (existing.any { it.name == name }) return GroupCreateOutcome.Rejected("已存在同名分组")
        val entity = BookGroupEntity(name = name, createdAt = now)
        return runCatching { groupDao.insertGroup(entity) }.fold(
            onSuccess = { id -> GroupCreateOutcome.Created(entity.copy(id = id).toDomain()) },
            onFailure = { GroupCreateOutcome.Rejected("已存在同名分组") },
        )
    }

    override suspend fun deleteGroup(groupId: Long) {
        transaction {
            groupDao.deleteLinksForGroup(groupId)
            groupDao.deleteGroup(groupId)
        }
    }

    override suspend fun setBookGroup(bookId: Long, groupId: Long, member: Boolean) {
        if (member) {
            groupDao.insertLink(BookGroupLinkEntity(bookId = bookId, groupId = groupId))
        } else {
            groupDao.deleteLink(bookId = bookId, groupId = groupId)
        }
    }

    override suspend fun clearBookGroups(bookId: Long) {
        groupDao.deleteLinksForBook(bookId)
    }
}
