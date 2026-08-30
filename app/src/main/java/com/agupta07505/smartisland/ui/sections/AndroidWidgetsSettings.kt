/*
 * Smart Island (2026)
 * Copyright Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.ui.sections

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.agupta07505.smartisland.data.SmartIslandSettings
import com.agupta07505.smartisland.data.SmartIslandSettingsRepository
import com.agupta07505.smartisland.data.WidgetHeight
import com.agupta07505.smartisland.data.WidgetLayoutSpec
import com.agupta07505.smartisland.data.WidgetWidth
import com.agupta07505.smartisland.ui.SliderSettingItem
import com.agupta07505.smartisland.util.SmartIslandWidgetHost
import kotlinx.coroutines.launch

private const val MAX_WIDGETS_PER_PAGE = 3

private data class WidgetProviderGroup(
    val packageName: String,
    val appName: String,
    val providers: List<AppWidgetProviderInfo>
)

@Composable
fun AndroidWidgetsSettings(
    settings: SmartIslandSettings,
    repository: SmartIslandSettingsRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val host = remember(context) { SmartIslandWidgetHost.acquire(context) }
    DisposableEffect(Unit) { onDispose { SmartIslandWidgetHost.release() } }

    val pages = settings.widgetPages.ifEmpty { settings.widgetIds.map { listOf(it) } }
    var pendingId by remember { mutableIntStateOf(AppWidgetManager.INVALID_APPWIDGET_ID) }
    var pendingPage by remember { mutableIntStateOf(-1) }
    var showWidgetCatalog by remember { mutableStateOf(false) }
    var localPageHeightPercent by remember(settings.widgetPageHeightPercent) {
        mutableFloatStateOf(
            settings.widgetPageHeightPercent.takeIf { it > 0f }
                ?: SmartIslandSettings.DEFAULT_WIDGET_PAGE_HEIGHT_PERCENT
        )
    }

    fun save(updated: List<List<Int>>) {
        scope.launch { repository.setWidgetPages(updated) }
    }

    fun forget(id: Int) {
        if (id > 0) runCatching { host.deleteAppWidgetId(id) }
        save(pages.map { page -> page - id }.filter { it.isNotEmpty() })
        pendingId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    fun keep(id: Int) {
        if (id <= 0) return
        val updated = pages.map { it.toMutableList() }.toMutableList()
        if (pendingPage in updated.indices && updated[pendingPage].size < MAX_WIDGETS_PER_PAGE) {
            updated[pendingPage].add(id)
        } else {
            updated.add(mutableListOf(id))
        }
        save(updated)
        pendingId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingPage = -1
    }

    val configureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId) ?: pendingId
        if (result.resultCode == Activity.RESULT_OK && id > 0) keep(id) else forget(id)
    }

    fun configureOrKeep(id: Int) {
        val configure = manager.getAppWidgetInfo(id)?.configure
        if (configure != null) {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                component = configure
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            }
            runCatching { configureLauncher.launch(intent) }
                .onFailure {
                    forget(id)
                    Toast.makeText(context, "Unable to configure this widget", Toast.LENGTH_SHORT).show()
                }
        } else {
            keep(id)
        }
    }

    val bindLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val id = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId) ?: pendingId
        if (result.resultCode != Activity.RESULT_OK || id <= 0) {
            forget(id)
        } else {
            configureOrKeep(id)
        }
    }

    fun addWidgetTo(pageIndex: Int) {
        pendingPage = pageIndex
        showWidgetCatalog = true
    }

    fun selectProvider(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingId = id
        showWidgetCatalog = false
        if (manager.bindAppWidgetIdIfAllowed(id, info.provider)) {
            configureOrKeep(id)
            return
        }
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        }
        runCatching { bindLauncher.launch(intent) }
            .onFailure {
                forget(id)
                Toast.makeText(context, "Unable to authorize this widget", Toast.LENGTH_SHORT).show()
            }
    }

    if (showWidgetCatalog) {
        WidgetCatalogDialog(
            manager = manager,
            onSelect = ::selectProvider,
            onDismiss = { showWidgetCatalog = false }
        )
    }

    fun movePage(from: Int, to: Int) {
        if (from !in pages.indices || to !in pages.indices) return
        val updated = pages.toMutableList()
        val page = updated.removeAt(from)
        updated.add(to, page)
        save(updated)
    }

    fun moveInsidePage(pageIndex: Int, from: Int, to: Int) {
        if (pageIndex !in pages.indices || from !in pages[pageIndex].indices || to !in pages[pageIndex].indices) return
        val updated = pages.map { it.toMutableList() }.toMutableList()
        val widget = updated[pageIndex].removeAt(from)
        updated[pageIndex].add(to, widget)
        save(updated)
    }

    fun moveToPage(pageIndex: Int, widgetIndex: Int, targetPage: Int) {
        if (pageIndex !in pages.indices || targetPage !in pages.indices ||
            widgetIndex !in pages[pageIndex].indices || pages[targetPage].size >= MAX_WIDGETS_PER_PAGE
        ) return
        val updated = pages.map { it.toMutableList() }.toMutableList()
        val widget = updated[pageIndex].removeAt(widgetIndex)
        updated[targetPage].add(widget)
        save(updated.filter { it.isNotEmpty() })
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Android widget pages", fontWeight = FontWeight.Bold)
            Text(
                "Arrange up to three native widgets on each island page. Previews below are live widgets, not placeholder icons.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hauteur automatique", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Adapte l’Island au contenu de la page.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = settings.widgetPageHeightPercent <= 0f,
                    onCheckedChange = { automatic ->
                        scope.launch {
                            repository.setWidgetPageHeightPercent(
                                if (automatic) 0f else localPageHeightPercent
                            )
                        }
                    }
                )
            }

            if (settings.widgetPageHeightPercent > 0f) {
                SliderSettingItem(
                    label = "Hauteur de la page Widgets",
                    value = localPageHeightPercent,
                    range = SmartIslandSettings.MIN_WIDGET_PAGE_HEIGHT_PERCENT..
                        SmartIslandSettings.MAX_WIDGET_PAGE_HEIGHT_PERCENT,
                    suffix = "%",
                    step = 1f,
                    onValueChange = { localPageHeightPercent = it },
                    onValueChangeFinished = {
                        scope.launch { repository.setWidgetPageHeightPercent(localPageHeightPercent) }
                    }
                )
                Text(
                    "80 % utilise la hauteur maximale. La page Widgets conserve une marge basse de 12 dp et des marges latérales doublées.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            pages.forEachIndexed { pageIndex, widgetIds ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Page ${pageIndex + 1} · ${widgetIds.size}/$MAX_WIDGETS_PER_PAGE",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(enabled = pageIndex > 0, onClick = { movePage(pageIndex, pageIndex - 1) }) { Text("←") }
                            TextButton(enabled = pageIndex < pages.lastIndex, onClick = { movePage(pageIndex, pageIndex + 1) }) { Text("→") }
                        }

                        widgetIds.forEachIndexed { widgetIndex, id ->
                            val info = manager.getAppWidgetInfo(id)
                            if (info != null) {
                                WidgetPreviewCard(
                                    id = id,
                                    info = info,
                                    host = host,
                                    layout = settings.widgetLayouts[id] ?: WidgetLayoutSpec.Default,
                                    canMoveUp = widgetIndex > 0,
                                    canMoveDown = widgetIndex < widgetIds.lastIndex,
                                    canMoveLeft = pageIndex > 0 && pages[pageIndex - 1].size < MAX_WIDGETS_PER_PAGE,
                                    canMoveRight = pageIndex < pages.lastIndex && pages[pageIndex + 1].size < MAX_WIDGETS_PER_PAGE,
                                    onMoveUp = { moveInsidePage(pageIndex, widgetIndex, widgetIndex - 1) },
                                    onMoveDown = { moveInsidePage(pageIndex, widgetIndex, widgetIndex + 1) },
                                    onMoveLeft = { moveToPage(pageIndex, widgetIndex, pageIndex - 1) },
                                    onMoveRight = { moveToPage(pageIndex, widgetIndex, pageIndex + 1) },
                                    onLayoutChange = { layout ->
                                        scope.launch { repository.setWidgetLayout(id, layout) }
                                    },
                                    onRemove = { forget(id) }
                                )
                            } else {
                                UnavailableWidgetCard(id = id, onRemove = { forget(id) })
                            }
                        }

                        OutlinedButton(
                            enabled = widgetIds.size < MAX_WIDGETS_PER_PAGE,
                            onClick = { addWidgetTo(pageIndex) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Add widget to this page") }
                    }
                }
            }

            OutlinedButton(
                onClick = { addWidgetTo(pages.size) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (pages.isEmpty()) "Add an Android widget" else "Create a new widget page")
            }
        }
    }
}

@Composable
private fun WidgetCatalogDialog(
    manager: AppWidgetManager,
    onSelect: (AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val packageManager = context.packageManager
    val groups = remember(manager) {
        manager.installedProviders
            .groupBy { it.provider.packageName }
            .map { (packageName, providers) ->
                val appName = runCatching {
                    val appInfo = packageManager.getApplicationInfo(packageName, 0)
                    packageManager.getApplicationLabel(appInfo).toString()
                }.getOrDefault(packageName)
                WidgetProviderGroup(
                    packageName = packageName,
                    appName = appName,
                    providers = providers.sortedBy { it.loadLabel(packageManager).lowercase() }
                )
            }
            .sortedBy { it.appName.lowercase() }
    }
    var expandedPackage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 760.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Choose an Android widget", fontWeight = FontWeight.Bold)
                        Text(
                            "Grouped by app · ${groups.sumOf { it.providers.size }} widgets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(groups, key = { it.packageName }) { group ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedPackage = if (expandedPackage == group.packageName) null else group.packageName
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(group.appName, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                    Text(
                                        "${group.providers.size}  ${if (expandedPackage == group.packageName) "▲" else "▼"}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (expandedPackage == group.packageName) {
                                    Column(
                                        modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        group.providers.forEach { info ->
                                            WidgetProviderChoice(info = info, onClick = { onSelect(info) })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetProviderChoice(info: AppWidgetProviderInfo, onClick: () -> Unit) {
    val context = LocalContext.current
    val densityDpi = context.resources.displayMetrics.densityDpi
    val preview = remember(info.provider, info.previewImage) {
        runCatching { info.loadPreviewImage(context, densityDpi) }.getOrNull()
            ?: runCatching { info.loadIcon(context, densityDpi) }.getOrNull()
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(info.loadLabel(context.packageManager), fontWeight = FontWeight.SemiBold)
            Text(
                "${info.minWidth} × ${info.minHeight} dp · ${info.provider.shortClassName.substringAfterLast('.')}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AndroidView(
                factory = { imageContext ->
                    ImageView(imageContext).apply {
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        adjustViewBounds = true
                        setImageDrawable(preview)
                    }
                },
                update = { it.setImageDrawable(preview) },
                modifier = Modifier.fillMaxWidth().height(118.dp)
            )
        }
    }
}

@Composable
private fun WidgetPreviewCard(
    id: Int,
    info: AppWidgetProviderInfo,
    host: android.appwidget.AppWidgetHost,
    layout: WidgetLayoutSpec,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onLayoutChange: (WidgetLayoutSpec) -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val packageManager = context.packageManager
    val appLabel = remember(info.provider.packageName) {
        runCatching {
            val appInfo = packageManager.getApplicationInfo(info.provider.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(info.provider.packageName)
    }
    val widgetLabel = remember(info) { info.loadLabel(packageManager) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("$appLabel — $widgetLabel", fontWeight = FontWeight.SemiBold)
            Text(
                "${info.minWidth} × ${info.minHeight} dp · ${info.provider.shortClassName.substringAfterLast('.')}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.08f))
            ) {
                AndroidView(
                    factory = { viewContext ->
                        host.createView(viewContext, id, info).apply {
                            setAppWidget(id, info)
                            setPadding(0, 0, 0, 0)
                            updateAppWidgetSize(Bundle(), 250, 90, 360, 112)
                        }
                    },
                    update = { view ->
                        view.setAppWidget(id, info)
                        view.updateAppWidgetSize(Bundle(), 250, 90, 360, 112)
                    },
                    modifier = Modifier.fillMaxWidth().height(112.dp)
                )
            }
            Text("Largeur dans l’Island", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayoutChoice("Pleine", layout.width == WidgetWidth.Full) {
                    onLayoutChange(layout.copy(width = WidgetWidth.Full))
                }
                LayoutChoice("Demi", layout.width == WidgetWidth.Half) {
                    onLayoutChange(layout.copy(width = WidgetWidth.Half))
                }
            }
            Text("Hauteur", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WidgetHeight.entries.forEach { height ->
                    LayoutChoice(
                        label = when (height) {
                            WidgetHeight.Compact -> "Compacte"
                            WidgetHeight.Standard -> "Standard"
                            WidgetHeight.Tall -> "Haute"
                            WidgetHeight.ExtraTall -> "Très haute"
                        },
                        selected = layout.height == height,
                        onClick = { onLayoutChange(layout.copy(height = height)) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = canMoveUp, onClick = onMoveUp) { Text("↑") }
                TextButton(enabled = canMoveDown, onClick = onMoveDown) { Text("↓") }
                TextButton(enabled = canMoveLeft, onClick = onMoveLeft) { Text("← page") }
                TextButton(enabled = canMoveRight, onClick = onMoveRight) { Text("page →") }
                TextButton(onClick = onRemove) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun LayoutChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.background(
            if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            RoundedCornerShape(10.dp)
        )
    ) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun UnavailableWidgetCard(id: Int, onRemove: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Widget indisponible", fontWeight = FontWeight.Bold)
                Text("L’app du widget a été retirée ou désactivée · ID $id", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onRemove) { Text("Retirer") }
        }
    }
}
