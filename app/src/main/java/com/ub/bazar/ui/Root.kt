package com.ub.bazar.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ub.bazar.R

enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    Home("home", R.string.tab_home, Icons.Filled.Home),
    List("list", R.string.tab_list, Icons.Filled.ShoppingCart),
    Family("family", R.string.tab_family, Icons.Filled.Person),
    History("history", R.string.tab_history, Icons.Filled.DateRange)
}

@Composable
fun UbBazarRoot(vm: MainViewModel = viewModel()) {
    val nav = rememberNavController()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val editor by vm.editor.collectAsStateWithLifecycle()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val goTo: (Tab) -> Unit = { tab ->
        nav.navigate(tab.route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { goTo(tab) },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = {
                            Text(
                                text = stringResource(tab.label),
                                fontSize = 12.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.Home.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    ui = ui,
                    onStartShopping = { goTo(Tab.List) },
                    onAddItem = vm::openNew,
                    onSetBudget = vm::setBudget
                )
            }
            composable(Tab.List.route) {
                ListScreen(
                    ui = ui,
                    onAdd = vm::openNew,
                    onEdit = vm::openEdit,
                    onToggle = vm::togglePurchased,
                    onFinish = vm::finishShopping
                )
            }
            composable(Tab.Family.route) {
                PlaceholderScreen(R.string.family_title, R.string.family_body, Tab.Family.icon)
            }
            composable(Tab.History.route) {
                PlaceholderScreen(R.string.history_title, R.string.history_body, Tab.History.icon)
            }
        }
    }

    when (val target = editor) {
        null -> Unit
        EditorTarget.New -> ItemEditorDialog(
            existing = null,
            onSave = vm::saveItem,
            onDelete = null,
            onDismiss = vm::closeEditor
        )
        is EditorTarget.Edit -> ItemEditorDialog(
            existing = target.item,
            onSave = vm::saveItem,
            onDelete = { vm.deleteItem(target.item.id) },
            onDismiss = vm::closeEditor
        )
    }
}
