package com.example.ui.screens.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.api.DailyQuizReviewDto
import com.example.ui.theme.*
import com.example.ui.viewmodel.DailyQuizViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQuizIntroScreen(
    viewModel: DailyQuizViewModel,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    val status by viewModel.status.collectAsState()
    val isLoading by viewModel.isLoadingStatus.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.fetchStatus()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Daily Current Affairs Quiz", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = RoyalBlue)
            } else if (status != null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .background(RoyalBlue.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Quiz,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(50.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = status?.date ?: "",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Today's Current Affairs",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Test your knowledge of today's news and current events. The quiz contains 30 questions carefully generated from today's updates.",
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Instructions:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            InstructionRow("1", "Contains exactly 30 multiple-choice questions.")
                            InstructionRow("2", "Select the most appropriate answer for each.")
                            InstructionRow("3", "You can go back and change your answers before submitting.")
                            InstructionRow("4", "Your progress is saved automatically.")
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    val buttonText = if (status?.status == "in_progress") "Continue Quiz" else "Start Quiz"
                    Button(
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(buttonText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Could not load quiz status", color = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { viewModel.fetchStatus() }) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}

@Composable
fun InstructionRow(num: String, text: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text("$num.", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RoyalBlue)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQuizActiveScreen(
    viewModel: DailyQuizViewModel,
    onBack: () -> Unit,
    onFinish: (String) -> Unit
) {
    val quizData by viewModel.quizData.collectAsState()
    val isLoading by viewModel.isLoadingQuiz.collectAsState()
    val isSubmitting by viewModel.isSubmitting.collectAsState()
    val error by viewModel.quizError.collectAsState()

    var currentIndex by remember { mutableStateOf(0) }
    var selectedAnswers by remember { mutableStateOf(mapOf<String, Int>()) }
    var showConfirmSubmit by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.startQuiz()
    }

    LaunchedEffect(quizData) {
        quizData?.let { data ->
            currentIndex = data.currentQuestionIndex
            selectedAnswers = data.answers ?: emptyMap()
        }
    }

    BackHandler {
        if (!isSubmitting) {
            viewModel.saveProgress(selectedAnswers, currentIndex)
            onBack()
        }
    }

    if (showConfirmSubmit && quizData != null) {
        val total = quizData!!.questions?.size ?: 30
        val attempted = selectedAnswers.size
        val unattempted = total - attempted
        AlertDialog(
            onDismissRequest = { showConfirmSubmit = false },
            title = { Text("Submit Quiz?") },
            text = { Text("You have answered $attempted out of $total questions.\nUnanswered: $unattempted") },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmSubmit = false
                        viewModel.submitQuiz(selectedAnswers) { success ->
                            if (success) {
                                onFinish(quizData!!.quizDate ?: "")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
                ) {
                    Text("Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSubmit = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val current = (currentIndex + 1)
                    val total = quizData?.questions?.size ?: 30
                    Text("Question $current of $total", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.saveProgress(selectedAnswers, currentIndex)
                        onBack()
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            if (quizData?.questions != null && !isLoading) {
                val total = quizData!!.questions!!.size
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentIndex > 0) {
                            OutlinedButton(onClick = {
                                viewModel.saveProgress(selectedAnswers, currentIndex - 1)
                                currentIndex--
                            }) {
                                Text("Previous")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        if (currentIndex < total - 1) {
                            Button(
                                onClick = {
                                    viewModel.saveProgress(selectedAnswers, currentIndex + 1)
                                    currentIndex++
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
                            ) {
                                Text("Next")
                            }
                        } else {
                            Button(
                                onClick = { showConfirmSubmit = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                            ) {
                                Text("Submit")
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isLoading || isSubmitting) {
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = RoyalBlue)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(if (isSubmitting) "Submitting..." else "Loading quiz...")
                }
            } else if (error != null) {
                Column(modifier = Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error ?: "Error", color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = { viewModel.startQuiz() }) { Text("Retry") }
                }
            } else if (quizData?.questions != null) {
                val questions = quizData!!.questions!!
                if (questions.isNotEmpty()) {
                    val q = questions[currentIndex]
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { (currentIndex + 1) / questions.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                            color = RoyalBlue
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = RoyalBlue.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = q.category,
                                color = RoyalBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = q.question,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 26.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        q.options.forEachIndexed { optIndex, optionText ->
                            val isSelected = selectedAnswers[q.id.toString()] == optIndex
                            val bgColor = if (isSelected) RoyalBlue.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface
                            val borderColor = if (isSelected) RoyalBlue else MaterialTheme.colorScheme.outlineVariant

                            Card(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable {
                                    selectedAnswers = selectedAnswers.toMutableMap().apply {
                                        put(q.id.toString(), optIndex)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
                                colors = CardDefaults.cardColors(containerColor = bgColor)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = null,
                                        colors = RadioButtonDefaults.colors(selectedColor = RoyalBlue)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = optionText,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQuizResultScreen(
    dateStr: String,
    viewModel: DailyQuizViewModel,
    onBack: () -> Unit
) {
    val result by viewModel.quizResult.collectAsState()
    val isLoading by viewModel.isLoadingStatus.collectAsState()

    var showReview by remember { mutableStateOf(false) }

    LaunchedEffect(dateStr) {
        viewModel.fetchResult(dateStr)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (showReview) "Review Answers" else "Quiz Result", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (showReview) showReview = false else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = RoyalBlue)
            } else if (result != null) {
                if (showReview) {
                    ReviewList(result!!.review ?: emptyList())
                } else {
                    ResultSummary(result = result!!, onViewReview = { showReview = true }, onDone = onBack)
                }
            } else {
                Column(modifier = Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Could not load result", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun ResultSummary(
    result: com.example.data.remote.api.DailyQuizResultResponse,
    onViewReview: () -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .clip(CircleShape)
                .background(if (result.percentage >= 50) Color(0xFF10B981).copy(alpha = 0.1f) else Color(0xFFEF4444).copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (result.percentage >= 50) Icons.Default.Star else Icons.Default.Check,
                contentDescription = null,
                tint = if (result.percentage >= 50) Color(0xFF10B981) else Color(0xFFEF4444),
                modifier = Modifier.size(50.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Score: ${result.score} / ${result.totalQuestions}",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = "${result.percentage}%",
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                ResultRow("Correct Answers", result.correctAnswers.toString(), Color(0xFF10B981))
                Spacer(modifier = Modifier.height(12.dp))
                ResultRow("Incorrect Answers", result.incorrectAnswers.toString(), Color(0xFFEF4444))
                Spacer(modifier = Modifier.height(12.dp))
                ResultRow("Unattempted", result.unattempted.toString(), Color.Gray)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        OutlinedButton(
            onClick = onViewReview,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, RoyalBlue)
        ) {
            Text("Review Answers", color = RoyalBlue, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("Return Home", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ResultRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
fun ReviewList(reviews: List<DailyQuizReviewDto>) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(reviews) { rev ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question ${rev.id + 1}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (rev.selectedOption == null) {
                            Text("Unattempted", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        } else if (rev.isCorrect) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Correct", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Close, null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Incorrect", color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = rev.question,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 22.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    rev.options.forEachIndexed { idx, opt ->
                        val isCorrectAns = idx == rev.correctIndex
                        val isSelected = idx == rev.selectedOption

                        val bgColor = when {
                            isCorrectAns -> Color(0xFF10B981).copy(alpha = 0.1f)
                            isSelected && !isCorrectAns -> Color(0xFFEF4444).copy(alpha = 0.1f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }

                        val textColor = when {
                            isCorrectAns -> Color(0xFF10B981)
                            isSelected && !isCorrectAns -> Color(0xFFEF4444)
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(8.dp)).background(bgColor).padding(12.dp)
                        ) {
                            Text(opt, color = textColor, fontSize = 14.sp, fontWeight = if (isCorrectAns || isSelected) FontWeight.Bold else FontWeight.Normal)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = RoyalBlue.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Explanation:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RoyalBlue)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(rev.explanation, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (rev.source.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Source: ${rev.source}", fontSize = 11.sp, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
        }
    }
}
