package com.example.ui.screens.shortnotes

import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AiStudyNotes
import com.example.data.model.Article
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.ShortNotesDetailUiState
import com.example.ui.viewmodel.ShortNotesDetailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiStudyNotesScreen(
    articleId: String,
    viewModel: ShortNotesDetailViewModel,
    onBack: () -> Unit,
    onNavigateToQuizConfig: (String, String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val article by viewModel.article.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(articleId) {
        viewModel.loadArticleAndCheckCache(articleId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("AI Study Notes", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    article?.let { art ->
                        IconButton(onClick = {
                            if (art.url.isNotBlank()) {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, art.url.toUri()))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Link not available", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.Launch, contentDescription = "Read Original")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (val state = uiState) {
                is ShortNotesDetailUiState.Idle -> {
                    article?.let { art ->
                        IdleArticleView(
                            article = art,
                            onGenerateNotes = { viewModel.generateAiNotes() }
                        )
                    } ?: Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RoyalBlue)
                    }
                }

                is ShortNotesDetailUiState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = RoyalBlue, strokeWidth = 3.dp, modifier = Modifier.size(52.dp))
                        Spacer(modifier = Modifier.height(20.dp))
                        Text("Analyzing news & generating structured AI Study Notes...", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Applying 10-point examination framework", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                is ShortNotesDetailUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(imageVector = Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(text = state.message, fontSize = 14.sp, color = MaterialTheme.colorScheme.error, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = { viewModel.generateAiNotes() },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Retry AI Generation")
                        }
                    }
                }

                is ShortNotesDetailUiState.Success -> {
                    StudyNotesContentView(
                        notes = state.notes,
                        isCached = state.isCached,
                        onRegenerate = { viewModel.generateAiNotes() },
                        onStartQuiz = {
                            onNavigateToQuizConfig(state.notes.easyExplanation, state.notes.title)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun IdleArticleView(
    article: Article,
    onGenerateNotes: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = RoyalBlue.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = article.category.uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(text = article.publishedDate, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = article.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 24.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = article.description.ifBlank { article.content },
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = onGenerateNotes,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generate AI Study Notes", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun StudyNotesContentView(
    notes: AiStudyNotes,
    isCached: Boolean,
    onRegenerate: () -> Unit,
    onStartQuiz: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_study_notes_content"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = RoyalBlue.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = notes.category.uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isCached) {
                                Surface(
                                    color = Color.Green.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text("Cached", fontSize = 10.sp, color = Color(0xFF2E7D32), modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(text = notes.publishedDate, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = notes.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = "Source: ${notes.source}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRegenerate,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Regenerate Fresh Notes", fontSize = 13.sp)
                    }
                }
            }
        }

        // 1. Easy Explanation
        item {
            SectionCard(title = "1. Easy Explanation", icon = Icons.Default.Lightbulb) {
                Text(
                    text = notes.easyExplanation,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 21.sp
                )
            }
        }

        // 2. Why in News?
        item {
            SectionCard(title = "2. Why in News?", icon = Icons.Default.Notifications) {
                Text(
                    text = notes.whyInNews,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 21.sp
                )
            }
        }

        // 3. Background and Context
        item {
            SectionCard(title = "3. Background & Context", icon = Icons.Default.History) {
                Text(
                    text = notes.backgroundAndContext,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 21.sp
                )
            }
        }

        // 4. Important Highlights
        if (notes.importantHighlights.isNotEmpty()) {
            item {
                SectionCard(title = "4. Important Highlights", icon = Icons.Default.Star) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        notes.importantHighlights.forEach { highlight ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text("• ", fontWeight = FontWeight.Bold, color = RoyalBlue)
                                Text(text = highlight, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }
        }

        // 5. Key Takeaways
        if (notes.keyTakeaways.isNotEmpty()) {
            item {
                SectionCard(title = "5. Key Takeaways", icon = Icons.Default.CheckCircle) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        notes.keyTakeaways.forEach { takeaway ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text("✔ ", color = RoyalBlue, fontWeight = FontWeight.Bold)
                                Text(text = takeaway, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }
        }

        // 6. Important Keywords
        if (notes.importantKeywords.isNotEmpty()) {
            item {
                SectionCard(title = "6. Important Keywords", icon = Icons.Default.Key) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        notes.importantKeywords.forEach { kw ->
                            Column {
                                Text(text = kw.term, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RoyalBlue)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = kw.definition, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }
        }

        // 7. Related Concepts
        if (notes.relatedConcepts.isNotEmpty()) {
            item {
                SectionCard(title = "7. Related Concepts", icon = Icons.Default.Hub) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        notes.relatedConcepts.forEach { concept ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = concept,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Exam Relevance
        item {
            SectionCard(title = "8. Exam Relevance", icon = Icons.Default.School) {
                Text(
                    text = notes.examRelevance,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 21.sp
                )
            }
        }

        // 9. Practice Questions (MCQs & Descriptive)
        item {
            SectionCard(title = "9. Practice Questions & MCQs", icon = Icons.Default.Quiz) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (notes.practiceQuestions.isNotEmpty()) {
                        Text("Exam MCQs", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RoyalBlue)
                        notes.practiceQuestions.forEachIndexed { index, q ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Q${index + 1}. ${q.question}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    q.options.forEachIndexed { optIdx, opt ->
                                        val isCorrect = optIdx == q.correctIndex
                                        Text(
                                            text = "${('A' + optIdx)}. $opt",
                                            fontSize = 12.sp,
                                            color = if (isCorrect) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                    if (q.explanation.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(text = "Exp: ${q.explanation}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    if (notes.descriptiveQuestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Mains Descriptive Questions", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RoyalBlue)
                        notes.descriptiveQuestions.forEachIndexed { idx, dq ->
                            Text("• $dq", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 18.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onStartQuiz,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Take Interactive Practice Quiz", fontSize = 13.sp)
                    }
                }
            }
        }

        // 10. Quick Revision
        if (notes.quickRevision.isNotEmpty()) {
            item {
                SectionCard(title = "10. Quick Revision Points", icon = Icons.Default.Speed) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        notes.quickRevision.forEachIndexed { idx, rev ->
                            Row(verticalAlignment = Alignment.Top) {
                                Text("${idx + 1}. ", fontWeight = FontWeight.Bold, color = RoyalBlue)
                                Text(text = rev, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null, tint = RoyalBlue, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = RoyalBlue)
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
