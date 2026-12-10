package za.co.hbit.scandeck.about

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import za.co.hbit.scandeck.R

// ─── Edit these to fill in the About tab ─────────────────────────────────────────────
// The About section shared by all of Hardus's apps (copied from the About export). Everything app-specific lives in AboutConfig,
// the changelog and the libraries list below; the rest is shared layout.
// Anything left empty falls back to WEBSITE. Links open in the phone's browser or
// messaging app, so the app itself needs no internet permission.
object AboutConfig {
    /** This app's name. Must match its entry in [apps] so its popup hides "Ask for it". */
    const val APP_NAME = "ScanDeck"
    /** The symbol beside the name on the welcome card. */
    const val APP_GLYPH = "▤"
    /** Shown after the version on the welcome card, e.g. "free". */
    const val PRICE_LABEL = "free"
    const val WELCOME = "I make these useful apps for free and hope they help you. I'd love to hear your thoughts, " +
        "and where else I can help."
    /** Above the Donate badge. Say what this app did for them. */
    const val SUPPORT_LINE = "If ScanDeck saved you a trip to the scanner, a small gift keeps these apps free."
    const val COPYRIGHT_YEAR = "2026"
    /** Small print under the licences. Empty hides it. */
    const val LICENCE_FOOTNOTE = "The other apps' names and icons belong to their owners."
    const val WEBSITE = "https://hbit.co.za"
    /** e.g. "you@example.com". Empty hides the e-mail button. */
    const val NAME = "Hardus Bouwer"
    const val EMAIL = "apps@hbit.co.za"
    /** International number, digits only, e.g. "27821234567". Empty hides the WhatsApp button. */
    const val WHATSAPP = ""
    /** PayShap ID shown in the Donate popup (pay it from any South African banking app). */
    const val PAYSHAP_ID = "0723755590@fnb"
    const val SPONSOR_URL = ""   // where "Become a sponsor" goes
    const val CUSTOM_APP_URL = "" // where "Need a custom app?" goes

    val sponsors: List<Sponsor> = listOf(
        // Sponsor(Tier.GOLD, "Joe's Plumbing", "General plumbing", "https://example.com", R.drawable.sponsor_joe),
    )

    /** Small icons, four to a row. Apps without an icon file show [OtherApp.glyph] on a coloured tile. */
    val apps: List<OtherApp> = listOf(
        OtherApp("Disk Scout", "Find what fills your storage", R.drawable.app_diskscout, "Android, Mac, Linux",
            "Shows which folders, files and apps use your storage, finds large files and duplicates so you can clean up, and copies and moves files in a dual-pane file manager. Everything stays on your device."),
        OtherApp("DroidDeck", "Phone ↔ computer link", R.drawable.app_droiddeck, "Android, Mac, Linux",
            "Links your Android phone to your computer: browse the phone's files in Finder or Nautilus, share the clipboard, mirror the screen and get your photos and apps, over your own network with no accounts or cloud."),
        OtherApp("Measurements", "Name to come", glyph = "📏", color = Color(0xFF6FA8FF), about =
            "A measurements app that's still being built. Its name and details are coming soon."),
        OtherApp("PhotoMark", "Edit and annotate photos", R.drawable.app_photomark, "Mac, Android",
            "Paste, drop or open a photo or screenshot, then crop, rotate and resize it, draw and add notes, remove the background, blur or hide private details, and export or copy the result. Laid out like Paint."),
        OtherApp("ReaderDeck", "Fast PDF reader", R.drawable.app_readerdeck, "Android, Mac, Linux, Windows",
            "A small, fast PDF reader built on PDFium, the engine used in Chrome, as a native app on every platform."),
        OtherApp("Sonoff Dashboard", "Smart switch control", glyph = "⚡", color = Color(0xFFFFA94D), about =
            "One dashboard to see and switch your Sonoff smart switches and plugs."),
        OtherApp("Image Preparer", "Product photo cut-outs", R.drawable.app_imagepreparer, "Windows, Mac, Linux",
            "Prepares product photos: removes the background, cleans the edges, positions and rotates the product, converts to black and white or colour, and exports an exact 600 × 450 PNG within a file-size limit. Works offline on your own computer."),
        OtherApp("WatchDesk", "TV & movie tracker", R.drawable.app_watchdesk, "Mac, Android",
            "Keeps track of the series and movies you watch: your library, watch history, episode progress, reminders and lists, with artwork and details from TVmaze, TMDB and others, kept in your own database."),
        OtherApp("ScanDeck", "Document and receipt scanner", R.drawable.app_scandeck, "Android",
            "Scans pages and receipts with the camera: finds the edges, flattens and crops the page, and cleans faded receipts to crisp black on white. Saves a PDF and pictures on your phone and shares them. No internet permission, no ads."),
        OtherApp("CodeDeck", "QR and barcode scanner", glyph = "▦", color = Color(0xFFB48CFF), platforms = "Android", about =
            "Scans QR codes and barcodes with the camera or from a picture, shows exactly what a code holds before anything opens, keeps a history, scans in batches to a CSV file, and makes new codes. No internet permission, no ads."),
        OtherApp("SpeedDeck", "GPS speedometer", glyph = "◔", color = Color(0xFF4FD1A5), platforms = "Android", about =
            "A big, clear GPS speedometer for the car: a dash layout and a windscreen HUD mode, an over-speed warning, and trip recording with distance, top speed and a route file you can open on a map. No internet permission, no ads."),
    )

