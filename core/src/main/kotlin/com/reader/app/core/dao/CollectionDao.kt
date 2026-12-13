package com.reader.app.core.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.reader.app.core.model.CollectionEntity
import com.reader.app.core.model.CollectionMemberEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

    // Collection operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(collection: CollectionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(collections: List<CollectionEntity>): List<Long>

    @Update
    suspend fun update(collection: CollectionEntity): Int

    @Query("DELETE FROM collections WHERE collection_id = :collectionId")
    suspend fun deleteByCollectionId(collectionId: String): Int

    @Query("SELECT * FROM collections WHERE collection_id = :collectionId")
    suspend fun getByCollectionId(collectionId: String): CollectionEntity?

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun getById(id: Long): CollectionEntity?

    @Query("SELECT * FROM collections WHERE type = :type ORDER BY sort_name ASC")
    fun getByType(type: Int): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE parent_collection_id = :parentId ORDER BY sort_order ASC, sort_name ASC")
    fun getChildren(parentId: String): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE type != :systemType ORDER BY sort_order ASC, sort_name ASC")
    fun getUserCollections(systemType: Int): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE type = :systemType ORDER BY sort_order ASC")
    fun getSystemCollections(systemType: Int): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE is_visible = 1 ORDER BY sort_order ASC, sort_name ASC")
    fun getVisibleCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY sort_order ASC, sort_name ASC")
    fun getAll(): Flow<List<CollectionEntity>>

    @Query("UPDATE collections SET member_count = (SELECT COUNT(*) FROM collection_members WHERE collection_id = collections.collection_id) WHERE collection_id = :collectionId")
    suspend fun updateMemberCount(collectionId: String): Int

    @Query("UPDATE collections SET modification_date = :timestamp WHERE collection_id = :collectionId")
    suspend fun updateModificationDate(collectionId: String, timestamp: Long): Int

    // Collection member operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMember(member: CollectionMemberEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMembers(members: List<CollectionMemberEntity>): List<Long>

    @Query("DELETE FROM collection_members WHERE collection_id = :collectionId AND book_id = :bookId")
    suspend fun removeMember(collectionId: String, bookId: String): Int

    @Query("DELETE FROM collection_members WHERE collection_id = :collectionId")
    suspend fun removeAllMembers(collectionId: String): Int

    @Query("SELECT * FROM collection_members WHERE collection_id = :collectionId ORDER BY sort_order ASC, date_added ASC")
    fun getMembers(collectionId: String): Flow<List<CollectionMemberEntity>>

    @Query("SELECT book_id FROM collection_members WHERE collection_id = :collectionId")
    suspend fun getMemberBookIds(collectionId: String): List<String>

    @Query("SELECT collection_id FROM collection_members WHERE book_id = :bookId")
    suspend fun getCollectionsForBook(bookId: String): List<String>

    @Transaction
    @Query("SELECT c.* FROM collections c INNER JOIN collection_members cm ON c.collection_id = cm.collection_id WHERE cm.book_id = :bookId ORDER BY c.sort_order ASC, c.sort_name ASC")
    fun getCollectionsContainingBook(bookId: String): Flow<List<CollectionEntity>>

    @Transaction
    @Query("SELECT b.* FROM books b INNER JOIN collection_members cm ON b.asset_id = cm.book_id WHERE cm.collection_id = :collectionId ORDER BY cm.sort_order ASC, b.sort_title ASC")
    fun getBooksInCollection(collectionId: String): Flow<List<com.reader.app.core.model.BookEntity>>

    @Query("SELECT COUNT(*) FROM collection_members WHERE collection_id = :collectionId")
    suspend fun getMemberCount(collectionId: String): Int

    @Query("UPDATE collection_members SET sort_order = :sortOrder WHERE collection_id = :collectionId AND book_id = :bookId")
    suspend fun updateMemberSortOrder(collectionId: String, bookId: String, sortOrder: Int): Int
}
