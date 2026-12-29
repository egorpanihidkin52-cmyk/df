package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.authStateFlow
import com.example.core.NetworkMonitor
import com.example.data.model.ProductItem
import com.example.data.model.UiState
import com.example.data.repository.AiRepository
import com.example.data.repository.CatalogRepository
import com.example.data.repository.UserRepository
import com.example.ui.components.OfflineBanner
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReviewAnalysisScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StoreIntegrationsScreen
import com.example.ui.theme.SpBgPrimary
import com.example.ui.theme.SpBgSecondary
import com.example.ui.theme.SpPurpleDim
import com.example.ui.theme.SpPurpleGlow
import com.example.ui.theme.SpTextSecondary
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Главная", Icons.Filled.Home, Icons.Outlined.Home),
    SEARCH("Поиск", Icons.Filled.Search, Icons.Outlined.Search),
    AI("AI-чат", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    FAVORITES("Избранное", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
    PROFILE("Профиль", Icons.Filled.Person, Icons.Outlined.Person)
}

private sealed interface SubRoute {
    data object None : SubRoute
    data class ProductDetail(val product: ProductItem) : SubRoute
    data object Stores : SubRoute
    data object Notifications : SubRoute
    data class ReviewAnalysis(val initialTitle: String = "") : SubRoute
    data object Admin : SubRoute
}

@Composable
fun SmartPriceApp(auth: FirebaseAuth = Firebase.auth) {
    var showSplash by remember { mutableStateOf(true) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
    } else {
        val user = currentUser
        if (user == null) {
            AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser automatically */ })
        } else {
            key(user.uid) {
                AuthenticatedAppShell(user = user)
            }
        }
    }
}