    /** Paid apps for businesses, shown in their own section under the free ones. */
    val paidApps: List<OtherApp> = listOf(
        OtherApp("ServiceDeck", "Field service and billing", R.drawable.app_servicedeck, "Web",
            "For installation companies: jobs and field work, serialized equipment and stock, and job billing in one place. Built for wireless internet installers."),
        OtherApp("Toolify", "Construction tool management", R.drawable.app_toolify, "Web",
            "Tracks tools, consumables and rentals for construction and scaffolding: what is in the yard, on each site and out on hire, with deliveries, returns, transfers and purchases, and who did what."),
        OtherApp("MailDeck", "Mail server and apps", R.drawable.app_maildeck, "Mac, Linux, Android",
            "Your own mail server with smart sorting and spam filtering, and fast mail apps for your computer and phone."),
    )
}

enum class Tier(val label: String, val color: Color) {
    DIAMOND("Diamond", Color(0xFFB9F2FF)),
    PLATINUM("Platinum", Color(0xFFE5E4E2)),
    GOLD("Gold", Color(0xFFFFD36B)),
    SILVER("Silver", Color(0xFFC9CED6)),
    BRONZE("Bronze", Color(0xFFD9A066)),
}

data class Sponsor(val tier: Tier, val name: String, val line: String, val url: String, @DrawableRes val icon: Int)
data class OtherApp(
    val name: String,
    val line: String,
    @DrawableRes val icon: Int? = null,
    /** Where it runs, shown in the popup. */
    val platforms: String = "",
    /** One or two sentences for the popup: what it is and what it does. */
    val about: String = "",
    val glyph: String = "",
    val color: Color = AboutPalette.green,
    val url: String = "",
)
// ──────────────────────────────────────────────────────────────────────────────────────

private fun openLink(context: Context, url: String, onMessage: (String) -> Unit) {
    val target = url.ifEmpty { AboutConfig.WEBSITE }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        onMessage("No app on this phone can open $target")
    }
}

private fun contactUri(subject: String): String = when {
    AboutConfig.WHATSAPP.isNotEmpty() -> "https://wa.me/${AboutConfig.WHATSAPP}?text=" + Uri.encode(subject)
    AboutConfig.EMAIL.isNotEmpty() -> "mailto:${AboutConfig.EMAIL}?subject=" + Uri.encode(subject)
    else -> AboutConfig.WEBSITE
}

private fun appVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""

/**
 * About / support / contact. Top: the message and "Love this app". Middle: support,
 * sponsors, other apps, contact. Bottom, always visible: "Need a custom app?".
 */
