package com.victorious.launch.search

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.victorious.launch.core.search.ContactHit
import com.victorious.launch.core.search.ContactRow
import com.victorious.launch.core.search.ContactSearch
import com.victorious.launch.prefs.AppSettings
import com.victorious.launch.theme.LocalFleetColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Contacts in drawer search. Off until the user turns it on in Settings → Search and allows
 * READ_CONTACTS. Rows are read from the system provider per query, kept in memory only,
 * never logged, never written to prefs or a backup. Call and Text open the dialer and the
 * messaging app with the number filled in; nothing is dialed or sent by VictorLaunch.
 */
object ContactsSource {
    private const val MAX_ROWS = 50

    fun isGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun query(context: Context, text: String): List<ContactRow> {
        val q = text.trim()
        if (q.isEmpty() || !isGranted(context)) return emptyList()
        val uri = Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q))
        val projection =
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )
        val out = mutableListOf<ContactRow>()
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < MAX_ROWS) {
                    out +=
                        ContactRow(
                            contactId = c.getLong(0),
                            lookupKey = c.getString(1).orEmpty(),
                            name = c.getString(2).orEmpty(),
                            phone = c.getString(3).orEmpty(),
                        )
                }
            }
        } catch (_: SecurityException) {
            return emptyList()
        } catch (_: IllegalArgumentException) {
            return emptyList()
        }
        return out
    }
}

@Composable
fun ContactRows(query: String, activity: Activity, settings: AppSettings?) {
    val enabled = settings?.isSearchContactsEnabled() == true
    var hits by remember { mutableStateOf<List<ContactHit>>(emptyList()) }
    LaunchedEffect(query, enabled) {
        hits = emptyList()
        if (!enabled || query.isBlank()) return@LaunchedEffect
        delay(150) // let typing settle before touching the provider
        val rows = withContext(Dispatchers.IO) { ContactsSource.query(activity, query) }
        hits = ContactSearch.rank(rows, query)
    }
    if (hits.isEmpty()) return
    val colors = LocalFleetColors.current
    Column(Modifier.padding(bottom = 4.dp)) {
        hits.forEach { h ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { openContact(activity, h) }, modifier = Modifier.weight(1f)) {
                    Text(
                        if (h.phone.isBlank() || h.phone == h.name) h.name else "${h.name}  ${h.phone}",
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        maxLines = 1,
                    )
                }
                if (h.phone.isNotBlank()) {
                    TextButton(onClick = { start(activity, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", h.phone, null))) }) {
                        Text("Call", color = colors.primary, fontSize = 13.sp)
                    }
                    TextButton(onClick = { start(activity, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", h.phone, null))) }) {
                        Text("Text", color = colors.primary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun openContact(activity: Activity, h: ContactHit) {
    val uri = ContactsContract.Contacts.getLookupUri(h.contactId, h.lookupKey)
    if (uri == null) {
        Toast.makeText(activity, "Contact not found", Toast.LENGTH_SHORT).show()
        return
    }
    start(activity, Intent(Intent.ACTION_VIEW, uri))
}

private fun start(activity: Activity, intent: Intent) {
    try {
        activity.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(activity, "No app on this phone can open that", Toast.LENGTH_SHORT).show()
    }
}
