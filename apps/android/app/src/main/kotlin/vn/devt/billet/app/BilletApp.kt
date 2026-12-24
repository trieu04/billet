package vn.devt.billet.app

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import vn.devt.billet.core.LocalServices
import vn.devt.billet.core.data.SessionState
import vn.devt.billet.core.model.User
import vn.devt.billet.core.ui.Billet
import vn.devt.billet.core.ui.BilletTheme
import vn.devt.billet.core.ui.ConfirmDialog
import vn.devt.billet.core.ui.LocalMoneyVisibility
import vn.devt.billet.feature.auth.ForgotPasswordScreen
import vn.devt.billet.feature.auth.LoginScreen
import vn.devt.billet.feature.auth.RegisterScreen
import vn.devt.billet.feature.expense.CaptureScreen
import vn.devt.billet.feature.expense.DetailScreen
import vn.devt.billet.feature.expense.PhotoFlightOverlay
import vn.devt.billet.feature.expense.ReviewArgs
import vn.devt.billet.feature.expense.ReviewExit
import vn.devt.billet.feature.expense.ReviewScreen
import vn.devt.billet.feature.expense.manualEntryPhoto
import vn.devt.billet.feature.lock.LockOverlay
import vn.devt.billet.feature.notifications.NotificationRoute
import vn.devt.billet.feature.onboarding.IntroExit
import vn.devt.billet.feature.onboarding.IntroScreen
import vn.devt.billet.feature.onboarding.OnboardingFlags
import vn.devt.billet.feature.onboarding.shouldShowIntro
import vn.devt.billet.feature.profile.ProfileScreen
import vn.devt.billet.feature.search.SearchScreen
import vn.devt.billet.feature.settings.SettingsScreen
import vn.devt.billet.feature.settings.SettingsSection
import vn.devt.billet.feature.share.ArrivalDecision
import vn.devt.billet.feature.share.DraftState
import vn.devt.billet.feature.share.SharedImage
import vn.devt.billet.feature.share.decideArrival
import vn.devt.billet.feature.statistics.linkedPeriod
import vn.devt.billet.feature.suggestion.SuggestionSettingsScreen

// Navigation tìm serializer bằng reflection, nên các route không được `private`. So route bằng `hasRoute`,
// không bằng tên lớp: R8 đổi tên lớp trong bản release.
@Serializable
internal data object LoginRoute

@Serializable
internal data object RegisterRoute

@Serializable
internal data object ForgotRoute

@Serializable
internal data object HomeRoute

@Serializable
internal data object IntroRoute

@Serializable
internal data object CaptureRoute

@Serializable
internal data class ReviewRoute(
    val photo: String,
    val capturedAt: Long,
    val categoryCode: String? = null,
    val sharedId: String? = null,
)

@Serializable
internal data class ExpenseRoute(val id: String)

@Serializable
internal data object SearchRoute

@Serializable
internal data object ProfileRoute

@Serializable
internal data object SuggestionsRoute

@Serializable
internal data class SettingsRoute(val section: SettingsSection)

private fun ReviewArgs.route() = ReviewRoute(photo.path, capturedAt.toEpochMilli(), categoryCode, sharedId)
private fun ReviewRoute.args() = ReviewArgs(File(photo), Instant.ofEpochMilli(capturedAt), categoryCode, sharedId)

@Composable
fun BilletApp(container: AppContainer) {
    val services = container.services
    val session by services.session.state.collectAsStateWithLifecycle()
    val settings by services.settings.settings.collectAsStateWithLifecycle()
    val dark = when (settings?.appearance ?: container.savedAppearance) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalServices provides services, LocalMoneyVisibility provides container.money) {
        BilletTheme(dark) {
            Box(Modifier.fillMaxSize().background(Billet.colors.canvas)) {
                when (val state = session) {
                    SessionState.Restoring -> Unit
                    SessionState.SignedOut -> {
                        SystemBars(dark)
                        AuthNavigation()
                    }
                    is SessionState.SignedIn ->
                        CompositionLocalProvider(LocalViewModelStoreOwner provides container.sessionOwner) {
                            SignedIn(container, state.user, dark)
                        }
                }
            }
        }
    }
}

/** Icon thanh trạng thái theo nền thật của app, vì app có thể khác chế độ của hệ thống. */
@Composable
private fun SystemBars(dark: Boolean) {
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}

@Composable
private fun AuthNavigation() {
    val nav = rememberNavController()
    NavHost(nav, LoginRoute) {
        composable<LoginRoute> { LoginScreen({ nav.navigate(RegisterRoute) }, { nav.navigate(ForgotRoute) }) }
        composable<RegisterRoute> { RegisterScreen { nav.popBackStack() } }
        composable<ForgotRoute> { ForgotPasswordScreen { nav.popBackStack() } }
    }
}

