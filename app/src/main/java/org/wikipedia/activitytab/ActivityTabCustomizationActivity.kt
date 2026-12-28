package org.wikipedia.activitytab

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.wikipedia.R
import org.wikipedia.activity.BaseActivity
import org.wikipedia.analytics.eventplatform.ActivityTabEvent
import org.wikipedia.compose.components.WikiTopAppBar
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.settings.SettingsRepository
import org.wikipedia.theme.Theme
import org.wikipedia.util.DeviceUtil

class ActivityTabCustomizationActivity : BaseActivity() {
    private val availableModules = ActivityTabModuleType.availableEntries()
    private val hiddenModules = SettingsRepository.hiddenActivityTabModules
        .stateIn(lifecycleScope, SharingStarted.Eagerly, null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceUtil.setEdgeToEdge(this)
        setContent {
            BaseTheme {
                val currentHiddenModules = hiddenModules.collectAsState().value ?: return@BaseTheme
                CustomizationScreen(
                    onBackButtonClick = {
                        finish()
                    },
                    modules = availableModules,
                    hiddenModules = currentHiddenModules,
                    onModuleCheckedChange = { moduleType, isChecked ->
                        lifecycleScope.launch {
                            SettingsRepository.setActivityTabModuleHidden(moduleType.name, !isChecked)
                        }
                    }
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        submitCustomizationModulesEvent()
    }

    private fun submitCustomizationModulesEvent() {
        val currentHiddenModules = hiddenModules.value ?: return
        fun onOff(moduleType: ActivityTabModuleType) = if (moduleType.name in currentHiddenModules) "off" else "on"
        ActivityTabEvent.submit(
            activeInterface = "activity_tab_customize",
            action = "customize_click",
            timeSpent = onOff(ActivityTabModuleType.TIME_SPENT),
            readingInsight = onOff(ActivityTabModuleType.READING_INSIGHTS),
            editingInsight = onOff(ActivityTabModuleType.EDITING_INSIGHTS),
            impact = onOff(ActivityTabModuleType.IMPACT),
            games = onOff(ActivityTabModuleType.GAMES),
            donations = if (ActivityTabModuleType.DONATIONS in availableModules) onOff(ActivityTabModuleType.DONATIONS) else null,
            timeline = onOff(ActivityTabModuleType.TIMELINE),
            all = when {
                availableModules.all { it.name in currentHiddenModules } -> "off"
                currentHiddenModules.isEmpty() -> "on"
                else -> null
            }
        )
    }

    companion object {
        fun newIntent(context: Context): Intent {
            return Intent(context, ActivityTabCustomizationActivity::class.java)
        }
    }
}

@Composable
fun CustomizationScreen(
    modifier: Modifier = Modifier,
    onBackButtonClick: () -> Unit,
    modules: List<ActivityTabModuleType>,
    hiddenModules: Set<String>,
    onModuleCheckedChange: (ActivityTabModuleType, Boolean) -> Unit
) {
    Scaffold(
        modifier = modifier
            .safeDrawingPadding(),
        topBar = {
            WikiTopAppBar(
                title = stringResource(R.string.activity_tab_menu_customize),
                onNavigationClick = onBackButtonClick
            )
        },
        containerColor = WikipediaTheme.colors.backgroundColor,
        content = { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .padding(paddingValues)
                    .padding(vertical = 16.dp),
            ) {
                item {
                    Text(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 16.dp),
                        text = stringResource(R.string.activity_tab_menu_customize_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = WikipediaTheme.colors.secondaryColor
                    )
                }
                itemsIndexed(modules) { index, moduleType ->
                    CustomizationScreenSwitch(
                        isChecked = moduleType.name !in hiddenModules,
                        title = stringResource(moduleType.title),
                        onCheckedChange = { isChecked ->
                            onModuleCheckedChange(moduleType, isChecked)
                        }
                    )
                    if (index < modules.size - 1) {
                        HorizontalDivider(
                            color = WikipediaTheme.colors.borderColor
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun CustomizationScreenSwitch(
    isChecked: Boolean,
    title: String,
    onCheckedChange: ((Boolean) -> Unit),
    modifier: Modifier = Modifier
) {
    ListItem(
        modifier = modifier,
        colors = ListItemDefaults.colors(
            containerColor = WikipediaTheme.colors.paperColor
        ),
        headlineContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = WikipediaTheme.colors.primaryColor
            )
        },
        trailingContent = {
            Switch(
                checked = isChecked,
                onCheckedChange = {
                    onCheckedChange(it)
                },
                colors = SwitchDefaults.colors(
                    uncheckedTrackColor = WikipediaTheme.colors.paperColor,
                    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                    checkedTrackColor = WikipediaTheme.colors.progressiveColor,
                    checkedThumbColor = WikipediaTheme.colors.paperColor
                )
            )
        }
    )
}

@Preview
@Composable
private fun CustomizationScreenPreview() {
    BaseTheme(
        currentTheme = Theme.LIGHT
    ) {
        CustomizationScreen(
            onBackButtonClick = {},
            modules = ActivityTabModuleType.entries,
            hiddenModules = ActivityTabModuleType.hiddenByDefault,
            onModuleCheckedChange = { _, _ -> }
        )
    }
}
