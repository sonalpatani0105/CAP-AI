package com.example.ui.screens.pyq

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.api.PyqPdfDto
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.PyqViewModel
import com.example.data.remote.api.TokenManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PyqScreen(
    viewModel: PyqViewModel
) {
    val selectedTab by viewModel.selectedTab.collectAsState()
    val pdfList by viewModel.pdfList.collectAsState()
    val isLoading by viewModel.isLoadingPdfs.collectAsState()
    val error by viewModel.pdfError.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    val context = LocalContext.current
    val tokenManager = remember { TokenManager(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pyq_screen")
    ) {
        // Tabs
        ScrollableTabRow(
            selectedTabIndex = viewModel.tabs.indexOf(selectedTab).coerceAtLeast(0),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = RoyalBlue,
            edgePadding = 16.dp
        ) {
            viewModel.tabs.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = {
                        searchQuery = ""
                        viewModel.setTab(tab)
                    },
                    text = { Text(tab, fontWeight = FontWeight.Bold) }
                )
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            placeholder = { Text("Search question papers...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            shape = RoundedCornerShape(12.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            )
        )

        // Content Area
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = RoyalBlue
                    )
                }
                error != null -> {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    val filteredList = pdfList.filter {
                        it.title.contains(searchQuery, ignoreCase = true) ||
                        (it.year != null && it.year.contains(searchQuery))
                    }

                    if (filteredList.isEmpty()) {
                        Text(
                            text = if (searchQuery.isNotEmpty()) "No matching PDFs found" else "No PDFs available in this category yet.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredList, key = { it.fileName }) { pdf ->
                                PyqPdfCard(
                                    pdf = pdf,
                                    onDownload = {
                                        downloadPdf(context, pdf, tokenManager.getToken())
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PyqPdfCard(
    pdf: PyqPdfDto,
    onDownload: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onDownload),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(RoyalBlue.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PictureAsPdf,
                    contentDescription = "PDF",
                    tint = RoyalBlue
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pdf.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pdf.year != null) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "Year: ${pdf.year}",
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "PDF Document",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDownload) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Download",
                    tint = RoyalBlue
                )
            }
        }
    }
}

private fun downloadPdf(context: Context, pdf: PyqPdfDto, token: String?) {
    try {
        val backendUrl = com.example.data.remote.api.ApiClient.BASE_URL
        // The endpoint is /api/pyq/:category/download/:filename
        val url = "${backendUrl}api/pyq/${pdf.category.lowercase()}/download/${pdf.fileName}"
        
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(pdf.title)
            .setDescription("Downloading Question Paper...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, pdf.fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
            
        // Add auth token if available
        if (token != null) {
            request.addRequestHeader("Authorization", "Bearer $token")
        }

        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        downloadManager.enqueue(request)
        
        Toast.makeText(context, "Download started...", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Error starting download: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
