package com.eveai.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eveai.app.R

/** The developer's contact links. Opened only when the user taps one; nothing is sent anywhere otherwise. */
object Contact {
    const val X_URL = "https://x.com/xos71"
    const val INSTAGRAM_URL = "https://www.instagram.com/_vexo69/"
    const val EMAIL = "xos71@hotmail.com"
    const val EMAIL_SUBJECT = "eveAI version 2"

    fun mailtoUri(): Uri = Uri.parse("mailto:$EMAIL?subject=" + Uri.encode(EMAIL_SUBJECT))

    fun openWeb(ctx: Context, url: String) =
        launch(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))

    fun email(ctx: Context) = launch(
        ctx,
        Intent(Intent.ACTION_SENDTO, mailtoUri())
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(EMAIL))
            .putExtra(Intent.EXTRA_SUBJECT, EMAIL_SUBJECT),
    )

    private fun launch(ctx: Context, intent: Intent) {
        try {
            ctx.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, R.string.contact_no_app, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(ctx, R.string.contact_no_app, Toast.LENGTH_SHORT).show()
        }
    }
}

private data class ContactLink(val icon: ImageVector, val label: Int, val open: (Context) -> Unit)

private val LINKS = listOf(
    ContactLink(XLogoIcon, R.string.contact_x) { Contact.openWeb(it, Contact.X_URL) },
    ContactLink(InstagramIcon, R.string.contact_instagram) { Contact.openWeb(it, Contact.INSTAGRAM_URL) },
    ContactLink(Icons.Default.Email, R.string.contact_email) { Contact.email(it) },
)

/** Three tappable rows (Settings). */
@Composable
fun ContactRows() {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    LINKS.forEach { l ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { l.open(ctx) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(cs.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { Icon(l.icon, null, Modifier.size(20.dp), tint = cs.primary) }
            Spacer(Modifier.width(12.dp))
            Text(stringResource(l.label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Compact row of round buttons for the bottom of the drawer. */
@Composable
fun ContactButtons(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.follow_us), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        LINKS.forEach { l ->
            val desc = stringResource(l.label)
            Box(
                Modifier.padding(start = 8.dp).size(40.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.12f))
                    .clickable(onClickLabel = desc) { l.open(ctx) },
                contentAlignment = Alignment.Center,
            ) { Icon(l.icon, desc, Modifier.size(20.dp), tint = cs.primary) }
        }
    }
}
