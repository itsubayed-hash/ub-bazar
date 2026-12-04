package com.ub.bazar.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ub.bazar.R

enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    Home("home", R.string.tab_home, Icons.Filled.Home),
    List("list", R.string.tab_list, Icons.Filled.ShoppingCart),
    Family("family", R.string.tab_family, Icons.Filled.Person),
    History("history", R.string.tab_history, Icons.Filled.DateRange)
}

private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_CATALOG = "catalog"
private const val ROUTE_SHOP = "shop"
private const val ROUTE_DETAIL = "history/{id}"

/** [startTab] is the tab index a notification asked for, or -1. */
@Composable
fun UbBazarRoot(startTab: Int = -1, vm: MainViewModel = viewModel(), familyVm: FamilyViewModel = viewModel()) {
    val nav = rememberNavController()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val editor by vm.editor.collectAsStateWithLifecycle()
    val unread by familyVm.unread.collectAsStateWithLifecycle()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val host = remember { SnackbarHostState() }
    CollectEvents(vm.eventFlow, host, onUndo = vm::undoPurchase, onTell = vm::tellRequester)

    val goTo: (Tab) -> Unit = { tab ->
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    LaunchedEffect(startTab) { if (startTab == 1) goTo(Tab.List) else if (startTab == 2) goTo(Tab.Family) }

    val showBar = Tab.entries.any { it.route == currentRoute }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(host) },
        bottomBar = {
            if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { goTo(tab) },
                        icon = {
                            if (tab == Tab.Family && unread > 0) {
                                BadgedBox(badge = { Badge { Text(if (unread > 99) "99+" else unread.toString()) } }) { Icon(tab.icon, contentDescription = null) }
                            } else Icon(tab.icon, contentDescription = null)
                        },
                        label = {
                            Text(
                                text = stringResource(tab.label), fontSize = 12.sp, maxLines = 2,
                                textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis
                            )
                        },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { padding ->
        NavHost(navController = nav, startDestination = Tab.Home.route, modifier = Modifier.padding(padding)) {
            composable(Tab.Home.route) {
                HomeScreen(
                    ui = ui,
                    onStartShopping = { goTo(Tab.List) },
                    onAddItem = vm::openNew,
                    onSetBudget = vm::setBudget,
                    onSettings = { nav.navigate(ROUTE_SETTINGS) },
                    onCatalog = { nav.navigate(ROUTE_CATALOG) },
                    onQuickAdd = vm::quickAdd,
                    onRemoveFavorite = vm::removeFavorite,
                    onQuickReminder = vm::quickReminder
                )
            }
            composable(Tab.List.route) {
                ListScreen(
                    ui = ui, onAdd = vm::openNew, onEdit = vm::openEdit, onToggle = vm::togglePurchased,
                    onFinish = vm::finishShopping, onShop = { nav.navigate(ROUTE_SHOP) }, onStar = vm::starItem
                )
            }
            composable(Tab.Family.route) { FamilyScreen(familyVm) }
            composable(Tab.History.route) { HistoryScreen(onOpen = { nav.navigate("history/$it") }) }
            composable(ROUTE_SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }) }
            composable(ROUTE_CATALOG) { CatalogScreen(onBack = { nav.popBackStack() }) }
            composable(ROUTE_SHOP) {
                ShoppingModeScreen(
                    ui = ui, onBack = { nav.popBackStack() },
                    onBuy = { item, price -> vm.setPurchased(item, true, price) },
                    onUnbuy = { vm.setPurchased(it, false) },
                    lastPrice = vm::lastPriceFor
                )
            }
            composable(ROUTE_DETAIL, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                HistoryDetailScreen(sessionId = e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
            }
        }
    }

    when (val target = editor) {
        null -> Unit
        EditorTarget.New -> ItemEditorDialog(existing = null, settings = ui.settings, onSave = vm::saveItem, onDelete = null, onDismiss = vm::closeEditor)
        is EditorTarget.Edit -> ItemEditorDialog(
            existing = target.item, settings = ui.settings, onSave = vm::saveItem,
            onDelete = { vm.deleteItem(target.item.id) }, onDismiss = vm::closeEditor
        )
    }
}
