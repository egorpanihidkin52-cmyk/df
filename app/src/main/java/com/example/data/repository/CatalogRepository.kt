package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.sanitizeFirestoreId
import com.example.data.model.CategoryItem
import com.example.data.model.PriceHistoryPoint
import com.example.data.model.ProductItem
import com.example.data.model.RecommendationItem
import com.example.data.model.ServerLogEntry
import com.example.data.model.StoreIntegrationRecord
import com.example.data.model.StoreOffer
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CatalogRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Требуется авторизация через Google.")

    private fun <T> safeFlow(
        uid: String,
        path: String,
        op: OperationType,
        source: Flow<T>
    ): Flow<T> = source.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        if (auth.currentUser?.uid == uid) {
            handleFirestoreError(firestoreError ?: error, op, path)
        }
        throw error
    }

    fun observeCategories(uid: String): Flow<List<CategoryItem>> = flow {
        emitAll(
            safeFlow(
                uid = uid,
                path = "categories",
                op = OperationType.LIST,
                source = db.collection("categories").snapshots().map { snap ->
                    snap.toObjects(CategoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
            )
        )
    }

    fun observeRecommendations(uid: String): Flow<List<RecommendationItem>> = flow {
        emitAll(
            safeFlow(
                uid = uid,
                path = "recommendations",
                op = OperationType.LIST,
                source = db.collection("recommendations").snapshots().map { snap ->
                    snap.toObjects(RecommendationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
            )
        )
    }

    fun observeProducts(uid: String): Flow<List<ProductItem>> = flow {
        emitAll(
            safeFlow(
                uid = uid,
                path = "products",
                op = OperationType.LIST,
                source = db.collection("products").snapshots().map { snap ->
                    snap.toObjects(ProductItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
            )
        )
    }

    fun observeStoreIntegrations(uid: String): Flow<List<StoreIntegrationRecord>> = flow {
        emitAll(
            safeFlow(
                uid = uid,
                path = "store_integrations",
                op = OperationType.LIST,
                source = db.collection("store_integrations").snapshots().map { snap ->
                    snap.toObjects(StoreIntegrationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            )
        )
    }

    fun observeAllUsersAdmin(uid: String): Flow<List<UserProfile>> = flow {
        emitAll(
            safeFlow(
                uid = uid,
                path = "users",
                op = OperationType.LIST,
                source = db.collection("users").snapshots().map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
            )
        )
    }

    fun observeServerLogsAdmin(uid: String): Flow<List<ServerLogEntry>> = flow {
        emitAll(
            safeFlow(
                uid = uid,
                path = "server_logs",
                op = OperationType.LIST,
                source = db.collection("server_logs").snapshots().map { snap ->
                    snap.toObjects(ServerLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
            )
        )
    }

    suspend fun logServerEvent(severity: String, source: String, message: String): Result<Unit> {
        val path = "server_logs"
        return try {
            val uid = requireUserId()
            val allowedSeverity = if (severity in listOf("info", "warning", "error")) severity else "error"
            db.collection(path).document().set(
                mapOf(
                    "userId" to uid,
                    "severity" to allowedSeverity,
                    "source" to source.trim().take(80).ifBlank { "app" },
                    "message" to message.trim().take(1000).ifBlank { "Неизвестное событие" },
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

    suspend fun deleteServerLog(logId: String): Result<Unit> = try {
        requireUserId()
        db.collection("server_logs").document(logId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "server_logs/$logId")
        Result.failure(e)
    }

    suspend fun saveCategory(
        existingId: String?,
        name: String,
        slug: String,
        iconKey: String,
        sortOrder: Long,
        active: Boolean
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() } ?: sanitizeFirestoreId(slug.ifBlank { name })
        val path = "categories/$docId"
        return try {
            requireUserId()
            val ref = db.collection("categories").document(docId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to name.trim().take(80).ifBlank { "Категория" },
                        "slug" to sanitizeFirestoreId(slug.ifBlank { name }).take(80),
                        "iconKey" to iconKey.trim().take(40).ifBlank { "devices" },
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "name" to name.trim().take(80).ifBlank { "Категория" },
                        "slug" to sanitizeFirestoreId(slug.ifBlank { name }).take(80),
                        "iconKey" to iconKey.trim().take(40).ifBlank { "devices" },
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteCategory(categoryId: String): Result<Unit> = try {
        requireUserId()
        db.collection("categories").document(categoryId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "categories/$categoryId")
        Result.failure(e)
    }

    suspend fun saveRecommendation(
        existingId: String?,
        title: String,
        subtitle: String,
        category: String,
        reason: String,
        targetBudgetRub: Long,
        productUrl: String?,
        active: Boolean
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() }
        val path = if (docId != null) "recommendations/$docId" else "recommendations"
        return try {
            val uid = requireUserId()
            val cleanUrl = productUrl?.trim()?.take(600)?.takeIf { it.startsWith("https://") }
            val ref = if (docId != null) {
                db.collection("recommendations").document(docId)
            } else {
                db.collection("recommendations").document()
            }
            if (docId != null && ref.get().await().exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "title" to title.trim().take(160).ifBlank { "Рекомендация" },
                    "subtitle" to subtitle.trim().take(240),
                    "category" to category.trim().take(80).ifBlank { "Смартфоны" },
                    "reason" to reason.trim().take(1000).ifBlank { "Проверенный подбор" },
                    "targetBudgetRub" to targetBudgetRub.coerceIn(0L, 100_000_000L),
                    "productUrl" to cleanUrl,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "title" to title.trim().take(160).ifBlank { "Рекомендация" },
                    "subtitle" to subtitle.trim().take(240),
                    "category" to category.trim().take(80).ifBlank { "Смартфоны" },
                    "reason" to reason.trim().take(1000).ifBlank { "Проверенный подбор" },
                    "targetBudgetRub" to targetBudgetRub.coerceIn(0L, 100_000_000L),
                    "productUrl" to cleanUrl,
                    "active" to active,
                    "createdByUid" to uid,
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

    suspend fun deleteRecommendation(recId: String): Result<Unit> = try {
        requireUserId()
        db.collection("recommendations").document(recId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "recommendations/$recId")
        Result.failure(e)
    }

    suspend fun saveProduct(
        existingId: String?,
        title: String,
        brand: String,
        model: String,
        category: String,
        specs: String,
        rating: Double,
        reviewsCount: Long,
        offers: List<StoreOffer>,
        priceHistory: List<PriceHistoryPoint>,
        popular: Boolean,
        greatDeal: Boolean
    ): Result<Unit> {
        val docId = existingId?.takeIf { it.isNotBlank() }
        val path = if (docId != null) "products/$docId" else "products"
        return try {
            requireUserId()
            val ref = if (docId != null) db.collection("products").document(docId)
            else db.collection("products").document()
            val offersMaps = offers.take(20).map { offer ->
                mapOf(
                    "storeKey" to offer.storeKey,
                    "storeName" to offer.storeName,
                    "priceRub" to offer.priceRub,
                    "productUrl" to offer.productUrl,
                    "updatedLabel" to offer.updatedLabel,
                    "verified" to offer.verified
                )
            }
            val historyMaps = priceHistory.take(60).map { pt ->
                mapOf(
                    "dateLabel" to pt.dateLabel,
                    "priceRub" to pt.priceRub,
                    "storeName" to pt.storeName
                )
            }
            if (docId != null && ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "title" to title.trim().take(200).ifBlank { "Товар" },
                        "brand" to brand.trim().take(100).ifBlank { "—" },
                        "model" to model.trim().take(120),
                        "category" to category.trim().take(80).ifBlank { "Смартфоны" },
                        "specs" to specs.trim().take(4000),
                        "rating" to rating.coerceIn(0.0, 5.0),
                        "reviewsCount" to reviewsCount.coerceIn(0L, 10_000_000L),
                        "offers" to offersMaps,
                        "priceHistory" to historyMaps,
                        "popular" to popular,
                        "greatDeal" to greatDeal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "title" to title.trim().take(200).ifBlank { "Товар" },
                        "brand" to brand.trim().take(100).ifBlank { "—" },
                        "model" to model.trim().take(120),
                        "category" to category.trim().take(80).ifBlank { "Смартфоны" },
                        "specs" to specs.trim().take(4000),
                        "rating" to rating.coerceIn(0.0, 5.0),
                        "reviewsCount" to reviewsCount.coerceIn(0L, 10_000_000L),
                        "offers" to offersMaps,
                        "priceHistory" to historyMaps,
                        "popular" to popular,
                        "greatDeal" to greatDeal,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteProduct(productId: String): Result<Unit> = try {
        requireUserId()
        db.collection("products").document(productId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "products/$productId")
        Result.failure(e)
    }

    suspend fun saveStoreIntegration(
        storeKey: String,
        displayName: String,
        status: String,
        apiEndpoint: String?,
        notes: String
    ): Result<Unit> {
        val docId = sanitizeFirestoreId(storeKey)
        val path = "store_integrations/$docId"
        return try {
            requireUserId()
            val cleanEndpoint = apiEndpoint?.trim()?.take(400)?.takeIf { it.startsWith("https://") }
            val allowedStatus = if (status in listOf("not_configured", "connected", "error", "rate_limited")) status else "not_configured"
            val payload = mutableMapOf<String, Any?>(
                "storeKey" to docId.take(40),
                "displayName" to displayName.trim().take(80),
                "status" to allowedStatus,
                "apiEndpoint" to cleanEndpoint,
                "notes" to notes.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("store_integrations").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
