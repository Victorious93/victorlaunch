package com.victorious.launch.search

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import com.victorious.launch.core.search.SearchExtra
import com.victorious.launch.core.search.SearchExtras
import com.victorious.launch.core.search.SearchExtrasConfig
import com.victorious.launch.core.search.WebSearch
import com.victorious.launch.core.search.WebSearchEngine
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors

/**
 * Calculator, unit-converter and "Search the web" rows for drawer search.
 * Calculator and unit rows are computed on the phone; tapping one copies the result.
 * The web row sends the query to the chosen engine only when tapped.
 */
@Composable
fun SearchExtrasRows(query: String, activity: Activity, settings: AppSettings?) {
    val colors = LocalFleetColors.current
    val config =
        SearchExtrasConfig(
            calculator = settings?.isSearchCalculatorEnabled() ?: true,
            webFallback = settings?.isSearchWebFallbackEnabled() ?: true,
        )
    val extras = SearchExtras.forQuery(query, config)
    if (extras.isEmpty()) return
    val engine = settings?.webSearchEngine() ?: WebSearchEngine.DEFAULT
    Column {
        extras.forEach { extra ->
            when (extra) {
                is SearchExtra.Calculation ->
                    TextButton(onClick = { copy(activity, extra.result) }) {
                        Text("= ${extra.result}   (tap to copy)", color = colors.primary, fontSize = 15.sp)
                    }
                is SearchExtra.UnitConversion ->
                    TextButton(onClick = { copy(activity, extra.result) }) {
                        Text("${extra.text}   (tap to copy)", color = colors.primary, fontSize = 15.sp)
                    }
                is SearchExtra.Web ->
                    TextButton(onClick = { openWebSearch(activity, extra.query, engine, settings?.customSearchTemplate()) }) {
                        val via = if (engine == WebSearchEngine.SYSTEM) "" else " with ${engineTitle(engine, settings)}"
                        Text("Search the web$via: \"${extra.query}\"", color = colors.muted, fontSize = 13.sp)
                    }
            }
        }
    }
}

private fun engineTitle(engine: WebSearchEngine, settings: AppSettings?): String =
    if (engine == WebSearchEngine.CUSTOM) {
        settings?.customSearchTemplate()?.removePrefix("https://")?.substringBefore('/') ?: engine.title
    } else {
        engine.title
    }

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("VictorLaunch result", text))
    Toast.makeText(context, "Copied $text", Toast.LENGTH_SHORT).show()
}

/** Opens [query] on [engine]. Falls back to the phone's search app when no URL can be built. */
fun openWebSearch(activity: Activity, query: String, engine: WebSearchEngine, customTemplate: String?) {
    val url = WebSearch.url(engine, query, customTemplate)
    val intent =
        if (url != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).also { view ->
                // A pinned Victorious Browser owns web search; otherwise the default browser.
                com.victorious.launch.fleet.FleetCapabilityResolver
                    .handoffPackage(activity, com.victorious.launch.core.fleet.FleetFeature.WEB)
                    ?.let { view.setPackage(it) }
            }
        } else {
            Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query.trim())
        }
    try {
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            if (intent.`package` == null) throw e
            activity.startActivity(intent.setPackage(null))
        }
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, "No browser or search app can open this", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(activity, "No browser or search app can open this", Toast.LENGTH_SHORT).show()
    }
}
