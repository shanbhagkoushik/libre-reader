package com.reader.app.data.repository

import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.CollectionMemberEntity
import kotlinx.coroutines.flow.Flow

interface CollectionRepository {

    // Collection operations
    suspend fun insert(collection: CollectionEntity): Long

    suspend fun insertAll(collections: List<CollectionEntity>): List<Long>

    suspend fun update(collection: CollectionEntity): Int

    suspend fun deleteByCollectionId(collectionId: String): Int

    suspend fun getByCollectionId(collectionId: String): CollectionEntity?

    suspend fun getById(id: Long): CollectionEntity?

    fun getByType(type: Int): Flow<List<CollectionEntity>>

    fun getChildren(parentId: String): Flow<List<CollectionEntity>>

    fun getUserCollections(): Flow<List<CollectionEntity>>

    fun getSystemCollections(): Flow<List<CollectionEntity>>

    fun getVisibleCollections(): Flow<List<CollectionEntity>>

    fun getAll(): Flow<List<CollectionEntity>>

    suspend fun updateMemberCount(collectionId: String): Int

    suspend fun updateModificationDate(collectionId: String): Int

    // Member operations
    suspend fun addMember(member: CollectionMemberEntity): Long

    suspend fun addMembers(members: List<CollectionMemberEntity>): List<Long>

    suspend fun removeMember(collectionId: String, bookId: String): Int

    suspend fun removeAllMembers(collectionId: String): Int

    fun getMembers(collectionId: String): Flow<List<CollectionMemberEntity>>

    suspend fun getMemberBookIds(collectionId: String): List<String>

    suspend fun getCollectionsForBook(bookId: String): List<String>

    fun getCollectionsContainingBook(bookId: String): Flow<List<CollectionEntity>>

    fun getBooksInCollection(collectionId: String): Flow<List<com.reader.app.core.model.BookEntity>>

    suspend fun getMemberCount(collectionId: String): Int

    suspend fun updateMemberSortOrder(collectionId: String, bookId: String, sortOrder: Int): Int
}