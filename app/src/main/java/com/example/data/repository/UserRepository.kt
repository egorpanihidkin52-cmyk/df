package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.sanitizeFirestoreId
import com.example.data.model.AppNotification
import com.example.data.model.ChatMessage
import com.example.data.model.FavoriteItem
import com.example.data.model.RecentlyViewedItem
import com.example.data.model.ReviewAnalysisRecord
import com.example.data.model.SearchHistoryEntry
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Требуется вход через Google для доступа к данным.")

    private fun <T> safeSnapshotFlow(
        uid: String,
        path: String,
        operation: OperationType,
        source: Flow<T>
    ): Flow<T> = source.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(firestoreError ?: error, operation, path)
        }
        throw error
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Пользователь EF"
            val email = user.email?.takeIf { it.isNotBlank() } ?: "unknown@example.com"
            val photoUrl = user.photoUrl?.toString()?.take(600)
            val isBootstrappedAdmin = user.isEmailVerified &&
                user.email.equals("egor.panihidkin52@gmail.com", ignoreCase = true)

            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName.take(120),
                    "email" to email.take(200),
                    "photoUrl" to photoUrl,
                    "role" to if (isBootstrappedAdmin) "admin" else "user",
                    "priceDropAlerts" to true,
                    "newOfferAlerts" to true,
                    "recommendationAlerts" to true,
                    "notificationFrequency" to "daily",
                    "saveSearchHistory" to true,
                    "shareUsageDiagnostics" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any?>(
                    "displayName" to displayName.take(120),
                    "email" to email.take(200),
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.GET,
                source = db.collection("users").document(userId)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
            )
        )
    }

    suspend fun updateNotificationAndPrivacySettings(
        priceDropAlerts: Boolean,
        newOfferAlerts: Boolean,
        recommendationAlerts: Boolean,
        notificationFrequency: String,
        saveSearchHistory: Boolean,
        shareUsageDiagnostics: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: "unauthenticated"
        val docPath = "users/$uid"
        return try {
            val verifiedUid = requireUserId()
            db.collection("users").document(verifiedUid).update(
                mapOf(
                    "priceDropAlerts" to priceDropAlerts,
                    "newOfferAlerts" to newOfferAlerts,
                    "recommendationAlerts" to recommendationAlerts,
                    "notificationFrequency" to notificationFrequency,
                    "saveSearchHistory" to saveSearchHistory,
                    "shareUsageDiagnostics" to shareUsageDiagnostics,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteItem>> = flow {
        val path = "users/$userId/favorites"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.LIST,
                source = db.collection("users").document(userId)
                    .collection("favorites")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(FavoriteItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    }
            )
        )
    }

    suspend fun saveFavorite(
        productId: String,
        title: String,
        brand: String,
        category: String,
        storeName: String,
        trackedPriceRub: Long,
        targetPriceRub: Long,
        productUrl: String?,
        alertEnabled: Boolean = true
    ): Result<Unit> {
        val docId = sanitizeFirestoreId(productId)
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/favorites/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("favorites").document(docId)
            val existing = ref.get().await()
            val cleanUrl = productUrl?.trim()?.take(600)?.takeIf { it.startsWith("https://") }
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "trackedPriceRub" to trackedPriceRub.coerceIn(0L, 100_000_000L),
                    "targetPriceRub" to targetPriceRub.coerceIn(0L, 100_000_000L),
                    "storeName" to storeName.take(80),
                    "productUrl" to cleanUrl,
                    "alertEnabled" to alertEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "productId" to docId,
                    "title" to title.trim().take(200).ifBlank { "Товар" },
                    "brand" to brand.trim().take(100),
                    "category" to category.trim().take(80),
                    "storeName" to storeName.trim().take(80),
                    "trackedPriceRub" to trackedPriceRub.coerceIn(0L, 100_000_000L),
                    "targetPriceRub" to targetPriceRub.coerceIn(0L, 100_000_000L),
                    "productUrl" to cleanUrl,
                    "alertEnabled" to alertEnabled,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFavorite(favoriteId: String): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/favorites/$favoriteId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("favorites")
                .document(favoriteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeSearchHistory(userId: String): Flow<List<SearchHistoryEntry>> = flow {
        val path = "users/$userId/search_history"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.LIST,
                source = db.collection("users").document(userId)
                    .collection("search_history")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(30)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(SearchHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
            )
        )
    }

    suspend fun addSearchHistory(query: String, category: String): Result<Unit> {
        val trimmed = query.trim().take(200)
        if (trimmed.isEmpty()) return Result.success(Unit)
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/search_history"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("search_history").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "query" to trimmed,
                    "category" to category.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSearchHistoryItem(entryId: String): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/search_history/$entryId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("search_history")
                .document(entryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeRecentlyViewed(userId: String): Flow<List<RecentlyViewedItem>> = flow {
        val path = "users/$userId/recently_viewed"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.LIST,
                source = db.collection("users").document(userId)
                    .collection("recently_viewed")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(RecentlyViewedItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.viewedAt?.seconds ?: 0L }
                            .take(12)
                    }
            )
        )
    }

    suspend fun recordRecentlyViewed(
        productId: String,
        title: String,
        brand: String,
        category: String,
        storeName: String,
        priceRub: Long
    ): Result<Unit> {
        val docId = sanitizeFirestoreId(productId)
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/recently_viewed/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("recently_viewed").document(docId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "title" to title.trim().take(200).ifBlank { "Товар" },
                        "brand" to brand.trim().take(100),
                        "category" to category.trim().take(80),
                        "storeName" to storeName.trim().take(80),
                        "priceRub" to priceRub.coerceIn(0L, 100_000_000L),
                        "viewedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "productId" to docId,
                        "title" to title.trim().take(200).ifBlank { "Товар" },
                        "brand" to brand.trim().take(100),
                        "category" to category.trim().take(80),
                        "storeName" to storeName.trim().take(80),
                        "priceRub" to priceRub.coerceIn(0L, 100_000_000L),
                        "viewedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeChatMessages(userId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/chat_messages"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.LIST,
                source = db.collection("users").document(userId)
                    .collection("chat_messages")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }
            )
        )
    }

    suspend fun saveChatMessage(sender: String, text: String, conversationId: String = "default"): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/chat_messages"
        return try {
            val uid = requireUserId()
            val validSender = if (sender == "ai") "ai" else "user"
            val docRef = db.collection("users").document(uid).collection("chat_messages").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "conversationId" to sanitizeFirestoreId(conversationId),
                    "sender" to validSender,
                    "text" to text.trim().take(12_000).ifBlank { "..." },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(messages: List<ChatMessage>): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/chat_messages"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("chat_messages")
            messages.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { msg ->
                    if (msg.id.isNotBlank()) batch.delete(col.document(msg.id))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeNotifications(userId: String): Flow<List<AppNotification>> = flow {
        val path = "users/$userId/notifications"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.LIST,
                source = db.collection("users").document(userId)
                    .collection("notifications")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    }
            )
        )
    }

    suspend fun createNotification(
        type: String,
        title: String,
        body: String,
        productId: String? = null
    ): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/notifications"
        return try {
            val uid = requireUserId()
            val allowedType = if (type in listOf("price_drop", "new_offer", "recommendation", "system")) type else "system"
            val docRef = db.collection("users").document(uid).collection("notifications").document()
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "type" to allowedType,
                "title" to title.trim().take(200).ifBlank { "Уведомление" },
                "body" to body.trim().take(1000).ifBlank { "Обновление SmartPrice by EF" },
                "productId" to productId?.let { sanitizeFirestoreId(it) },
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("notifications")
                .document(notificationId)
                .update("read", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("notifications")
                .document(notificationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeReviewAnalyses(userId: String): Flow<List<ReviewAnalysisRecord>> = flow {
        val path = "users/$userId/review_analyses"
        emitAll(
            safeSnapshotFlow(
                uid = userId,
                path = path,
                operation = OperationType.LIST,
                source = db.collection("users").document(userId)
                    .collection("review_analyses")
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ReviewAnalysisRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    }
            )
        )
    }

    suspend fun saveReviewAnalysis(record: ReviewAnalysisRecord): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/review_analyses"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("review_analyses").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "productTitle" to record.productTitle.trim().take(200).ifBlank { "Товар" },
                    "sourceName" to record.sourceName.trim().take(120),
                    "sourceReliability" to record.sourceReliability.trim().take(80),
                    "reviewsCount" to record.reviewsCount.coerceIn(0L, 1_000_000L),
                    "overallRating" to record.overallRating.coerceIn(0.0, 5.0),
                    "rawReviewsText" to record.rawReviewsText.trim().take(15_000).ifBlank { "—" },
                    "aiSummary" to record.aiSummary.trim().take(4_000),
                    "pros" to record.pros.take(20).map { it.take(300) },
                    "cons" to record.cons.take(20).map { it.take(300) },
                    "verdict" to record.verdict.trim().take(2_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReviewAnalysis(analysisId: String): Result<Unit> {
        val uidSafe = auth.currentUser?.uid ?: "unauthenticated"
        val path = "users/$uidSafe/review_analyses/$analysisId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("review_analyses")
                .document(analysisId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