@Composable
private fun SignedIn(container: AppContainer, user: User?, themeDark: Boolean) {
    val nav = rememberNavController()
    val home = rememberSaveable(saver = Saver({ it.tab.name }, { HomeState(HomeTab.valueOf(it)) })) { HomeState() }
    val entry by nav.currentBackStackEntryAsState()
    val capturing = entry?.destination?.hasRoute<CaptureRoute>() == true
    val lock = container.lock
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as? FragmentActivity

    SystemBars(themeDark || capturing)
    LaunchedEffect(Unit) { container.push.register() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { container.push.register() } }

    MainNavigation(container, nav, home, user)
    PhotoFlightOverlay(container.flow)
    if (!lock.locked) {
        IntroGate(container, nav)
        NotificationRouter(container, nav, home)
        ShareCoordinator(container, nav)
    } else {
        LockOverlay(
            onUnlock = { activity?.let { scope.launch { lock.unlock(it) } } },
            onLogout = { container.services.scope.launch { container.services.session.logout() } },
        )
    }
}

/** Về Home và bỏ mọi màn phía trên. */
private fun NavHostController.home() {
    popBackStack(HomeRoute, inclusive = false)
}

private fun NavHostController.review(args: ReviewArgs) {
    navigate(args.route()) {
        // Một ảnh chỉ có một màn nhập: thay cả màn chụp lẫn màn nhập cũ.
        popUpTo(HomeRoute)
    }
}

@Composable
private fun MainNavigation(container: AppContainer, nav: NavHostController, home: HomeState, user: User?) {
    val services = container.services
    val scope = rememberCoroutineScope()
    val duration = 260
    NavHost(
        nav,
        HomeRoute,
        enterTransition = { slideIntoContainer(SlideDirection.Start, tween(duration)) { it / 4 } + fadeIn(tween(duration)) },
        exitTransition = { fadeOut(tween(duration)) },
        popEnterTransition = { fadeIn(tween(duration)) },
        popExitTransition = { slideOutOfContainer(SlideDirection.End, tween(duration)) { it / 4 } + fadeOut(tween(duration)) },
    ) {
        composable<HomeRoute> {
            val actions = remember(nav) {
                HomeActions(
                    capture = { nav.navigate(CaptureRoute) { launchSingleTop = true } },
                    search = { nav.navigate(SearchRoute) { launchSingleTop = true } },
                    profile = { nav.navigate(ProfileRoute) { launchSingleTop = true } },
                    expense = { nav.navigate(ExpenseRoute(it)) { launchSingleTop = true } },
                    settings = { nav.navigate(SettingsRoute(it)) { launchSingleTop = true } },
                )
            }
            HomeScreen(home, container.flow, user?.displayName?.trim()?.take(1)?.uppercase()?.ifEmpty { null }, actions)
        }
        composable<IntroRoute> {
            IntroScreen({ exit ->
                // Cờ trên máy bù cho lúc request lỗi; dấu trên server đi theo tài khoản sang máy khác.
                user?.let { OnboardingFlags(services.prefs, it.id).introDone = true }
                services.scope.launch { runCatching { services.settings.update { put("introCompleted", true) } } }
                nav.home()
                when (exit) {
                    IntroExit.Journal -> Unit
                    IntroExit.Capture -> nav.navigate(CaptureRoute)
                    IntroExit.Manual -> scope.launch {
                        try {
                            val sample = manualEntryPhoto()
                            nav.review(ReviewArgs(container.flow.files.fromSample(sample), Instant.now(), sample.categoryCode))
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            nav.navigate(CaptureRoute)
                        }
                    }
                }
            })
        }
        composable<CaptureRoute>(
            enterTransition = { slideIntoContainer(SlideDirection.Up, tween(duration)) },
            popExitTransition = { slideOutOfContainer(SlideDirection.Down, tween(duration)) },
        ) { CaptureScreen(container.flow.files, { nav.popBackStack() }) { nav.review(it) } }
        composable<ReviewRoute>(
            enterTransition = { fadeIn(tween(duration)) },
            // Ảnh tự bay về Nhật ký nên màn nhập biến mất ngay.
            popExitTransition = { if (container.flow.flight != null) ExitTransition.None else fadeOut(tween(duration)) },
            popEnterTransition = { EnterTransition.None },
        ) { entry ->
            val args = entry.toRoute<ReviewRoute>().args()
            ReviewScreen(args, container.engine, container.location, container.flow) { exit ->
                args.sharedId?.let(container.inbox::complete)
                nav.home()
                if (exit == ReviewExit.Camera) nav.navigate(CaptureRoute)
            }
        }
        composable<ExpenseRoute> { entry ->
            DetailScreen(entry.toRoute<ExpenseRoute>().id, container.location, container.flow) { nav.popBackStack() }
        }
        composable<SearchRoute> { entry ->
            SearchScreen(entry.savedStateHandle, { nav.popBackStack() }) { nav.navigate(ExpenseRoute(it)) { launchSingleTop = true } }
        }
        composable<ProfileRoute> {
            ProfileScreen(
                container.lock,
                { nav.popBackStack() },
                { nav.navigate(SettingsRoute(it)) { launchSingleTop = true } },
                { nav.navigate(SuggestionsRoute) { launchSingleTop = true } },
            )
        }
        composable<SuggestionsRoute> { SuggestionSettingsScreen(container.engine) { nav.popBackStack() } }
        composable<SettingsRoute> { entry ->
            SettingsScreen(entry.toRoute<SettingsRoute>().section) { nav.popBackStack() }
        }
    }
}