@Composable
private fun AuthenticatedAppShell(user: FirebaseUser) {
    val context = LocalContext.current
    val uid = user.uid

    val mainVm: MainViewModel = viewModel(
        key = "main_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(UserRepository(db), CatalogRepository(db), user)
            }
        }
    )

    val aiVm: AiViewModel = viewModel(
        key = "ai_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AiViewModel(AiRepository(), UserRepository(db), CatalogRepository(db), uid)
            }
        }
    )

    val adminVm: AdminViewModel = viewModel(
        key = "admin_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                AdminViewModel(CatalogRepository(db), uid)
            }
        }
    )

    val networkMonitor = remember(context) { NetworkMonitor(context) }
    val isOnline by networkMonitor.isOnline.collectAsStateWithLifecycle(initialValue = true)

    val profileState by mainVm.profileState.collectAsStateWithLifecycle()
    val categoriesState by mainVm.categoriesState.collectAsStateWithLifecycle()
    val recommendationsState by mainVm.recommendationsState.collectAsStateWithLifecycle()
    val productsState by mainVm.productsState.collectAsStateWithLifecycle()
    val storesState by mainVm.storeIntegrationsState.collectAsStateWithLifecycle()
    val favoritesState by mainVm.favoritesState.collectAsStateWithLifecycle()
    val searchHistoryState by mainVm.searchHistoryState.collectAsStateWithLifecycle()
    val recentlyViewedState by mainVm.recentlyViewedState.collectAsStateWithLifecycle()
    val notificationsState by mainVm.notificationsState.collectAsStateWithLifecycle()
    val unreadCount by mainVm.unreadNotificationsCount.collectAsStateWithLifecycle()
    val isAdmin by mainVm.isAdmin.collectAsStateWithLifecycle()
    val searchFilter by mainVm.searchFilter.collectAsStateWithLifecycle()
    val filteredProducts by mainVm.filteredProducts.collectAsStateWithLifecycle()
    val feedback by mainVm.feedbackMessage.collectAsStateWithLifecycle()

    val chatHistoryState by aiVm.chatHistoryState.collectAsStateWithLifecycle()
    val aiStreamState by aiVm.streamState.collectAsStateWithLifecycle()
    val reviewState by aiVm.reviewState.collectAsStateWithLifecycle()
    val savedReviewsState by aiVm.savedReviewsState.collectAsStateWithLifecycle()

    val adminMsg by adminVm.message.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var subRoute by remember { mutableStateOf<SubRoute>(SubRoute.None) }
    var pendingAiPrompt by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        if (!feedback.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedback!!)
            mainVm.clearFeedback()
        }
    }
    LaunchedEffect(adminMsg) {
        if (!adminMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(adminMsg!!)
            adminVm.clearMessage()
        }
    }

    val allProducts = (productsState as? UiState.Success)?.data.orEmpty()
    val favoritesList = (favoritesState as? UiState.Success)?.data.orEmpty()

    // Full-screen secondary destinations with BackHandler
    when (val route = subRoute) {
        is SubRoute.ProductDetail -> {
            ProductDetailScreen(
                product = route.product,
                isFavorite = favoritesList.any { it.productId == route.product.id },
                onBack = { subRoute = SubRoute.None },
                onToggleFavorite = { mainVm.toggleFavorite(route.product) },
                onAskAiAboutProduct = { prompt ->
                    pendingAiPrompt = prompt
                    subRoute = SubRoute.None
                    currentTab = MainTab.AI
                },
                onOpenReviewAnalysis = { title ->
                    subRoute = SubRoute.ReviewAnalysis(title)
                }
            )
            return
        }
        SubRoute.Stores -> {
            StoreIntegrationsScreen(
                storesState = storesState,
                onBack = { subRoute = SubRoute.None }
            )
            return
        }
        SubRoute.Notifications -> {
            NotificationsScreen(
                notificationsState = notificationsState,
                onMarkRead = mainVm::markNotificationRead,
                onDelete = mainVm::deleteNotification,
                onBack = { subRoute = SubRoute.None }
            )
            return
        }
        is SubRoute.ReviewAnalysis -> {
            ReviewAnalysisScreen(
                initialProductTitle = route.initialTitle,
                reviewState = reviewState,
                savedReviewsState = savedReviewsState,
                onAnalyze = aiVm::analyzeReviews,
                onDeleteSaved = aiVm::deleteSavedReview,
                onBack = { subRoute = SubRoute.None }
            )
            return
        }
        SubRoute.Admin -> {
            val usersState by adminVm.usersState.collectAsStateWithLifecycle()
            val logsState by adminVm.serverLogsState.collectAsStateWithLifecycle()
            AdminScreen(
                adminVm = adminVm,
                categoriesState = categoriesState,
                recommendationsState = recommendationsState,
                productsState = productsState,
                storesState = storesState,
                usersState = usersState,
                logsState = logsState,
                onBack = { subRoute = SubRoute.None }
            )
            return
        }
        SubRoute.None -> Unit
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(SpBgPrimary)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = SpBgPrimary,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = SpBgSecondary) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SpPurpleGlow,
                                    selectedTextColor = Color.White,
                                    indicatorColor = SpPurpleDim.copy(alpha = 0.7f),
                                    unselectedIconColor = SpTextSecondary,
                                    unselectedTextColor = SpTextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = SpBgSecondary,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SpPurpleGlow,
                                    selectedTextColor = Color.White,
                                    indicatorColor = SpPurpleDim.copy(alpha = 0.7f),
                                    unselectedIconColor = SpTextSecondary,
                                    unselectedTextColor = SpTextSecondary
                                )
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    OfflineBanner(isOnline = isOnline)
                    Box(modifier = Modifier.weight(1f)) {
                        when (currentTab) {
                            MainTab.HOME -> HomeScreen(
                                categoriesState = categoriesState,
                                productsState = productsState,
                                recommendationsState = recommendationsState,
                                recentlyViewedState = recentlyViewedState,
                                storesState = storesState,
                                unreadNotifications = unreadCount,
                                onSearchSubmit = { q ->
                                    mainVm.submitSearch(q)
                                    currentTab = MainTab.SEARCH
                                },
                                onCategoryClick = { cat ->
                                    mainVm.selectCategoryFilter(cat)
                                    currentTab = MainTab.SEARCH
                                },
                                onProductClick = { product ->
                                    mainVm.recordProductViewed(product)
                                    subRoute = SubRoute.ProductDetail(product)
                                },
                                onOpenAiChat = { prompt ->
                                    pendingAiPrompt = prompt
                                    currentTab = MainTab.AI
                                },
                                onOpenReviewAnalysis = { subRoute = SubRoute.ReviewAnalysis() },
                                onOpenStores = { subRoute = SubRoute.Stores },
                                onOpenNotifications = { subRoute = SubRoute.Notifications }
                            )
                            MainTab.SEARCH -> SearchScreen(
                                filter = searchFilter,
                                filteredProducts = filteredProducts,
                                allProductsState = productsState,
                                categoriesState = categoriesState,
                                searchHistoryState = searchHistoryState,
                                onQueryChange = mainVm::updateSearchQuery,
                                onSubmitSearch = { q -> mainVm.submitSearch(q) },
                                onSelectCategory = mainVm::selectCategoryFilter,
                                onUpdatePriceRange = mainVm::updatePriceRange,
                                onUpdateSort = mainVm::updateSortOption,
                                onResetFilters = mainVm::resetFilters,
                                onToggleCompare = mainVm::toggleCompareSelection,
                                onClearCompare = mainVm::clearCompareSelection,
                                onProductClick = { product ->
                                    mainVm.recordProductViewed(product)
                                    subRoute = SubRoute.ProductDetail(product)
                                },
                                onAskAi = { prompt ->
                                    pendingAiPrompt = prompt
                                    currentTab = MainTab.AI
                                },
                                onOpenStores = { subRoute = SubRoute.Stores }
                            )
                            MainTab.AI -> AiChatScreen(
                                chatHistoryState = chatHistoryState,
                                streamState = aiStreamState,
                                catalogProducts = allProducts,
                                initialPrompt = pendingAiPrompt,
                                onConsumeInitialPrompt = { pendingAiPrompt = null },
                                onSendMessage = aiVm::sendChatMessage,
                                onDismissError = aiVm::dismissChatError,
                                onClearHistory = aiVm::clearHistory
                            )
                            MainTab.FAVORITES -> FavoritesScreen(
                                favoritesState = favoritesState,
                                onToggleAlert = mainVm::updateFavoriteAlert,
                                onRemove = mainVm::removeFavorite,
                                onAddManual = mainVm::addManualFavorite
                            )
                            MainTab.PROFILE -> ProfileScreen(
                                displayNameFallback = user.displayName ?: "Пользователь EF",
                                emailFallback = user.email.orEmpty(),
                                profileState = profileState,
                                searchHistoryState = searchHistoryState,
                                favoritesCount = favoritesList.size,
                                isAdmin = isAdmin,
                                onUpdateSettings = mainVm::updateSettings,
                                onDeleteHistory = mainVm::deleteSearchHistoryEntry,
                                onOpenFavorites = { currentTab = MainTab.FAVORITES },
                                onOpenStores = { subRoute = SubRoute.Stores },
                                onOpenAdmin = { subRoute = SubRoute.Admin }
                            )
                        }
                    }
                }
            }
        }
    }
}
