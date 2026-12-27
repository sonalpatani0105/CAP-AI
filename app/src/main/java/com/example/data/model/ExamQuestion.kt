package com.example.data.model

import java.util.UUID

data class ExamQuestion(
    val id: String = UUID.randomUUID().toString(),
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val difficulty: String = "Medium",
    val category: String = "Current Affairs",
    val relatedConcept: String = "",
    val examType: String = "General"
)