@Composable
fun AboutScreen(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val link: (String) -> Unit = { openLink(context, it, onMessage) }
    // Accordion: every section starts collapsed, and opening one closes the others.
    var openSection by rememberSaveable { mutableStateOf<String?>(null) }
    val toggle: (String) -> Unit = { id -> openSection = if (openSection == id) null else id }
    @Composable
    fun section(
        id: String, glyph: String, title: String, summary: String, icon: Int? = null,
        tint: Color = AboutPalette.green, badge: String? = null, body: @Composable () -> Unit,
    ) = AccordionSection(glyph, title, summary, tint, icon, badge, expanded = openSection == id, onToggle = { toggle(id) }, content = body)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Welcome(context, onMessage) }
            // Short sections stay open; only the long ones fold up.
            item { PlainSection("Support my work") { Support(link, onMessage) } }
            item { PlainSection("Sponsors") { Sponsors(link) } }
            item { section("free", "▦", "My free apps", "${AboutConfig.apps.size} apps · tap one to read more", R.drawable.section_free, badge = "FREE") { OtherApps(link) } }
            if (AboutConfig.paidApps.isNotEmpty()) item { PlainSection("Apps for your business", R.drawable.section_paid, "Paid apps for companies") { PaidApps(link) } }
            item { PlainSection("Get in touch") { Contact(link) } }
            item { PlainSection("Made by AI") { MadeByAi() } }
            item { section("changelog", "↻", "Changelog", "Version ${changelog.first().version} · what's new", R.drawable.section_changelog) { Changelog() } }
            item { section("licences", "§", "Licences", "Open-source libraries in this app", R.drawable.section_licences) { Licences(link) } }
        }
        CustomAppBar { link(AboutConfig.CUSTOM_APP_URL.ifEmpty { contactUri("I need a custom app") }) }
    }
}

/** A section header picture, 44 dp, with an optional word on its lower part. */
@Composable
private fun SectionIcon(@DrawableRes icon: Int, badge: String? = null) {
    Box(Modifier.size(44.dp)) {
        Image(painterResource(icon), contentDescription = null, Modifier.size(44.dp))
        if (badge != null) {
            Text(
                badge,
                Modifier.align(Alignment.TopCenter).offset(y = 28.5.dp),
                color = Color.Black,
                fontSize = 8.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
            )
        }
    }
}

/**
 * An always-open card, for the short sections: a small heading, or with [icon] the same
 * header as the folding sections (picture, title, summary) without the chevron.
 */
@Composable
private fun PlainSection(title: String, icon: Int? = null, summary: String = "", content: @Composable () -> Unit) {
    AboutCard {
        Column {
            if (icon == null) {
                AboutEyebrow(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp))
                Spacer(Modifier.height(10.dp))
            } else {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionIcon(icon)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, color = AboutPalette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        if (summary.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(summary, color = AboutPalette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(AboutPalette.line))
                Spacer(Modifier.height(14.dp))
            }
            content()
        }
    }
}

/**
 * A card that shows only its header (icon, title, one-line summary, chevron) until tapped.
 * The header is a comfortable 72 dp tall so a collapsed list is still easy to read and tap.
 */
