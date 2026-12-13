package com.reader.app.data.repository

import com.reader.app.core.dao.CollectionDao
import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.CollectionMemberEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CollectionRepositoryImpl @Inject constructor(
    private val collectionDao: CollectionDao
) : CollectionRepository {

    override suspend fun insert(collection: CollectionEntity): Long = collectionDao.insert(collection)

    override suspend fun insertAll(collections: List<CollectionEntity>): List<Long> = collectionDao.insertAll(collections)

    override suspend fun update(collection: CollectionEntity): Int = collectionDao.update(collection)

    override suspend fun deleteByCollectionId(collectionId: String): Int = collectionDao.deleteByCollectionId(collectionId)

    override suspend fun getByCollectionId(collectionId: String): CollectionEntity? = collectionDao.getByCollectionId(collectionId)

    override suspend fun getById(id: Long): CollectionEntity? = collectionDao.getById(id)

    override fun getByType(type: Int): Flow<List<CollectionEntity>> = collectionDao.getByType(type)

    override fun getChildren(parentId: String): Flow<List<CollectionEntity>> = collectionDao.getChildren(parentId)

    override fun getUserCollections(): Flow<List<CollectionEntity>> = collectionDao.getUserCollections(CollectionEntity.TYPE_SYSTEM)

    override fun getSystemCollections(): Flow<List<CollectionEntity>> = collectionDao.getSystemCollections(CollectionEntity.TYPE_SYSTEM)

    override fun getVisibleCollections(): Flow<List<CollectionEntity>> = collectionDao.getVisibleCollections()

    override fun getAll(): Flow<List<CollectionEntity>> = collectionDao.getAll()

    override suspend fun updateMemberCount(collectionId: String): Int = collectionDao.updateMemberCount(collectionId)

    override suspend fun updateModificationDate(collectionId: String): Int = collectionDao.updateModificationDate(collectionId, System.currentTimeMillis())

    override suspend fun addMember(member: CollectionMemberEntity): Long = collectionDao.addMember(member)

    override suspend fun addMembers(members: List<CollectionMemberEntity>): List<Long> = collectionDao.addMembers(members)

    override suspend fun removeMember(collectionId: String, bookId: String): Int = collectionDao.removeMember(collectionId, bookId)

    override suspend fun removeAllMembers(collectionId: String): Int = collectionDao.removeAllMembers(collectionId)

    override fun getMembers(collectionId: String): Flow<List<CollectionMemberEntity>> = collectionDao.getMembers(collectionId)

    override suspend fun getMemberBookIds(collectionId: String): List<String> = collectionDao.getMemberBookIds(collectionId)

    override suspend fun getCollectionsForBook(bookId: String): List<String> = collectionDao.getCollectionsForBook(bookId)

    override fun getCollectionsContainingBook(bookId: String): Flow<List<CollectionEntity>> = collectionDao.getCollectionsContainingBook(bookId)

    override fun getBooksInCollection(collectionId: String): Flow<List<com.reader.app.core.model.BookEntity>> = collectionDao.getBooksInCollection(collectionId)

    override suspend fun getMemberCount(collectionId: String): Int = collectionDao.getMemberCount(collectionId)

    override suspend fun updateMemberSortOrder(collectionId: String, bookId: String, sortOrder: Int): Int = collectionDao.updateMemberSortOrder(collectionId, bookId, sortOrder)
}