/** Mở phần giới thiệu một lần cho tài khoản mới; lỗi mạng thì để lần mở app sau. */
@Composable
private fun IntroGate(container: AppContainer, nav: NavHostController) {
    var checked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (checked) return@LaunchedEffect
        val profile = try {
            container.services.settings.profile()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            return@LaunchedEffect
        }
        checked = true
        val done = OnboardingFlags(container.services.prefs, profile.id).introDone
        val atHome = nav.currentDestination?.hasRoute<HomeRoute>() == true
        if (atHome && shouldShowIntro(profile, done, container.inbox.pending != null)) nav.navigate(IntroRoute)
    }
}

@Composable
private fun NotificationRouter(container: AppContainer, nav: NavHostController, home: HomeState) {
    val route by container.push.route.collectAsStateWithLifecycle()
    // Đang nhập dở thì giữ thông báo lại, không cướp mất nội dung chưa lưu.
    val flow = container.flow
    val editing = flow.draft == DraftState.Dirty || flow.draft == DraftState.Saving
    LaunchedEffect(route, editing) {
        val target = route ?: return@LaunchedEffect
        if (editing) return@LaunchedEffect
        container.push.consumeRoute()
        // Ảnh chia sẻ chưa sửa gì thì bỏ luôn, nếu không nó tự mở lại và che mất đích của thông báo.
        flow.reviewSharedId?.let(container.inbox::complete)
        nav.home()
        when (target) {
            NotificationRoute.Capture -> nav.navigate(CaptureRoute)
            is NotificationRoute.Statistics -> home.openStatistics(linkedPeriod(target.period, target.date))
            is NotificationRoute.Expense -> nav.navigate(ExpenseRoute(target.id))
        }
    }
}

/** Đưa ảnh được chia sẻ vào màn nhập, và hỏi trước khi thay một bản đang sửa dở. */
@Composable
private fun ShareCoordinator(container: AppContainer, nav: NavHostController) {
    val inbox = container.inbox
    val flow = container.flow
    val pending = inbox.pending
    var asking by remember { mutableStateOf<SharedImage?>(null) }

    fun open(image: SharedImage) {
        inbox.open(image)
        nav.review(ReviewArgs(image.file, image.receivedAt, sharedId = image.id))
    }
    LaunchedEffect(pending?.id, flow.draft, flow.formActive, flow.reviewSharedId) {
        val image = pending ?: return@LaunchedEffect
        if (image.id == flow.reviewSharedId) return@LaunchedEffect
        val current = nav.currentBackStackEntry
        val restored = current?.destination?.hasRoute<ReviewRoute>() == true &&
            current.toRoute<ReviewRoute>().sharedId == image.id
        if (restored) return@LaunchedEffect
        when (decideArrival(flow.draft, flow.formActive)) {
            ArrivalDecision.Open, ArrivalDecision.Replace -> open(image)
            ArrivalDecision.Ask -> asking = image
            ArrivalDecision.Defer -> Unit
        }
    }
    asking?.takeIf { it.id == pending?.id }?.let { image ->
        ConfirmDialog(
            "Thay bằng ảnh vừa chia sẻ?",
            "Nội dung đang sửa sẽ bị bỏ.",
            "Thay ảnh",
            onConfirm = {
                asking = null
                open(image)
            },
            onDismiss = {
                asking = null
                inbox.complete(image.id)
            },
            dismiss = "Giữ bản đang sửa",
        )
    }
    inbox.error?.let { message ->
        ConfirmDialog("Không thể nhận ảnh", message, "Đã hiểu", inbox::dismissError, inbox::dismissError, dismiss = "Đóng", danger = false)
    }
}