@Composable
private fun AccordionSection(
    glyph: String,
    title: String,
    summary: String,
    tint: Color,
    /** A picture for the header; [glyph] on a tinted tile when null. */
    @DrawableRes icon: Int?,
    /** A word printed on the icon (the free-apps icon has room for "FREE" under its squares). */
    badge: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    AboutCard {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    SectionIcon(icon, badge)
                } else {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tint.copy(alpha = 0.14f))
                            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(glyph, color = tint, fontSize = 19.sp) }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = AboutPalette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(summary, color = AboutPalette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text("⌄", Modifier.rotate(turn), color = if (expanded) tint else AboutPalette.muted, fontSize = 22.sp)
            }
            AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(AboutPalette.line))
                    Spacer(Modifier.height(14.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun Welcome(context: Context, onMessage: (String) -> Unit) {
    // Remembered in the app's own preferences file, under its own name so it can't clash.
    val prefs = remember { context.getSharedPreferences("about", Context.MODE_PRIVATE) }
    var loved by remember { mutableStateOf(prefs.getBoolean("loved", false)) }
    AboutCard {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(AboutConfig.APP_GLYPH, color = AboutPalette.green, fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(AboutConfig.APP_NAME, color = AboutPalette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Version ${appVersion(context)} · ${AboutConfig.PRICE_LABEL}", style = aboutMono(10, AboutPalette.muted))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                AboutConfig.WELCOME,
                color = AboutPalette.textSoft, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(14.dp))
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Color(0xFFFF6B81).copy(alpha = if (loved) 0.18f else 0.08f))
                    .border(1.dp, Color(0xFFFF6B81).copy(alpha = 0.45f), shape)
                    .clickable {
                        loved = true
                        prefs.edit().putBoolean("loved", true).apply()
                        onMessage("Thanks, good to know! ❤️")
                    }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (loved) "❤️" else "🤍", fontSize = 18.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (loved) "Thanks, good to know!" else "I love this app",
                    color = Color(0xFFFFB3C0), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun Support(link: (String) -> Unit, onMessage: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    if (open) DonateDialog(link, onMessage, onDismiss = { open = false })
    Box {
        Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    AboutConfig.SUPPORT_LINE,
                    color = AboutPalette.muted, fontSize = 13.sp, lineHeight = 19.sp,
                )
            }
            Spacer(Modifier.width(14.dp))
            DonateBadge { open = true }
        }
    }
}

/** How to donate: PayShap ID (tap to copy) and a button to ask for bank details by e-mail. */
@Composable
private fun DonateDialog(link: (String) -> Unit, onMessage: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Donate", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        text = {
            // Scrolls: a small phone on its side has no room for all of it.
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Thank you! Pay any amount with PayShap from your banking app.",
                    color = AboutPalette.textSoft, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                PayShapMark()
                Spacer(Modifier.height(12.dp))
                Text("ShapID", style = aboutMono(10, AboutPalette.muted), letterSpacing = 1.2.sp)
                Spacer(Modifier.height(4.dp))
                val shape = RoundedCornerShape(10.dp)
                Row(
                    Modifier
                        .clip(shape)
                        .background(AboutPalette.control)
                        .border(1.dp, AboutPalette.controlBorder, shape)
                        .clickable {
                            context.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("ShapID", AboutConfig.PAYSHAP_ID))
                            onMessage("ShapID copied")
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(AboutConfig.PAYSHAP_ID, style = aboutMono(16, AboutPalette.text), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(10.dp))
                    Text("Copy", color = AboutPalette.green, fontSize = 12.sp)
                }
                Spacer(Modifier.height(18.dp))
                AboutActionButton("Request bank details", Modifier.fillMaxWidth(), glyph = "✉") {
                    onDismiss()
                    link("mailto:${AboutConfig.EMAIL}?subject=" + Uri.encode("Bank details for a donation"))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = AboutPalette.muted) } },
    )
}

/** The PayShap logo (supplied by Hardus, res/drawable-nodpi/payshap_logo.png). */
@Composable
private fun PayShapMark() {
    Image(
        painterResource(R.drawable.payshap_logo),
        contentDescription = "PayShap",
        Modifier.width(200.dp).clip(RoundedCornerShape(10.dp)),
    )
}

/** A round "Donate" logo: a heart on a warm coin. */
@Composable
private fun DonateBadge(onClick: () -> Unit) {
    val gold = Color(0xFFFFC94D)
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(gold.copy(alpha = 0.16f))
                .border(2.dp, gold, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("♥", color = Color(0xFFFF6B81), fontSize = 26.sp) }
        Spacer(Modifier.height(4.dp))
        Text("DONATE", style = aboutMono(10, gold), letterSpacing = 1.2.sp)
    }
}

