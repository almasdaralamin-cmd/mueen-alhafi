package com.example.ui.screens.library

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FavoriteBookUi
import com.example.data.model.TafsirBook
import com.example.data.model.TafsirEntry
import com.example.data.recitation.ProxyConfig
import com.example.ui.components.SanctuaryEmptyState
import com.example.ui.components.SourceReferenceBanner
import com.example.ui.theme.AmiriFontFamily

@Composable
fun LibraryScreen(
    tafsirBook: TafsirBook?,
    favoriteBooks: List<FavoriteBookUi>,
    onAddFavoriteBook: (title: String, author: String, url: String) -> Unit,
    onDeleteFavoriteBook: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val titles = listOf("التفسير الميسر", "المكتبة الشاملة", "المصادر")

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "المكتبة الدينية والتفاسير",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        )

        PrimaryTabRow(
            selectedTabIndex = selectedSubTab,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            titles.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedSubTab == idx,
                    onClick = { selectedSubTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("library_subtab_$idx")
                )
            }
        }

        when (selectedSubTab) {
            0 -> TafsirMuyassarTab(tafsirBook)
            1 -> ShamelaBooksTab(
                favoriteBooks = favoriteBooks,
                onAddBook = onAddFavoriteBook,
                onDeleteBook = onDeleteFavoriteBook
            )
            2 -> SourcesAndLicensesTab()
        }
    }
}

@Composable
private fun TafsirMuyassarTab(tafsirBook: TafsirBook?) {
    if (tafsirBook == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("جاري تحميل التفسير الميسر...", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    var search by remember { mutableStateOf("") }
    val filtered = remember(tafsirBook, search) {
        if (search.isBlank()) tafsirBook.entries
        else tafsirBook.entries.filter {
            it.surahName.contains(search.trim()) ||
                it.ayahSnippet.contains(search.trim()) ||
                it.tafsir.contains(search.trim())
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("ابحث في التفسير الميسر أو اسم السورة...") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "بحث") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("tafsir_search_input")
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(filtered, key = { it.id }) { entry ->
                TafsirCard(entry)
            }
        }
    }
}

@Composable
private fun TafsirCard(entry: TafsirEntry) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tafsir_card_${entry.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "سورة ${entry.surahName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "الآيات ${entry.ayahRange}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = entry.ayahSnippet,
                    fontFamily = AmiriFontFamily,
                    fontSize = 18.sp,
                    lineHeight = 30.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Text(
                text = entry.tafsir,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 24.sp,
                color = MaterialTheme.colorScheme.onSurface
            )

            SourceReferenceBanner(sourceReference = entry.sourceReference)
        }
    }
}

@Composable
private fun ShamelaBooksTab(
    favoriteBooks: List<FavoriteBookUi>,
    onAddBook: (title: String, author: String, url: String) -> Unit,
    onDeleteBook: (Long) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    fun openSafeExternalUrl(rawUrl: String) {
        if (!ProxyConfig.isValidHttpsUrl(rawUrl)) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "البحث في المكتبة الشاملة (shamela.ws)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "تُفتح الروابط بأمان عبر متصفح النظام الخارجي (Intent.ACTION_VIEW لروابط https:// فقط دون WebView).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("ابحث عن كتاب أو مسألة شرعية...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("shamela_search_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { openSafeExternalUrl(ProxyConfig.buildShamelaSearchUrl(query)) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("shamela_open_search_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("فتح البحث")
                        }
                        FilledTonalButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_favorite_book_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("حفظ رابط")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "الكتب والروابط المحفوظة محلياً (${favoriteBooks.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (favoriteBooks.isEmpty()) {
            item {
                SanctuaryEmptyState(
                    title = "لا توجد كتب محفوظة بعد",
                    description = "احفظ روابط كتبك المفضلة من المكتبة الشاملة (https://) للرجوع إليها سريعاً.",
                    icon = Icons.Outlined.BookmarkAdded
                )
            }
        } else {
            items(favoriteBooks, key = { it.id }) { book ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.LocalLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(book.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    book.author,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { openSafeExternalUrl(book.url) }) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = "فتح في المتصفح",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteBook(book.id) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "حذف الكتاب",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        SourceReferenceBanner(sourceReference = book.sourceReference)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var author by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://shamela.ws/") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("حفظ رابط كتاب (HTTPS فقط)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان الكتاب") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = author,
                        onValueChange = { author = it },
                        label = { Text("المؤلف / الناشر") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("الرابط (https://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddBook(title, author, url)
                        showAddDialog = false
                    },
                    enabled = title.isNotBlank() && ProxyConfig.isValidHttpsUrl(url)
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun SourcesAndLicensesTab() {
    val sources = listOf(
        "مصحف المدينة النبوية برواية حفص عن عاصم" to "مجمع الملك فهد لطباعة المصحف الشريف (مقاطع التسميع وفهرس السور الـ 114 — دون عرض صفحات المصحف).",
        "التفسير الميسر" to "مجمع الملك فهد لطباعة المصحف الشريف — المدينة المنورة.",
        "المختصر في التفسير" to "مركز تفسير للدراسات القرآنية (مقاصد ومحاور السور المفصّلة).",
        "البرهان في توجيه متشابه القرآن" to "الإمام محمود بن حمزة الكرماني (ت 505هـ).",
        "درة التنزيل وغرة التأويل" to "الإمام الخطيب الإسكافي (ت 420هـ).",
        "حصن المسلم من أذكار الكتاب والسنة" to "الشيخ سعيد بن علي بن وهف القحطاني.",
        "الأربعون النووية" to "الإمام محيي الدين يحيى بن شرف النووي (ت 676هـ).",
        "المكتبة الشاملة" to "روابط خارجية آمنة عبر متصفح النظام (https://shamela.ws)."
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Verified,
                        contentDescription = "توثيق",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "يلتزم تطبيق مُعين الحافظ بقاعدة التوثيق الإلزامية (source_reference) أسفل كل نص شرعي أو حديثي أو علمي، ويُمنع اختلاق أي نص أو تخريج، ولا يعرض صفحات المصحف داخل التطبيق.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        items(sources) { (title, detail) ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
