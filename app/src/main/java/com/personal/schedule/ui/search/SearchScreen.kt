package com.personal.schedule.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.ui.navigation.Routes
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.course.CourseCard
import com.personal.schedule.ui.navigation.LocalNavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: SearchViewModel = viewModel(factory = viewModelFactory { initializer { SearchViewModel(application.container) } })
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    Scaffold(topBar = { TopAppBar(title = { Text("搜索课程") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(value = query, onValueChange = vm.query::value, label = { Text("课程名或教师") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotBlank() && results.isEmpty()) item { MessageScreen("没有匹配课程") }
            items(results, key = { it.id }) { course ->
                CourseCard(course) { navController.navigate(Routes.detail(course.id)) }
            }
        }
    }
}