@Composable
private fun Sponsors(link: (String) -> Unit) {
    Box {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            val sponsors = AboutConfig.sponsors.sortedBy { it.tier.ordinal }
            if (sponsors.isEmpty()) {
                Text(
                    "Your business could be here: your logo and one line, seen by everyone who uses these apps.",
                    color = AboutPalette.muted, fontSize = 13.sp, lineHeight = 19.sp,
                )
            }
            for (sponsor in sponsors) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { link(sponsor.url) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painterResource(sponsor.icon), contentDescription = sponsor.name,
                        Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).border(2.dp, sponsor.tier.color, RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sponsor.name, color = AboutPalette.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sponsor.line, color = AboutPalette.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(sponsor.tier.label, style = aboutMono(10, sponsor.tier.color))
                }
            }
            Spacer(Modifier.height(10.dp))
            AboutChip("Become a sponsor →") { link(AboutConfig.SPONSOR_URL.ifEmpty { contactUri("I'd like to sponsor your apps") }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherApps(link: (String) -> Unit) {
    Box {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            AppGrid(AboutConfig.apps, link, askTile = true)
        }
    }
}

@Composable
private fun PaidApps(link: (String) -> Unit) {
    if (AboutConfig.paidApps.isEmpty()) return
    Box {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            Text(
                "Paid apps, set up and supported for your company. Tap one to read more.",
                color = AboutPalette.muted, fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(12.dp))
            AppGrid(AboutConfig.paidApps, link, askTile = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppGrid(apps: List<OtherApp>, link: (String) -> Unit, askTile: Boolean) {
    var open by remember { mutableStateOf<OtherApp?>(null) }
    open?.let { app -> AppInfoDialog(app, paid = !askTile, link = link, onDismiss = { open = null }) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = 4,
    ) {
        for (app in apps) {
            AppTile(app.name, Modifier.weight(1f), { open = app }) { AppIcon(app, 40.dp) }
        }
        if (askTile) AppTile("I need an app for…", Modifier.weight(1f), { link(contactUri("I need an app for…")) }) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, AboutPalette.green.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .background(AboutPalette.green.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) { Text("+", color = AboutPalette.green, fontSize = 22.sp) }
        }
        // Keep the last row's tiles the same width as the others.
        val tiles = apps.size + if (askTile) 1 else 0
        repeat((4 - tiles % 4) % 4) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun AppIcon(app: OtherApp, size: androidx.compose.ui.unit.Dp) {
    val corner = RoundedCornerShape(size / 4)
    if (app.icon != null) {
        Image(painterResource(app.icon), contentDescription = null, Modifier.size(size).clip(corner))
    } else {
        Box(
            Modifier.size(size).clip(corner).background(app.color.copy(alpha = 0.18f))
                .border(1.dp, app.color.copy(alpha = 0.5f), corner),
            contentAlignment = Alignment.Center,
        ) {
            Text(app.glyph, color = app.color, fontSize = (size.value * if (app.glyph.length == 1) 0.55f else 0.4f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** The small popup when an app's icon is tapped: what it is, what it does, where it runs. */
@Composable
private fun AppInfoDialog(app: OtherApp, paid: Boolean, link: (String) -> Unit, onDismiss: () -> Unit) {
    val isThisApp = app.name == AboutConfig.APP_NAME
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(app, 56.dp) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(app.name, textAlign = TextAlign.Center)
                Text(app.line, color = AboutPalette.green, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(app.about.ifEmpty { app.line }, color = AboutPalette.textSoft, fontSize = 14.sp, lineHeight = 20.sp)
                if (app.platforms.isNotEmpty() || paid) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        listOfNotNull(app.platforms.ifEmpty { null }, if (paid) "Paid, for businesses" else if (!isThisApp) "Free" else null)
                            .joinToString(" · "),
                        style = aboutMono(11, AboutPalette.muted),
                    )
                }
            }
        },
        confirmButton = {
            when {
                isThisApp -> Unit
                app.url.isNotEmpty() -> TextButton(onClick = { onDismiss(); link(app.url) }) { Text("Open") }
                else -> TextButton(onClick = {
                    onDismiss()
                    link(contactUri(if (paid) "I'd like to know more about ${app.name}" else "I'd like to try ${app.name}"))
                }) { Text(if (paid) "Ask about it" else "Ask for it") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = AboutPalette.muted) } },
    )
}

@Composable
private fun AppTile(name: String, modifier: Modifier, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Spacer(Modifier.height(5.dp))
        Text(name, color = AboutPalette.textSoft, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Contact(link: (String) -> Unit) {
    Box {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            Text(AboutConfig.NAME, color = AboutPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(AboutConfig.EMAIL, style = aboutMono(12, AboutPalette.green))
            Spacer(Modifier.height(8.dp))
            Text(
                "Questions, ideas or a bug? Send a message: no sign-up, it goes straight to me.",
                color = AboutPalette.muted, fontSize = 13.sp, lineHeight = 19.sp,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (AboutConfig.WHATSAPP.isNotEmpty()) {
                    AboutChip("WhatsApp") { link("https://wa.me/${AboutConfig.WHATSAPP}?text=" + Uri.encode("Hi! About ${AboutConfig.APP_NAME}: ")) }
                }
                if (AboutConfig.EMAIL.isNotEmpty()) {
                    AboutChip("E-mail") { link("mailto:${AboutConfig.EMAIL}?subject=" + Uri.encode(AboutConfig.APP_NAME)) }
                }
                AboutChip("Website") { link(AboutConfig.WEBSITE) }
            }
        }
    }
}

/** Says plainly that the app was made with AI. */
@Composable
private fun MadeByAi() {
    // Claude's terracotta. A neutral spark, not Anthropic's logo: drop the official one in R.drawable to replace it.
    val claude = Color(0xFFD97757)
    Box {
        Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(claude.copy(alpha = 0.15f))
                    .border(1.dp, claude.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { Text("✳", color = claude, fontSize = 26.sp) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Built with Claude", color = AboutPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Designed and directed by ${AboutConfig.NAME}; the code was written with Claude Code by Anthropic.",
                    color = AboutPalette.muted, fontSize = 12.sp, lineHeight = 17.sp,
                )
            }
        }
    }
}

private data class Release(
    val version: String,
    val date: String,
    /** Shown under the version, e.g. "Hardus Bouwer" or "Recommended by Arnold Muller". */
    val credit: String,
    val features: List<String>,
)

/**
 * The changelog, newest first. Add a Release at the top for each new version (and bump
 * versionCode/versionName in build.gradle.kts). Must not be empty: the section summary
 * reads the first entry.
 */
private val changelog = listOf(
    Release(
        "1.1", "December 2026", "Hardus Bouwer",
        listOf(
            "Joins a long slip scanned in overlapping sections into one picture; sections it can't line up are kept whole",
            "Slips archive: the text of archived slips is read on the phone, so you can search by shop, item or amount",
            "Warranties: keep track of what you bought, when the warranty ends, and the slip that proves it",
        ),
    ),
    Release(
        "1.0", "December 2026", "Hardus Bouwer",
        listOf(
            "Scans pages and receipts with the camera, or from a picture in your gallery",
            "Finds the edges, flattens the page and crops it",
            "Receipt style: removes shadows and darkens faded print",
            "Saves a PDF and pictures on your phone, and shares them",
            "Keeps your scans in a list you can search, rename and delete from",
            "English and Afrikaans",
        ),
    ),
)

@Composable
private fun Changelog() {
    Box {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            // Scrolls inside the card once the list outgrows it.
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                changelog.forEachIndexed { index, release ->
                    if (index > 0) {
                        Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(AboutPalette.line))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "v${release.version}",
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AboutPalette.green.copy(alpha = 0.12f))
                                .border(1.dp, AboutPalette.green.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            style = aboutMono(12, AboutPalette.green),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(release.credit, color = AboutPalette.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(release.date, style = aboutMono(10, AboutPalette.dim))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    for (feature in release.features) {
                        Row(Modifier.padding(start = 4.dp, top = 3.dp)) {
                            Text("•", color = AboutPalette.green, fontSize = 13.sp, modifier = Modifier.width(14.dp))
                            Text(feature, color = AboutPalette.textSoft, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

private data class Library(val name: String, val by: String, val version: String)

/**
 * Every library in the release build, under the Apache License 2.0 unless [Library.by] says
 * otherwise. Check with `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`.
 */
private val libraries = listOf(
    Library("Jetpack Compose UI, Foundation and Animation", "Google (AndroidX)", "1.12.1"),
    Library("Compose Material 3", "Google (AndroidX)", "1.4.0"),
    Library("AndroidX Core", "Google (AndroidX)", "1.19.1"),
    Library("AndroidX Activity", "Google (AndroidX)", "1.13.0"),
    Library("AndroidX AppCompat", "Google (AndroidX)", "1.8.0"),
    Library("AndroidX Lifecycle and ViewModel", "Google (AndroidX)", "2.11.0"),
    Library("AndroidX Room and SQLite", "Google (AndroidX)", "2.8.5"),
    Library("AndroidX DataStore", "Google (AndroidX)", "1.3.0"),
    Library("AndroidX ExifInterface", "Google (AndroidX)", "1.0.0"),
    Library("AndroidX SavedState, Emoji2, Window and other AndroidX support libraries", "Google (AndroidX)", "BOM 2026.09.00"),
    Library("Material Symbols (icons)", "Google", ""),
    Library("DataTransport", "Google", "2.3.3"),
    Library("Firebase components and encoders", "Google", ""),
    Library("Kotlin standard library", "JetBrains", "2.4.21"),
    Library("Kotlin coroutines", "JetBrains", "1.9.0"),
    Library("Kotlin serialization core", "JetBrains", "1.7.3"),
    Library("Kotlin atomicfu", "JetBrains", "0.28.0"),
    Library("Okio", "Square", "3.17.0"),
    Library("JetBrains Java annotations", "JetBrains", "23.0.0"),
    Library("JSpecify annotations", "JSpecify", "1.0.0"),
    Library("javax.inject annotations", "JSR-330 Expert Group", "1"),
    Library("Guava ListenableFuture", "Google", "1.0"),
    Library("Protocol Buffers (inside DataStore)", "Google · BSD 3-Clause License", ""),
)

private const val ANDROID_SDK_TERMS = "https://developer.android.com/studio/terms.html"
private const val ML_KIT_TERMS = "https://developers.google.com/ml-kit/terms"

/** Google's own libraries. They are free to use but not open source. */
private val googleLibraries = listOf(
    Library("ML Kit Document Scanner", "ML Kit Terms of Service", "16.0.0"),
    Library("ML Kit Text Recognition (Latin, on the phone)", "ML Kit Terms of Service", "16.0.1"),
    Library("ML Kit common, vision common and image", "ML Kit Terms of Service", "18.11.0"),
    Library("Google Play services (base, basement, tasks)", "Android Software Development Kit License", "18.11.1"),
)

@Composable
private fun LibraryRow(library: Library) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(library.name, color = AboutPalette.textSoft, fontSize = 13.sp, lineHeight = 17.sp)
            Text(library.by, color = AboutPalette.dim, fontSize = 11.sp)
        }
        if (library.version.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(library.version, style = aboutMono(10, AboutPalette.muted))
        }
    }
}

@Composable
private fun Licences(link: (String) -> Unit) {
    val context = LocalContext.current
    var showText by remember { mutableStateOf<Pair<String, Int>?>(null) }
    showText?.let { (title, resource) ->
        val text = remember(resource) {
            runCatching { context.resources.openRawResource(resource).bufferedReader().use { it.readText() } }
                .getOrDefault("https://www.apache.org/licenses/LICENSE-2.0")
        }
        AlertDialog(
            onDismissRequest = { showText = null },
            title = { Text(title) },
            text = {
                Text(
                    text,
                    Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    style = aboutMono(10, AboutPalette.textSoft),
                )
            },
            confirmButton = { TextButton(onClick = { showText = null }) { Text("Close") } },
        )
    }
    Box {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
            Text(
                "${AboutConfig.APP_NAME} ${appVersion(context)} © ${AboutConfig.COPYRIGHT_YEAR} ${AboutConfig.NAME}. Free to use. " +
                    "It's built on these open-source libraries, under the Apache License 2.0 unless noted:",
                color = AboutPalette.muted, fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            for (library in libraries) LibraryRow(library)
            Spacer(Modifier.height(10.dp))
            AboutChip("Read the Apache License 2.0") { showText = "Apache License 2.0" to R.raw.apache_2_0 }
            Spacer(Modifier.height(6.dp))
            AboutChip("Read the BSD 3-Clause License") { showText = "BSD 3-Clause License" to R.raw.bsd_3_clause_protobuf }
            Spacer(Modifier.height(14.dp))
            Text(
                "It also uses these libraries from Google, which are not open source and come under Google's terms:",
                color = AboutPalette.muted, fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            for (library in googleLibraries) LibraryRow(library)
            Spacer(Modifier.height(10.dp))
            AboutChip("ML Kit Terms of Service") { link(ML_KIT_TERMS) }
            Spacer(Modifier.height(6.dp))
            AboutChip("Android SDK License") { link(ANDROID_SDK_TERMS) }
            if (AboutConfig.LICENCE_FOOTNOTE.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(AboutConfig.LICENCE_FOOTNOTE, color = AboutPalette.dim, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
    }
}

/** The last line of the page, pinned to the bottom so it's always in view. */
@Composable
private fun CustomAppBar(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(AboutPalette.panel)
            .border(1.dp, AboutPalette.panelBorder)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Need help with a custom app?", Modifier.weight(1f), color = AboutPalette.textSoft, fontSize = 13.sp)
        Text("Tap here →", color = AboutPalette.green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
